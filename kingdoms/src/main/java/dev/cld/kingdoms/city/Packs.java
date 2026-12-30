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
    // terrace: схема сама с уступом или водой по краю (плавильня в склоне, лесопилка с запрудой), это не ошибка посадки
    public record Bp(String path, String hut, int level, int sx, int sy, int sz, int ground, int front, boolean alt, boolean terrace) {}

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
        int fixed = 0;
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
                    int[] rim = earth(bp);
                    int own = rim[0];
                    if (own != ground) {
                        KingdomsMod.LOG.debug("Схема {} {}: земли {} слоя, по метке {}", pack, sub, own, ground);
                        ground = Math.min(bp.getSizeY() - 1, own);
                        fixed++;
                    }
                    idx.add(new Bp(sub, id.getPath(), level, bp.getSizeX(), bp.getSizeY(), bp.getSizeZ(), ground, front(bp, ground), name.contains("alt"), rim[1] == 1));
                } catch (Throwable e) {
                    KingdomsMod.LOG.debug("Схема {} не читается: {}", file, e.toString());
                }
            }
        } catch (Throwable e) {
            KingdomsMod.LOG.error("Набор схем {} не читается", pack, e);
        }
        KingdomsMod.LOG.info("Набор схем {}: {} построек за {} мс, уровень земли поправлен у {}", pack, idx.count, System.currentTimeMillis() - t0, fixed);
        return idx;
    }

    private static final java.util.Set<String> EARTH = java.util.Set.of("dirt", "grass_block", "coarse_dirt", "podzol", "rooted_dirt", "mycelium", "stone", "sand", "red_sand",
            "gravel", "dirt_path", "farmland", "mud", "snow_block", "sandstone", "cobblestone", "water");

    // Сколько нижних слоёв схемы уходит в землю. Метки groundlevel у большинства схем нет, и MineColonies тогда отвечает 1,
    // а в схеме под землёй от двух до восьми слоёв (подпол, погреб): дом вставал на тумбу из своей же земли выше соседей.
    // Без метки считаем сами: слои снизу, где по краю схемы нет воздуха и три четверти края это грунт или блок-заглушка.
    // На схемах с меткой счёт совпадает с ней или меньше на слой (сверено по наборам трёх народов), то есть дом не уходит в яму.
    // Слой с грунтом по половине края и без воздуха тоже земля: край из булыжника и брусчатки в три четверти не укладывался.
    // Ответ: число слоёв и 1, если над землёй по краю ещё уступ из грунта или в верхнем слое земли по краю вода и воздух.
    private static int[] earth(Blueprint bp) {
        int tagged = BlueprintTagUtils.getNumberOfGroundLevels(bp, -1);
        int sx = bp.getSizeX(), sz = bp.getSizeZ(), sy = bp.getSizeY();
        if (sy < 2) return new int[]{1, 0};
        boolean[] air = new boolean[sy];
        int[] seen = new int[sy], soil = new int[sy], solid = new int[sy], wet = new int[sy];
        for (BlockInfo info : bp.getBlockInfoAsList()) {
            BlockPos p = info.getPos();
            if (p.getY() < 0 || p.getY() >= sy) continue;
            if (p.getX() != 0 && p.getZ() != 0 && p.getX() != sx - 1 && p.getZ() != sz - 1) continue;
            seen[p.getY()]++;
            BlockState st = info.getState();
            if (st == null || st.isAir()) {
                air[p.getY()] = true;
                continue;
            }
            String id = BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath();
            boolean keep = id.contains("substitution");
            if (EARTH.contains(id) || keep) soil[p.getY()]++;
            if (id.equals("water")) wet[p.getY()]++;
            else if (EARTH.contains(id) || id.contains("solidsubstitution")) solid[p.getY()]++;
        }
        int rim = sx > 1 && sz > 1 ? 2 * (sx + sz) - 4 : sx * sz;
        int n = 0;
        // клетка без записи в схеме тоже воздух
        while (n < sy - 1 && !air[n] && seen[n] >= rim && (soil[n] * 4 >= rim * 3 || solid[n] * 2 >= rim)) n++;
        n = Math.max(1, n);
        if (tagged > 0) n = Math.min(sy - 1, tagged);
        int gaps = rim - seen[n - 1] + wet[n - 1];
        boolean terrace = solid[n] * 4 > rim || gaps * 4 > rim;
        return new int[]{n, terrace ? 1 : 0};
    }

    private static boolean door(BlockState st) {
        return st != null && (st.getBlock() instanceof DoorBlock || st.getBlock() instanceof FenceGateBlock);
    }

    private static boolean open(BlockState st) {
        return st == null || st.isAir() || door(st) || !st.blocksMotion();
    }

    // Фасад: с каждой стороны идём внутрь на уровне человека, пока не упрёмся в стену.
    // Фасад там, откуда лучи чаще всего доходят до двери или ворот; глухие стены сбоку и сзади лучи не пускают.
    // Стороны: 0 юг (+z), 1 запад, 2 север, 3 восток.
    private static int front(Blueprint bp, int ground) {
        int sx = bp.getSizeX(), sz = bp.getSizeZ(), sy = bp.getSizeY();
        BlockState[][][] at = new BlockState[sy][sz][sx];
        for (BlockInfo info : bp.getBlockInfoAsList()) {
            BlockPos p = info.getPos();
            if (p.getY() >= 0 && p.getY() < sy && p.getZ() >= 0 && p.getZ() < sz && p.getX() >= 0 && p.getX() < sx) at[p.getY()][p.getZ()][p.getX()] = info.getState();
        }
        int[] doors = new int[4];
        double[] depth = new double[4];
        // пол бывает поднят на крыльцо, поэтому смотрим несколько высот
        for (int lift = 0; lift < 4; lift++)
        for (int side = 0; side < 4; side++) {
            int y0 = Math.min(sy - 1, ground + lift), y1 = Math.min(sy - 1, ground + lift + 1);
            boolean alongX = side == 0 || side == 2;
            int width = alongX ? sx : sz, len = alongX ? sz : sx;
            for (int t = 0; t < width; t++) {
                int reach = 0;
                for (int k = 0; k < len; k++) {
                    int x = alongX ? t : (side == 1 ? k : sx - 1 - k);
                    int z = alongX ? (side == 0 ? sz - 1 - k : k) : t;
                    BlockState lo = at[y0][z][x], hi = at[y1][z][x];
                    if (door(lo) || door(hi)) {
                        doors[side]++;
                        break;
                    }
                    if (!open(lo) || !open(hi)) break;
                    reach++;
                }
                depth[side] += (double) reach / len / width;
            }
        }
        int best = -1;
        for (int i = 0; i < 4; i++) {
            if (doors[i] == 0) continue;
            if (best < 0 || doors[i] > doors[best] || (doors[i] == doors[best] && depth[i] > depth[best])) best = i;
        }
        if (best >= 0) return best;
        BlockPos a = bp.getPrimaryBlockOffset();
        int[] d = {sz - 1 - a.getZ(), a.getX(), a.getZ(), sx - 1 - a.getX()};
        best = 0;
        for (int i = 1; i < 4; i++) if (d[i] < d[best]) best = i;
        return best;
    }
}
