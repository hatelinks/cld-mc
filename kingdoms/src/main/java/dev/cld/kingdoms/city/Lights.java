package dev.cld.kingdoms.city;

import dev.cld.kingdoms.Cfg;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.Blocks;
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
                    if (!place) seen.merge(at.getBlock().toString() + " на " + below.getBlock().toString(), 1, Integer::sum);
                    if (!place) continue;
                    BlockPos spot = spot(p, lx, lz);
                    if (spot == null) continue;
                    level.setBlock(spot, LAMP, 2);
                    placed.computeIfAbsent(cell(spot.getX(), spot.getY(), spot.getZ()), k -> new ArrayList<>()).add(spot);
                    torches++;
                }
            }
        }
    }

    // на улице и дорожке фонарь мешает ходить: сдвигаем его на соседний блок вне дороги, если такой есть
    private BlockPos spot(BlockPos p, int lx, int lz) {
        boolean here = free(p) && LAMP.canSurvive(level, p);
        if (here && !road(plan.kind(lx, lz))) return p.immutable();
        for (int r = 1; r <= 2; r++) {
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

    // воздух, трава или снег: фонарь встанет вместо них
    private boolean free(BlockPos p) {
        BlockState st = level.getBlockState(p);
        return st.isAir() || (st.canBeReplaced() && st.getFluidState().isEmpty());
    }

    private static boolean road(int kind) {
        return kind == CityPlan.ROAD || kind == CityPlan.PATH || kind == CityPlan.GATE || kind == CityPlan.PLAZA;
    }
}
