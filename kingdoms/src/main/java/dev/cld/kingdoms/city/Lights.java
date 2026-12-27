package dev.cld.kingdoms.city;

import dev.cld.kingdoms.Cfg;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import dev.cld.kingdoms.world.Nation;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Досветка поселения: на всей его земле и в постройках не остаётся места, где ночью может появиться монстр.
// Идём по столбцам сверху вниз, ищем пол, на котором может встать зомби, и если света от блоков мало, ставим фонарь.
public final class Lights {
    // на столько блоков ниже общего профиля земли смотрим подвалы
    private static final int DEPTH = 14;
    // свет фонаря 15, за шаг теряет единицу. Факелы не ставим: от них слишком много частиц (просьба владельца)
    private static final int TORCH = 15;
    private static final BlockState LAMP = Blocks.LANTERN.defaultBlockState();

    private final ServerLevel level;
    private final CityPlan plan;
    private final Stamp stamp;
    // фонари этого прохода: свет от них движок посчитает позже, поэтому учитываем их сами
    private final Map<Long, List<BlockPos>> placed = new HashMap<>();
    public int torches, dark;
    // что стоит в тёмных местах, для команды проверки
    public final Map<String, Integer> seen = new HashMap<>();
    // первые тёмные места с координатами
    public final List<String> where = new java.util.ArrayList<>();

    public Lights(ServerLevel level, CityPlan plan, Stamp stamp) {
        this.level = level;
        this.plan = plan;
        this.stamp = stamp;
    }

    public void nextPass() {
        placed.clear();
        torches = 0;
        dark = 0;
    }

    private static long cell(int x, int y, int z) {
        return BlockPos.asLong(x >> 3, y >> 3, z >> 3);
    }

