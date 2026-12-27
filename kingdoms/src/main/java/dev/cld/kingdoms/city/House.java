package dev.cld.kingdoms.city;

import dev.cld.kingdoms.world.Nation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.SlabBlock;

// Готовый дом игрока (ответ 158): город ставит маленький дом 7 на 7 в стиле народа там, где стоит игрок.
public final class House {
    private House() {}

    public static final int R = 3;

    // можно ли ставить: всё пятно на свободной земле поселения и почти ровное. Вернёт высоту пола или минимум мира
    public static int fit(ServerLevel level, CityPlan plan, int cx, int cz) {
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int dx = -R - 1; dx <= R + 1; dx++) {
            for (int dz = -R - 1; dz <= R + 1; dz++) {
                int wx = cx + dx, wz = cz + dz;
                if (plan != null && plan.kind(plan.toLocalX(wx), plan.toLocalZ(wz)) != CityPlan.NONE) return Integer.MIN_VALUE;
                int y = Stamp.ground(level, wx, wz);
                if (!level.getFluidState(new BlockPos(wx, y, wz)).isEmpty()) return Integer.MIN_VALUE;
                // чужие постройки не сносим: над землёй только воздух, трава и листва
                for (int h = 1; h <= 5; h++) {
                    BlockState st = level.getBlockState(new BlockPos(wx, y + h, wz));
                    if (!st.isAir() && !st.canBeReplaced() && !st.is(net.minecraft.tags.BlockTags.LEAVES) && !st.is(net.minecraft.tags.BlockTags.LOGS)) return Integer.MIN_VALUE;
                }
                lo = Math.min(lo, y);
                hi = Math.max(hi, y);
            }
        }
        if (hi - lo > 3) return Integer.MIN_VALUE;
        return hi;
    }

    // пол на высоте floor, дверь на юг. Возвращает место у кровати
    public static BlockPos build(ServerLevel level, Nation n, int cx, int floor, int cz) {
        Block slab = slabOf(n.plank);
        for (int dx = -R; dx <= R; dx++) {
            for (int dz = -R; dz <= R; dz++) {
                int x = cx + dx, z = cz + dz;
                boolean edge = Math.abs(dx) == R || Math.abs(dz) == R, corner = Math.abs(dx) == R && Math.abs(dz) == R;
                // фундамент до земли, чтобы дом не висел
                for (int y = floor - 1; y > floor - 6; y--) {
                    BlockPos at = new BlockPos(x, y, z);
                    BlockState st = level.getBlockState(at);
                    if (st.isSolidRender(level, at) && !st.is(net.minecraft.tags.BlockTags.LEAVES)) break;
                    put(level, at, n.base.defaultBlockState());
                }
                put(level, new BlockPos(x, floor, z), (edge ? n.base : n.plank).defaultBlockState());
                for (int h = 1; h <= 7; h++) put(level, new BlockPos(x, floor + h, z), Blocks.AIR.defaultBlockState());
                if (edge) {
                    for (int h = 1; h <= 3; h++) {
                        BlockState st = corner ? n.log.defaultBlockState() : n.brick.defaultBlockState();
                        // окна посередине боковых и задней стены
                        if (h == 2 && !corner && (dx == 0 && dz == -R || dz == 0)) st = Blocks.GLASS_PANE.defaultBlockState();
                        put(level, new BlockPos(x, floor + h, z), st);
                    }
                }
                // крыша ступенями из плит и досок
                int ring = Math.max(Math.abs(dx), Math.abs(dz));
                BlockState low = slab.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
                if (ring == R) put(level, new BlockPos(x, floor + 4, z), n.plank.defaultBlockState());
                else if (ring == 2) put(level, new BlockPos(x, floor + 5, z), low);
                else if (ring == 1) put(level, new BlockPos(x, floor + 5, z), n.plank.defaultBlockState());
                else put(level, new BlockPos(x, floor + 6, z), low);
            }
        }
        // карниз из плит на блок шире стен
        for (int d = -R - 1; d <= R + 1; d++) {
            for (int[] e : new int[][]{{d, -R - 1}, {d, R + 1}, {-R - 1, d}, {R + 1, d}}) {
                BlockPos at = new BlockPos(cx + e[0], floor + 4, cz + e[1]);
                if (level.getBlockState(at).canBeReplaced()) put(level, at, slab.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
            }
        }
        // стекло стыкуется со стенами только после обновления формы
        for (int[] w : new int[][]{{0, -R}, {-R, 0}, {R, 0}}) {
            BlockPos at = new BlockPos(cx + w[0], floor + 2, cz + w[1]);
            BlockState st = Blocks.GLASS_PANE.defaultBlockState();
            level.setBlock(at, Block.updateFromNeighbourShapes(st, level, at), 35);
        }
        Block door = doorOf(n.plank);
        BlockPos d = new BlockPos(cx, floor + 1, cz + R);
        put(level, d, door.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH).setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        put(level, d.above(), door.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH).setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        // крыльцо, если земля ниже пола
        BlockPos step = new BlockPos(cx, floor, cz + R + 1);
        if (level.getBlockState(step).canBeReplaced()) put(level, step, slab.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
        BlockPos foot = new BlockPos(cx - 2, floor + 1, cz - 1), head = foot.north();
        put(level, foot, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH).setValue(BedBlock.PART, BedPart.FOOT));
        put(level, head, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH).setValue(BedBlock.PART, BedPart.HEAD));
        put(level, new BlockPos(cx + 2, floor + 1, cz - 2), Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.WEST));
        put(level, new BlockPos(cx + 2, floor + 1, cz - 1), Blocks.CRAFTING_TABLE.defaultBlockState());
        put(level, new BlockPos(cx + 2, floor + 1, cz), Blocks.FURNACE.defaultBlockState().setValue(net.minecraft.world.level.block.FurnaceBlock.FACING, Direction.WEST));
        put(level, new BlockPos(cx, floor + 1, cz), carpetOf(n).defaultBlockState());
        // фонарь под коньком: свет внутри, нечисть не появится
        put(level, new BlockPos(cx, floor + 5, cz), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        return new BlockPos(cx - 1, floor + 1, cz - 1);
    }

    private static void put(ServerLevel level, BlockPos at, BlockState st) { level.setBlock(at, st, 34); }

    private static Block slabOf(Block plank) {
        if (plank == Blocks.SPRUCE_PLANKS) return Blocks.SPRUCE_SLAB;
        if (plank == Blocks.ACACIA_PLANKS) return Blocks.ACACIA_SLAB;
        return Blocks.OAK_SLAB;
    }

    private static Block doorOf(Block plank) {
        if (plank == Blocks.SPRUCE_PLANKS) return Blocks.SPRUCE_DOOR;
        if (plank == Blocks.ACACIA_PLANKS) return Blocks.ACACIA_DOOR;
        return Blocks.OAK_DOOR;
    }

    private static Block carpetOf(Nation n) {
        if (n == Nation.NORTH) return Blocks.LIGHT_BLUE_CARPET;
        if (n == Nation.DESERT) return Blocks.ORANGE_CARPET;
        return Blocks.RED_CARPET;
    }
}
