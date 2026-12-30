package dev.cld.kingdoms.war;

import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.squad.Soldier;
import dev.cld.kingdoms.squad.Squad;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Names;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

// Личная гвардия короля-игрока (ответ 75 анкеты механик): до четырёх именных гвардейцев, у каждого своя история и преданность.
// Нанимает капитан столицы, жалованье из казны. Преданные прикрывают короля от убийц, обиженный уходит.
public final class Guard {
    private Guard() {}

    public static final int MAX = 4, PRICE = 40, WAGE = 3, STORIES = 8;
    public static final String TAG = "cld_guard";

    private static String key(Kingdom k, int i) { return "guard|" + k.id + "|" + i; }

    // преданность гвардейца 1-100 или 0, если места никто не занял
    static int loyalty(Realm realm, Kingdom k, int i) { return realm.flags.getOrDefault(key(k, i), 0); }

    private static long seed(Realm realm, Kingdom k, int i) { return k.seed * 13 + i * 6151L + realm.flags.getOrDefault(key(k, i) + "|ep", 0) * 389L; }

    static String name(Realm realm, Kingdom k, int i) {
        long s = seed(realm, k, i);
        return Names.person(k.nation, s, false) + " " + Residents.surname(k.nation, s ^ 0x5EED);
    }

    private static int story(Realm realm, Kingdom k, int i) { return (int) Math.floorMod(seed(realm, k, i), (long) STORIES); }

    private static void leave(Realm realm, Kingdom k, int i) {
        realm.flags.remove(key(k, i));
        realm.flags.merge(key(k, i) + "|ep", 1, Integer::sum);
        realm.setDirty();
    }

    static void clear(Realm realm, Kingdom k) {
        for (int i = 0; i < MAX; i++) if (loyalty(realm, k, i) > 0) leave(realm, k, i);
    }

    static void shift(Realm realm, Kingdom k, int delta) {
        for (int i = 0; i < MAX; i++) {
            int l = loyalty(realm, k, i);
            if (l > 0) realm.flags.put(key(k, i), Math.max(1, Math.min(100, l + delta)));
        }
    }

    // сколько гвардейцев готовы закрыть короля собой
    static int loyal(Realm realm, Kingdom k) {
        int n = 0;
        for (int i = 0; i < MAX; i++) if (loyalty(realm, k, i) >= 60) n++;
        return n;
    }

    // раз в день: жалованье, преданность растёт у сытых и падает у забытых
    static void day(MinecraftServer server, Realm realm, Kingdom k) {
        if (k.player == null) return;
        ServerPlayer king = server.getPlayerList().getPlayer(k.player);
        for (int i = 0; i < MAX; i++) {
            int l = loyalty(realm, k, i);
            if (l <= 0) continue;
            if (k.treasury >= WAGE) {
                k.treasury -= WAGE;
                l = Math.min(100, l + 2);
            } else l -= 10;
            if (l <= 0) {
                String who = name(realm, k, i);
                leave(realm, k, i);
                discard(server.overworld(), k, i);
                if (king != null) king.sendSystemMessage(tr("guard.left", who).withStyle(ChatFormatting.RED));
                continue;
            }
            realm.flags.put(key(k, i), l);
        }
        realm.setDirty();
    }

    private static int tag(Kingdom k, int i) { return k.id * 8 + i + 1; }

    private static void discard(ServerLevel level, Kingdom k, int i) {
        for (var e : level.getAllEntities()) if (e instanceof Soldier s && s.getPersistentData().getInt(TAG) == tag(k, i)) s.discard();
    }

    // гвардеец пал в бою: он ранен, два дня его не позвать, обиды нет
    public static boolean fallen(ServerLevel level, Soldier s) {
        int t = s.getPersistentData().getInt(TAG);
        if (t <= 0) return false;
        Realm realm = Realm.get(level.getServer());
        Kingdom k = realm.kingdom((t - 1) / 8);
        int i = (t - 1) % 8;
        if (k != null && loyalty(realm, k, i) > 0) {
            realm.flags.put(key(k, i) + "|hurt", (int) realm.simDay + 2);
            realm.setDirty();
            ServerPlayer king = k.player == null ? null : level.getServer().getPlayerList().getPlayer(k.player);
            if (king != null) king.sendSystemMessage(tr("guard.hurt", name(realm, k, i)).withStyle(ChatFormatting.GRAY));
        }
        return true;
    }

    public static void topics(List<String> out, Realm realm, ServerPlayer p, Site site, Kingdom k, String role, String topic) {
        if (!Residents.CAPTAIN.equals(role) || site.id != k.capital || !Crown.king(k, p.getUUID())) return;
        if (!topic.startsWith("guard")) {
            out.add("guard");
            return;
        }
        int have = 0;
        for (int i = 0; i < MAX; i++) if (loyalty(realm, k, i) > 0) have++;
        if (have < MAX) out.add("guard_hire");
        if (have > 0) out.add("guard_call");
    }

    public static MutableComponent talk(String topic, ServerLevel level, Realm realm, ServerPlayer p, Kingdom k) {
        if (!Crown.king(k, p.getUUID())) return tr("court.not_king");
        if (topic.equals("guard_hire")) {
            int slot = -1;
            for (int i = MAX - 1; i >= 0; i--) if (loyalty(realm, k, i) <= 0) slot = i;
            if (slot < 0) return tr("guard.full", MAX);
            if (k.treasury < PRICE) return tr("court.build_poor", PRICE, k.treasury);
            k.treasury -= PRICE;
            realm.flags.put(key(k, slot), 50);
            realm.flags.remove(key(k, slot) + "|hurt");
            realm.setDirty();
            Sim.info(p);
            return tr("guard.hired", name(realm, k, slot)).append(" ").append(tr("guard.story." + story(realm, k, slot)));
        }
        if (topic.equals("guard_call")) {
            int n = 0, hurt = 0;
            for (int i = 0; i < MAX; i++) {
                if (loyalty(realm, k, i) <= 0) continue;
                if (realm.flags.getOrDefault(key(k, i) + "|hurt", 0) > realm.simDay) {
                    hurt++;
                    continue;
                }
                int t = tag(k, i);
                boolean here = false;
                for (Soldier s : level.getEntitiesOfClass(Soldier.class, p.getBoundingBox().inflate(128))) if (s.getPersistentData().getInt(TAG) == t) here = true;
                if (here) continue;
                discard(level, k, i);
                Soldier s = Squad.spawn(level, Squad.free(level, p.blockPosition()), k, p.getUUID(), 4);
                if (s == null) continue;
                s.setKind(new int[]{Soldier.SWORD, Soldier.SPEAR, Soldier.ARCHER, Soldier.SWORD}[i]);
                s.garb = Soldier.G_KNIGHT;
                s.getPersistentData().putInt(TAG, t);
                s.setCustomName(Component.translatable("cld_kingdoms.talk.guard.title", name(realm, k, i)));
                n++;
            }
            return tr("guard.called", n, hurt);
        }
        // список: имя, история, преданность словом
        MutableComponent text = tr("guard.intro", PRICE, WAGE);
        for (int i = 0; i < MAX; i++) {
            int l = loyalty(realm, k, i);
            if (l <= 0) continue;
            text.append(" ").append(tr("guard.line", name(realm, k, i), tr("guard.story." + story(realm, k, i)), tr("guard.loy." + (l >= 80 ? 3 : l >= 60 ? 2 : l >= 30 ? 1 : 0))));
        }
        return text;
    }

    private static MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms.talk." + key, args); }
}
