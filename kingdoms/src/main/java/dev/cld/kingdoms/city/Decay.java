package dev.cld.kingdoms.city;

import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Упадок (ответ 106 анкеты механик): в поселениях бедной державы улицы зарастают сорняками.
// Что тронуто, записано в свой файл мира: когда держава поправит дела, улицы расчистят.
public final class Decay {
    private Decay() {}

    public static final int MAX = 120;

    public static final class Store extends SavedData {
        // поселение, потом пары: клетка земли и была ли там тропа
        final Map<Integer, List<long[]>> weeds = new HashMap<>();

        static Store get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Store::new, Store::load), "cld_kingdoms_decay");
        }

        static Store load(CompoundTag tag, HolderLookup.Provider reg) {
            Store s = new Store();
            for (String key : tag.getAllKeys()) {
                long[] a = tag.getLongArray(key);
                List<long[]> l = new ArrayList<>();
                for (int i = 0; i + 1 < a.length; i += 2) l.add(new long[]{a[i], a[i + 1]});
                s.weeds.put(Integer.parseInt(key), l);
            }
            return s;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
            for (var e : weeds.entrySet()) {
                long[] a = new long[e.getValue().size() * 2];
                for (int i = 0; i < e.getValue().size(); i++) {
                    a[i * 2] = e.getValue().get(i)[0];
                    a[i * 2 + 1] = e.getValue().get(i)[1];
                }
                tag.putLongArray(String.valueOf(e.getKey()), a);
            }
            return tag;
        }
    }

    public static boolean on(Realm realm, Site site) { return realm.flags.getOrDefault("decay|" + site.id, 0) > 0; }

    public static int count(ServerLevel level, Site site) {
        List<long[]> l = Store.get(level).weeds.get(site.id);
        return l == null ? 0 : l.size();
    }

    private static boolean weed(BlockState s) { return s.is(Blocks.SHORT_GRASS) || s.is(Blocks.FERN) || s.is(Blocks.DEAD_BUSH); }

    public static void tick(MinecraftServer server, Realm realm) {
        if (server.getTickCount() % 100 != 27) return;
        ServerLevel level = server.overworld();
        Store store = Store.get(level);
        for (Site site : realm.sites) {
            boolean on = on(realm, site);
            List<long[]> l = store.weeds.get(site.id);
            if (!on && (l == null || l.isEmpty())) continue;
            if (site.state != Site.BUILT) continue;
            boolean near = false;
            for (ServerPlayer p : level.players()) if (site.dist(p.getX(), p.getZ()) < site.land() + 64) near = true;
            if (!near) continue;
            if (on) grow(level, store, site);
            else clean(level, store, l);
        }
    }

    // сорняки встают на тропах и на траве дворов, по нескольку за раз
    private static void grow(ServerLevel level, Store store, Site site) {
        List<long[]> l = store.weeds.computeIfAbsent(site.id, i -> new ArrayList<>());
        if (l.size() >= MAX) return;
        int r = Math.max(16, site.land() - 4);
        for (int i = 0; i < 10 && l.size() < MAX; i++) {
            int x = site.x + level.random.nextInt(r * 2 + 1) - r, z = site.z + level.random.nextInt(r * 2 + 1) - r;
            if (site.dist(x, z) > r || !dev.cld.kingdoms.world.Chunks.ready(level, x >> 4, z >> 4)) continue;
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
            BlockPos g = top.below();
            BlockState ground = level.getBlockState(g);
            if (!level.getBlockState(top).isAir() || !level.canSeeSky(top)) continue;
            boolean path = ground.is(Blocks.DIRT_PATH);
            if (!path && !ground.is(Blocks.GRASS_BLOCK)) continue;
            if (path) level.setBlock(g, Blocks.COARSE_DIRT.defaultBlockState(), 2);
            int pick = level.random.nextInt(6);
            level.setBlock(top, (pick == 0 ? Blocks.DEAD_BUSH : pick < 3 ? Blocks.FERN : Blocks.SHORT_GRASS).defaultBlockState(), 2);
            l.add(new long[]{g.asLong(), path ? 1 : 0});
            store.setDirty();
        }
    }

    private static void clean(ServerLevel level, Store store, List<long[]> l) {
        int n = 0;
        for (int i = l.size() - 1; i >= 0 && n < 30; i--) {
            BlockPos g = BlockPos.of(l.get(i)[0]);
            if (!dev.cld.kingdoms.world.Chunks.ready(level, g.getX() >> 4, g.getZ() >> 4)) continue;
            if (weed(level.getBlockState(g.above()))) level.setBlock(g.above(), Blocks.AIR.defaultBlockState(), 2);
            if (l.get(i)[1] == 1 && level.getBlockState(g).is(Blocks.COARSE_DIRT) && level.getBlockState(g.above()).isAir()) level.setBlock(g, Blocks.DIRT_PATH.defaultBlockState(), 2);
            l.remove(i);
            n++;
        }
        if (n > 0) store.setDirty();
    }
}
