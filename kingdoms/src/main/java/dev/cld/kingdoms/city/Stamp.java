package dev.cld.kingdoms.city;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.world.Nation;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.HashMap;
import java.util.Map;

// Ставит стены, башни, ворота, улицы, фонари и поля по одному столбцу. Что стоять в столбце, говорит CityPlan.
public final class Stamp {
    public static final int WALL_H = 8, TOWER_H = 13, GATE_H = 11, INNER_H = 6;

    private final ServerLevel level;
    private final CityPlan plan;
    private final Nation nation;
    private final boolean ruin;
    private final int sea;
    // высота земли по генератору в точках вдоль стены: одна на отрезок, чтобы стена шла ступенями, а не по каждой кочке
    private final Map<Long, Integer> baseCache = new HashMap<>();
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

    public Stamp(ServerLevel level, CityPlan plan) {
        this.level = level;
        this.plan = plan;
        this.nation = plan.kingdom.nation;
        this.ruin = plan.site.type == SiteType.RUIN;
        this.sea = level.getSeaLevel();
    }

    private static long mix(long a, long b) {
        long h = a * 0x9E3779B97F4A7C15L + b * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0xD6E8FEB86659FD93L;
        return h ^ (h >>> 29);
    }

    private int hash(int x, int z, int mod) { return (int) Math.floorMod(mix(mix(plan.site.seed, x), z), (long) mod); }

