package dev.cld.perf.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// Колонны пузырей пускают частицы мимо настройки Частицы (addAlwaysVisibleParticle), по две на каждый
// случайно выбранный блок колонны. В тёплом океане WWOO на дне гидротермальные жерла из песка душ,
// над каждым колонна до поверхности, и вокруг игрока живёт около 16 тысяч пузырей (предел движка).
// Здесь рядом с камерой пузырей меньше, вдали почти нет, и настройка Частицы тоже учитывается.
// Сама колонна (подъём, звук, воздух) не меняется. Выключить: -Dcld_perf.vanillaBubbles=true
@Mixin(BubbleColumnBlock.class)
public class BubbleColumnBlockMixin {
    @Unique
    private static final boolean cld$off = Boolean.getBoolean("cld_perf.vanillaBubbles");

    @Redirect(method = "animateTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addAlwaysVisibleParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private void cld$thin(Level level, ParticleOptions p, double x, double y, double z, double dx, double dy, double dz,
                          BlockState state, Level lvl, BlockPos pos, RandomSource random) {
        if (cld$off || random.nextFloat() < cld$chance(x, y, z))
            level.addAlwaysVisibleParticle(p, x, y, z, dx, dy, dz);
    }

    @Unique
    private static float cld$chance(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        double d2 = cam.distanceToSqr(x, y, z);
        // в 12 блоках каждый седьмой пузырь, дальше каждый пятидесятый
        float c = d2 < 144 ? 0.15f : 0.02f;
        ParticleStatus s = mc.options.particles().get();
        if (s == ParticleStatus.DECREASED) c *= 0.75f;
        else if (s == ParticleStatus.MINIMAL) c *= 0.5f;
        return c;
    }
}