    private boolean nearPlaced(BlockPos p, int reach) {
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
            List<BlockPos> l = placed.get(BlockPos.asLong((p.getX() >> 3) + dx, (p.getY() >> 3) + dy, (p.getZ() >> 3) + dz));
            if (l == null) continue;
            for (BlockPos q : l) if (q.distManhattan(p) <= reach) return true;
        }
        return false;
    }

    private boolean inside(int lx, int lz) {
        return lx * lx + lz * lz <= plan.land * plan.land;
    }

    // тёмное место, где может появиться монстр
    private boolean spawnable(BlockPos.MutableBlockPos p, BlockState at, BlockState below) {
        // монстр встаёт и в траву, и в слой снега, и на ковёр: проверяем так же, как сама игра
        if (!NaturalSpawner.isValidEmptySpawnBlock(level, p, at, at.getFluidState(), EntityType.ZOMBIE)) return false;
        // в ступеньке или плите монстру тесно
        if (!at.getCollisionShape(level, p).isEmpty()) return false;
        if (!below.isValidSpawn(level, p.below(), EntityType.ZOMBIE)) return false;
        BlockState up = level.getBlockState(p.above());
        if (!NaturalSpawner.isValidEmptySpawnBlock(level, p.above(), up, up.getFluidState(), EntityType.ZOMBIE)) return false;
        if (!up.getCollisionShape(level, p.above()).isEmpty()) return false;
        return level.getBrightness(LightLayer.BLOCK, p) < Cfg.LIGHT_MIN.get();
    }

    // один чанк: place=false только считает тёмные места
    public void chunk(ChunkPos c, boolean place) {
        int min = Cfg.LIGHT_MIN.get();
        int reach = TORCH - min;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int wx = c.getMinBlockX() + dx, wz = c.getMinBlockZ() + dz;
                int lx = wx - plan.site.x, lz = wz - plan.site.z;
                if (!inside(lx, lz)) continue;
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, wx, wz);
                int bottom = Math.max(level.getMinBuildHeight() + 1, stamp.grade().y(lx, lz) - DEPTH);
                BlockState above = level.getBlockState(p.set(wx, top, wz));
                for (int y = top; y >= bottom; y--) {
                    BlockState below = level.getBlockState(p.set(wx, y - 1, wz));
                    BlockState at = above;
                    above = below;
                    if (below.isAir() || at.isSolidRender(level, p)) continue;
                    p.set(wx, y, wz);
                    if (!spawnable(p, at, below)) continue;
                    if (nearPlaced(p, reach)) continue;
                    dark++;
                    if (!place) {
                        seen.merge(at.getBlock().toString() + " на " + below.getBlock().toString(), 1, Integer::sum);
                        if (where.size() < 8) where.add(wx + "," + y + "," + wz);
                    }
                    if (!place) continue;
                    BlockPos spot = ahead(p, lx, lz, reach);
                    if (spot == null) spot = spot(p, lx, lz);
                    if (spot == null) continue;
                    spot = dress(spot);
                    placed.computeIfAbsent(cell(spot.getX(), spot.getY(), spot.getZ()), k -> new ArrayList<>()).add(spot);
                    torches++;
                }
            }
        }
    }

    // Под открытым небом фонарь ставим не в самой тёмной точке, а впереди по ходу обхода, чтобы она оказалась на краю
    // его света: так фонарей нужно вдвое-втрое меньше и они не идут частоколом.
    private BlockPos ahead(BlockPos p, int lx, int lz, int reach) {
        if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ()) > p.getY()) return null;
        int step = Math.max(2, (reach - 4) / 2);
        for (int s = step; s >= 2; s--) {
            int x = p.getX() + s, z = p.getZ() + s;
            if (!inside(lx + s, lz + s) || level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) continue;
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            // свет идёт по воздуху: на другой высоте фонарь тёмную точку не достанет
            if (Math.abs(top - p.getY()) > 1) continue;
            BlockPos q = new BlockPos(x, top, z);
            if (road(plan.kind(lx + s, lz + s)) || !free(q) || !LAMP.canSurvive(level, q)) continue;
            if (plan.kind(lx + s, lz + s) == CityPlan.LOT) continue;
            return q;
        }
        return null;
    }

    private boolean nearRoad(BlockPos p) {
        int lx = p.getX() - plan.site.x, lz = p.getZ() - plan.site.z;
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) if (road(plan.kind(lx + dx, lz + dz))) return true;
        return false;
    }

    // на улице и дорожке фонарь мешает ходить: сдвигаем его на соседний блок вне дороги, если такой есть
    private BlockPos spot(BlockPos p, int lx, int lz) {
        boolean here = free(p) && LAMP.canSurvive(level, p);
        if (here && !road(plan.kind(lx, lz))) return p.immutable();
        for (int r = 1; r <= 4; r++) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos q = p.relative(d, r);
                if (road(plan.kind(lx + d.getStepX() * r, lz + d.getStepZ() * r))) continue;
                if (!free(q)) continue;
                if (!LAMP.canSurvive(level, q)) continue;
                return q;
            }
        }
        // на цветок или ковёр фонарь не ставим: если рядом места нет, пропускаем
        return here ? p.immutable() : null;
    }

    // Оформление фонаря по месту. Под крышей он висит под потолком, на улице стоит на столбе в стиле народа,
    // на стене и в руинах остаётся низким. Возвращает место самого фонаря.
    private BlockPos dress(BlockPos spot) {
        int room = 1;
        BlockState over = Blocks.AIR.defaultBlockState();
        for (; room <= 7; room++) {
            over = level.getBlockState(spot.above(room));
            if (!over.isAir()) break;
        }
        boolean open = room > 7 || over.is(BlockTags.LEAVES);
        if (!open) {
            // под потолком, если под фонарём остаётся проход в два блока
            BlockPos top = spot.above(room - 1);
            BlockState hang = LAMP.setValue(LanternBlock.HANGING, true);
            if (room >= 3 && hang.canSurvive(level, top)) {
                level.setBlock(top, hang, 34);
                return top;
            }
            level.setBlock(spot, LAMP, 34);
            return spot;
        }
        int kind = plan.kind(spot.getX() - plan.site.x, spot.getZ() - plan.site.z);
        boolean onWall = kind == CityPlan.WALL || kind == CityPlan.TOWER || kind == CityPlan.GATE || kind == CityPlan.INNER_WALL || kind == CityPlan.INNER_GATE;
        if (onWall || room < 4) {
            level.setBlock(spot, LAMP, 34);
            return spot;
        }
        Nation n = plan.kingdom.nation;
        // высокий столб только у улицы, на лугу и в саду низкий светильник
        boolean low = plan.site.type == SiteType.RUIN || room < 5 || !nearRoad(spot);
        // вид столба зависит от места, чтобы одинаковые не шли подряд
        int pick = Math.floorMod(spot.getX() * 31 + spot.getZ() * 17, 3);
        if (n == Nation.DESERT) {
            // тумба из песчаника с оградкой и фонарём наверху
            put(spot, (pick == 0 ? Blocks.CHISELED_SANDSTONE : Blocks.CUT_SANDSTONE).defaultBlockState());
            if (low) return lamp(spot.above());
            put(spot.above(), Blocks.SANDSTONE_WALL.defaultBlockState());
            return lamp(spot.above(2));
        }
        Block foot = n == Nation.NORTH ? Blocks.COBBLED_DEEPSLATE_WALL : Blocks.COBBLESTONE_WALL;
        put(spot, foot.defaultBlockState());
        if (low) return lamp(spot.above());
        put(spot.above(), n.fence.defaultBlockState());
        if (pick == 0 || room < 6) {
            // прямой столб с фонарём наверху
            put(spot.above(2), n.fence.defaultBlockState());
            return lamp(spot.above(3));
        }
        // столб с перекладиной, фонарь висит сбоку на высоте головы всадника
        Direction side = Direction.from2DDataValue(Math.floorMod(spot.getX() * 7 + spot.getZ() * 13, 4));
        BlockPos arm = spot.above(3).relative(side);
        BlockPos hung = arm.below();
        if (!level.getBlockState(arm).isAir() || !level.getBlockState(hung).isAir() || !level.getBlockState(hung.below()).isAir()) {
            put(spot.above(2), n.fence.defaultBlockState());
            return lamp(spot.above(3));
        }
        put(spot.above(2), n.fence.defaultBlockState());
        put(spot.above(3), n.fence.defaultBlockState());
        put(arm, n.fence.defaultBlockState());
        // забор сам соединяется с соседним
        for (BlockPos q : new BlockPos[]{spot.above(3), arm}) {
            level.setBlock(q, Block.updateFromNeighbourShapes(level.getBlockState(q), level, q), 34);
        }
        level.setBlock(hung, LAMP.setValue(LanternBlock.HANGING, true), 34);
        return hung;
    }

    private void put(BlockPos p, BlockState st) {
        level.setBlock(p, st, 34);
    }

    private BlockPos lamp(BlockPos p) {
        level.setBlock(p, LAMP, 34);
        return p;
    }

    // воздух, трава или снег: фонарь встанет вместо них
    private boolean free(BlockPos p) {
        BlockState st = level.getBlockState(p);
        return st.isAir() || (st.canBeReplaced() && st.getFluidState().isEmpty());
    }

    private static boolean road(int kind) {
        return kind == CityPlan.ROAD || kind == CityPlan.PATH || kind == CityPlan.GATE || kind == CityPlan.PLAZA;
    }
}
