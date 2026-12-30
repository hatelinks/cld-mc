package dev.cld.kingdoms.war;

import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Names;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Random;

// Должности при короле-игроке (ответ 68 анкеты механик): казначей, маршал, канцлер.
// На каждую три претендента с разным умением, жалованьем и верностью, король назначает через советника.
public final class Offices {
    private Offices() {}

    public static final int TREASURER = 0, MARSHAL = 1, CHANCELLOR = 2, COUNT = 3;

    private static String key(Kingdom k, int office) { return "office|" + k.id + "|" + office; }

    // претендент c на должность: {умение 1-3, жалованье в день, верность 0-2, женщина}
    private static int[] cand(Realm realm, Kingdom k, int office, int c) {
        int ep = realm.flags.getOrDefault(key(k, office) + "|ep", 0);
        Random r = new Random(k.seed * 31 + office * 7919L + ep * 131L);
        // умения 1, 2 и 3 достаются троим в случайном порядке
        int[] skills = {1, 2, 3};
        for (int i = 2; i > 0; i--) {
            int j = r.nextInt(i + 1), t = skills[i];
            skills[i] = skills[j];
            skills[j] = t;
        }
        int[][] all = new int[3][];
        for (int i = 0; i < 3; i++) all[i] = new int[]{skills[i], skills[i] * 2 + r.nextInt(3), r.nextInt(3), r.nextInt(4) == 0 ? 1 : 0};
        return all[c];
    }

    // имена троих на одну должность не повторяются: имён у народа немного
    private static String name(Realm realm, Kingdom k, int office, int c) {
        int ep = realm.flags.getOrDefault(key(k, office) + "|ep", 0);
        String[] got = new String[c + 1];
        for (int i = 0; i <= c; i++) {
            boolean female = cand(realm, k, office, i)[3] == 1;
            for (int t = 0; t < 12; t++) {
                got[i] = Names.person(k.nation, k.seed * 17 + office * 101L + ep * 13L + i * 977L + t * 7919L, female);
                boolean same = false;
                for (int j = 0; j < i; j++) if (got[j].equals(got[i])) same = true;
                if (!same) break;
            }
        }
        return got[c];
    }

    // кто на должности: номер претендента или -1
    private static int holder(Realm realm, Kingdom k, int office) { return realm.flags.getOrDefault(key(k, office), 0) - 1; }

    // умение человека на должности, 0 если она пуста или король не игрок
    public static int skill(Realm realm, Kingdom k, int office) {
        if (k.player == null) return 0;
        int c = holder(realm, k, office);
        return c < 0 ? 0 : cand(realm, k, office, c)[0];
    }

    // верность: 0 предан, 1 себе на уме, 2 честолюбив. -1 если должность пуста
    public static int loyalty(Realm realm, Kingdom k, int office) {
        int c = holder(realm, k, office);
        return c < 0 || k.player == null ? -1 : cand(realm, k, office, c)[2];
    }

    public static String holderName(Realm realm, Kingdom k, int office) {
        int c = holder(realm, k, office);
        return c < 0 ? null : name(realm, k, office, c);
    }

    // должность пустеет, следующие претенденты будут другие
    static void vacate(Realm realm, Kingdom k, int office) {
        realm.flags.remove(key(k, office));
        realm.flags.merge(key(k, office) + "|ep", 1, Integer::sum);
        realm.setDirty();
    }

    // корона ушла: двор распущен
    static void clear(Realm realm, Kingdom k) {
        Guard.clear(realm, k);
        Empire.clear(realm, k);
        for (int o = 0; o < COUNT; o++) if (holder(realm, k, o) >= 0) vacate(realm, k, o);
    }

