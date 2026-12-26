package dev.cld.compat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Atmospherics рисует у горизонта полосу дымки цвета биома (haze в пресете). Это тот же туман,
// только поверх неба, поэтому не рисуем её совсем. Кометы в том же классе не трогаем.
@Mixin(targets = "com.beash.atmospherics.util.HorizonHazeCometRenderer", remap = false)
public abstract class AtmosphericsHazeMixin {
    @Inject(method = "renderHaze", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void cld$noHaze(@Coerce Object matrices, @Coerce Object projection, float tickDelta, CallbackInfo ci) {
        ci.cancel();
    }
}
