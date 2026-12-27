package dev.cld.far.client;

import com.mojang.datafixers.util.Pair;
import dev.cld.far.gen.TileMesh;
import dev.cld.tcw.gen.Macro;
import dev.cld.tcw.gen.Simplex;
import dev.cld.tcw.gen.Terrain;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.OverworldBiomeBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// Цвет земли по биому без чанков. Все параметры климата у TelipailoCraft берутся из модели рельефа (Terrain.climate),
// поэтому выбор биома повторяется на клиенте: сначала свои горные биомы tcw (как TcwBiomeSource.pick у поверхности),
// иначе ванильная таблица OverworldBiomeBuilder. Цвет травы и воды, из реестра биомов, который сервер присылает клиенту.
final class BiomePalette implements TileMesh.Palette {
    private static final Logger LOG = LoggerFactory.getLogger("cld_far");
    private static final Simplex N = new Simplex(4242);

    private final Climate.ParameterList<ResourceKey<Biome>> params;
    private final Registry<Biome> biomes;
    private final Map<ResourceKey<Biome>, Integer> look = new ConcurrentHashMap<>();
    private final Map<ResourceKey<Biome>, Double> forest = new ConcurrentHashMap<>();
    private final Map<ResourceKey<Biome>, Integer> floors = new ConcurrentHashMap<>(), woods = new ConcurrentHashMap<>();
    private final ResourceKey<Biome> subalpine = tcw("subalpine_forest"), meadow = tcw("alpine_meadow"), tundra = tcw("alpine_tundra"),
            scree = tcw("scree_slopes"), glacier = tcw("glacier"), volcanic = tcw("volcanic_slopes"),
            volcIsland = tcw("volcanic_island"), iceMount = tcw("ice_mountain"), polarSea = tcw("polar_sea"), sunken = tcw("sunken_forest"),
            pillars = tcw("pillar_forest"), cherryPillars = tcw("cherry_pillar_forest"), bambooPillars = tcw("bamboo_pillar_forest"),
            canyon = tcw("canyon"), greenCanyon = tcw("green_canyon"),
            river = mc("river"), frozenRiver = mc("frozen_river"), beach = mc("beach"), snowyBeach = mc("snowy_beach");
    // биомы моря и озёр по номеру из Terrain.WATER_BIOMES (tcw 0.11.4)
    private static final List<ResourceKey<Biome>> WATER = java.util.Arrays.stream(Terrain.WATER_BIOMES).map(BiomePalette::mc).toList();

    // пост-режимы: яркость травы и листвы и цвета пород, с текстурами блоков как в игре, без них прежние
    private final Map<ResourceKey<Biome>, Integer> surfaces = new ConcurrentHashMap<>();
    private final Map<String, Integer> blocks = new ConcurrentHashMap<>();
    private final boolean textures;
    private double grassK = 0.78, leafK = 0.62;

    private BiomePalette(Climate.ParameterList<ResourceKey<Biome>> params, Registry<Biome> biomes, boolean textures) {
        this.params = params;
        this.biomes = biomes;
        this.textures = textures;
        if (textures) {
            // у травы и листвы текстура серая, цвет даёт биом: яркость текстуры и есть доля цвета биома
            double g = BlockLook.grey(net.minecraft.world.level.block.Blocks.GRASS_BLOCK), l = BlockLook.grey(net.minecraft.world.level.block.Blocks.OAK_LEAVES);
            if (g > 0.2 && g < 1) grassK = g;
            if (l > 0.2 && l < 1) leafK = l;
        }
    }

    @Override
    public int surface(Terrain t, Terrain.Column c, double x, double z) {
        return surfaces.computeIfAbsent(biome(t, c, x, z), k -> look(k, grassK, leafK));
    }

    @Override
    public int block(String name) {
        return blocks.computeIfAbsent(name, n -> {
            int c = textures ? BlockLook.texture(n) : -1;
            return c >= 0 ? c : dev.cld.far.gen.RockLook.color(n);
        });
    }

