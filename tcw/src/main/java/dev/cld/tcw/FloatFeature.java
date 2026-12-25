package dev.cld.tcw;

import com.mojang.serialization.Codec;
import dev.cld.tcw.gen.Islands;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.neoforge.common.Tags;

// Убирает висящие в воздухе куски камня и земли: шум рельефа, карнизы и пещеры оставляют обрывки,
// которые ни с чем не связаны. Шаг raw_generation, первым: после карверов, до деревьев и небесных островов.
// Кусок убирается, если он целиком из природных блоков, не больше MAX блоков, не касается воды и лавы
// и весь лежит в окне 3x3 чанка вокруг текущего. Всё, что связано с землёй, остаётся.
public final class FloatFeature extends Feature<NoneFeatureConfiguration> {
    static final int MAX = Integer.getInteger("tcw.floatMax", 512);
    static final boolean OFF = Boolean.getBoolean("tcw.keepFloating");
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    // вид блока по состоянию: проверка тегов дорогая, а состояний немного
    private static final java.util.concurrent.ConcurrentHashMap<BlockState, Byte> KINDS = new java.util.concurrent.ConcurrentHashMap<>();

    public FloatFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    // природные блоки, которые даёт рельеф до фич; кусок с чем-то другим (постройка, блок мода) не трогаем
    static boolean natural(BlockState s) {
        return RockFeature.natural(s) || s.is(Tags.Blocks.STONES) || s.is(Tags.Blocks.COBBLESTONES) || s.is(Tags.Blocks.ORES)
                || s.is(BlockTags.SNOW) || s.is(BlockTags.ICE) || s.is(Blocks.CALCITE) || s.is(Blocks.TUFF) || s.is(Blocks.DRIPSTONE_BLOCK)
                || s.is(Blocks.BASALT) || s.is(Blocks.SMOOTH_BASALT) || s.is(Blocks.MAGMA_BLOCK) || s.is(Blocks.OBSIDIAN)
                || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.MOSSY_COBBLESTONE) || s.is(Blocks.SMOOTH_SANDSTONE) || s.is(Blocks.SMOOTH_RED_SANDSTONE)
                || s.is(Blocks.DEEPSLATE) || s.is(Blocks.RAW_IRON_BLOCK) || s.is(Blocks.RAW_COPPER_BLOCK) || s.is(Blocks.AMETHYST_BLOCK);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if (OFF) return false;
        WorldGenLevel level = ctx.level();
        BlockPos o = ctx.origin();
        return new Scan(level, Worlds.terrain(level).islands, o.getX() >> 4, o.getZ() >> 4).run() > 0;
    }

    static final class Scan {
        final WorldGenLevel level;
        final Islands islands;
        final int cx, cz, minY, maxY, minSec;
        final ChunkAccess[] chunks = new ChunkAccess[9];
        final LongOpenHashSet grounded = new LongOpenHashSet();
        final LongOpenHashSet seen = new LongOpenHashSet();
        final LongArrayList queue = new LongArrayList();
        final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();

        Scan(WorldGenLevel level, Islands islands, int cx, int cz) {
            this.level = level;
            this.islands = islands;
            this.cx = cx;
            this.cz = cz;
            minY = level.getMinBuildHeight();
            maxY = level.getMaxBuildHeight() - 1;
            minSec = level.getMinSection();
            for (int i = 0; i < 3; i++)
                for (int j = 0; j < 3; j++) chunks[i + 3 * j] = level.getChunk(cx - 1 + i, cz - 1 + j);
        }

        // 0 воздух, 1 жидкость, 2 твёрдый природный, 3 твёрдый прочий, -1 вне окна
        int kind(int x, int y, int z) {
            int i = (x >> 4) - cx + 1, j = (z >> 4) - cz + 1;
            if (i < 0 || i > 2 || j < 0 || j > 2 || y < minY || y > maxY) return -1;
            LevelChunkSection sec = chunks[i + 3 * j].getSection((y >> 4) - minSec);
            if (sec.hasOnlyAir()) return 0;
            BlockState s = sec.getBlockState(x & 15, y & 15, z & 15);
            if (s.isAir()) return 0;
            Byte k = KINDS.get(s);
            if (k == null) {
                k = (byte) (!s.getFluidState().isEmpty() ? 1 : natural(s) ? 2 : 3);
                KINDS.put(s, k);
            }
            return k;
        }

        int run() {
            int removed = 0;
            int x0 = cx << 4, z0 = cz << 4;
            // у дна мира бедрок, его не трогаем
            int lo = minY + 6;
            ChunkAccess c = chunks[4];
            int top = Integer.MIN_VALUE;
            for (int sy = c.getSectionsCount() - 1; sy >= 0; sy--)
                if (!c.getSection(sy).hasOnlyAir()) { top = ((sy + minSec) << 4) + 15; break; }
            for (int dz = 0; dz < 16; dz++)
                for (int dx = 0; dx < 16; dx++) {
                    int x = x0 + dx, z = z0 + dz;
                    int prev = kind(x, lo - 1, z);
                    for (int y = lo; y <= top; y++) {
                        int k = kind(x, y, z);
                        // нижний блок любого висящего куска стоит над воздухом
                        if (prev == 0 && k == 2) {
                            long key = BlockPos.asLong(x, y, z);
                            int n = grounded.contains(key) ? 0 : fill(key);
                            if (n > 0) { removed += n; k = 0; }
                        }
                        prev = k;
                    }
                }
            return removed;
        }

        // обход куска от блока; если он висит, убирает его и возвращает число блоков
        int fill(long start) {
            seen.clear();
            queue.clear();
            seen.add(start);
            queue.add(start);
            boolean free = true;
            for (int qi = 0; qi < queue.size(); qi++) {
                long key = queue.getLong(qi);
                int x = BlockPos.getX(key), y = BlockPos.getY(key), z = BlockPos.getZ(key);
                for (int d = 0; d < 6; d++) {
                    int nx = x, ny = y, nz = z;
                    switch (d) {
                        case 0 -> nx++;
                        case 1 -> nx--;
                        case 2 -> ny++;
                        case 3 -> ny--;
                        case 4 -> nz++;
                        default -> nz--;
                    }
                    long nk = BlockPos.asLong(nx, ny, nz);
                    if (seen.contains(nk)) continue;
                    int k = kind(nx, ny, nz);
                    if (k == 0) continue;
                    // вода, постройка, край окна, бедрок или уже известная земля: кусок держится
                    if (k != 2 || ny < minY + 6 || grounded.contains(nk)) { free = false; break; }
                    seen.add(nk);
                    queue.add(nk);
                    if (queue.size() > MAX) { free = false; break; }
                }
                if (!free) break;
            }
            // часть небесного острова, который соседний чанк уже поставил, а этот ещё нет
            if (free && islands != null && islands.at(BlockPos.getX(start), BlockPos.getY(start), BlockPos.getZ(start)) != null) free = false;
            if (!free) {
                grounded.addAll(seen);
                return 0;
            }
            for (int qi = 0; qi < queue.size(); qi++) {
                long key = queue.getLong(qi);
                p.set(BlockPos.getX(key), BlockPos.getY(key), BlockPos.getZ(key));
                level.setBlock(p, AIR, 2);
            }
            return queue.size();
        }
    }
}
