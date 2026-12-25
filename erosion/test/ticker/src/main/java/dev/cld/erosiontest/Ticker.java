package dev.cld.erosiontest;

import it.unimi.dsi.fastutil.longs.LongIterator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

// Служебный мод для проверки без игры: без игрока сервер не даёт случайных тиков даже чанкам из /forceload.
// Здесь случайные тики идут как в ServerLevel.tickChunk по всем принудительно загруженным чанкам, -Dticktest.speed=N.
// Время своего цикла печатается строкой TICKTEST каждые 200 тиков.
@Mod("cld_erosiontest")
public final class Ticker {
    private static final int SPEED = Integer.getInteger("ticktest.speed", 0);
    private final RandomSource rand = RandomSource.create(42);
    private long nanos, ticks, calls;

    public Ticker() {
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> {
            if (SPEED > 0 && e.getLevel() instanceof ServerLevel l && l.dimension() == net.minecraft.world.level.Level.OVERWORLD) tick(l);
        });
    }

    private void tick(ServerLevel level) {
        long t0 = System.nanoTime();
        LongIterator it = level.getForcedChunks().iterator();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        while (it.hasNext()) {
            long k = it.nextLong();
            LevelChunk c = level.getChunkSource().getChunkNow(ChunkPos.getX(k), ChunkPos.getZ(k));
            if (c == null) continue;
            LevelChunkSection[] secs = c.getSections();
            for (int i = 0; i < secs.length; i++) {
                LevelChunkSection s = secs[i];
                if (!s.isRandomlyTicking()) continue;
                int by = c.getSectionYFromSectionIndex(i) << 4;
                for (int n = 0; n < SPEED; n++) {
                    int x = rand.nextInt(16), y = rand.nextInt(16), z = rand.nextInt(16);
                    BlockState st = s.getBlockState(x, y, z);
                    m.set(c.getPos().getMinBlockX() + x, by + y, c.getPos().getMinBlockZ() + z);
                    if (st.isRandomlyTicking()) { st.randomTick(level, m.immutable(), rand); calls++; }
                    FluidState fs = st.getFluidState();
                    if (fs.isRandomlyTicking()) fs.randomTick(level, m.immutable(), rand);
                }
            }
        }
        nanos += System.nanoTime() - t0;
        if (++ticks % 200 == 0) {
            System.out.printf("TICKTEST %.3f ms/tick, block ticks %d/tick%n", nanos / 1e6 / 200, calls / 200);
            nanos = 0;
            calls = 0;
        }
    }
}
