package dev.cld.kingdoms.war;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.city.Landmark;
import dev.cld.kingdoms.net.Net;
import dev.cld.kingdoms.quest.Camps;
import dev.cld.kingdoms.squad.Soldier;
import dev.cld.kingdoms.squad.Squad;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;

// Отделение вассалов (ответ 63 анкеты механик): город или замок, где недовольство долго держится у предела,
// откладывается в новую державу отступников. Видов отступников четыре на народ, у каждого свой оплот по проекту скилла
// (build.py rebel1-rebel4): вольная лига, братство меча, мятежный владетель, община. Бывший сюзерен идёт войной вернуть своё.
public final class Secede {
    private static final String TAG = "cld_khold";
    private static final int UP = 2, BAD = 3, LEFT = 4;
    // названия держав по народу (север, срединные земли, пустыня) и виду отступников
    private static final String[][] NAMES = {
            {"Торговый двор %s", "Братство %s", "Вольное ярлство %s", "Тинг %s"},
            {"Вольный город %s", "Орден %s", "Баронство %s", "Община %s"},
            {"Торговая лига %s", "Братство песков %s", "Вольный эмират %s", "Обитель %s"}};

    private Secede() {}

    private static String hold(int site) { return "hold|" + site; }

    // раз в игровой день: счёт дней недовольства и судьба подавленных мятежей
    static void day(MinecraftServer server, Realm realm, long day) {
        if (!Cfg.SECEDE.get()) return;
        for (Kingdom k : new java.util.ArrayList<>(realm.kingdoms)) {
            if (k.rebel == 0 || k.gone) continue;
            Site cap = realm.site(k.capital);
            if (cap != null && cap.kingdom == k.id) continue;
            // оплот взят: державы отступников больше нет, остатки земель возвращаются сюзерену
            Kingdom lord = realm.kingdom(k.from);
            k.gone = true;
            // люди оплота уходят, башня остаётся пустой
            if (cap != null && realm.flags.getOrDefault(hold(cap.id), 0) == UP) realm.flags.put(hold(cap.id), LEFT);
            for (Site s : realm.sites) {
                if (s.kingdom != k.id || lord == null) continue;
                s.kingdom = lord.id;
                s.parent = lord.capital;
                Conquest.taken(server, realm, s, lord);
                realm.flags.remove("exodus|" + s.id);
            }
            realm.wars.removeIf(w -> w.a == k.id || w.b == k.id);
            Sim.news(server, realm, day, "secede_end", k.name, lord == null ? "" : lord.name);
            for (ServerPlayer p : server.getPlayerList().getPlayers()) Net.sync(p);
        }
        grow(server, realm, day);
        for (Site s : new java.util.ArrayList<>(realm.sites)) {
            if (s.type != SiteType.CITY && s.type != SiteType.CASTLE) continue;
            Kingdom k = realm.kingdom(s.kingdom);
            String key = "secede|" + s.id;
            if (k == null || k.gone || k.capital == s.id || s.unrest < Cfg.SECEDE_AT.get()) {
                realm.flags.remove(key);
                continue;
            }
            int n = realm.flags.merge(key, 1, Integer::sum);
            if (n < Cfg.SECEDE_DAYS.get()) continue;
            realm.flags.remove(key);
            // не чаще одного отделения в 20 дней на весь мир и только от державы, где останется хотя бы два поселения
            if (day - realm.flags.getOrDefault("secede_last", -100) < 20) continue;
            now(server, realm, s, day);
        }
    }

    // Новая столица не остаётся замком с парой дворов: раз в несколько дней она прибавляет ступень роста.
    // Пока идёт война за саму столицу, не строят.
    private static void grow(MinecraftServer server, Realm realm, long day) {
        if (!Cfg.GROW.get()) return;
        for (Kingdom k : realm.kingdoms) {
            if (k.gone) continue;
            Site s = realm.site(k.capital);
            if (s == null || s.kingdom != k.id || s.type == SiteType.CAPITAL || s.state != Site.BUILT || s.grow >= Cfg.GROW_MAX.get()) continue;
            String key = "grown|" + s.id;
            if (!realm.flags.containsKey(key)) {
                realm.flags.put(key, (int) day);
                continue;
            }
            if (day - realm.flags.get(key) < Cfg.GROW_DAYS.get()) continue;
            boolean siege = false;
            for (War w : realm.wars) if (w.target == s.id) siege = true;
            if (siege) continue;
            if (!dev.cld.kingdoms.city.CityBuilder.grow(realm, s).isEmpty()) continue;
            realm.flags.put(key, (int) day);
            Sim.news(server, realm, day, "grow", s.name, k.name);
        }
    }

