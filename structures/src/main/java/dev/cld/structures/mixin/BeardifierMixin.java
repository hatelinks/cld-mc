package dev.cld.structures.mixin;

import dev.cld.structures.Terra;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.levelgen.Beardifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// К ванильной подсыпке чанка добавляем холмы и кратеры вокруг наземных структур
@Mixin(Beardifier.class)
public abstract class BeardifierMixin {
    @Inject(method = "forStructuresInChunk", at = @At("RETURN"), cancellable = true)
    private static void cld$terra(StructureManager sm, ChunkPos pos, CallbackInfoReturnable<Beardifier> cir) {
        Beardifier v = cir.getReturnValue();
        Beardifier w = Terra.wrap(v, sm, pos);
        if (w != v) cir.setReturnValue(w);
    }
}