    // null, если ванильную таблицу биомов достать не удалось (тогда цвета из модели).
    static TileMesh.Palette create(RegistryAccess access, boolean textures) {
        try {
            List<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> list = new ArrayList<>();
            Method add = OverworldBiomeBuilder.class.getDeclaredMethod("addBiomes", Consumer.class);
            add.setAccessible(true);
            Consumer<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> sink = list::add;
            add.invoke(new OverworldBiomeBuilder(), sink);
            return new BiomePalette(new Climate.ParameterList<>(list), access.registryOrThrow(Registries.BIOME), textures);
        } catch (Throwable e) {
            LOG.warn("Дальний рельеф: таблица биомов недоступна, цвета по модели рельефа", e);
            return null;
        }
    }

    private static ResourceKey<Biome> mc(String name) {
        return ResourceKey.create(Registries.BIOME, ResourceLocation.withDefaultNamespace(name));
    }

    private static ResourceKey<Biome> tcw(String name) {
        return ResourceKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath("tcw", name));
    }

    @Override
    public int ground(Terrain t, Terrain.Column c, double x, double z) {
        return look.computeIfAbsent(biome(t, c, x, z), this::look);
    }

    @Override
    public int water(Terrain t, Terrain.Column c, double x, double z) {
        Biome b = biomes.get(biome(t, c, x, z));
        return b != null ? b.getWaterColor() & 0xFFFFFF : -1;
    }

    @Override
    public double trees(Terrain t, Terrain.Column c, double x, double z) {
        return forest.computeIfAbsent(biome(t, c, x, z), BiomePalette::density);
    }

    @Override
    public int floor(Terrain t, Terrain.Column c, double x, double z) {
        return floors.computeIfAbsent(biome(t, c, x, z), this::floorLook);
    }

    @Override
    public int tree(Terrain t, Terrain.Column c, double x, double z) {
        return woods.computeIfAbsent(biome(t, c, x, z), this::wood);
    }

    // Земля под отдельными деревьями: в лесных биомах трава, а не листва, как у крон старых режимов.
    private int floorLook(ResourceKey<Biome> k) {
        String p = k.location().getPath();
        if (p.contains("snowy") || p.contains("frozen") || p.contains("grove") || p.contains("badlands")) return look(k);
        if (p.contains("forest") || p.contains("jungle") || p.contains("taiga") || p.contains("swamp")) {
            Biome b = biomes.get(k);
            return scale(b != null ? b.getGrassColor(0, 0) : 0x79C05A, grassK);
        }
        return look(k, grassK, leafK);
    }

    // Дерево биома по имени: вид в старшем байте (ColumnTile.OAK и другие), ниже цвет листвы.
    private int wood(ResourceKey<Biome> k) {
        String p = k.location().getPath();
        Biome b = biomes.get(k);
        int leaves = b != null ? b.getFoliageColor() : 0x59AE30;
        int kind = dev.cld.far.gen.ColumnTile.OAK;
        if (p.contains("cherry")) { kind = dev.cld.far.gen.ColumnTile.CHERRY; leaves = 0xF2B8D8; }
        // холодные биомы: ели. WWOO даёт им красную листву (у него там клёны), и наш дуб с цветом биома
        // выходил красным лесом на снегу (заснеженные равнины, ледяные пики, 1.5.4)
        else if (p.contains("snowy") || p.contains("frozen") || p.contains("ice") || b != null && b.getBaseTemperature() < 0.15f) {
            kind = dev.cld.far.gen.ColumnTile.SPRUCE;
            leaves = net.minecraft.world.level.FoliageColor.getEvergreenColor();
        } else if (p.contains("birch")) { kind = dev.cld.far.gen.ColumnTile.BIRCH; leaves = net.minecraft.world.level.FoliageColor.getBirchColor(); }
        else if (p.contains("taiga") || p.contains("grove") || p.contains("subalpine") || p.contains("spruce") || p.contains("pine") || p.contains("windswept")) {
            kind = dev.cld.far.gen.ColumnTile.SPRUCE;
            leaves = net.minecraft.world.level.FoliageColor.getEvergreenColor();
        } else if (p.contains("jungle") || p.contains("bamboo") || p.contains("sunken")) kind = dev.cld.far.gen.ColumnTile.JUNGLE;
        else if (p.contains("savanna")) kind = dev.cld.far.gen.ColumnTile.ACACIA;
        else if (p.contains("dark_forest")) kind = dev.cld.far.gen.ColumnTile.DARK_OAK;
        else if (p.contains("swamp") || p.contains("mangrove")) kind = dev.cld.far.gen.ColumnTile.SWAMP;
        // цвет биома на яркость текстуры листвы, как у блока вблизи. Раньше тут было умножение больше 1
        // без ограничения, и зелёный переполнялся в красный: кроны выходили красными (1.5.1)
        return kind << 24 | scale(leaves, leafK) & 0xFFFFFF;
    }

    @Override
    public boolean frozen(Terrain t, Terrain.Column c, double x, double z) {
        Biome b = biomes.get(biome(t, c, x, z));
        return b != null && b.getBaseTemperature() < 0.15f;
    }

    // Густота леса по имени биома (у модовых биомов тоже обычно forest, jungle, taiga в имени).
    private static double density(ResourceKey<Biome> k) {
        String p = k.location().getPath();
        if (p.contains("jungle")) return p.contains("sparse") ? 0.5 : 1.3;
        if (p.contains("dark_forest") || p.contains("mangrove")) return 1.2;
        if (p.contains("forest") || p.contains("taiga") || p.contains("grove") || p.contains("woodland")) return p.contains("sparse") ? 0.4 : 1.0;
        if (p.contains("swamp")) return 0.7;
        if (p.contains("savanna") || p.contains("wooded")) return 0.3;
        if (p.contains("plains") || p.contains("meadow")) return 0.06;
        return 0;
    }

    // Последний биом потока: земля, вода, лес и лёд спрашиваются подряд в одной точке, биом считается один раз.
    private static final class Last {
        double x = Double.NaN, z;
        Terrain t;
        ResourceKey<Biome> k;
    }
    private final ThreadLocal<Last> last = ThreadLocal.withInitial(Last::new);

    private ResourceKey<Biome> biome(Terrain t, Terrain.Column c, double x, double z) {
        Last l = last.get();
        if (l.x == x && l.z == z && l.t == t) return l.k;
        ResourceKey<Biome> k = find(t, c, x, z);
        l.x = x;
        l.z = z;
        l.t = t;
        l.k = k;
        return k;
    }

    private ResourceKey<Biome> find(Terrain t, Terrain.Column c, double x, double z) {
        ResourceKey<Biome> k = pick(t, c, x, z);
        if (k == null) {
            double y = c.height;
            k = params.findValue(Climate.target((float) t.climate(c, Terrain.P_TEMPERATURE, x, y, z), (float) t.climate(c, Terrain.P_VEGETATION, x, y, z),
                    (float) t.climate(c, Terrain.P_CONTINENTS, x, y, z), (float) t.climate(c, Terrain.P_EROSION, x, y, z),
                    (float) t.climate(c, Terrain.P_DEPTH, x, y, z), (float) t.climate(c, Terrain.P_RIDGES, x, y, z)));
        }
        return k;
    }

    // Свои биомы tcw у поверхности (повторяет TcwBiomeSource.pick при y ~ высота).
    private ResourceKey<Biome> pick(Terrain t, Terrain.Column c, double x, double z) {
        double h = c.height;
        // биомы по видео (tcw 0.9.0 и 0.10.0), как в TcwBiomeSource.pick
        if (c.sea.isle != null && c.waterKind != Terrain.WATER_OCEAN) return c.sea.isle.kind == dev.cld.tcw.gen.SeaIsles.VOLCANO ? volcIsland : iceMount;
        if (c.polarVar >= 0 && (c.waterKind == Terrain.WATER_OCEAN || c.islet)) return polarSea;
        if (!Double.isNaN(c.iceTop)) return glacier;
        dev.cld.tcw.gen.Lands.Hit lh = c.land;
        if (lh.pit != null && lh.pd < 1.05) return sunken;
        // русло реки и низкий берег, как в tcw 0.10.3
        int sh = Terrain.shore(c);
        if (sh != Terrain.SHORE_NONE) {
            boolean cold = c.temp < -0.45;
            return sh == Terrain.SHORE_RIVER ? (cold ? frozenRiver : river) : (cold ? snowyBeach : beach);
        }
        // море, заливы и озёра одним биомом по климату, как в tcw 0.11.4
        int wb = Terrain.waterBiome(c);
        if (wb >= 0) return WATER.get(wb);
        // вода в каньонах и между столбами ванильная, как в tcw
        boolean sea = c.waterKind != Terrain.WATER_NONE;
        if (lh.kind == dev.cld.tcw.gen.Lands.PILLAR && !sea) return lh.var == 7 ? cherryPillars : lh.var == 8 ? bambooPillars : pillars;
        if (lh.kind == dev.cld.tcw.gen.Lands.CANYON && !sea) return lh.var == 7 ? greenCanyon : canyon;
        if (c.waterKind != Terrain.WATER_NONE || c.riverDist < 6) return null;
        Macro.Style st = c.dominant();
        if (st == Macro.Style.MESA || st == Macro.Style.KARST) return null;
        double sl = t.snowLine(x, z, c.temp) + 10 * N.noise(x / 60.0, z / 60.0);
        double tree = sl - 115;
        if (h < tree - 55 || c.mountain < 0.12) return null;
        if (c.style[Macro.Style.VOLCANIC.ordinal()] > 0.5 && h < sl) return volcanic;
        if (h > sl + 10) return c.temp < -0.2 && c.slope < 0.45 ? glacier : null;
        if (h > sl - 45) return c.slope > 0.35 ? scree : tundra;
        if (h > tree) {
            if (c.slope > 0.8) return scree;
            return c.humid > -0.25 && c.temp > -0.45 ? meadow : tundra;
        }
        return c.temp > -0.55 ? subalpine : null;
    }

    // Цвет поверхности биома: песок, снег, камень или трава/листва с его оттенком.
    private int look(ResourceKey<Biome> k) { return look(k, 0.78, 0.62); }

    private int look(ResourceKey<Biome> k, double grassK, double leafK) {
        String p = k.location().getPath();
        Biome b = biomes.get(k);
        int grass = b != null ? b.getGrassColor(0, 0) : 0x79C05A, leaves = b != null ? b.getFoliageColor() : 0x59AE30;
        int c;
        if (p.contains("desert") || p.contains("beach") && !p.contains("snowy")) c = 0xDBCFA3;
        else if (p.contains("badlands") || p.equals("canyon")) c = p.contains("wooded") ? 0xA0703F : 0xC0683A;
        else if (p.contains("snowy") || p.contains("frozen") || p.contains("ice") || p.contains("grove") || p.equals("glacier")) c = 0xF0F4F8;
        else if (p.contains("stony") || p.contains("scree") || p.contains("windswept_gravelly")) c = 0x8A8986;
        else if (p.contains("volcanic")) c = 0x48433F;
        else if (p.contains("mushroom")) c = 0x6F6369;
        else if (p.contains("forest") || p.contains("jungle") || p.contains("taiga") || p.contains("swamp")) c = scale(leaves, leafK);
        else c = scale(grass, grassK);
        return c;
    }

    private static int scale(int c, double k) {
        return ((int) Math.min(255, ((c >> 16) & 255) * k) << 16) | ((int) Math.min(255, ((c >> 8) & 255) * k) << 8) | (int) Math.min(255, (c & 255) * k);
    }
}