    // отделение прямо сейчас; строка с итогом для команды проверки
    public static String now(MinecraftServer server, Realm realm, Site s, long day) {
        Kingdom old = realm.kingdom(s.kingdom);
        if (old == null || old.capital == s.id) return "столица не отделяется";
        int left = 0;
        for (Site o : realm.sites) if (o.kingdom == old.id && o.type != SiteType.RUIN && o.id != s.id && o.parent != s.id) left++;
        if (left < 2) return "у державы останется меньше двух поселений";
        Kingdom nk = new Kingdom();
        nk.id = realm.kingdoms.size();
        nk.nation = old.nation;
        nk.seed = s.seed ^ (day * 0x9E3779B97F4A7C15L);
        nk.pack = old.pack;
        nk.rebel = 1 + (int) Math.floorMod(nk.seed >>> 7, 4L);
        nk.from = old.id;
        nk.capital = s.id;
        nk.treasury = 150;
        nk.tax = 8;
        nk.name = String.format(NAMES[Math.min(old.nation.ordinal(), NAMES.length - 1)][nk.rebel - 1], s.name);
        nk.relations.put(old.id, -70);
        old.relations.put(nk.id, -70);
        realm.kingdoms.add(nk);
        // за городом уходят его замки и деревни
        for (Site o : realm.sites) {
            if (o.id != s.id && o.parent != s.id || o.kingdom != old.id) continue;
            o.kingdom = nk.id;
            if (o.id == s.id) o.parent = -1;
            o.unrest = 10;
            Conquest.taken(server, realm, o, nk);
            // свои же жители никуда не уходят
            realm.flags.remove("exodus|" + o.id);
        }
        realm.flags.put("secede_last", (int) day);
        realm.flags.put(hold(s.id), 1);
        Sim.news(server, realm, day, "secede", s.name, old.name, nk.name);
        // сюзерен идёт возвращать своё, если руки не связаны другой войной
        if (Sim.warOf(realm, old.id) == null) {
            War w = new War();
            w.a = old.id;
            w.b = nk.id;
            w.cause = 4;
            w.start = day;
            w.end = day + 10;
            w.goal = War.CAPTURE;
            w.target = s.id;
            realm.wars.add(w);
            Sim.news(server, realm, day, "secede_war", old.name, nk.name, s.name, w.end - day);
        }
        realm.setDirty();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) Net.sync(p);
        KingdomsMod.LOG.info("{} отделился от {}: {}, вид отступников {}", s.name, old.name, nk.name, nk.rebel);
        return nk.name + ", вид " + nk.rebel;
    }

    // раз в секунду, работа раз в 5 секунд: оплот у стен мятежной столицы и его люди
    public static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.SECEDE.get() || server.getTickCount() % 100 != 47) return;
        ServerLevel level = server.overworld();
        for (Kingdom k : realm.kingdoms) {
            if (k.rebel == 0) continue;
            if (k.gone) {
                leave(level, realm, k);
                continue;
            }
            Site s = realm.site(k.capital);
            if (s == null || s.kingdom != k.id || s.state == Site.PLAN) continue;
            int st = realm.flags.getOrDefault(hold(s.id), 0);
            if (st == 0 || st == BAD) continue;
            boolean near = false;
            for (ServerPlayer p : level.players()) if (!p.isSpectator() && s.dist(p.getX(), p.getZ()) < s.land() + 120) near = true;
            if (!near) continue;
            if (st == 1) st = build(level, realm, s, k);
            if (st == UP) men(level, realm, s, k);
        }
    }

    private static void leave(ServerLevel level, Realm realm, Kingdom k) {
        if (realm.flags.getOrDefault(hold(k.capital), 0) != LEFT) return;
        int x = realm.flags.getOrDefault(hold(k.capital) + "|x", 0), y = realm.flags.getOrDefault(hold(k.capital) + "|y", 64), z = realm.flags.getOrDefault(hold(k.capital) + "|z", 0);
        if (!dev.cld.kingdoms.world.Chunks.ready(level, x >> 4, z >> 4)) return;
        for (Soldier m : level.getEntitiesOfClass(Soldier.class, new AABB(x - 48, y - 30, z - 48, x + 48, y + 50, z + 48), e -> e.getPersistentData().getInt(TAG) == k.capital + 1)) m.discard();
        realm.flags.remove(hold(k.capital));
        realm.setDirty();
    }

    private static int build(ServerLevel level, Realm realm, Site s, Kingdom k) {
        // город уже отделялся раньше: старый оплот занимают снова, второй не строят
        if (realm.flags.containsKey(hold(s.id) + "|x")) {
            realm.flags.put(hold(s.id), UP);
            realm.setDirty();
            return UP;
        }
        String kind = "rebel" + k.rebel;
        int[] size = Landmark.size(kind);
        // вне земли поселения, по очереди с четырёх сторон
        int side = realm.flags.getOrDefault(hold(s.id) + "|side", 0);
        int r = s.land() + 22;
        int ax = s.x + (side == 1 ? r : side == 3 ? -r : 0), az = s.z + (side == 0 ? r : side == 2 ? -r : 0);
        int[] at = Camps.place(level, realm, ax, az, kind, k.nation, size[0], size[1], null);
        if (at != null && at.length == 0) return 1;
        if (at == null) {
            if (side < 3) {
                realm.flags.put(hold(s.id) + "|side", side + 1);
                return 1;
            }
            realm.flags.put(hold(s.id), BAD);
            realm.setDirty();
            KingdomsMod.LOG.info("Оплот отступников у {}: места нет", s.name);
            return BAD;
        }
        realm.flags.put(hold(s.id), UP);
        realm.flags.put(hold(s.id) + "|x", at[0]);
        realm.flags.put(hold(s.id) + "|y", at[1]);
        realm.flags.put(hold(s.id) + "|z", at[2]);
        realm.setDirty();
        KingdomsMod.LOG.info("Оплот отступников {} у {} поставлен: {} {} {}", kind, s.name, at[0], at[1], at[2]);
        for (ServerPlayer p : level.players()) if (s.dist(p.getX(), p.getZ()) < s.land() + 120) p.sendSystemMessage(Component.translatable("cld_kingdoms.secede.hold", s.name).withStyle(ChatFormatting.YELLOW));
        return UP;
    }

    // у входа глава отступников и двое стражей
    private static void men(ServerLevel level, Realm realm, Site s, Kingdom k) {
        int x = realm.flags.getOrDefault(hold(s.id) + "|x", 0), y = realm.flags.getOrDefault(hold(s.id) + "|y", 64), z = realm.flags.getOrDefault(hold(s.id) + "|z", 0);
        if (!dev.cld.kingdoms.world.Chunks.ready(level, x >> 4, z >> 4)) return;
        int[] size = Landmark.size("rebel" + k.rebel);
        int have = level.getEntitiesOfClass(Soldier.class, new AABB(x - 40, y - 20, z - 40, x + 40, y + 40, z + 40), e -> e.getPersistentData().getInt(TAG) == s.id + 1).size();
        for (int i = have; i < 3; i++) {
            // вход с севера: люди стоят перед ним
            BlockPos post = Squad.free(level, new BlockPos(x + (i - 1) * 2, y + 1, z - size[1] / 2 - 1));
            Soldier m = Squad.spawn(level, post, k, null, i == 1 ? 4 : 3);
            if (m == null) continue;
            if (i != 1) m.setKind(Soldier.SPEAR);
            m.garb = Soldier.G_REBEL + ((k.rebel - 1) & 3);
            m.setCustomName(Component.translatable(i == 1 ? "cld_kingdoms.secede.head" : "cld_kingdoms.secede.guard"));
            m.getPersistentData().putInt(TAG, s.id + 1);
            m.setOrder(Soldier.GUARD);
            m.setPersistenceRequired();
        }
    }
}
