package dev.cld.structures.mixin;

import com.mojang.datafixers.util.Either;
import dev.cld.structures.Relief;
import java.util.Optional;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Место для структуры проверяется здесь, а не при постройке: так и /locate не показывает отвергнутые.
// Части собираются один раз и уходят дальше готовыми, второй раз их не считаем.
@Mixin(Structure.class)
public abstract class ReliefMixin {
    @Inject(method = "findValidGenerationPoint", at = @At("RETURN"), cancellable = true)
    private void cld$relief(Structure.GenerationContext ctx, CallbackInfoReturnable<Optional<Structure.GenerationStub>> cir) {
        Optional<Structure.GenerationStub> o = cir.getReturnValue();
        if (o.isEmpty()) return;
        Structure self = (Structure) (Object) this;
        if (!dev.cld.structures.Terra.eligible(self)) return;
        Structure.GenerationStub stub = o.get();
        StructurePiecesBuilder builder = stub.getPiecesBuilder();
        if (builder.isEmpty()) return;
        if (Relief.reject(self, builder.build().pieces(), ctx) != null) cir.setReturnValue(Optional.empty());
        else cir.setReturnValue(Optional.of(new Structure.GenerationStub(stub.position(), Either.right(builder))));
    }
}
