package dev.cld.erosion;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;

// Что делает текущая вода на случайном тике. Логика перенесена из Tasks оригинала Water Erosion (13rac1, GPL-3.0):
// подмыв края, пробой стенки по течению, обмеление дна, мох. Добавлены настройки, защита и лимит.
// Прорыв берегов стоячими источниками убран: ради него случайные тики получала бы вся вода, в том числе океаны.
public final class Flow {
    private Flow() {}

    private static final int SOURCE = 0, FLOW7 = 7, FALLING7 = 15;
    private static final int NOT_FOUND = 128;

    private static final Vec3i DOWN = new Vec3i(0, -1, 0), UP = new Vec3i(0, 1, 0);
    private static final Vec3i[] AROUND = {
            new Vec3i(0, 0, -1), new Vec3i(1, 0, -1), new Vec3i(1, 0, 0), new Vec3i(1, 0, 1),
            new Vec3i(0, 0, 1), new Vec3i(-1, 0, 1), new Vec3i(-1, 0, 0), new Vec3i(-1, 0, -1)};

    public static void run(ServerLevel level, BlockState state, BlockPos pos, RandomSource rand) {
        Settings c = Settings.now;
        if (!c.enabled || state.getBlock() != Blocks.WATER) return;
        int lv = state.getValue(LiquidBlock.LEVEL);
        if (lv == SOURCE) return;
        if (c.activity < 1f && rand.nextFloat() >= c.activity) return;
        if (!Guard.area(level, pos, c)) { Stats.area++; return; }
        Stats.runs++;

        if (c.moss && addMoss(level, pos, rand, c)) return;
        if (c.wall && lv <= FLOW7 && wall(level, state, pos, rand, lv, c)) return;
        if (c.edge && erodeEdge(level, pos, rand, lv, c)) return;
        if (c.bed) decayUnder(level, state, pos, lv, c);
    }

    private static boolean isFluid(BlockState s) {
        return s.getBlock() instanceof LiquidBlock;
    }

    private static boolean isAir(BlockState s) {
        return s.is(Blocks.AIR) || s.is(Blocks.CAVE_AIR);
    }

