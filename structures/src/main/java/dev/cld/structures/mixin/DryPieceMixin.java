package dev.cld.structures.mixin;

import dev.cld.structures.Terra;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

// Корабли MineColonies ставятся в воду. Ступеньки, заборы и плиты в трюме пропитывались водой
// там, где до них была вода, и потом заливали весь трюм. Для шаблонов из dry_templates не пропитываем.
@Mixin(PoolElementStructurePiece.class)
public abstract class DryPieceMixin {
    @Shadow @Final protected StructurePoolElement element;

    @ModifyArg(method = "place", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/structure/pools/StructurePoolElement;place(Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplateManager;Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Rotation;Lnet/minecraft/world/level/levelgen/structure/BoundingBox;Lnet/minecraft/util/RandomSource;Lnet/minecraft/world/level/levelgen/structure/templatesystem/LiquidSettings;Z)Z"),
            index = 9)
    private LiquidSettings cld$dry(LiquidSettings s) {
        return Terra.dry(element) ? LiquidSettings.IGNORE_WATERLOGGING : s;
    }
}
