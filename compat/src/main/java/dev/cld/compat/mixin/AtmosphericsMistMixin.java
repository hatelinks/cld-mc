package dev.cld.compat.mixin;

import java.lang.reflect.Field;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Atmospherics пускает частицы тумана у игрока и над землёй (air haze). Оба места спрашивают
// AirHazeBiomeSettings.current(), поэтому отдаём из него выключенную дымку.
// Объект внутренний (сглаженная копия), в конфиг он не пишется.
@Mixin(targets = "com.beash.atmospherics.particle.AirHazeBiomeSettings", remap = false)
public abstract class AtmosphericsMistMixin {
    private static Field cld$enabled;
    private static Field cld$intensity;
    private static boolean cld$broken;

    @Inject(method = "current", at = @At("RETURN"), remap = false, require = 0)
    private static void cld$noMist(CallbackInfoReturnable<Object> cir) {
        Object s = cir.getReturnValue();
        if (s == null || cld$broken) return;
        try {
            if (cld$enabled == null) {
                cld$enabled = s.getClass().getField("enabled");
                cld$intensity = s.getClass().getField("intensity");
            }
            cld$enabled.setBoolean(s, false);
            cld$intensity.setFloat(s, 0f);
        } catch (ReflectiveOperationException e) {
            cld$broken = true;
        }
    }
}
