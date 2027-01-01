package dev.cld.kingdoms.war;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.quest.Camps;
import dev.cld.kingdoms.squad.Soldier;
import dev.cld.kingdoms.squad.Squad;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

// Осадный лагерь (ответ 54 анкеты механик): у стен поселения, которое хотят отнять, стоит лагерь врага.
// Шаблон siege_<народ> скилла, ставится при подходе игрока. После мира лагерь брошен: людей нет, костры погашены.
public final class Siege {
    private static final int W = 27, D = 23;
    // состояния по ключу siege|<поселение>: нет записи лагеря нет, 1 стоит и занят, 2 брошен, 3 места нет
    private static final int LIVE = 1, LEFT = 2, BAD = 3;
    private static final String TAG = "cld_ksiege";

    private Siege() {}

    // стороны поселения, где места для лагеря не нашлось: по номеру поселения, биты
    private static final java.util.Map<Integer, Integer> TRIED = new java.util.concurrent.ConcurrentHashMap<>();

    private static String key(int site) { return "siege|" + site; }

    // для проверок: что с лагерем и почему его может не быть
    public static String state(Realm realm, int site) {
        int st = realm.flags.getOrDefault(key(site), 0);
        return st == LIVE ? "camp stands" : st == BAD ? "no flat dry place for a camp" : st == LEFT ? "camp left" : "camp waits for a player on foot within the land plus 120 blocks, not a spectator";
    }

    public static boolean live(Realm realm, int site) { return realm.flags.getOrDefault(key(site), 0) == LIVE; }

    // середина лагеря: x, y, z
    public static int[] pos(Realm realm, int site) {
        return new int[]{realm.flags.getOrDefault(key(site) + "|x", 0), realm.flags.getOrDefault(key(site) + "|y", 64), realm.flags.getOrDefault(key(site) + "|z", 0)};
    }

    // при каком поселении стоит этот осаждающий, -1 если он не из лагеря
    public static int of(Soldier s) { return s.getPersistentData().getInt(TAG) - 1; }

    public static boolean atWar(Realm realm, int site) { return warFor(realm, site) != null; }

    static War warFor(Realm realm, int site) {
        for (War w : realm.wars) if (w.goal == War.CAPTURE && w.target == site) return w;
        return null;
    }

