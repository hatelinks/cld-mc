package dev.cld.tcw;

import dev.cld.tcw.gen.Options;
import dev.cld.tcw.gen.Terrain;
import java.util.Optional;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.dimension.LevelStem;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** Генераторы по сиду и общий кэш столбцов. */
public final class Worlds {
    private static volatile Terrain last;

    private Worlds() {}

    /** Генератор для сида с настройками текущего мира (сервера). */
    public static Terrain terrain(long seed) { return terrain(seed, currentOptions()); }

    public static Terrain terrain(long seed, Options opt) {
        Terrain t = last;
        if (t != null && t.seed() == seed && t.opt.equals(opt)) return t;
        synchronized (Worlds.class) {
            t = last;
            if (t == null || t.seed() != seed || !t.opt.equals(opt)) {
                last = t = new Terrain(seed, opt);
                // старый генератор больше не нужен, не держим его в общем кэше
                if (SHARED != null) java.util.Arrays.fill(SHARED, null);
            }
            return t;
        }
    }

    private static volatile MinecraftServer optServer;
    private static volatile Options optCached = Options.DEFAULT;

    /** Настройки из генератора Верхнего мира запущенного сервера (сохраняются в level.dat вместе с источником биомов). */
    public static Options currentOptions() {
        MinecraftServer server;
        try {
            server = ServerLifecycleHooks.getCurrentServer();
        } catch (LinkageError e) { // вне игры (проверочные инструменты)
            return Options.DEFAULT;
        }
        if (server == null) return Options.DEFAULT;
        if (server == optServer) return optCached;
        Options o = server.registryAccess().registry(Registries.LEVEL_STEM)
                .map(r -> r.get(LevelStem.OVERWORLD))
                .map(stem -> stem.generator().getBiomeSource() instanceof TcwBiomeSource b ? b.options() : Options.DEFAULT)
                .orElse(Options.DEFAULT);
        optCached = o;
        optServer = server;
        return o;
    }

    public static final ResourceKey<net.minecraft.world.level.levelgen.synth.NormalNoise.NoiseParameters> SEED_NOISE =
            ResourceKey.create(Registries.NOISE, ResourceLocation.fromNamespaceAndPath(TcwMod.NS, "seed"));

    /** Сид генератора из шума tcw:seed, созданного RandomState от сида мира. */
    public static long seedFrom(net.minecraft.world.level.levelgen.synth.NormalNoise n) {
        long a = Double.doubleToLongBits(n.getValue(1234.5, 17.25, -4321.75));
        long b = Double.doubleToLongBits(n.getValue(-987.125, 3.5, 6543.25));
        return a * 0x9E3779B97F4A7C15L ^ Long.rotateLeft(b, 29);
    }

    /** Генератор для мира, в котором идёт декорация (тот же, что у функций плотности). */
    public static Terrain terrain(net.minecraft.world.level.WorldGenLevel level) {
        var rs = level.getLevel().getChunkSource().randomState();
        return terrain(seedFrom(rs.getOrCreateNoise(SEED_NOISE)));
    }

    public static Terrain terrain(net.minecraft.world.level.levelgen.RandomState rs) {
        return terrain(seedFrom(rs.getOrCreateNoise(SEED_NOISE)));
    }

    public static Terrain terrain(net.minecraft.server.level.ServerLevel level) {
        return terrain(seedFrom(level.getChunkSource().randomState().getOrCreateNoise(SEED_NOISE)));
    }

    /** Размер кэша столбцов на поток (степень двойки), -Dtcw.columnCache=N для замеров (по умолчанию 4096). */
    private static final int CACHE = Integer.highestOneBit(Math.max(256, Integer.getInteger("tcw.columnCache", 4096)));

    private static final class Cache {
        final long[] keys = new long[CACHE];
        final Terrain[] owners = new Terrain[CACHE];
        final Terrain.Column[] cols = new Terrain.Column[CACHE];
        { java.util.Arrays.fill(keys, Long.MIN_VALUE); }
    }

