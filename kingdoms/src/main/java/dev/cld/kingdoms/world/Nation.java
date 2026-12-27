package dev.cld.kingdoms.world;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

// Нация: культура по теплоте биома. Стиль построек берётся из наборов схем MineColonies.
public enum Nation {
    NORTH("north", new String[]{"Nordic Spruce", "Medieval Spruce"},
            Blocks.COBBLED_DEEPSLATE, Blocks.DEEPSLATE_BRICKS, Blocks.POLISHED_DEEPSLATE, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_LOG,
            Blocks.SPRUCE_FENCE, Blocks.COBBLESTONE, Blocks.LIGHT_BLUE_WOOL, Blocks.WHITE_WOOL),
    MIDLAND("midland", new String[]{"Medieval Oak", "Medieval Birch", "Medieval Dark Oak"},
            Blocks.COBBLESTONE, Blocks.STONE_BRICKS, Blocks.SMOOTH_STONE, Blocks.OAK_PLANKS, Blocks.OAK_LOG,
            Blocks.OAK_FENCE, Blocks.DIRT_PATH, Blocks.RED_WOOL, Blocks.YELLOW_WOOL),
    DESERT("desert", new String[]{"Desert Oasis"},
            Blocks.SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.ACACIA_PLANKS, Blocks.ACACIA_LOG,
            Blocks.ACACIA_FENCE, Blocks.SMOOTH_SANDSTONE, Blocks.ORANGE_WOOL, Blocks.CYAN_WOOL);

    public final String key;
    public final String[] packs;
    // основание стены, кладка, верх, доски, столбы, забор, мостовая, два цвета знамени
    public final Block base, brick, cap, plank, log, fence, pave, flagA, flagB;

    Nation(String key, String[] packs, Block base, Block brick, Block cap, Block plank, Block log, Block fence, Block pave, Block flagA, Block flagB) {
        this.key = key;
        this.packs = packs;
        this.base = base;
        this.brick = brick;
        this.cap = cap;
        this.plank = plank;
        this.log = log;
        this.fence = fence;
        this.pave = pave;
        this.flagA = flagA;
        this.flagB = flagB;
    }

    // температура биома как в игре: тайга 0.25, равнины 0.8, пустыня 2.0
    public static Nation byTemperature(float t, boolean dry) {
        if (t <= 0.3f) return NORTH;
        if (t >= 1.5f && dry) return DESERT;
        return MIDLAND;
    }
}
