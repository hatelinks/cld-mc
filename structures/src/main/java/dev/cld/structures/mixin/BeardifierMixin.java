package dev.cld.structures.mixin;

import dev.cld.structures.Terra;
import dev.cld.structures.TerraParts;
import it.unimi.dsi.fastutil.objects.ObjectListIterator;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.DensityFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Холмы и кратеры вокруг наземных структур прямо в ванильной подсыпке, без своего объекта:
// моды, которые пересобирают Beardifier (Integrated API, YUNG API), его не потеряют
@Mixin(Beardifier.class)
public abstract class BeardifierMixin implements TerraParts {
    @Unique private Terra.Part[] cld$parts;

    @Override
    public void cld$setParts(Terra.Part[] parts) { cld$parts = parts; }

    // список частей для ванильного конструктора: добавляем пустышки, по которым tcw считает диапазон высот
    @ModifyArg(method = "forStructuresInChunk", index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/Beardifier;<init>(Lit/unimi/dsi/fastutil/objects/ObjectListIterator;Lit/unimi/dsi/fastutil/objects/ObjectListIterator;)V"))
    private static ObjectListIterator<Beardifier.Rigid> cld$pieces(ObjectListIterator<Beardifier.Rigid> pieces) {
        return Terra.prepare(pieces);
    }

    @Inject(method = "compute", at = @At("RETURN"), cancellable = true)
    private void cld$terra(DensityFunction.FunctionContext ctx, CallbackInfoReturnable<Double> cir) {
        Terra.Part[] p = cld$parts;
        if (p == null) return;
        double d = Terra.density(p, ctx.blockX(), ctx.blockY(), ctx.blockZ());
        if (d != 0.0) cir.setReturnValue(cir.getReturnValueD() + d);
    }
}
