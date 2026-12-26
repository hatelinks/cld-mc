package dev.cld.kingdoms.mixin;

import dev.cld.kingdoms.world.Blocked;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// На территории поселения структуры других модов не начинаются: ни деревни, ни данжи, ни корабли.
@Mixin(ChunkGenerator.class)
public abstract class StructureBlockMixin {
    @Inject(method = "createStructures", at = @At("HEAD"), cancellable = true)
    private void cld$noStructuresInCity(RegistryAccess registries, ChunkGeneratorStructureState state, StructureManager manager,
                                        ChunkAccess chunk, StructureTemplateManager templates, CallbackInfo ci) {
        if (Blocked.blocked(state, chunk.getPos().x, chunk.getPos().z)) ci.cancel();
    }
}
