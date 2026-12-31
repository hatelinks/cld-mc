package dev.cld.kingdoms.war;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.law.Law;
import dev.cld.kingdoms.net.Net;
import dev.cld.kingdoms.quest.Quest;
import dev.cld.kingdoms.quest.Quests;
import dev.cld.kingdoms.squad.Soldier;
import dev.cld.kingdoms.squad.Squad;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

// Жизнь держав без игрока: казна, налоги с поселений, недовольство, отношения, войны и мир (ответы 78-81, 98, 117-126).
// Считается раз в игровой день по записям плана, чанки и колонии для этого не нужны.
public final class Sim {
    private Sim() {}

    private static final Random RND = new Random();
    // сколько изумрудов в день даёт поселение при налоге 10%
    private static final int[] BASE = {20, 12, 6, 4, 0};

    private static int base(Site s) {
        return switch (s.type) {
            case CAPITAL -> BASE[0];
            case CITY -> BASE[1];
            case CASTLE -> BASE[2];
            case VILLAGE -> BASE[3];
            default -> 0;
        };
    }

    // доход от построек и счастья жителей, в процентах (ответ 118). Пока поселение не построено, ровно 100
    private static int wealth(MinecraftServer server, Site s) {
        if (!Cfg.TAX_WEALTH.get() || s.colonyId < 0) return 100;
        try {
            var colony = com.minecolonies.api.colony.IColonyManager.getInstance().getColonyByWorld(s.colonyId, server.overworld());
            if (colony == null) return 100;
            int houses = colony.getServerBuildingManager().getBuildings().size();
            // счастье 0-10: при 5 доход обычный, каждая постройка сверх десяти прибавляет процент
            int pct = 70 + (int) Math.round(colony.getOverallHappiness() * 6) + Math.max(0, houses - 10);
            return Math.max(50, Math.min(160, pct));
        } catch (Throwable e) {
            return 100;
        }
    }

    // Налог построенного поселения по правилам War n Taxes (ответы 79, 117): что колония накопила, уходит в казну державы
    // по ставке короля. Во время рейда и войны колоний War n Taxes налог не отдаёт, тогда поселение в этот день не платит.
    // Вернёт null, если War n Taxes этой колонии ничего не начислял: тогда доход считается по своей модели.
    private static Integer colonyTax(MinecraftServer server, Site s, int tax) {
        if (!Cfg.TAX_WNT.get() || s.colonyId < 0) return null;
        try {
            var colony = com.minecolonies.api.colony.IColonyManager.getInstance().getColonyByWorld(s.colonyId, server.overworld());
            if (colony == null) return null;
            int stored = net.machiavelli.minecolonytax.TaxManager.getStoredTaxForColony(colony);
            if (stored == 0) return null;
            int cap = base(s) * 3;
            if (stored < 0) {
                // долг колонии за содержание построек гасит казна, не больше дневного дохода поселения
                int pay = Math.min(-stored, base(s));
                net.machiavelli.minecolonytax.TaxManager.adjustTax(colony, pay);
                return -pay;
            }
            int got = net.machiavelli.minecolonytax.TaxManager.claimTax(colony);
            return Math.min(cap, got * tax / 10 * Cfg.TAX_WNT_SHARE.get() / 100);
        } catch (Throwable e) {
            return null;
        }
    }

    public static int rel(Kingdom a, Kingdom b) { return a.relations.getOrDefault(b.id, 0); }

    // мир по переговорам короля
    static void endWar(MinecraftServer server, Realm realm, War w, String key, Object... args) {
        Kingdom a = realm.kingdom(w.a), b = realm.kingdom(w.b);
        realm.wars.remove(w);
        Tension.onPeace(realm, w, server.overworld().getDayTime() / 24000L + realm.flags.getOrDefault("sim_off", 0));
        if (a != null && b != null) setRel(a, b, -15);
        news(server, realm, server.overworld().getDayTime() / 24000L, key, args);
    }

