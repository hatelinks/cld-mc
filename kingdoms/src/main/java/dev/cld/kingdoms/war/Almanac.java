package dev.cld.kingdoms.war;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.city.Colonies;
import dev.cld.kingdoms.city.Monuments;
import dev.cld.kingdoms.net.Net;
import dev.cld.kingdoms.quest.Quests;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Monument;
import dev.cld.kingdoms.world.Nation;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// Вкладки журнала по анкете механик (ответы 149-154): люди, слухи, календарь, окно поселения, обучение у первых ворот.
public final class Almanac {
    private Almanac() {}

    private static MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms.almanac." + key, args); }

    // знает ли игрок державу: был в её поселении, есть отношение или ранг
    static boolean known(Realm realm, UUID id, Kingdom k) {
        if (k.gone) return false;
        if (realm.kingdomRep(id, k.id) != 0 || realm.rank(id, k.id)[0] > 0) return true;
        for (Site s : realm.sites) if (s.kingdom == k.id && s.discovered) return true;
        return false;
    }

    // вид вести для настройки: 0 война, 1 двор, 2 города
    static int kind(String key) {
        if (key.startsWith("war_") || key.startsWith("peace_") || key.startsWith("clash") || key.startsWith("ally_") || key.equals("secede_war")) return 0;
        if (key.startsWith("fealty") || key.startsWith("empire") || key.startsWith("pact_") || key.startsWith("secede")
                || key.equals("proclaim") || key.equals("coup") || key.equals("oath") || key.equals("succession")) return 1;
        return 2;
    }

    // слать ли весть в чат (ответ 152)
    static boolean loud(String key) {
        int kind = kind(key);
        return kind == 0 ? Cfg.NEWS_WAR.get() : kind == 1 ? Cfg.NEWS_COURT.get() : Cfg.NEWS_TOWN.get();
    }

    public static void send(ServerPlayer p, Realm realm) {
        UUID id = p.getUUID();
        ServerLevel level = p.server.overworld();
        List<Component> people = new ArrayList<>(), rumors = new ArrayList<>(), cal = new ArrayList<>();
        long day = Math.max(0, realm.simDay);
        cal.add(tr("day", day, tr("weekday." + Math.floorMod(day, 7L))).withStyle(ChatFormatting.GOLD));
        int every = Cfg.TOURNEY_DAYS.get();
        if (every > 0) {
            long now = level.getDayTime() / 24000L;
            long left = Math.floorMod(-now, (long) every);
            cal.add(left == 0 ? tr("tourney_now").withStyle(ChatFormatting.GREEN) : tr("tourney", left));
        }
        Integer wage = realm.flags.get(id + "|wageday");
        if (wage != null && dev.cld.kingdoms.squad.Squad.count(realm, id) > 0) {
            long left = Math.max(0, wage + 7 - level.getDayTime() / 24000L);
            cal.add(tr("wage", left));
        }
        cal.add(Component.empty());
        for (Kingdom k : realm.kingdoms) {
            if (!known(realm, id, k)) continue;
            Site cap = realm.site(k.capital);
            people.add(Component.literal(k.name).withStyle(ChatFormatting.GOLD));
            if (k.player != null) {
                // король не в игре: имя из кэша профилей сервера
                ServerPlayer king = p.server.getPlayerList().getPlayer(k.player);
                String name = king != null ? king.getGameProfile().getName()
                        : p.server.getProfileCache() == null ? null : p.server.getProfileCache().get(k.player).map(com.mojang.authlib.GameProfile::getName).orElse(null);
                people.add(name == null ? tr("king_away") : tr("king_player", name));
            } else if (cap != null) {
                people.add(tr("ruler", Dynasty.ruler(k, cap, cap.reign), Dynasty.house(k), k.gen + 1));
                if (Cfg.DYNASTY.get()) people.add(tr("heir", Dynasty.ruler(k, cap, cap.reign + 1)));
            }
            for (int o = 0; o < Offices.COUNT; o++) {
                String name = Offices.holderName(realm, k, o);
                if (name != null) people.add(tr("office." + o, name));
            }
            for (Monument m : realm.monuments) {
                if (m.kingdom != k.id || m.ruin || m.cave || !m.found.contains(id)) continue;
                people.add(tr("keeper", dev.cld.kingdoms.city.Wonders.keeperName(k, m), Component.translatable("cld_kingdoms.monument." + m.kind)));
            }
            int[] rank = realm.rank(id, k.id);
            if (rank[0] > 0) people.add(tr("you", Component.translatable("cld_kingdoms.rank." + rank[0])).withStyle(ChatFormatting.DARK_GREEN));
            people.add(Component.empty());

            // календарь державы: сколько правит государь, сколько осталось войне
            if (k.crowned != Long.MIN_VALUE && k.player == null) cal.add(tr("reign", k.name, Math.max(0, realm.simDay - k.crowned)));
            War w = Sim.warOf(realm, k.id);
            if (w != null && w.a == k.id) {
                Kingdom foe = realm.kingdom(w.b);
                cal.add(tr("war", k.name, foe == null ? "?" : foe.name, Math.max(0, realm.simDay - w.start), Math.max(0, w.end - realm.simDay)).withStyle(ChatFormatting.RED));
            }
            // слухи: неспокойные города и натянутые отношения
            for (Site s : realm.sites) {
                if (s.kingdom == k.id && s.type != SiteType.RUIN && s.unrest >= 50) rumors.add(tr("unrest", s.name, k.name));
            }
            for (Kingdom o : realm.kingdoms) {
                if (o.id <= k.id || o.gone || !known(realm, id, o)) continue;
                int lv = Tension.level(realm, k, o, realm.simDay);
                if (lv >= 40 && lv < 100) rumors.add(tr("tension", k.name, o.name));
            }
        }
        Monument m = Monuments.unfound(realm, EnumSet.allOf(Nation.class), id, p.getX(), p.getZ());
        if (m != null && Math.hypot(m.x - p.getX(), m.z - p.getZ()) < 6000) {
            double a = Math.toDegrees(Math.atan2(m.x - p.getX(), -(m.z - p.getZ())));
            int dir = (int) Math.floorMod(Math.round(a / 45.0), 8L);
            int far = (int) (Math.round(Math.hypot(m.x - p.getX(), m.z - p.getZ()) / 100.0) * 100);
            rumors.add(tr("monument", Component.translatable("cld_kingdoms.talk.rumor.dir." + dir), Math.max(100, far)));
        }
        if (!rumors.isEmpty()) rumors.add(Component.empty());
        for (int i = realm.news.size() - 1; i >= 0; i--) {
            CompoundTag t = realm.news.get(i);
            rumors.add(Component.translatable("cld_kingdoms.realm.news_line", t.getLong("day"), Sim.line(t)));
        }
        Net.send(p, new Net.Almanac(people, rumors, cal));
    }

