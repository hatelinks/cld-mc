// Сид генератора tcw по сиду мира, как Worlds.seedFrom в игре. Нужны классы игры из LIBS:
// javac -cp "$CP" -d /tmp/seedof qa/bench/SeedOf.java && java -cp "$CP:/tmp/seedof" SeedOf <сид мира>
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

public class SeedOf {
    public static void main(String[] a) {
        long seed = Long.parseLong(a[0]);
        // так RandomState делает шум tcw:seed (не legacy, параметры из tcw/tools/build_data.py)
        PositionalRandomFactory f = new XoroshiroRandomSource(seed).forkPositional();
        NormalNoise n = NormalNoise.create(f.fromHashOf(ResourceLocation.fromNamespaceAndPath("tcw", "seed")), new NormalNoise.NoiseParameters(-7, 1.0));
        long x = Double.doubleToLongBits(n.getValue(1234.5, 17.25, -4321.75));
        long y = Double.doubleToLongBits(n.getValue(-987.125, 3.5, 6543.25));
        System.out.println(x * 0x9E3779B97F4A7C15L ^ Long.rotateLeft(y, 29));
    }
}
