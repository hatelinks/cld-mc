package dev.cld.kingdoms.city;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.ldtteam.structurize.storage.StructurePackMeta;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.util.BlockInfo;
import dev.cld.kingdoms.KingdomsMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

// Опись набора схем MineColonies: какая схема для какой хижины и уровня, размеры, где вход.
// Названия файлов в наборах разные (farmer, farm, fisher), поэтому вид постройки берётся по блоку хижины в схеме.
public final class Packs {
    private Packs() {}

    // сторона входа: 0 юг (+z), 1 запад (-x), 2 север (-z), 3 восток (+x)
    public record Bp(String path, String hut, int level, int sx, int sy, int sz, int ground, int front, boolean alt) {}

    public static final class Index {
        public final String pack;
        // хижина, потом уровень, потом варианты
        private final Map<String, Map<Integer, List<Bp>>> byHut = new HashMap<>();
        public int count;

        Index(String pack) { this.pack = pack; }

        void add(Bp b) {
            byHut.computeIfAbsent(b.hut, k -> new HashMap<>()).computeIfAbsent(b.level, k -> new ArrayList<>()).add(b);
            count++;
        }

        public boolean has(String hut) { return byHut.containsKey(hut); }

        // схема хижины нужного уровня или ближайшего ниже, вариант по числу variant
        public Bp find(String hut, int level, int variant) {
            Map<Integer, List<Bp>> m = byHut.get(hut);
            if (m == null) return null;
            for (int l = level; l >= 1; l--) {
                List<Bp> list = m.get(l);
                if (list != null && !list.isEmpty()) return list.get(Math.floorMod(variant, list.size()));
            }
            for (int l = level + 1; l <= 5; l++) {
                List<Bp> list = m.get(l);
                if (list != null && !list.isEmpty()) return list.get(Math.floorMod(variant, list.size()));
            }
            return null;
        }

        // та же постройка (тот же файл без цифры уровня) другого уровня
        public Bp sameAt(Bp b, int level) {
            Map<Integer, List<Bp>> m = byHut.get(b.hut);
            if (m == null) return null;
            List<Bp> list = m.get(level);
            if (list == null) return null;
            String stem = stem(b.path);
            for (Bp o : list) if (stem(o.path).equals(stem)) return o;
            return null;
        }

        public Bp byPath(String path) {
            for (Map<Integer, List<Bp>> m : byHut.values()) {
                for (List<Bp> l : m.values()) for (Bp b : l) if (b.path.equals(path)) return b;
            }
            return null;
        }

        public int maxLevel(Bp b) {
            int max = b.level;
            for (int l = b.level + 1; l <= 5; l++) if (sameAt(b, l) != null) max = l;
            return max;
        }
    }

    private static String stem(String path) {
        String p = path.endsWith(".blueprint") ? path.substring(0, path.length() - 10) : path;
        return p.replaceAll("[0-9]+$", "");
    }

    private static final Map<String, CompletableFuture<Index>> CACHE = new ConcurrentHashMap<>();

    public static void clear() { CACHE.clear(); }

    // готовая опись или null, пока она считается в фоне
    public static Index get(String pack, HolderLookup.Provider provider) {
        CompletableFuture<Index> f = CACHE.computeIfAbsent(pack, p -> CompletableFuture.supplyAsync(() -> scan(p, provider)));
        if (!f.isDone()) return null;
        try {
            return f.get();
        } catch (Exception e) {
            KingdomsMod.LOG.error("Опись набора схем {} не получилась", pack, e);
            return new Index(pack);
        }
    }

    private static Index scan(String pack, HolderLookup.Provider provider) {
        Index idx = new Index(pack);
        long t0 = System.currentTimeMillis();
        try {
            StructurePackMeta meta = StructurePacks.getStructurePack(pack);
            if (meta == null) {
                KingdomsMod.LOG.warn("Набора схем {} нет", pack);
                return idx;
            }
            List<Path> files;
            try (Stream<Path> s = Files.walk(meta.getPath())) {
                files = s.filter(p -> p.toString().endsWith(".blueprint")).toList();
            }
            for (Path file : files) {
                try {
                    Blueprint bp = StructurePacks.getBlueprint(pack, file, true, provider);
                    if (bp == null) continue;
                    BlockPos anchor = bp.getPrimaryBlockOffset();
                    BlockState st = bp.getBlockState(anchor);
                    if (st == null) continue;
                    ResourceLocation id = BuiltInRegistries.BLOCK.getKey(st.getBlock());
                    if (!"minecolonies".equals(id.getNamespace()) || !id.getPath().startsWith("blockhut")) continue;
                    String sub = meta.getSubPath(file);
                    String name = file.getFileName().toString().replace(".blueprint", "");
                    int level = 0;
                    if (!name.isEmpty() && Character.isDigit(name.charAt(name.length() - 1))) level = name.charAt(name.length() - 1) - '0';
                    if (level < 1 || level > 5) continue;
                    int ground = Math.max(1, Math.min(bp.getSizeY() - 1, BlueprintTagUtils.getNumberOfGroundLevels(bp, 1)));
                    idx.add(new Bp(sub, id.getPath(), level, bp.getSizeX(), bp.getSizeY(), bp.getSizeZ(), ground, front(bp, ground), name.contains("alt")));
                } catch (Throwable e) {
                    KingdomsMod.LOG.debug("Схема {} не читается: {}", file, e.toString());
                }
            }
        } catch (Throwable e) {
            KingdomsMod.LOG.error("Набор схем {} не читается", pack, e);
        }
        KingdomsMod.LOG.info("Набор схем {}: {} построек за {} мс", pack, idx.count, System.currentTimeMillis() - t0);
        return idx;
    }

    // сторона, к краю которой ближе всего дверь на уровне земли
    private static int front(Blueprint bp, int ground) {
        int sx = bp.getSizeX(), sz = bp.getSizeZ();
        int best = -1, bestDist = Integer.MAX_VALUE;
        for (BlockInfo info : bp.getBlockInfoAsList()) {
            BlockState st = info.getState();
            if (st == null) continue;
            if (!(st.getBlock() instanceof DoorBlock) && !(st.getBlock() instanceof FenceGateBlock)) continue;
            BlockPos p = info.getPos();
            if (p.getY() < ground - 1 || p.getY() > ground + 3) continue;
            int[] d = {sz - 1 - p.getZ(), p.getX(), p.getZ(), sx - 1 - p.getX()};
            for (int i = 0; i < 4; i++) {
                if (d[i] < bestDist) {
                    bestDist = d[i];
                    best = i;
                }
            }
        }
        if (best >= 0) return best;
        BlockPos a = bp.getPrimaryBlockOffset();
        int[] d = {sz - 1 - a.getZ(), a.getX(), a.getZ(), sx - 1 - a.getX()};
        best = 0;
        for (int i = 1; i < 4; i++) if (d[i] < d[best]) best = i;
        return best;
    }
}
