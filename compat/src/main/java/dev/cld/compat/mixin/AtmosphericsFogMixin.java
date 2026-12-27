package dev.cld.compat.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Atmospherics 2.6.5 ставит свой туман в каждом биоме: свой цвет и конец тумана из пресета,
// не глядя на дальность прорисовки (саванна жёлтый от -10 до 180 блоков, тайга до 350,
// пещеры зелёный от камеры). Отсюда и жёлтая дымка над всем дальним рельефом.
// Без результата Atmospherics оставляет цвет и дальность тумана игре, как без мода.
// Небо, облака, звёзды и песчаные бури остаются.
@Mixin(targets = "com.beash.atmospherics.util.AtmosphericEnvironmentVisuals", remap = false)
public abstract class AtmosphericsFogMixin {
    @Inject(method = "getSmoothedFog", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void cld$noBiomeFog(ClientLevel world, Vec3 pos, CallbackInfoReturnable<float[]> cir) {
        cir.setReturnValue(null);
    }
}