    private static final ThreadLocal<Cache> CACHES = ThreadLocal.withInitial(Cache::new);

    private static final ThreadLocal<Cache> GROUND = ThreadLocal.withInitial(Cache::new);

    // Столбец без горных озёр, свой кэш на поток. Для выбора биома: его спрашивают и поиск крепостей, и /locate
    // в тысячах далёких точек, а клетка озёр дорогая (с ней новый мир открывался минутами)
    public static Terrain.Column ground(Terrain t, int x, int z) {
        Cache c = GROUND.get();
        long key = ((long) x << 32) ^ (z & 0xffffffffL);
        int slot = (int) (mix(key) & (CACHE - 1));
        if (c.keys[slot] == key && c.owners[slot] == t) return c.cols[slot];
        Terrain.Column col = c.cols[slot];
        if (col == null) c.cols[slot] = col = new Terrain.Column();
        t.ground(x, z, col);
        c.keys[slot] = key;
        c.owners[slot] = t;
        return col;
    }

    /** Столбец рельефа (кэш на поток, прямое отображение). */
    public static Terrain.Column column(Terrain t, int x, int z) {
        Cache c = CACHES.get();
        long key = ((long) x << 32) ^ (z & 0xffffffffL);
        int slot = (int) (mix(key) & (CACHE - 1));
        if (c.keys[slot] == key && c.owners[slot] == t) return c.cols[slot];
        Terrain.Column col = c.cols[slot];
        if (col == null) c.cols[slot] = col = new Terrain.Column();
        Shared[] shared = SHARED;
        if (shared == null) {
            t.column(x, z, col);
        } else {
            int s2 = (int) ((mix(key) >>> 24) & (shared.length - 1));
            Shared e = shared[s2];
            if (e != null && e.key == key && e.owner == t) {
                col.copyFrom(e.col);
            } else {
                t.column(x, z, col);
                shared[s2] = new Shared(key, t, Terrain.Column.snapshot(col));
            }
        }
        c.keys[slot] = key;
        c.owners[slot] = t;
        return col;
    }

    // Общий кэш столбцов для всех потоков, второй уровень за кэшем потока (из tcw 0.8.2).
    // Один и тот же столбец нужен на нескольких шагах генерации чанка (шум, поверхность, биомы, фичи),
    // шаги идут в разных потоках и в разное время, и без общего кэша большая часть расчетов повторная.
    // Размер в столбцах: -Dtcw.sharedColumns=N, 0 выключает.
    private static final Shared[] SHARED = sharedSize() == 0 ? null : new Shared[sharedSize()];

    private static int sharedSize() {
        int n = Integer.getInteger("tcw.sharedColumns", 1 << 17);
        return n <= 0 ? 0 : Integer.highestOneBit(Math.max(1024, n));
    }

    // Запись общего кэша. Столбец после записи больше не меняется, поля final: другой поток
    // без блокировок видит либо старую запись, либо новую целиком
    private static final class Shared {
        final long key;
        final Terrain owner;
        final Terrain.Column col;

        Shared(long key, Terrain owner, Terrain.Column col) {
            this.key = key;
            this.owner = owner;
            this.col = col;
        }
    }

    private static long mix(long h) {
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        return h;
    }

    public static Optional<ResourceLocation> overworldType(RegistryAccess access) {
        return access.registry(Registries.LEVEL_STEM)
                .map(r -> r.get(LevelStem.OVERWORLD))
                .flatMap(stem -> stem.type().unwrapKey())
                .map(ResourceKey::location);
    }

    public static boolean isTcw(ResourceLocation type) {
        return type != null && TcwMod.NS.equals(type.getNamespace());
    }

    public static boolean currentIsTcw() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server != null && overworldType(server.registryAccess()).map(Worlds::isTcw).orElse(false);
    }
}