    // земля под деревьями и травой: y верхнего блока грунта
    public static int ground(ServerLevel level, int x, int z) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y, z);
        int min = level.getMinBuildHeight();
        for (int i = 0; i < 48 && y > min; i++) {
            BlockState st = level.getBlockState(p.setY(y));
            if (!st.getFluidState().isEmpty()) return y;
            if (soil(st)) return y;
            y--;
        }
        return y;
    }

    private static boolean soil(BlockState st) {
        if (st.isAir() || st.is(BlockTags.LOGS) || st.is(BlockTags.LEAVES) || st.canBeReplaced()) return false;
        if (st.is(Blocks.MUSHROOM_STEM) || st.is(Blocks.RED_MUSHROOM_BLOCK) || st.is(Blocks.BROWN_MUSHROOM_BLOCK)) return false;
        if (st.is(Blocks.BAMBOO) || st.is(Blocks.CACTUS) || st.is(Blocks.SUGAR_CANE) || st.is(Blocks.PUMPKIN) || st.is(Blocks.MELON)) return false;
        return st.blocksMotion();
    }

    // убирает деревья и траву над столбцом
    public static void clearAbove(ServerLevel level, int x, int from, int z, int height) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, from, z);
        int top = Math.min(level.getMaxBuildHeight() - 1, from + height);
        for (int y = from; y <= top; y++) {
            BlockState st = level.getBlockState(p.setY(y));
            if (st.isAir()) continue;
            if (y > from + 6 && !st.is(BlockTags.LOGS) && !st.is(BlockTags.LEAVES) && !st.is(Blocks.SNOW)) continue;
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    private void set(int x, int y, int z, BlockState st) {
        level.setBlock(pos.set(x, y, z), st, 2);
    }

    private void set(int x, int y, int z, Block b) { set(x, y, z, b.defaultBlockState()); }

    // высота земли по генератору на отрезке стены
    public int wallBase(int wx, int wz) {
        long key = ((long) (wx >> 3) << 32) ^ ((wz >> 3) & 0xffffffffL);
        Integer v = baseCache.get(key);
        if (v != null) return v;
        int cx = (wx >> 3 << 3) + 4, cz = (wz >> 3 << 3) + 4;
        int h = level.getChunkSource().getGenerator().getBaseHeight(cx, cz, Heightmap.Types.OCEAN_FLOOR_WG, level, level.getChunkSource().randomState());
        h = Math.max(h, sea);
        baseCache.put(key, h);
        return h;
    }

    private Block pave(int x, int z) {
        int h = hash(x, z, 10);
        return switch (nation) {
            case NORTH -> h < 5 ? Blocks.COBBLED_DEEPSLATE : h < 8 ? Blocks.COBBLESTONE : Blocks.STONE;
            case DESERT -> h < 6 ? Blocks.SMOOTH_SANDSTONE : h < 9 ? Blocks.CUT_SANDSTONE : Blocks.SANDSTONE;
            default -> h < 5 ? Blocks.COBBLESTONE : h < 8 ? Blocks.STONE_BRICKS : h < 9 ? Blocks.GRAVEL : Blocks.ANDESITE;
        };
    }

    private Block brick(int x, int y, int z) {
        int h = hash(x * 31 + y, z, 12);
        return switch (nation) {
            case NORTH -> h < 9 ? Blocks.DEEPSLATE_BRICKS : h < 11 ? Blocks.CRACKED_DEEPSLATE_BRICKS : Blocks.COBBLED_DEEPSLATE;
            case DESERT -> h < 8 ? Blocks.CUT_SANDSTONE : h < 11 ? Blocks.SANDSTONE : Blocks.CHISELED_SANDSTONE;
            default -> h < 9 ? Blocks.STONE_BRICKS : h < 11 ? Blocks.CRACKED_STONE_BRICKS : Blocks.COBBLESTONE;
        };
    }

    private Block banner() {
        return switch (nation) {
            case NORTH -> Blocks.LIGHT_BLUE_BANNER;
            case DESERT -> Blocks.ORANGE_BANNER;
            default -> Blocks.RED_BANNER;
        };
    }

    private int clearRadius() {
        if (plan.wall > 0) return plan.wall + 3;
        return (int) Math.round(plan.site.radius * plan.site.type.core * Cfg.SCALE.get()) + 6;
    }

    // убирает деревья, бамбук и грибы над землёй, остальное не трогает
    private void fell(int wx, int wz) {
        int g = ground(level, wx, wz);
        int top = Math.min(level.getMaxBuildHeight() - 1, g + 48);
        for (int y = g + 1; y <= top; y++) {
            BlockState st = level.getBlockState(pos.set(wx, y, wz));
            if (st.isAir()) continue;
            if (st.is(BlockTags.LOGS) || st.is(BlockTags.LEAVES) || st.is(Blocks.BAMBOO) || st.is(Blocks.VINE)
                    || st.is(Blocks.MUSHROOM_STEM) || st.is(Blocks.RED_MUSHROOM_BLOCK) || st.is(Blocks.BROWN_MUSHROOM_BLOCK)
                    || st.is(BlockTags.WART_BLOCKS) || st.is(Blocks.COCOA) || st.is(Blocks.BEE_NEST)
                    // снег с кроны, иначе он висит в воздухе
                    || (y > g + 1 && st.is(Blocks.SNOW))) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
        }
    }

    // один столбец мира
    public void column(int wx, int wz) {
        int lx = plan.toLocalX(wx), lz = plan.toLocalZ(wz);
        int kind = plan.kind(lx, lz);
        if (ruin && kind != CityPlan.WALL && kind != CityPlan.TOWER && kind != CityPlan.GATE) return;
        // внутри стен и между домами деревни лес сводим целиком: кроны не должны закрывать дома и улицы
        if (!ruin && kind != CityPlan.LOT && Math.hypot(lx, lz - plan.wcz) <= clearRadius()) fell(wx, wz);
        switch (kind) {
            case CityPlan.ROAD, CityPlan.PLAZA -> { if (Cfg.ROADS.get()) road(wx, wz, lx, lz, kind == CityPlan.PLAZA); }
            case CityPlan.WALL -> wall(wx, wz, lx, lz, WALL_H, plan.wall, plan.wcz);
            case CityPlan.INNER_WALL -> wall(wx, wz, lx, lz, INNER_H, plan.inner, plan.icz);
            case CityPlan.TOWER -> tower(wx, wz, lx, lz);
            case CityPlan.GATE -> gate(wx, wz, lx, lz, plan.gates, 6, GATE_H);
            case CityPlan.INNER_GATE -> gate(wx, wz, lx, lz, plan.innerGates, 5, INNER_H + 3);
            case CityPlan.FIELD -> field(wx, wz, lx, lz);
            case CityPlan.NONE -> {
                if (!pier(wx, wz, lx, lz) && Cfg.LAMPS.get()) lamp(wx, wz, lx, lz);
            }
            default -> { }
        }
    }

    // пристань портового города: причал вдоль берега у дороги от ворот и два мостка в воду
    private boolean pierSearched;
    private int pierX, pierZ, pierDx, pierDz;
    private boolean pierFound;

    private void findPier() {
        pierSearched = true;
        if (plan.port == 0 || ruin || !Cfg.PORTS.get()) return;
        pierDx = plan.port == 2 ? -1 : plan.port == 4 ? 1 : 0;
        pierDz = plan.port == 1 ? 1 : plan.port == 3 ? -1 : 0;
        var gen = level.getChunkSource().getGenerator();
        var rs = level.getChunkSource().randomState();
        int from = Math.max(plan.wall, 24) + 10;
        int water = 0;
        for (int r = from; r < plan.extent - 18; r += 2) {
            int lx = pierDx * r, lz = (pierDz != 0 ? plan.wcz : 0) + pierDz * r;
            int h = gen.getBaseHeight(plan.site.x + lx, plan.site.z + lz, Heightmap.Types.OCEAN_FLOOR_WG, level, rs);
            water = h < sea - 1 ? water + 1 : 0;
            // три пробы подряд под водой: это берег, а не лужа
            if (water >= 3) {
                pierX = lx - pierDx * 2;
                pierZ = lz - pierDz * 2;
                pierFound = true;
                return;
            }
        }
    }

    private boolean pier(int wx, int wz, int lx, int lz) {
        if (!pierSearched) findPier();
        if (!pierFound) return false;
        int s = (lx - pierX) * pierDx + (lz - pierZ) * pierDz;
        int t = Math.abs((lx - pierX) * pierDz + (lz - pierZ) * pierDx);
        boolean quay = t <= 12 && s >= 0 && s <= 2;
        boolean jetty = t >= 10 && t <= 12 && s >= 3 && s <= 14;
        if (!quay && !jetty) return false;
        int y = ground(level, wx, wz);
        if (level.getBlockState(pos.set(wx, y, wz)).getFluidState().isEmpty()) return false;
        set(wx, y, wz, nation.plank);
        clearAbove(level, wx, y + 1, wz, 4);
        // столбы с фонарями по углам и вдоль причала
        boolean post = (jetty && s == 14 && t != 11) || (quay && s == 2 && t % 6 == 3);
        if (post) {
            set(wx, y + 1, wz, nation.fence);
            set(wx, y + 2, wz, Blocks.LANTERN);
        }
        return true;
    }

    private void road(int wx, int wz, int lx, int lz, boolean plaza) {
        int y = ground(level, wx, wz);
        BlockState top = level.getBlockState(pos.set(wx, y, wz));
        if (!top.getFluidState().isEmpty()) {
            // мост: настил по воде
            set(wx, y, wz, nation.plank);
            clearAbove(level, wx, y + 1, wz, 4);
            return;
        }
        clearAbove(level, wx, y + 1, wz, 30);
        set(wx, y, wz, plaza && ((lx + lz) & 1) == 0 ? nation.cap : pave(wx, wz));
        if (plaza && lx == 0 && lz == 0) well(wx, y, wz);
    }

    // колодец посреди площади
    private void well(int wx, int y, int wz) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                boolean rim = dx != 0 || dz != 0;
                set(wx + dx, y + 1, wz + dz, rim ? nation.brick.defaultBlockState() : Blocks.WATER.defaultBlockState());
                set(wx + dx, y, wz + dz, nation.brick);
            }
        }
        for (int dx = -1; dx <= 1; dx += 2) {
            for (int dz = -1; dz <= 1; dz += 2) {
                set(wx + dx, y + 2, wz + dz, nation.fence);
                set(wx + dx, y + 3, wz + dz, nation.fence);
            }
        }
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(wx + dx, y + 4, wz + dz, nation.plank);
        set(wx, y + 3, wz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    private void fillDown(int wx, int from, int wz, int limit) {
        int min = level.getMinBuildHeight();
        for (int y = from, i = 0; y > min && i < limit; y--, i++) {
            BlockState st = level.getBlockState(pos.set(wx, y, wz));
            if (soil(st) && st.getFluidState().isEmpty()) break;
            level.setBlock(pos, nation.base.defaultBlockState(), 2);
        }
    }

    private void wall(int wx, int wz, int lx, int lz, int height, int radius, int cz) {
        int base = wallBase(wx, wz);
        int top = base + height;
        double r = Math.hypot(lx, lz - cz);
        if (ruin) {
            // у руин стена обвалилась: местами ниже, местами её нет
            int gap = hash(wx >> 2, wz >> 2, 10);
            if (gap < 3) return;
            top = base + 1 + hash(wx >> 1, wz >> 1, height - 1);
        }
        int g = Math.min(ground(level, wx, wz), base);
        clearAbove(level, wx, g + 1, wz, 34);
        fillDown(wx, g, wz, 40);
        for (int y = g + 1; y <= top; y++) set(wx, y, wz, y <= base + 1 ? nation.base : brick(wx, y, wz));
        if (ruin) return;
        // зубцы по внешнему краю
        if (r > radius + 0.6) {
            double a = Math.atan2(lz - cz, lx);
            int step = (int) Math.floor(a * radius / 2.0);
            if ((step & 1) == 0) set(wx, top + 1, wz, nation.brick);
        } else if (r >= radius - 0.6) {
            set(wx, top, wz, nation.cap);
        }
    }

    private void tower(int wx, int wz, int lx, int lz) {
        double[] t = null;
        double bd = 99;
        for (double[] c : plan.towers) {
            double d = Math.hypot(lx - c[0], lz - c[1]);
            if (d < bd) {
                bd = d;
                t = c;
            }
        }
        if (t == null) return;
        int tx = plan.site.x + (int) Math.round(t[0]), tz = plan.site.z + (int) Math.round(t[1]);
        int base = wallBase(tx, tz);
        int top = base + TOWER_H;
        if (ruin) {
            if (hash(tx, tz, 3) == 0) return;
            top = base + 3 + hash(wx, wz, 6);
        }
        int g = Math.min(ground(level, wx, wz), base);
        clearAbove(level, wx, g + 1, wz, 38);
        fillDown(wx, g, wz, 40);
        boolean shell = bd > 3.2;
        for (int y = g + 1; y <= top; y++) {
            // внутри башни комната на уровне стены
            boolean room = !shell && y > base + WALL_H && y < top;
            if (room && !ruin) set(wx, y, wz, Blocks.AIR);
            else set(wx, y, wz, y <= base + 1 ? nation.base : brick(wx, y, wz));
        }
        if (ruin) return;
        if (shell) {
            double a = Math.atan2(lz - t[1], lx - t[0]);
            if ((((int) Math.floor(a * 3.2)) & 1) == 0) set(wx, top + 1, wz, nation.brick);
            // бойницы в комнате
            if (bd > 4.0 && hash(wx, wz, 4) == 0) set(wx, base + WALL_H + 2, wz, Blocks.AIR);
        }
        if (Math.round(t[0]) == lx && Math.round(t[1]) == lz) {
            set(wx, top + 1, wz, nation.fence);
            set(wx, top + 2, wz, nation.fence);
            if (Cfg.BANNERS.get()) set(wx, top + 3, wz, banner());
            else set(wx, top + 3, wz, Blocks.LANTERN);
        }
    }

    private void gate(int wx, int wz, int lx, int lz, java.util.List<int[]> gates, int half, int height) {
        int[] gate = null;
        for (int[] g : gates) if (Math.abs(lx - g[0]) <= half && Math.abs(lz - g[1]) <= half) gate = g;
        if (gate == null) return;
        int gx = plan.site.x + gate[0], gz = plan.site.z + gate[1];
        int base = wallBase(gx, gz);
        int top = base + height;
        // вдоль проезда и поперёк
        int across = gate[2] == 0 ? lx - gate[0] : lz - gate[1];
        int along = gate[2] == 0 ? lz - gate[1] : lx - gate[0];
        boolean opening = Math.abs(across) <= 2;
        int g = ground(level, wx, wz);
        clearAbove(level, wx, Math.min(g, base) + 1, wz, 34);
        if (ruin) {
            if (opening || hash(wx, wz, 3) == 0) return;
            top = base + 2 + hash(wx >> 1, wz >> 1, 5);
        }
        if (opening) {
            // проезд: мостовая на уровне ворот, над ней свод
            fillDown(wx, base, wz, 40);
            for (int y = Math.min(g, base) + 1; y < base; y++) set(wx, y, wz, nation.base);
            set(wx, base, wz, pave(wx, wz));
            for (int y = base + 1; y <= base + 5; y++) set(wx, y, wz, Blocks.AIR);
            if (Math.abs(along) <= half - 2) {
                for (int y = base + 6; y <= top; y++) set(wx, y, wz, brick(wx, y, wz));
            }
            // фонари под сводом
            if (along == 0 && across == 0) set(wx, base + 5, wz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
            return;
        }
        if (Math.abs(along) > half - 2 && Math.abs(across) < half - 1) {
            // перед воротами и за ними площадка без стен
            return;
        }
        fillDown(wx, Math.min(g, base), wz, 40);
        for (int y = Math.min(g, base) + 1; y <= top; y++) set(wx, y, wz, y <= base + 1 ? nation.base : brick(wx, y, wz));
        if (ruin) return;
        boolean edge = Math.abs(across) == half || Math.abs(along) == half - 2;
        if (edge && ((across + along) & 1) == 0) set(wx, top + 1, wz, nation.brick);
        if (Cfg.BANNERS.get() && Math.abs(across) == 4 && along == 0) {
            set(wx, top + 1, wz, nation.fence);
            set(wx, top + 2, wz, banner());
        }
    }

    private void field(int wx, int wz, int lx, int lz) {
        CityPlan.Field f = null;
        for (CityPlan.Field c : plan.fields) if (c.hit(lx, lz)) f = c;
        if (f == null) return;
        int y = ground(level, wx, wz);
        if (!level.getBlockState(pos.set(wx, y, wz)).getFluidState().isEmpty()) return;
        clearAbove(level, wx, y + 1, wz, 30);
        boolean edge = lx == f.x0() || lz == f.z0() || lx == f.x0() + f.w() - 1 || lz == f.z0() + f.d() - 1;
        if (edge) {
            set(wx, y, wz, nation == Nation.DESERT ? Blocks.SMOOTH_SANDSTONE : Blocks.COARSE_DIRT);
            return;
        }
        int cx = f.x0() + f.w() / 2, cz = f.z0() + f.d() / 2;
        if (lx == cx && lz == cz) {
            set(wx, y, wz, Blocks.WATER);
            return;
        }
        set(wx, y, wz, Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
        Block crop = switch (hash(f.x0(), f.z0(), 4)) {
            case 0 -> Blocks.CARROTS;
            case 1 -> Blocks.POTATOES;
            default -> Blocks.WHEAT;
        };
        BlockState st = crop.defaultBlockState();
        if (crop instanceof CropBlock c) st = c.getStateForAge(hash(wx, wz, c.getMaxAge() + 1));
        set(wx, y + 1, wz, st);
    }

    // фонарь у края улицы
    private void lamp(int wx, int wz, int lx, int lz) {
        boolean spot = (Math.floorMod(lx, 16) == 8 && (isRoad(lx, lz - 1) || isRoad(lx, lz + 1)))
                || (Math.floorMod(lz, 16) == 8 && (isRoad(lx - 1, lz) || isRoad(lx + 1, lz)));
        if (!spot) return;
        int reach = plan.wall > 0 ? plan.wall : plan.extent;
        if (Math.hypot(lx, lz - plan.wcz) > reach + 40) return;
        int y = ground(level, wx, wz);
        if (!level.getBlockState(pos.set(wx, y, wz)).getFluidState().isEmpty()) return;
        clearAbove(level, wx, y + 1, wz, 12);
        set(wx, y + 1, wz, nation.fence);
        set(wx, y + 2, wz, nation.fence);
        set(wx, y + 3, wz, Blocks.LANTERN);
    }

    private boolean isRoad(int lx, int lz) {
        int k = plan.kind(lx, lz);
        return k == CityPlan.ROAD || k == CityPlan.PLAZA;
    }
}