    // край уступа: под одним из соседей сбоку уже вода
    private static boolean isEdge(ServerLevel level, BlockPos pos) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 8; i += 2) {
            Vec3i d = AROUND[i];
            m.set(pos.getX() + d.getX(), pos.getY() - 1, pos.getZ() + d.getZ());
            if (isFluid(level.getBlockState(m))) return true;
        }
        return false;
    }

    private static boolean erodeEdge(ServerLevel level, BlockPos pos, RandomSource rand, int lv, Settings c) {
        BlockPos under = pos.below();
        BlockState us = level.getBlockState(under);
        if (!Erodables.canErode(us) || !Erodables.maybeErode(rand, us)) return false;
        // подмывают края потока, а конец потока (уровень 7) копает вниз
        boolean end = lv == FLOW7 && c.digDown;
        if (!end && !isEdge(level, pos)) return false;

        Block decay = Erodables.maybeDecay(rand, us.getBlock());
        if (decay != Blocks.AIR) {
            if (!Guard.change(level, pos, under, c)) return false;
            level.setBlockAndUpdate(under, keepShape(us, decay));
            return true;
        }
        if (!Guard.change(level, pos, under, c)) return false;
        int below = lv < FALLING7 ? lv + 1 : FALLING7;
        level.setBlockAndUpdate(under, Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, below));
        if (!c.lowerWater) return true;

        // вода над ямой опускается: убираем этот блок и до трёх сверху, пока не встретится источник
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        BlockPos.MutableBlockPos up = pos.above().mutable();
        for (int n = 0; n < 3; n++) {
            BlockState s = level.getBlockState(up);
            if (!isFluid(s) || s.getValue(LiquidBlock.LEVEL) == SOURCE) break;
            level.setBlockAndUpdate(up, Blocks.AIR.defaultBlockState());
            up.move(0, 1, 0);
        }
        return true;
    }

    // поток упирается в стенку: пробить её в сторону, где ближе воздух или вода
    private static boolean wall(ServerLevel level, BlockState state, BlockPos pos, RandomSource rand, int lv, Settings c) {
        Vec3 v = state.getFluidState().getFlow(level, pos);
        if (Math.abs(v.x) < 0.8 && Math.abs(v.z) < 0.8) return false;
        Vec3i fwd = new Vec3i((int) Math.round(v.x), lv == FLOW7 ? -1 : 0, (int) Math.round(v.z));
        Vec3i dir = shortest(level, pos, lv, fwd, c);
        if (dir == null) return false;
        BlockPos at = pos.offset(dir);
        BlockState ws = level.getBlockState(at);
        if (!Erodables.maybeErode(rand, ws)) return false;
        if (!Guard.change(level, pos, at, c)) return false;
        level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        return true;
    }

    private static Vec3i shortest(ServerLevel level, BlockPos pos, int lv, Vec3i fwd, Settings c) {
        BlockState f = level.getBlockState(pos.offset(fwd));
        if (isAir(f) || f.is(Blocks.WATER) || f.is(Blocks.LAVA)) return null;
        Vec3i left = fwd.cross(DOWN), right = fwd.cross(UP);
        Vec3i best = null;
        int bestDist = NOT_FOUND;
        for (Vec3i d : new Vec3i[]{fwd, left, right}) {
            BlockPos p = pos.offset(d);
            if (!Erodables.canErode(level.getBlockState(p))) continue;
            if (c.trees && treeAbove(level, p)) continue;
            int dist = distanceToOpen(level, pos, d, lv);
            if (dist < bestDist) { bestDist = dist; best = d; }
        }
        return best;
    }

    // над блоком ствол дерева (до 5 блоков вверх), такие не подмываем
    private static boolean treeAbove(ServerLevel level, BlockPos pos) {
        BlockPos.MutableBlockPos m = pos.mutable();
        for (int i = 0; i < 5; i++) {
            m.move(0, 1, 0);
            BlockState s = level.getBlockState(m);
            if (s.is(BlockTags.LOGS)) return true;
            if (isAir(s)) return false;
        }
        return false;
    }

    // сколько блоков размываемой земли до воздуха или воды, если пройти по течению (как в оригинале)
    private static int distanceToOpen(ServerLevel level, BlockPos pos, Vec3i dir, int lv) {
        if (lv > FLOW7) return NOT_FOUND;
        int dist = 0;
        int left = 7 - lv;
        BlockPos.MutableBlockPos m = pos.mutable();
        while (left > 0) {
            left--;
            dist++;
            m.move(dir);
            BlockState s = level.getBlockState(m);
            if (isAir(s) || s.is(BlockTags.LEAVES) || s.is(Blocks.WATER)) return dist;
            if (!Erodables.canErode(s)) return NOT_FOUND;
        }
        m.move(0, -1, 0);
        left = 8;
        while (left > 0) {
            BlockState s = level.getBlockState(m);
            if (isAir(s) || s.is(BlockTags.LEAVES) || s.is(Blocks.WATER)) return dist;
            if (!Erodables.canErode(s)) return NOT_FOUND;
            left--;
            dist++;
            m.move(dir);
        }
        return NOT_FOUND;
    }

    // дно русла слабеет, если ниже по течению лежит то, во что оно превращается
    private static void decayUnder(ServerLevel level, BlockState state, BlockPos pos, int lv, Settings c) {
        if (lv > FLOW7) return;
        BlockPos under = pos.below();
        BlockState us = level.getBlockState(under);
        if (!Erodables.canErode(us)) return;
        Block decay = Erodables.decayTo(us.getBlock());
        if (decay == Blocks.AIR) return;
        Vec3 v = state.getFluidState().getFlow(level, pos);
        if (Math.abs(v.x) < 0.8 && Math.abs(v.z) < 0.8) return;
        BlockPos next = under.offset((int) Math.round(v.x), 0, (int) Math.round(v.z));
        if (!Erodables.chain(us.getBlock()).contains(level.getBlockState(next).getBlock())) return;
        if (!Guard.change(level, pos, under, c)) return;
        level.setBlockAndUpdate(under, keepShape(us, decay));
    }

    // мох на булыжнике и каменном кирпиче рядом с водой (в оригинале смотрел одного случайного соседа)
    private static boolean addMoss(ServerLevel level, BlockPos pos, RandomSource rand, Settings c) {
        BlockPos side = pos.offset(AROUND[rand.nextInt(AROUND.length)]);
        BlockState ss = level.getBlockState(side);
        Block b = ss.getBlock();
        if (!Erodables.isCobble(b) && !Erodables.isStoneBrick(b)) return false;
        if (!Erodables.canErode(ss) || !Erodables.maybeErode(rand, ss)) return false;
        Block moss = Erodables.maybeDecay(rand, b);
        if (moss == Blocks.AIR) return false;
        if (!Guard.change(level, pos, side, c)) return false;
        level.setBlockAndUpdate(side, copy(ss, moss.defaultBlockState()));
        return true;
    }

    // ступеньки, плиты и стенки сохраняют форму при превращении
    private static BlockState keepShape(BlockState from, Block to) {
        Block b = from.getBlock();
        BlockState s = to.defaultBlockState();
        if (Erodables.isCobble(b) || Erodables.isStoneBrick(b) || Erodables.isMossyStoneBrick(b)) s = copy(from, s);
        return s;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState copy(BlockState from, BlockState to) {
        for (Property p : from.getProperties()) {
            if (to.hasProperty(p)) to = to.setValue(p, from.getValue(p));
        }
        return to;
    }
}
