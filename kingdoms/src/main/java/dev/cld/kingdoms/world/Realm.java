package dev.cld.kingdoms.world;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;

// Все королевства мира. Хранится в data/cld_kingdoms.dat верхнего мира.
public final class Realm extends SavedData {
    public static final String FILE = "cld_kingdoms";

    public final List<Kingdom> kingdoms = new ArrayList<>();
    public final List<Site> sites = new ArrayList<>();
    // план составлен (или мир старый и план не нужен)
    public boolean planned;
    // мир был старым при первом запуске с модом, городов в нём нет
    public boolean oldWorld;
    // расчёт плана в этом мире уже начинали: если он не дошёл до конца, после перезапуска начнётся снова
    public boolean planBegun;
    public int spawnX, spawnZ;
    // дороги между поселениями: ломаные из пар x, z, держава каждой и чанки, где камень уже уложен
    public final List<int[]> roads = new ArrayList<>();
    public final List<Integer> roadKingdom = new ArrayList<>();
    public final java.util.Set<Long> roadDone = new java.util.HashSet<>();
    // маршруты дорог посчитаны (в мирах до 0.5.0 считаются при первом запуске)
    public boolean roadsPlanned;
    // памятники у земель держав (world/Monument) и посчитаны ли их места
    public final java.util.List<Monument> monuments = new java.util.ArrayList<>();
    public boolean monumentsPlanned;

    // памятник, на участке которого стоит точка, или null
    public Monument monumentAt(double x, double z, int margin) {
        for (Monument m : monuments) if (m.inside(x, z, margin)) return m;
        return null;
    }
    // долги игроков перед королевствами в изумрудах: игрок, номер королевства, сумма
    public final java.util.Map<java.util.UUID, java.util.Map<Integer, Integer>> debts = new java.util.HashMap<>();
    // кто сидит в камере: игрок, номер поселения и сколько тиков осталось
    public final java.util.Map<java.util.UUID, long[]> jailed = new java.util.HashMap<>();

    // задания игроков, репутация в поселениях, честь и кто из жителей уже дал задание в этот день
    public final List<dev.cld.kingdoms.quest.Quest> quests = new ArrayList<>();
    public int nextQuest = 1;
    // войны держав, лента новостей и последний посчитанный игровой день
    public final List<dev.cld.kingdoms.war.War> wars = new ArrayList<>();
    public final List<CompoundTag> news = new ArrayList<>();
    public long simDay = -1;
    public final java.util.Map<java.util.UUID, java.util.Map<Integer, Integer>> rep = new java.util.HashMap<>();
    public final java.util.Map<java.util.UUID, Integer> honor = new java.util.HashMap<>();
    public final java.util.Map<String, Long> offered = new java.util.HashMap<>();
    // сколько заданий игрок сделал для этого жителя: ключ игрок:поселение:житель (ответ 69)
    public final java.util.Map<String, Integer> friends = new java.util.HashMap<>();
    // сюжет: глава и шаг по державам, выборы, найденные осколки. Ключи собирает story/Story
    public final java.util.Map<String, Integer> flags = new java.util.HashMap<>();

    public int rep(java.util.UUID player, int site) {
        java.util.Map<Integer, Integer> m = rep.get(player);
        return m == null ? 0 : m.getOrDefault(site, 0);
    }

    public void addRep(java.util.UUID player, int site, int delta) {
        int v = Math.max(-200, Math.min(2000, rep(player, site) + delta));
        rep.computeIfAbsent(player, k -> new java.util.HashMap<>()).put(site, v);
        dev.cld.kingdoms.talk.Street.remember(this, player, site, delta);
        setDirty();
    }

    // ранг игрока в державе и сколько её заданий он сделал
    public final java.util.Map<java.util.UUID, java.util.Map<Integer, int[]>> ranks = new java.util.HashMap<>();

    // пара: ранг, сделано заданий
    public int[] rank(java.util.UUID player, int kingdom) {
        return ranks.computeIfAbsent(player, k -> new java.util.HashMap<>()).computeIfAbsent(kingdom, k -> new int[2]);
    }

    // отношение ко всей державе: сумма по её поселениям
    public int kingdomRep(java.util.UUID player, int kingdom) {
        java.util.Map<Integer, Integer> m = rep.get(player);
        if (m == null) return 0;
        int sum = 0;
        for (var e : m.entrySet()) {
            Site s = site(e.getKey());
            if (s != null && s.kingdom == kingdom) sum += e.getValue();
        }
        return sum;
    }

    public int honor(java.util.UUID player) { return honor.getOrDefault(player, 0); }

    public void addHonor(java.util.UUID player, int delta) {
        honor.put(player, Math.max(-1000, Math.min(1000, honor(player) + delta)));
        setDirty();
    }

    public int debt(java.util.UUID player, int kingdom) {
        java.util.Map<Integer, Integer> m = debts.get(player);
        return m == null ? 0 : m.getOrDefault(kingdom, 0);
    }