    // раз в день: жалованье из казны, без денег человек уходит; канцлер гасит недовольство в самом беспокойном поселении
    static void day(MinecraftServer server, Realm realm, Kingdom k) {
        if (k.player == null) return;
        ServerPlayer king = server.getPlayerList().getPlayer(k.player);
        for (int o = 0; o < COUNT; o++) {
            int c = holder(realm, k, o);
            if (c < 0) continue;
            int wage = cand(realm, k, o, c)[1];
            if (k.treasury < wage) {
                String who = name(realm, k, o, c);
                vacate(realm, k, o);
                if (king != null) king.sendSystemMessage(tr("office.left", who, tr("office.name." + o)).withStyle(ChatFormatting.RED));
                continue;
            }
            k.treasury -= wage;
        }
        int ch = skill(realm, k, CHANCELLOR);
        if (ch > 0) {
            Site worst = null;
            for (Site s : realm.sites) if (s.kingdom == k.id && s.type != SiteType.RUIN && (worst == null || s.unrest > worst.unrest)) worst = s;
            if (worst != null) worst.unrest = Math.max(0, worst.unrest - ch);
        }
    }

    // прибавка казначея к доходу дня
    static int income(Realm realm, Kingdom k, int income) {
        return income > 0 ? income * skill(realm, k, TREASURER) * 6 / 100 : 0;
    }

    public static void topics(List<String> out, Realm realm, ServerPlayer p, Site site, Kingdom k, String role, String topic) {
        if (role == null || !role.startsWith(Residents.ADVISOR) || !Crown.king(k, p.getUUID())) return;
        if (!topic.startsWith("office")) {
            out.add("office");
            return;
        }
        int o = office(topic);
        if (o < 0) {
            for (int i = 0; i < COUNT; i++) out.add("office_" + i);
            return;
        }
        if (holder(realm, k, o) >= 0) out.add("office_" + o + "_x");
        else for (int c = 0; c < 3; c++) out.add("office_" + o + "_" + c + ":" + name(realm, k, o, c));
        out.add("office");
    }

    private static int office(String topic) {
        if (topic.length() < 8 || !topic.startsWith("office_")) return -1;
        int o = topic.charAt(7) - '0';
        return o >= 0 && o < COUNT ? o : -1;
    }

    public static MutableComponent talk(String topic, Realm realm, ServerPlayer p, Kingdom k) {
        if (!Crown.king(k, p.getUUID())) return tr("court.not_king");
        int o = office(topic);
        if (o < 0) {
            // обзор двора: кто на какой должности
            MutableComponent text = tr("office.intro");
            for (int i = 0; i < COUNT; i++) {
                int c = holder(realm, k, i);
                text.append(" ").append(c < 0 ? tr("office.empty", tr("office.name." + i))
                        : tr("office.held", tr("office.name." + i), name(realm, k, i, c), cand(realm, k, i, c)[1]));
            }
            return text;
        }
        if (topic.endsWith("_x")) {
            String who = holderName(realm, k, o);
            if (who == null) return tr("office.empty", tr("office.name." + o));
            vacate(realm, k, o);
            Sim.info(p);
            return tr("office.fired", who, tr("office.name." + o));
        }
        if (topic.length() > 9 && holder(realm, k, o) < 0) {
            int c = topic.charAt(9) - '0';
            if (c >= 0 && c < 3) {
                realm.flags.put(key(k, o), c + 1);
                realm.setDirty();
                Sim.info(p);
                return tr("office.named", name(realm, k, o, c), tr("office.name." + o)).append(" ").append(tr("office.bonus." + o, bonus(o, cand(realm, k, o, c)[0])));
            }
        }
        int c = holder(realm, k, o);
        if (c >= 0) {
            int[] d = cand(realm, k, o, c);
            return tr("office.held", tr("office.name." + o), name(realm, k, o, c), d[1]).append(" ").append(tr("office.bonus." + o, bonus(o, d[0])));
        }
        // трое претендентов: умение видно, верность только намёком
        MutableComponent text = tr("office.pick", tr("office.name." + o));
        for (int i = 0; i < 3; i++) {
            int[] d = cand(realm, k, o, i);
            text.append(" ").append(tr("office.cand", i + 1, name(realm, k, o, i), tr("office.skill." + d[0]), d[1], tr("office.loyal." + d[2])));
        }
        return text;
    }

    // число в строке о пользе: проценты дохода, сила войска, недовольство в день
    private static int bonus(int office, int skill) { return office == TREASURER ? skill * 6 : office == MARSHAL ? skill * 2 : skill; }

    private static MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms.talk." + key, args); }
}
