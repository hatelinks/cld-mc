package dev.cld.perf.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.AmbientParticleSettings;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Частицы в воздухе биома (пепел, споры) клиент пробует пустить в 1334 случайных точках за тик.
// WWOO дал ванильным биомам огромную частоту: frozen_peaks белый пепел 0.2, windswept_hills пепел
// и mushroom_fields споры по 0.118, это сотни частиц за тик и до 10 тысяч живых. В ванили в
// Верхнем мире таких биомов нет, а в Незере частоты свои и их не трогаем.
// Вне Незера частота не выше 0.02. Выключить: -Dcld_perf.vanillaBiomeParticles=true
@Mixin(AmbientParticleSettings.class)
public class AmbientParticleSettingsMixin {
    @Unique
    private static final float cld$MAX = 0.02f;
    @Unique
    private static final boolean cld$off = Boolean.getBoolean("cld_perf.vanillaBiomeParticles");

    @Shadow
    @Final
    private float probability;

    @Inject(method = "canSpawn", at = @At("HEAD"), cancellable = true)
    private void cld$cap(RandomSource random, CallbackInfoReturnable<Boolean> cir) {
        if (cld$off || probability <= cld$MAX) return;
        Level level = Minecraft.getInstance().level;
        if (level != null && level.dimension() == Level.NETHER) return;
        cir.setReturnValue(random.nextFloat() <= cld$MAX);
    }
}
