package dev.cld.erosion.mixin;

import dev.cld.erosion.Flow;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LiquidBlock.class)
public abstract class LiquidBlockMixin {
    // Случайные тики только у текущей воды. Источники (океаны, озёра, реки) не тикают, остальное как в игре.
    // Оригинал заменял весь метод и включал тики всей воде, в том числе океанам.
    @Inject(method = "isRandomlyTicking", at = @At("RETURN"), cancellable = true)
    private void cld_erosion$ticking(BlockState state, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && state.getBlock() == Blocks.WATER && state.getValue(LiquidBlock.LEVEL) != 0) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "randomTick", at = @At("HEAD"))
    private void cld_erosion$tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource rand, CallbackInfo ci) {
        Flow.run(level, state, pos, rand);
    }
}