    public static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.SIEGE_CAMPS.get() || server.getTickCount() % 100 != 47) return;
        ServerLevel level = server.overworld();
        // новые лагеря у целей идущих войн
        for (War w : realm.wars) {
            if (w.goal != War.CAPTURE) continue;
            Site t = realm.site(w.target);
            Kingdom a = realm.kingdom(w.a);
            if (t == null || a == null || t.state == Site.PLAN) continue;
            int st = realm.flags.getOrDefault(key(t.id), 0);
            // место не нашлось: раз в минуту пробуем снова, игрок мог подойти с другой стороны
            if (st == BAD && server.getTickCount() % 1200 != 47) continue;
            if (st == BAD) st = 0;
            for (ServerPlayer p : level.players()) {
                if (p.isSpectator() || t.dist(p.getX(), p.getZ()) > t.land() + 120) continue;
                if (st == 0) st = build(level, realm, t, a, p);
                if (st == LEFT) st = back(level, realm, t);
                if (st == LIVE) men(level, realm, t, a);
                break;
            }
        }
        // война кончилась: лагерь пустеет
        for (Site t : realm.sites) {
            if (realm.flags.getOrDefault(key(t.id), 0) != LIVE || warFor(realm, t.id) != null) continue;
            int x = realm.flags.getOrDefault(key(t.id) + "|x", 0), z = realm.flags.getOrDefault(key(t.id) + "|z", 0);
            if (!dev.cld.kingdoms.world.Chunks.ready(level, x >> 4, z >> 4)) continue;
            leave(level, realm, t, x, realm.flags.getOrDefault(key(t.id) + "|y", 64), z);
        }
    }

    private static int build(ServerLevel level, Realm realm, Site t, Kingdom a, ServerPlayer p) {
        // рогатки шаблона смотрят на север, поэтому лагерь встаёт к югу от стен
        // если к югу склоны или вода, пробуем юго-запад и юго-восток, потом запад и восток
        int far = t.land() + 36, side = far * 7 / 10;
        int[][] spots = {{0, far}, {-side, side}, {side, side}, {-far, 0}, {far, 0}};
        int[] at = null;
        boolean wait = false;
        int tried = TRIED.getOrDefault(t.id, 0);
        for (int i = 0; i < spots.length; i++) {
            // где уже искали и не нашли, второй раз не меряем
            if ((tried >> i & 1) != 0) continue;
            at = Camps.place(level, realm, t.x + spots[i][0], t.z + spots[i][1], "siege", a.nation, W, D);
            if (at != null && at.length > 0) break;
            if (at != null) wait = true;
            else tried |= 1 << i;
            at = null;
        }
        TRIED.put(t.id, tried);
        if (at == null && wait) return 0;
        TRIED.remove(t.id);
        if (at == null) {
            realm.flags.put(key(t.id), BAD);
            realm.setDirty();
            return BAD;
        }
        realm.flags.put(key(t.id), LIVE);
        realm.flags.put(key(t.id) + "|x", at[0]);
        realm.flags.put(key(t.id) + "|y", at[1]);
        realm.flags.put(key(t.id) + "|z", at[2]);
        realm.setDirty();
        KingdomsMod.LOG.info("Осадный лагерь у {} поставлен: {} {} {}", t.name, at[0], at[1], at[2]);
        p.sendSystemMessage(Component.translatable("cld_kingdoms.siege.camp", a.name, t.name).withStyle(ChatFormatting.RED));
        return LIVE;
    }

    // тот же лагерь занят снова: костры горят
    private static int back(ServerLevel level, Realm realm, Site t) {
        int x = realm.flags.getOrDefault(key(t.id) + "|x", 0), z = realm.flags.getOrDefault(key(t.id) + "|z", 0);
        if (!dev.cld.kingdoms.world.Chunks.ready(level, x >> 4, z >> 4)) return LEFT;
        fires(level, x, realm.flags.getOrDefault(key(t.id) + "|y", 64), z, true);
        realm.flags.put(key(t.id), LIVE);
        realm.flags.remove(key(t.id) + "|dead");
        realm.setDirty();
        return LIVE;
    }

    private static void men(ServerLevel level, Realm realm, Site t, Kingdom a) {
        int x = realm.flags.getOrDefault(key(t.id) + "|x", 0), y = realm.flags.getOrDefault(key(t.id) + "|y", 64), z = realm.flags.getOrDefault(key(t.id) + "|z", 0);
        if (!dev.cld.kingdoms.world.Chunks.ready(level, x >> 4, z >> 4)) return;
        int dead = realm.flags.getOrDefault(key(t.id) + "|dead", 0);
        int want = Cfg.SIEGE_MEN.get() - dead;
        int have = level.getEntitiesOfClass(Soldier.class, new AABB(x - 48, y - 30, z - 48, x + 48, y + 40, z + 48), s -> s.getPersistentData().getInt(TAG) == t.id + 1).size();
        for (int i = have; i < want; i++) {
            BlockPos pos = Squad.free(level, new BlockPos(x - 8 + (i * 5) % 17, y + 1, z - 4 + (i * 3) % 7));
            Soldier s = Squad.spawn(level, pos, a, null, 2 + (i == 0 ? 1 : 0));
            if (s == null) continue;
            s.duty = Soldier.SIEGE;
            // командир, а последний в строю при пушке
            s.garb = i == 0 ? Soldier.G_CHIEF : i == want - 1 && i > 2 ? Soldier.G_GUNNER : 0;
            s.setKind(i == 0 ? Soldier.SWORD : i % 3 == 1 ? Soldier.ARCHER : i % 3 == 2 ? Soldier.SPEAR : Soldier.SWORD);
            s.setCustomName(Component.translatable(i == 0 ? "cld_kingdoms.siege.chief" : "cld_kingdoms.siege.man", a.name));
            s.getPersistentData().putInt(TAG, t.id + 1);
            s.setOrder(Soldier.GUARD);
            s.setPersistenceRequired();
        }
    }

    private static void leave(ServerLevel level, Realm realm, Site t, int x, int y, int z) {
        for (Soldier s : level.getEntitiesOfClass(Soldier.class, new AABB(x - 64, y - 40, z - 64, x + 64, y + 60, z + 64), s -> s.getPersistentData().getInt(TAG) == t.id + 1)) s.discard();
        fires(level, x, y, z, false);
        realm.flags.put(key(t.id), LEFT);
        realm.setDirty();
    }

    private static void fires(ServerLevel level, int x, int y, int z, boolean lit) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = -W / 2; dx <= W / 2; dx++) for (int dz = -D / 2; dz <= D / 2; dz++) for (int dy = 0; dy <= 3; dy++) {
            BlockState s = level.getBlockState(m.set(x + dx, y + dy, z + dz));
            if (s.getBlock() instanceof CampfireBlock && s.getValue(CampfireBlock.LIT) != lit) level.setBlock(m, s.setValue(CampfireBlock.LIT, lit), 3);
        }
    }

    // павший осаждающий не возвращается до конца войны, а убивший его игрок помогает обороне
    public static void onDeath(ServerLevel level, Soldier s, Entity killer) {
        int site = s.getPersistentData().getInt(TAG) - 1;
        if (site < 0) return;
        Realm realm = Realm.get(level.getServer());
        realm.flags.merge(key(site) + "|dead", 1, Integer::sum);
        Site t = realm.site(site);
        if (t != null && killer instanceof ServerPlayer p) {
            Sim.boost(realm, t.kingdom, 2);
            realm.addRep(p.getUUID(), t.id, 4);
            // лагерь выбит целиком: осада снята на этот раз
            if (realm.flags.getOrDefault(key(site) + "|dead", 0) >= Cfg.SIEGE_MEN.get()) {
                Sim.boost(realm, t.kingdom, 6);
                realm.addHonor(p.getUUID(), 3);
                p.sendSystemMessage(Component.translatable("cld_kingdoms.siege.broken", t.name).withStyle(ChatFormatting.GREEN));
            }
        }
        realm.setDirty();
    }
}
