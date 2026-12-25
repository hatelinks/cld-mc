package dev.cld.erosion;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

// Какие блоки вода размывает, насколько они прочные и во что превращаются.
// Таблица и шансы перенесены из ErodableBlocks оригинала (13rac1), добавлены группы для настроек.
public final class Erodables {
    private Erodables() {}

    public static final TagKey<Block> IMMUNE = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(ErosionMod.NS, "immune"));

    enum Group { NATURAL, LEAVES, FARMLAND, BUILD, WOOL }

    // 0 значит не размывается никогда
    private static final int NEVER = 0;
    private static final int LEAF = 1, SAND = 1, WOOL_R = 1, GRAVEL = 2, CLAY = 5, DIRT = 4, GRASS = 6, COBBLE = 20, BRICK = 25;

    // шанс, что блок превратится в следующий, а не просто исчезнет: 0 всегда, 100 никогда, n значит 1 из n
    private static final int ALWAYS = 0, NO_DECAY = 100;

    static final class Entry {
        final int resist;
        final Block decay;
        final Group group;
        final List<Block> chain = new ArrayList<>();
        Entry(int resist, Block decay, Group group) { this.resist = resist; this.decay = decay; this.group = group; }
    }

    private static Map<Block, Entry> table;
    private static Map<Block, Integer> decayOdds;
    // включённые сейчас блоки, пересчитываются при смене настроек
    private static volatile Map<Block, Boolean> enabledCache = new IdentityHashMap<>();

    static void reset() { enabledCache = new IdentityHashMap<>(); }

    private static synchronized void init() {
        if (table != null) return;
        Map<Block, Integer> d = new IdentityHashMap<>();
        d.put(Blocks.AIR, ALWAYS);
        d.put(Blocks.CLAY, 20);
        d.put(Blocks.SAND, 1);
        d.put(Blocks.GRAVEL, ALWAYS);
        d.put(Blocks.MUD, 1);
        d.put(Blocks.DIRT, 1);
        d.put(Blocks.COARSE_DIRT, 1);
        d.put(Blocks.GRASS_BLOCK, 1);
        d.put(Blocks.MOSSY_COBBLESTONE, ALWAYS);
        d.put(Blocks.MOSSY_COBBLESTONE_SLAB, ALWAYS);
        d.put(Blocks.MOSSY_COBBLESTONE_STAIRS, ALWAYS);
        d.put(Blocks.MOSSY_COBBLESTONE_WALL, ALWAYS);
        d.put(Blocks.MOSSY_STONE_BRICKS, 1);
        d.put(Blocks.MOSSY_STONE_BRICK_SLAB, 1);
        d.put(Blocks.MOSSY_STONE_BRICK_STAIRS, 1);
        d.put(Blocks.MOSSY_STONE_BRICK_WALL, 1);
        d.put(Blocks.COBBLESTONE, 1);
        d.put(Blocks.CRACKED_STONE_BRICKS, 1);

        Map<Block, Entry> t = new IdentityHashMap<>();
        Group n = Group.NATURAL, b = Group.BUILD;
        t.put(Blocks.CLAY, new Entry(CLAY, Blocks.AIR, n));
        t.put(Blocks.RED_SAND, new Entry(SAND, Blocks.CLAY, n));
        t.put(Blocks.SAND, new Entry(SAND, Blocks.CLAY, n));
        t.put(Blocks.GRAVEL, new Entry(GRAVEL, Blocks.SAND, n));
        t.put(Blocks.MUD, new Entry(DIRT, Blocks.GRAVEL, n));
        t.put(Blocks.COARSE_DIRT, new Entry(DIRT, Blocks.MUD, n));
        t.put(Blocks.DIRT, new Entry(DIRT, Blocks.COARSE_DIRT, n));
        t.put(Blocks.PODZOL, new Entry(DIRT, Blocks.COARSE_DIRT, n));
        t.put(Blocks.GRASS_BLOCK, new Entry(GRASS, Blocks.DIRT, n));
        t.put(Blocks.SHORT_GRASS, new Entry(GRASS, Blocks.AIR, n));
        t.put(Blocks.FARMLAND, new Entry(DIRT, Blocks.COARSE_DIRT, Group.FARMLAND));
        // в оригинале тропинка становилась короткой травой, здесь блоком травы
        t.put(Blocks.DIRT_PATH, new Entry(GRASS, Blocks.GRASS_BLOCK, b));
        t.put(Blocks.MOSSY_COBBLESTONE, new Entry(COBBLE, Blocks.GRAVEL, b));
        t.put(Blocks.MUD_BRICKS, new Entry(COBBLE, Blocks.MUD, b));
        t.put(Blocks.MUD_BRICK_SLAB, new Entry(COBBLE, Blocks.AIR, b));
        t.put(Blocks.MUD_BRICK_STAIRS, new Entry(COBBLE, Blocks.AIR, b));
        t.put(Blocks.MUD_BRICK_WALL, new Entry(COBBLE, Blocks.AIR, b));
        t.put(Blocks.MOSSY_COBBLESTONE_SLAB, new Entry(COBBLE, Blocks.AIR, b));
        t.put(Blocks.MOSSY_COBBLESTONE_STAIRS, new Entry(COBBLE, Blocks.AIR, b));
        t.put(Blocks.MOSSY_COBBLESTONE_WALL, new Entry(COBBLE, Blocks.AIR, b));
        t.put(Blocks.COBBLESTONE, new Entry(COBBLE, Blocks.MOSSY_COBBLESTONE, b));
        t.put(Blocks.COBBLESTONE_SLAB, new Entry(COBBLE, Blocks.MOSSY_COBBLESTONE_SLAB, b));
        t.put(Blocks.COBBLESTONE_STAIRS, new Entry(COBBLE, Blocks.MOSSY_COBBLESTONE_STAIRS, b));
        t.put(Blocks.COBBLESTONE_WALL, new Entry(COBBLE, Blocks.MOSSY_COBBLESTONE_WALL, b));
        t.put(Blocks.CRACKED_STONE_BRICKS, new Entry(BRICK, Blocks.COBBLESTONE, b));
        t.put(Blocks.MOSSY_STONE_BRICKS, new Entry(BRICK, Blocks.CRACKED_STONE_BRICKS, b));
        t.put(Blocks.MOSSY_STONE_BRICK_SLAB, new Entry(BRICK, Blocks.MOSSY_COBBLESTONE_SLAB, b));
        t.put(Blocks.MOSSY_STONE_BRICK_STAIRS, new Entry(BRICK, Blocks.MOSSY_COBBLESTONE_STAIRS, b));
        t.put(Blocks.MOSSY_STONE_BRICK_WALL, new Entry(BRICK, Blocks.MOSSY_COBBLESTONE_WALL, b));
        t.put(Blocks.STONE_BRICKS, new Entry(BRICK, Blocks.MOSSY_STONE_BRICKS, b));
        t.put(Blocks.STONE_BRICK_SLAB, new Entry(BRICK, Blocks.MOSSY_STONE_BRICK_SLAB, b));
        t.put(Blocks.STONE_BRICK_STAIRS, new Entry(BRICK, Blocks.MOSSY_STONE_BRICK_STAIRS, b));
        t.put(Blocks.STONE_BRICK_WALL, new Entry(BRICK, Blocks.MOSSY_STONE_BRICK_WALL, b));
        // цепочка, во что блок превращается по шагам, до воздуха
        for (Entry e : t.values()) {
            Entry cur = e;
            while (cur != null && cur.decay != Blocks.AIR && e.chain.size() < 16) {
                e.chain.add(cur.decay);
                cur = t.get(cur.decay);
            }
        }
        decayOdds = d;
        table = t;
    }

    private static Entry entry(Block block) {
        if (table == null) init();
        return table.get(block);
    }

    // группа блока по таблице или по тегам (песок, листва, шерсть из модов тоже)
    private static Group group(BlockState s) {
        Entry e = entry(s.getBlock());
        if (e != null) return e.group;
        if (s.is(BlockTags.LEAVES)) return Group.LEAVES;
        if (s.is(BlockTags.SAND)) return Group.NATURAL;
        if (s.is(BlockTags.WOOL)) return Group.WOOL;
        return null;
    }

    private static boolean groupOn(Group g, Settings c) {
        return switch (g) {
            case NATURAL -> c.natural;
            case LEAVES -> c.leaves;
            case FARMLAND -> c.farmland;
            case BUILD -> c.build;
            case WOOL -> c.wool;
        };
    }

    private static int baseResist(BlockState s) {
        Entry e = entry(s.getBlock());
        if (e != null) return e.resist;
        if (s.is(BlockTags.LEAVES)) return LEAF;
        if (s.is(BlockTags.SAND)) return SAND;
        if (s.is(BlockTags.WOOL)) return WOOL_R;
        return NEVER;
    }

    // размывается ли блок при текущих настройках (ответ по блоку кэшируется)
    public static boolean canErode(BlockState s) {
        Block block = s.getBlock();
        Map<Block, Boolean> cache = enabledCache;
        Boolean r = cache.get(block);
        if (r == null) {
            Group g = group(s);
            r = g != null && groupOn(g, Settings.now) && !s.is(IMMUNE) && baseResist(s) != NEVER;
            Map<Block, Boolean> next = new IdentityHashMap<>(cache);
            next.put(block, r);
            enabledCache = next;
        }
        return r;
    }

    public static boolean maybeErode(RandomSource rand, BlockState s) {
        int r = Math.max(1, (int) Math.round(baseResist(s) * Settings.now.resist));
        return r == 1 || rand.nextInt(r) == 0;
    }

    // во что превращается блок или воздух
    public static Block maybeDecay(RandomSource rand, Block block) {
        Entry e = entry(block);
        Block to = e != null ? e.decay : Blocks.AIR;
        Integer odds = decayOdds.get(to);
        if (odds == null || odds == NO_DECAY) return Blocks.AIR;
        if (odds == ALWAYS) return to;
        return rand.nextInt(odds) == 0 ? to : Blocks.AIR;
    }

    public static Block decayTo(Block block) {
        Entry e = entry(block);
        return e != null ? e.decay : Blocks.AIR;
    }

    public static List<Block> chain(Block block) {
        Entry e = entry(block);
        return e != null ? e.chain : List.of();
    }

    public static boolean isCobble(Block b) {
        return b == Blocks.COBBLESTONE || b == Blocks.COBBLESTONE_WALL || b == Blocks.COBBLESTONE_STAIRS || b == Blocks.COBBLESTONE_SLAB;
    }

    public static boolean isStoneBrick(Block b) {
        return b == Blocks.STONE_BRICKS || b == Blocks.STONE_BRICK_WALL || b == Blocks.STONE_BRICK_STAIRS || b == Blocks.STONE_BRICK_SLAB;
    }

    public static boolean isMossyStoneBrick(Block b) {
        return b == Blocks.MOSSY_STONE_BRICKS || b == Blocks.MOSSY_STONE_BRICK_WALL || b == Blocks.MOSSY_STONE_BRICK_STAIRS || b == Blocks.MOSSY_STONE_BRICK_SLAB;
    }
}