    // окно поселения (ответ 154): жители, казна, нужды, отношение
    public static void site(ServerPlayer p, int siteId) {
        Realm realm = Realm.get(p.server);
        Site s = realm.site(siteId);
        if (s == null || !s.discovered && realm.at(p.getX(), p.getZ()) != s) return;
        Kingdom k = realm.kingdomOf(s);
        if (k == null) return;
        List<Component> out = new ArrayList<>();
        out.add(tr("site.realm", k.name, Component.translatable("cld_kingdoms.nation." + k.nation.key)));
        var colony = s.colonyId < 0 ? null : Colonies.byId(p.server.overworld(), s.colonyId);
        if (colony == null) out.add(tr(s.type == SiteType.RUIN ? "site.ruin" : "site.unbuilt"));
        else out.add(tr("site.people", colony.getCitizenManager().getCitizens().size(), colony.getServerBuildingManager().getBuildings().size()));
        out.add(tr("site.treasury", k.treasury, k.tax));
        out.add(tr("site.unrest", s.unrest));
        int rep = realm.rep(p.getUUID(), s.id);
        out.add(tr("site.rep", Component.translatable("cld_kingdoms.rep.level." + Quests.level(rep)), rep));
        int[] rank = realm.rank(p.getUUID(), k.id);
        out.add(tr("site.rank", Component.translatable("cld_kingdoms.rank." + rank[0])));
        int debt = realm.debt(p.getUUID(), k.id);
        if (debt > 0) out.add(tr("site.debt", debt).withStyle(ChatFormatting.RED));
        if (colony != null) {
            out.add(Component.empty());
            out.add(tr("site.needs").withStyle(ChatFormatting.GOLD));
            out.add(dev.cld.kingdoms.talk.Talk.needs(colony, false));
        }
        out.add(Component.empty());
        out.add(tr("site.pos", s.x, s.z, (int) Math.hypot(s.x - p.getX(), s.z - p.getZ())));
        Net.send(p, new Net.SiteInfo(Component.translatable("cld_kingdoms.almanac.site.title", Component.translatable("cld_kingdoms.type." + s.type.key), s.name), out));
    }

    // обучение у первых ворот (ответ 151): пять коротких строк с паузой, один раз на игрока
    private static final Map<UUID, long[]> TUTOR = new HashMap<>();
    private static final int LINES = 5;

    public static void tutor(MinecraftServer server, Realm realm) {
        if (!Cfg.TUTOR.get()) return;
        ServerLevel level = server.overworld();
        long now = level.getGameTime();
        for (ServerPlayer p : level.players()) {
            String key = p.getUUID() + "|tutor";
            if (p.isSpectator() || realm.flags.getOrDefault(key, 0) != 0) continue;
            Site s = realm.at(p.getX(), p.getZ());
            long[] st = TUTOR.get(p.getUUID());
            if (st == null) {
                if (s == null || s.colonyId < 0) continue;
                st = new long[]{0, now + 60};
                TUTOR.put(p.getUUID(), st);
            }
            if (now < st[1]) continue;
            Kingdom k = s == null ? null : realm.kingdomOf(s);
            MutableComponent line = st[0] == 0 ? tr("tutor.0", s == null ? "" : s.name, k == null ? "" : k.name)
                    : st[0] == 1 ? tr("tutor.1", Component.keybind("key.cld_kingdoms.journal")) : tr("tutor." + st[0]);
            p.sendSystemMessage(tr("tutor.prefix").withStyle(ChatFormatting.AQUA).append(line.withStyle(ChatFormatting.WHITE)));
            st[0]++;
            st[1] = now + 120;
            if (st[0] >= LINES) {
                TUTOR.remove(p.getUUID());
                realm.flags.put(key, 1);
                realm.setDirty();
            }
        }
    }
}
