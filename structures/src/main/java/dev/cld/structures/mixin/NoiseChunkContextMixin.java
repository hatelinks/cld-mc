package dev.cld.structures.mixin;

import dev.cld.structures.Terra;
import dev.cld.structures.TerraParts;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NoiseBasedChunkGenerator.class)
public abstract class NoiseChunkContextMixin {
    // генератор для Terra: ему нужна высота земли под структурами, а в Beardifier генератора нет
    @Inject(method = "createNoiseChunk", at = @At("HEAD"))
    private void cld$ctx(ChunkAccess chunk, StructureManager sm, Blender blender, RandomState random,
                         CallbackInfoReturnable<NoiseChunk> cir) {
        Terra.begin((ChunkGenerator) (Object) this, random, chunk, sm);
    }

    // сюда приходит подсыпка, которую вернули все моды; к ней и цепляем части холмов и кратеров
    @ModifyArg(method = "createNoiseChunk", index = 2, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/NoiseChunk;forChunk(Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/levelgen/DensityFunctions$BeardifierOrMarker;Lnet/minecraft/world/level/levelgen/NoiseGeneratorSettings;Lnet/minecraft/world/level/levelgen/Aquifer$FluidPicker;Lnet/minecraft/world/level/levelgen/blending/Blender;)Lnet/minecraft/world/level/levelgen/NoiseChunk;"))
    private DensityFunctions.BeardifierOrMarker cld$attach(DensityFunctions.BeardifierOrMarker b) {
        Terra.Part[] parts = Terra.take();
        if (parts != null && b instanceof TerraParts t) t.cld$setParts(parts);
        return b;
    }
}