    // послы и подарки сдвигают отношения держав
    public static void shiftRel(Kingdom a, Kingdom b, int delta) { setRel(a, b, rel(a, b) + delta); }

    private static void setRel(Kingdom a, Kingdom b, int v) {
        v = Math.max(-100, Math.min(100, v));
        a.relations.put(b.id, v);
        b.relations.put(a.id, v);
    }

    public static War warOf(Realm realm, int kingdom) {
        for (War w : realm.wars) if (w.a == kingdom || w.b == kingdom) return w;
        return null;
    }

    public static boolean atWar(Realm realm, int a, int b) {
        for (War w : realm.wars) if ((w.a == a && w.b == b) || (w.a == b && w.b == a)) return true;
        return false;
    }

    static int strength(Realm realm, Kingdom k) {
        int s = 0;
        for (Site site : realm.sites) if (site.kingdom == k.id) s += base(site);
        return s / 4 + Math.max(0, k.treasury) / 60 + Offices.skill(realm, k, Offices.MARSHAL) * 2;
    }

    // раз в секунду: смена дня, бои у ворот, чужие отряды без задания
    public static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.WARS.get() || realm.kingdoms.isEmpty()) return;
        ServerLevel level = server.overworld();
        // дни, добавленные командой проверки, держим сдвигом: иначе следующий тик откатывал день к времени мира
        long day = level.getDayTime() / 24000L + realm.flags.getOrDefault("sim_off", 0);
        if (realm.simDay < 0) {
            start(realm, day);
        } else if (day > realm.simDay) {
            // долгий сон или смена времени командой: больше трёх дней за раз не досчитываем
            int n = (int) Math.min(3, day - realm.simDay);
            for (int i = 0; i < n; i++) day(server, realm, day - n + 1 + i);
            realm.simDay = day;
            realm.setDirty();
            for (ServerPlayer p : server.getPlayerList().getPlayers()) info(p);
        } else if (day < realm.simDay) {
            realm.simDay = day;
        }
        battles(server, realm, level);
    }

    // для проверок: прожить день сейчас или начать войну державы с ближайшей соседкой
    public static void debugDay(MinecraftServer server, Realm realm) {
        if (realm.simDay < 0) start(realm, server.overworld().getDayTime() / 24000L);
        day(server, realm, ++realm.simDay);
        realm.flags.merge("sim_off", 1, Integer::sum);
        realm.setDirty();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) info(p);
    }

    public static boolean debugWar(MinecraftServer server, Realm realm, Kingdom a) {
        if (realm.simDay < 0) start(realm, server.overworld().getDayTime() / 24000L);
        if (warOf(realm, a.id) != null) return false;
        Site cap = realm.site(a.capital);
        Kingdom best = null;
        for (Kingdom o : realm.kingdoms) {
            if (o == a || warOf(realm, o.id) != null) continue;
            Site oc = realm.site(o.capital);
            if (cap == null || oc == null) continue;
            Site bc = best == null ? null : realm.site(best.capital);
            if (bc == null || cap.dist(oc.x, oc.z) < cap.dist(bc.x, bc.z)) best = o;
        }
        if (best == null) return false;
        declare(server, realm, realm.simDay, a, best);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) info(p);
        return true;
    }

    // для проверок: поселение сразу переходит другой державе
    public static boolean debugTake(MinecraftServer server, Realm realm, Site target) {
        Kingdom foe = null;
        for (Kingdom o : realm.kingdoms) if (o.id != target.kingdom && !o.gone) { foe = o; break; }
        if (foe == null) return false;
        target.kingdom = foe.id;
        target.parent = foe.capital;
        Conquest.taken(server, realm, target, foe);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) Net.sync(p);
        return true;
    }

    public static boolean debugSiege(MinecraftServer server, Realm realm, Site target) {
        if (realm.simDay < 0) start(realm, server.overworld().getDayTime() / 24000L);
        // для проверки идущие войны обеих сторон снимаются
        Kingdom foe = null;
        for (Kingdom o : realm.kingdoms) if (o.id != target.kingdom && !o.gone) { foe = o; break; }
        if (foe == null) return false;
        final int fid = foe.id;
        realm.wars.removeIf(x -> x.a == target.kingdom || x.b == target.kingdom || x.a == fid || x.b == fid);
        War w = new War();
        w.a = foe.id;
        w.b = target.kingdom;
        w.start = realm.simDay;
        w.end = realm.simDay + 10;
        w.goal = War.CAPTURE;
        w.target = target.id;
        realm.wars.add(w);
        realm.setDirty();
        return true;
    }

    private static void start(Realm realm, long day) {
        realm.simDay = day;
        for (Kingdom k : realm.kingdoms) {
            int n = 0;
            for (Site s : realm.sites) if (s.kingdom == k.id && s.type != SiteType.RUIN) n++;
            k.treasury = 100 + n * 20;
            k.tax = 10;
            for (Kingdom o : realm.kingdoms) {
                if (o.id <= k.id) continue;
                // свои по крови ближе, чужие настороже
                setRel(k, o, (o.nation == k.nation ? 15 : -10) + new Random(k.seed ^ o.seed).nextInt(41) - 20);
            }
        }
        realm.setDirty();
    }

    private static void day(MinecraftServer server, Realm realm, long day) {
        dev.cld.kingdoms.trade.Estate.day(server, realm, day);
        Oath.day(server, realm);
        Players.day(server, realm);
        dev.cld.kingdoms.story.Rival.day(server, realm);
        for (Kingdom k : realm.kingdoms) {
            // неурожай (ответ 81): несколько дней голода, недовольство растёт, пока король не купит зерно или беда не пройдёт сама
            String fk = "famine" + k.id;
            int until = realm.flags.getOrDefault(fk, 0);
            if (until > 0 && day >= until) {
                realm.flags.remove(fk);
                until = 0;
                news(server, realm, day, "famine_end", k.name);
            } else if (until == 0 && Cfg.FAMINE.get() > 0 && RND.nextInt(1000) < Cfg.FAMINE.get()) {
                until = (int) day + 5 + RND.nextInt(4);
                realm.flags.put(fk, until);
                news(server, realm, day, "famine", k.name);
            }
            boolean famine = until > 0;
            int income = 0;
            for (Site s : realm.sites) {
                if (s.kingdom != k.id || s.type == SiteType.RUIN) continue;
                // недовольство: высокий налог злит, низкий успокаивает (ответы 81, 119)
                int before = s.unrest;
                int mood = (k.tax > 15 ? k.tax - 15 : -2) + ((k.laws & Crown.DRAFT) != 0 ? 1 : 0) - ((k.laws & Crown.FAITH) != 0 ? 3 : 0) + (famine ? 4 : 0)
                        + (k.player != null ? ((k.laws & Crown.CURFEW) != 0 ? 1 : 0) + ((k.laws & Crown.ARMS) != 0 ? 1 : 0) - ((k.laws & Crown.PRICES) != 0 ? 2 : 0) : 0);
                s.unrest = Math.max(0, Math.min(100, s.unrest + mood));
                if (s.unrest >= 100 && before < 100) {
                    news(server, realm, day, "riot", s.name, k.name);
                    Crown.onRiot(server, realm, k, s);
                }
                if (s.unrest >= 100) continue;
                Integer byColony = colonyTax(server, s, k.tax);
                income += byColony != null ? byColony : base(s) * k.tax / 10 * wealth(server, s) / 100;
            }
            // вольная торговля прибавляет доход, праздники стоят казне
            if ((k.laws & Crown.TRADE) != 0) income += income * 15 / 100;
            if ((k.laws & Crown.FAITH) != 0) income -= 10;
            // твёрдые цены съедают десятую часть сборов, казначей прибавляет по умению
            if (k.player != null && (k.laws & Crown.PRICES) != 0) income -= income / 10;
            income += Offices.income(realm, k, income);
            income += Empire.income(realm, k, income);
            Empire.day(server, realm, k, day);
            Offices.day(server, realm, k);
            Guard.day(server, realm, k);
            Prosper.day(server, realm, k, day);
            Plot.day(server, realm, k, day);
            income += Pacts.income(realm, k);
            k.treasury += income;
            // правитель сам двигает налог: пустая казна тянет его вверх, полная вниз, бунт пугает
            boolean riot = false;
            for (Site s : realm.sites) if (s.kingdom == k.id && s.unrest >= 60) riot = true;
            if (k.player == null) {
                if (riot) k.tax = Math.max(5, k.tax - 2);
                else if (k.treasury < 80) k.tax = Math.min(22, k.tax + 2);
                else if (k.treasury > 500) k.tax = Math.max(6, k.tax - 1);
            }
            // казна не копится без конца: лишнее уходит на улучшения городов
            if (k.treasury > 1200) k.treasury = 1200;
        }
        for (Kingdom a : realm.kingdoms) {
            for (Kingdom b : realm.kingdoms) {
                if (b.id <= a.id || a.gone || b.gone || atWar(realm, a.id, b.id)) continue;
                setRel(a, b, rel(a, b) + RND.nextInt(9) - 4 + (a.nation == b.nation ? 1 : -1));
                if (rel(a, b) < -50 && !Pacts.peace(realm, a.id, b.id) && warOf(realm, a.id) == null && warOf(realm, b.id) == null && RND.nextInt(100) < Cfg.WAR_CHANCE.get()) {
                    Kingdom who = a.treasury >= b.treasury ? a : b, whom = who == a ? b : a;
                    if (who.treasury >= 120 && (who.player == null || !Cfg.COUNCIL.get())) declare(server, realm, day, who, whom);
                }
            }
        }
        for (War w : new ArrayList<>(realm.wars)) fight(server, realm, day, w);
        Secede.day(server, realm, day);
        Dynasty.day(server, realm, day);
        Pacts.day(server, realm, day);
        Tension.day(server, realm, day);
    }

    static void declare(MinecraftServer server, Realm realm, long day, Kingdom a, Kingdom b) {
        declare(server, realm, day, a, b, RND.nextInt(4), -1, 8 + RND.nextInt(8));
    }

    // goal меньше нуля: цель по жребию; случайная война задаёт причину, цель и срок сама
    static void declare(MinecraftServer server, Realm realm, long day, Kingdom a, Kingdom b, int cause, int goal, int days) {
        War w = new War();
        w.a = a.id;
        w.b = b.id;
        w.cause = cause;
        w.start = day;
        w.end = day + days;
        // цель: ближайший к нашей столице чужой замок или деревня, иначе дань (ответ 122)
        Site cap = realm.site(a.capital);
        Site best = null;
        for (Site s : realm.sites) {
            if (s.kingdom != b.id || (s.type != SiteType.CASTLE && s.type != SiteType.VILLAGE) || cap == null) continue;
            if (best == null || cap.dist(s.x, s.z) < cap.dist(best.x, best.z)) best = s;
        }
        if (best != null && (goal < 0 ? RND.nextBoolean() : goal == War.CAPTURE)) {
            w.goal = War.CAPTURE;
            w.target = best.id;
        }
        a.treasury -= 100;
        realm.wars.add(w);
        news(server, realm, day, w.goal == War.CAPTURE ? "war_capture" : "war_tribute", a.name, b.name,
                Component.translatable("cld_kingdoms.war.cause." + w.cause), best != null && w.goal == War.CAPTURE ? best.name : "", w.end - day);
        Tension.allies(server, realm, day, w);
    }

    private static void fight(MinecraftServer server, Realm realm, long day, War w) {
        Kingdom a = realm.kingdom(w.a), b = realm.kingdom(w.b);
        if (a == null || b == null) {
            realm.wars.remove(w);
            return;
        }
        int sa = strength(realm, a) + RND.nextInt(7) + w.boostA + Pacts.support(realm, a, b, o -> strength(realm, o)), sb = strength(realm, b) + RND.nextInt(7) + w.boostB + Pacts.support(realm, b, a, o -> strength(realm, o));
        w.boostA = 0;
        w.boostB = 0;
        if (sa != sb) w.score += Math.max(-2, Math.min(2, sa > sb ? Math.max(1, (sa - sb) / 4) : Math.min(-1, (sa - sb) / 4)));
        a.treasury -= 8;
        b.treasury -= 8;
        if (day < w.end && Math.abs(w.score) < 12 && a.treasury > 0 && b.treasury > 0) return;
        // мир (ответ 123): дань, передача поселения, пленных меняют
        realm.wars.remove(w);
        Tension.onPeace(realm, w, day);
        setRel(a, b, -15);
        if (Math.abs(w.score) < 3) {
            news(server, realm, day, "peace_white", a.name, b.name);
            return;
        }
        Kingdom win = w.score > 0 ? a : b, lose = win == a ? b : a;
        Site target = realm.site(w.target);
        if (w.goal == War.CAPTURE && win == a && w.score >= 6 && target != null && target.kingdom == b.id) {
            target.kingdom = a.id;
            target.parent = a.capital;
            target.unrest = 40;
            Conquest.taken(server, realm, target, a);
            news(server, realm, day, "peace_capture", win.name, lose.name, target.name);
            if (target.id == b.capital) Crown.onRiot(server, realm, b, target);
            for (ServerPlayer p : server.getPlayerList().getPlayers()) Net.sync(p);
        } else {
            int tribute = Math.max(0, Math.min(lose.treasury, 100 + Math.abs(w.score) * 15));
            lose.treasury -= tribute;
            win.treasury += tribute;
            news(server, realm, day, "peace_tribute", win.name, lose.name, tribute);
        }
    }

    // новость: в ленту державы и в чат всем, кто в игре
    public static void say(MinecraftServer server, Realm realm, String key, Object... args) {
        news(server, realm, server.overworld().getDayTime() / 24000L, key, args);
    }

    static void news(MinecraftServer server, Realm realm, long day, String key, Object... args) {
        CompoundTag t = new CompoundTag();
        t.putString("key", key);
        t.putLong("day", day);
        ListTag list = new ListTag();
        for (Object o : args) {
            CompoundTag a = new CompoundTag();
            if (o instanceof Component c) a.putString("tr", ((net.minecraft.network.chat.contents.TranslatableContents) c.getContents()).getKey());
            else a.putString("s", String.valueOf(o));
            list.add(a);
        }
        t.put("args", list);
        realm.news.add(t);
        while (realm.news.size() > 12) realm.news.remove(0);
        realm.setDirty();
        if (Cfg.WAR_NEWS.get() && Almanac.loud(key)) {
            Component line = Component.translatable("cld_kingdoms.news.prefix").append(line(t)).withStyle(ChatFormatting.GOLD);
            for (ServerPlayer p : server.getPlayerList().getPlayers()) p.sendSystemMessage(line);
        }
    }

    static MutableComponent line(CompoundTag t) {
        ListTag list = t.getList("args", Tag.TAG_COMPOUND);
        Object[] args = new Object[list.size()];
        for (int i = 0; i < args.length; i++) {
            CompoundTag a = list.getCompound(i);
            args[i] = a.contains("tr") ? Component.translatable(a.getString("tr")) : a.getString("s");
        }
        return Component.translatable("cld_kingdoms.news." + t.getString("key"), args);
    }

    // игрок помог державе в войне: бой у ворот или взнос в казну
    public static void boost(Realm realm, int kingdom, int v) {
        War w = warOf(realm, kingdom);
        if (w == null) return;
        if (w.a == kingdom) w.boostA += v;
        else w.boostB += v;
        realm.setDirty();
    }

    // что должностное лицо расскажет о делах державы
    public static MutableComponent report(Realm realm, Kingdom k) {
        int sites = 0, vassals = 0;
        for (Site s : realm.sites) {
            if (s.kingdom != k.id || s.type == SiteType.RUIN) continue;
            sites++;
            if (s.type == SiteType.CASTLE || s.type == SiteType.VILLAGE) vassals++;
        }
        MutableComponent out = Component.translatable("cld_kingdoms.talk.war.state", k.treasury, k.tax, sites, vassals);
        War w = warOf(realm, k.id);
        if (w == null) {
            out.append(" ").append(Component.translatable("cld_kingdoms.talk.war.peace"));
        } else {
            Kingdom foe = realm.kingdom(w.a == k.id ? w.b : w.a);
            int score = w.a == k.id ? w.score : -w.score;
            out.append(" ").append(Component.translatable("cld_kingdoms.talk.war.now", foe == null ? "?" : foe.name,
                    Component.translatable("cld_kingdoms.war.cause." + w.cause),
                    Component.translatable(score > 2 ? "cld_kingdoms.war.winning" : score < -2 ? "cld_kingdoms.war.losing" : "cld_kingdoms.war.even")));
        }
        return out;
    }

    // задание войны: отбить отряд врага у ворот этого поселения (ответы 98, 99)
    public static Quest battle(ServerLevel level, Realm realm, ServerPlayer p, Kingdom k, Site site, String giver) {
        War w = warOf(realm, k.id);
        if (w == null) return null;
        Kingdom foe = realm.kingdom(w.a == k.id ? w.b : w.a);
        if (foe == null) return null;
        Quest q = new Quest();
        q.player = p.getUUID();
        q.site = site.id;
        q.giver = giver;
        q.giverId = -1;
        q.day = level.getDayTime() / 24000L;
        q.kind = Quest.BATTLE;
        q.foe = foe.id;
        q.need = 5 + Math.min(5, realm.rank(p.getUUID(), k.id)[0]);
        q.emeralds = 15 + q.need * 2;
        q.rep = 20;
        // враг идёт со стороны своей столицы
        Site cap = realm.site(foe.capital);
        double dx = cap == null ? 1 : cap.x - site.x, dz = cap == null ? 0 : cap.z - site.z;
        double len = Math.max(1, Math.hypot(dx, dz));
        q.tx = site.x + (int) Math.round(dx / len * (site.land() + 16));
        q.tz = site.z + (int) Math.round(dz / len * (site.land() + 16));
        return q;
    }

    public static Quest battleOf(Realm realm, UUID player) {
        for (Quest q : Quests.of(realm, player)) if (q.kind == Quest.BATTLE) return q;
        return null;
    }

    private static void battles(MinecraftServer server, Realm realm, ServerLevel level) {
        for (Quest q : realm.quests) {
            if ((q.kind != Quest.BATTLE && q.kind != Quest.COUP && q.kind != Quest.SIEGE) || q.spawned) continue;
            ServerPlayer p = server.getPlayerList().getPlayer(q.player);
            if (p == null || p.serverLevel() != level || p.distanceToSqr(q.tx + 0.5, p.getY(), q.tz + 0.5) > 40 * 40) continue;
            if (!dev.cld.kingdoms.world.Chunks.ready(level, q.tx >> 4, q.tz >> 4)) continue;
            q.spawned = true;
            realm.setDirty();
            Kingdom foe = realm.kingdom(q.foe);
            for (int i = 0; i < q.need; i++) {
                int x = q.tx + RND.nextInt(11) - 5, z = q.tz + RND.nextInt(11) - 5;
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                Soldier s = Squad.spawn(level, Squad.free(level, new BlockPos(x, y, z)), foe, null, (q.kind == Quest.COUP ? 2 : 1) + RND.nextInt(2));
                if (s == null) continue;
                if (q.kind == Quest.COUP) s.setCustomName(Component.translatable("cld_kingdoms.coup.guard"));
                s.raid = q.id;
                s.setTarget(p);
            }
            p.sendSystemMessage(Component.translatable(q.kind == Quest.COUP ? "cld_kingdoms.coup.fight" : q.kind == Quest.SIEGE ? "cld_kingdoms.siege.fight" : "cld_kingdoms.war.battle_start", foe == null ? "?" : foe.name).withStyle(ChatFormatting.RED));
        }
        // отряд, чьё задание бросили или сдали, уходит
        for (net.minecraft.world.entity.Entity en : level.getAllEntities()) {
            if (!(en instanceof Soldier s) || s.raid < 0 || !s.isAlive()) continue;
            boolean live = false;
            for (Quest q : realm.quests) if (q.id == s.raid && (q.kind == Quest.BATTLE || q.kind == Quest.COUP || q.kind == Quest.SIEGE) && q.have < q.need) live = true;
            if (!live) s.discard();
        }
    }

    // воин вражеского отряда пал
    public static void onRaidDeath(Soldier s, net.minecraft.world.entity.Entity killer) {
        if (!(s.level() instanceof ServerLevel level)) return;
        Realm realm = Realm.get(level.getServer());
        for (Quest q : realm.quests) {
            if (q.id != s.raid) continue;
            if (q.kind == Quest.COUP) {
                q.have++;
                realm.setDirty();
                ServerPlayer plotter = level.getServer().getPlayerList().getPlayer(q.player);
                if (q.have >= q.need) Coup.onGuardDown(level, realm, q);
                else if (plotter != null) Quests.sync(plotter);
                return;
            }
            if (q.kind == Quest.SIEGE) {
                q.have++;
                realm.setDirty();
                ServerPlayer owner = level.getServer().getPlayerList().getPlayer(q.player);
                if (q.have >= q.need) Players.onSiegeWon(level, realm, q);
                else if (owner != null) Quests.sync(owner);
                return;
            }
            if (q.kind != Quest.BATTLE) continue;
            q.have++;
            if (killer instanceof ServerPlayer o && !o.getUUID().equals(q.player)) q.helpers.add(o.getUUID());
            realm.setDirty();
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(q.player);
            if (p != null) {
                Site home = realm.site(q.site);
                if (q.have >= q.need) p.sendSystemMessage(Component.translatable("cld_kingdoms.war.battle_won", home == null ? "?" : home.name).withStyle(ChatFormatting.GREEN));
                Quests.sync(p);
            }
        }
    }

    // бой у ворот выигран и сдан: перевес в войне и обида врага
    public static void onBattleDone(Realm realm, ServerPlayer p, Site home, Quest q) {
        boost(realm, home.kingdom, 3);
        Kingdom foe = realm.kingdom(q.foe);
        Site cap = foe == null ? null : realm.site(foe.capital);
        if (cap != null) realm.addRep(p.getUUID(), cap.id, -15);
        realm.addHonor(p.getUUID(), 2);
    }

    // плен (ответ 105): игрока одолел воин вражеского отряда. Выкуп записывается долгом, очнётся в камере врага, если она есть
    public static void onPlayerDeath(ServerPlayer p, Soldier by) {
        if (by.raid < 0) return;
        Realm realm = Realm.get(p.server);
        for (Quest q : realm.quests) {
            if (q.id != by.raid || q.kind != Quest.COUP) continue;
            Coup.onPlayerDeath(p, realm);
            return;
        }
        if (!Cfg.WAR_PRISON.get()) return;
        Kingdom foe = realm.kingdom(by.kingdom());
        if (foe == null) return;
        int ransom = Cfg.WAR_RANSOM.get();
        realm.setDebt(p.getUUID(), foe.id, Math.max(realm.debt(p.getUUID(), foe.id), ransom));
        Site cell = null;
        for (Site s : realm.sites) {
            if (s.kingdom != foe.id || s.state != Site.BUILT || s.type == SiteType.RUIN) continue;
            if (cell == null || s.dist(p.getX(), p.getZ()) < cell.dist(p.getX(), p.getZ())) cell = s;
        }
        if (cell != null) Law.toCell(p.getUUID(), cell.id);
        p.sendSystemMessage(Component.translatable(cell != null ? "cld_kingdoms.war.prisoner" : "cld_kingdoms.war.prisoner_free", foe.name, ransom).withStyle(ChatFormatting.RED));
    }

    // последние вести державы для разговора (ответ 129)
    public static MutableComponent newsTalk(Realm realm) {
        if (realm.news.isEmpty()) return Component.translatable("cld_kingdoms.talk.news.none");
        MutableComponent text = Component.translatable("cld_kingdoms.talk.news.head");
        for (int i = realm.news.size() - 1, n = 0; i >= 0 && n < 3; i--, n++) text.append(" ").append(line(realm.news.get(i))).append(".");
        return text;
    }

    // экран державы (ответ 128): казна, налог, вассалы, войны, отношения, новости
    public static void info(ServerPlayer p) {
        Realm realm = Realm.get(p.server);
        List<Component> out = new ArrayList<>();
        if (Cfg.WARS.get()) {
            for (Kingdom k : realm.kingdoms) {
                boolean known = realm.kingdomRep(p.getUUID(), k.id) != 0 || realm.rank(p.getUUID(), k.id)[0] > 0;
                for (Site s : realm.sites) if (s.kingdom == k.id && s.discovered) known = true;
                if (!known) continue;
                int sites = 0, vassals = 0, unrest = 0;
                for (Site s : realm.sites) {
                    if (s.kingdom != k.id || s.type == SiteType.RUIN) continue;
                    sites++;
                    if (s.type == SiteType.CASTLE || s.type == SiteType.VILLAGE) vassals++;
                    unrest = Math.max(unrest, s.unrest);
                }
                out.add(Component.literal(k.name).withStyle(ChatFormatting.GOLD));
                out.add(Component.translatable("cld_kingdoms.realm.line", k.treasury, k.tax, sites, vassals, unrest));
                War w = warOf(realm, k.id);
                if (w != null) {
                    Kingdom foe = realm.kingdom(w.a == k.id ? w.b : w.a);
                    Site target = realm.site(w.target);
                    int score = w.a == k.id ? w.score : -w.score;
                    out.add(Component.translatable(w.goal == War.CAPTURE ? "cld_kingdoms.realm.war_capture" : "cld_kingdoms.realm.war_tribute",
                            foe == null ? "?" : foe.name, target == null ? "" : target.name, Math.max(0, w.end - realm.simDay), score).withStyle(ChatFormatting.RED));
                }
                StringBuilder friends = new StringBuilder(), foes = new StringBuilder();
                for (Kingdom o : realm.kingdoms) {
                    if (o == k) continue;
                    int r = rel(k, o);
                    if (r >= 40) friends.append(friends.length() > 0 ? ", " : "").append(o.name);
                    if (r <= -40) foes.append(foes.length() > 0 ? ", " : "").append(o.name);
                }
                for (Kingdom o : realm.kingdoms) {
                    if (o == k || o.gone || k.gone) continue;
                    int lv = Tension.level(realm, k, o, realm.simDay);
                    if (lv >= 20 && lv < 100) out.add(Component.translatable(Tension.clash(realm, k.id, o.id) ? "cld_kingdoms.realm.clash" : "cld_kingdoms.realm.tension", o.name, Tension.bar(lv), lv).withStyle(lv >= 60 ? ChatFormatting.RED : ChatFormatting.YELLOW));
                }
                if (friends.length() > 0) out.add(Component.translatable("cld_kingdoms.realm.friends", friends.toString()).withStyle(ChatFormatting.GREEN));
                if (foes.length() > 0) out.add(Component.translatable("cld_kingdoms.realm.foes", foes.toString()).withStyle(ChatFormatting.GRAY));
                out.add(Component.empty());
            }
            if (!realm.news.isEmpty()) out.add(Component.translatable("cld_kingdoms.realm.news").withStyle(ChatFormatting.GOLD));
            for (int i = realm.news.size() - 1; i >= 0; i--) {
                CompoundTag t = realm.news.get(i);
                out.add(Component.translatable("cld_kingdoms.realm.news_line", t.getLong("day"), line(t)));
            }
        }
        Net.send(p, new Net.RealmInfo(out, Squad.count(realm, p.getUUID()), Squad.limit(realm, p.getUUID())));
        Almanac.send(p, realm);
    }
}