    public void setDebt(java.util.UUID player, int kingdom, int value) {
        if (value <= 0) {
            java.util.Map<Integer, Integer> m = debts.get(player);
            if (m != null) {
                m.remove(kingdom);
                if (m.isEmpty()) debts.remove(player);
            }
        } else {
            debts.computeIfAbsent(player, k -> new java.util.HashMap<>()).put(kingdom, value);
        }
        setDirty();
    }

    public static Realm get(ServerLevel overworld) {
        return overworld.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Realm::new, Realm::load), FILE);
    }

    public static Realm get(MinecraftServer server) { return get(server.overworld()); }

    public Site site(int id) { return id >= 0 && id < sites.size() ? sites.get(id) : null; }

    public Kingdom kingdom(int id) { return id >= 0 && id < kingdoms.size() ? kingdoms.get(id) : null; }

    public Kingdom kingdomOf(Site s) { return kingdom(s.kingdom); }

    // поселение, на территории которого стоит точка
    public Site at(double x, double z) {
        Site best = null;
        double bd = Double.MAX_VALUE;
        for (Site s : sites) {
            double d = s.dist(x, z);
            if (d <= s.land() && d < bd) {
                bd = d;
                best = s;
            }
        }
        return best;
    }

    public Site nearest(double x, double z, SiteType type) {
        Site best = null;
        double bd = Double.MAX_VALUE;
        for (Site s : sites) {
            if (type != null && s.type != type) continue;
            double d = s.dist(x, z);
            if (d < bd) {
                bd = d;
                best = s;
            }
        }
        return best;
    }

    public Site byColony(int colonyId) {
        if (colonyId < 0) return null;
        for (Site s : sites) if (s.colonyId == colonyId) return s;
        return null;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putBoolean("planned", planned);
        tag.putBoolean("old_world", oldWorld);
        tag.putBoolean("plan_begun", planBegun);
        tag.putInt("spawn_x", spawnX);
        tag.putInt("spawn_z", spawnZ);
        ListTag ks = new ListTag();
        for (Kingdom k : kingdoms) ks.add(k.save());
        tag.put("kingdoms", ks);
        ListTag ss = new ListTag();
        for (Site s : sites) ss.add(s.save());
        tag.put("sites", ss);
        ListTag ds = new ListTag();
        for (var e : debts.entrySet()) {
            for (var d : e.getValue().entrySet()) {
                CompoundTag t = new CompoundTag();
                t.putUUID("player", e.getKey());
                t.putInt("kingdom", d.getKey());
                t.putInt("debt", d.getValue());
                ds.add(t);
            }
        }
        tag.put("debts", ds);
        ListTag js = new ListTag();
        for (var e : jailed.entrySet()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("player", e.getKey());
            t.putInt("site", (int) e.getValue()[0]);
            t.putLong("left", e.getValue()[1]);
            js.add(t);
        }
        tag.put("jailed", js);
        ListTag qs = new ListTag();
        for (var q : quests) qs.add(q.save());
        tag.put("quests", qs);
        tag.putInt("next_quest", nextQuest);
        ListTag ws = new ListTag();
        for (var w : wars) ws.add(w.save());
        tag.put("wars", ws);
        ListTag ns = new ListTag();
        ns.addAll(news);
        tag.put("news", ns);
        tag.putLong("sim_day", simDay);
        ListTag rp = new ListTag();
        for (var e : rep.entrySet()) {
            for (var d : e.getValue().entrySet()) {
                CompoundTag t = new CompoundTag();
                t.putUUID("player", e.getKey());
                t.putInt("site", d.getKey());
                t.putInt("rep", d.getValue());
                rp.add(t);
            }
        }
        tag.put("rep", rp);
        ListTag hs = new ListTag();
        for (var e : honor.entrySet()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("player", e.getKey());
            t.putInt("honor", e.getValue());
            hs.add(t);
        }
        tag.put("honor", hs);
        ListTag rk = new ListTag();
        for (var e : ranks.entrySet()) {
            for (var d : e.getValue().entrySet()) {
                CompoundTag t = new CompoundTag();
                t.putUUID("player", e.getKey());
                t.putInt("kingdom", d.getKey());
                t.putInt("rank", d.getValue()[0]);
                t.putInt("done", d.getValue()[1]);
                rk.add(t);
            }
        }
        tag.put("ranks", rk);
        CompoundTag of = new CompoundTag();
        for (var e : offered.entrySet()) of.putLong(e.getKey(), e.getValue());
        tag.put("offered", of);
        CompoundTag fr = new CompoundTag();
        for (var e : friends.entrySet()) fr.putInt(e.getKey(), e.getValue());
        tag.put("friends", fr);
        CompoundTag fl = new CompoundTag();
        for (var e : flags.entrySet()) fl.putInt(e.getKey(), e.getValue());
        tag.put("flags", fl);
        ListTag rs = new ListTag();
        for (int[] r : roads) rs.add(new net.minecraft.nbt.IntArrayTag(r));
        tag.put("roads", rs);
        tag.putBoolean("roads_planned", roadsPlanned);
        ListTag ms = new ListTag();
        for (Monument m : monuments) ms.add(m.save());
        tag.put("monuments", ms);
        tag.putBoolean("monuments_planned", monumentsPlanned);
        tag.putIntArray("road_kingdom", roadKingdom.stream().mapToInt(Integer::intValue).toArray());
        tag.putLongArray("road_done", roadDone.stream().mapToLong(Long::longValue).toArray());
        return tag;
    }

    public static Realm load(CompoundTag tag, HolderLookup.Provider provider) {
        Realm r = new Realm();
        r.planned = tag.getBoolean("planned");
        r.oldWorld = tag.getBoolean("old_world");
        r.planBegun = tag.getBoolean("plan_begun");
        r.spawnX = tag.getInt("spawn_x");
        r.spawnZ = tag.getInt("spawn_z");
        ListTag ks = tag.getList("kingdoms", Tag.TAG_COMPOUND);
        for (int i = 0; i < ks.size(); i++) r.kingdoms.add(Kingdom.load(ks.getCompound(i)));
        ListTag ss = tag.getList("sites", Tag.TAG_COMPOUND);
        for (int i = 0; i < ss.size(); i++) r.sites.add(Site.load(ss.getCompound(i)));
        ListTag ds = tag.getList("debts", Tag.TAG_COMPOUND);
        for (int i = 0; i < ds.size(); i++) {
            CompoundTag t = ds.getCompound(i);
            r.debts.computeIfAbsent(t.getUUID("player"), k -> new java.util.HashMap<>()).put(t.getInt("kingdom"), t.getInt("debt"));
        }
        ListTag js = tag.getList("jailed", Tag.TAG_COMPOUND);
        for (int i = 0; i < js.size(); i++) {
            CompoundTag t = js.getCompound(i);
            r.jailed.put(t.getUUID("player"), new long[]{t.getInt("site"), t.getLong("left")});
        }
        ListTag qs = tag.getList("quests", Tag.TAG_COMPOUND);
        for (int i = 0; i < qs.size(); i++) r.quests.add(dev.cld.kingdoms.quest.Quest.load(qs.getCompound(i)));
        r.nextQuest = Math.max(1, tag.getInt("next_quest"));
        ListTag ws = tag.getList("wars", Tag.TAG_COMPOUND);
        for (int i = 0; i < ws.size(); i++) r.wars.add(dev.cld.kingdoms.war.War.load(ws.getCompound(i)));
        ListTag ns = tag.getList("news", Tag.TAG_COMPOUND);
        for (int i = 0; i < ns.size(); i++) r.news.add(ns.getCompound(i));
        r.simDay = tag.contains("sim_day") ? tag.getLong("sim_day") : -1;
        ListTag rp = tag.getList("rep", Tag.TAG_COMPOUND);
        for (int i = 0; i < rp.size(); i++) {
            CompoundTag t = rp.getCompound(i);
            r.rep.computeIfAbsent(t.getUUID("player"), k -> new java.util.HashMap<>()).put(t.getInt("site"), t.getInt("rep"));
        }
        ListTag hs = tag.getList("honor", Tag.TAG_COMPOUND);
        for (int i = 0; i < hs.size(); i++) r.honor.put(hs.getCompound(i).getUUID("player"), hs.getCompound(i).getInt("honor"));
        ListTag rk = tag.getList("ranks", Tag.TAG_COMPOUND);
        for (int i = 0; i < rk.size(); i++) {
            CompoundTag t = rk.getCompound(i);
            int[] v = r.rank(t.getUUID("player"), t.getInt("kingdom"));
            v[0] = t.getInt("rank");
            v[1] = t.getInt("done");
        }
        CompoundTag of = tag.getCompound("offered");
        for (String k : of.getAllKeys()) r.offered.put(k, of.getLong(k));
        CompoundTag fr = tag.getCompound("friends");
        for (String k : fr.getAllKeys()) r.friends.put(k, fr.getInt(k));
        CompoundTag fl = tag.getCompound("flags");
        for (String k : fl.getAllKeys()) r.flags.put(k, fl.getInt(k));
        ListTag rs = tag.getList("roads", Tag.TAG_INT_ARRAY);
        for (int i = 0; i < rs.size(); i++) r.roads.add(rs.getIntArray(i));
        for (int v : tag.getIntArray("road_kingdom")) r.roadKingdom.add(v);
        r.roadsPlanned = tag.getBoolean("roads_planned");
        for (Tag t : tag.getList("monuments", Tag.TAG_COMPOUND)) {
            Monument m = Monument.load((CompoundTag) t);
            if (m.kind() != null) r.monuments.add(m);
        }
        r.monumentsPlanned = tag.getBoolean("monuments_planned");
        for (long v : tag.getLongArray("road_done")) r.roadDone.add(v);
        return r;
    }
}
