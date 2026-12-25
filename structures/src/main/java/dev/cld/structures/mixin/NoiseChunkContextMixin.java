package dev.cld.structures.mixin;

import dev.cld.structures.Terra;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Запоминаем генератор для Terra: ему нужна высота земли под структурами, а в Beardifier генератора нет
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class NoiseChunkContextMixin {
    @Inject(method = "createNoiseChunk", at = @At("HEAD"))
    private void cld$ctx(ChunkAccess chunk, StructureManager sm, Blender blender, RandomState random,
                         CallbackInfoReturnable<NoiseChunk> cir) {
        Terra.begin((ChunkGenerator) (Object) this, random, chunk);
    }
}
