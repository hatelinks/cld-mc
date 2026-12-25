package dev.cld.structures.mixin;

import dev.cld.structures.Terra;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Холм и кратер выходят за части структуры, поэтому чанки вокруг тоже должны о ней знать (как ваниль делает на 12 блоков)
@Mixin(Structure.class)
public abstract class StructureBoxMixin {
    @Inject(method = "adjustBoundingBox", at = @At("RETURN"), cancellable = true)
    private void cld$inflate(BoundingBox box, CallbackInfoReturnable<BoundingBox> cir) {
        if (Terra.eligible((Structure) (Object) this)) cir.setReturnValue(box.inflatedBy(Math.max(12, Terra.reach())));
    }
}
