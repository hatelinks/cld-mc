package dev.cld.structures;

import it.unimi.dsi.fastutil.objects.ObjectListIterator;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;

// Ванильная подсыпка плюс холмы и кратеры Terra. Наследник Beardifier, чтобы миксины tcw на нём работали как раньше.
public class TerraBeardifier extends Beardifier {
    private final Terra.Part[] parts;

    TerraBeardifier(ObjectListIterator<Beardifier.Rigid> pieces, ObjectListIterator<JigsawJunction> junctions, Terra.Part[] parts) {
        super(pieces, junctions);
        this.parts = parts;
    }

    @Override
    public double compute(DensityFunction.FunctionContext ctx) {
        return super.compute(ctx) + Terra.density(parts, ctx.blockX(), ctx.blockY(), ctx.blockZ());
    }
}
