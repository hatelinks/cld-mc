package dev.cld.kingdoms.mixin;

import com.ldtteam.structurize.util.BlockUtils;
import dev.cld.kingdoms.city.Colonies;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Function;

// Structurize подбирает опору под песок и гравий схемы расчётом генератора мира и ради него грузит чанки вокруг
// прямо на потоке сервера. Пока ставится постройка города NPC, отдаём готовый блок: иначе игра встаёт на секунды.
@Mixin(value = BlockUtils.class, remap = false)
public abstract class WorldgenBlockMixin {
    @Inject(method = "getWorldgenBlock", at = @At("HEAD"), cancellable = true, remap = false)
    private static void cld$cityFill(Level level, BlockPos pos, Function<BlockPos, BlockState> virtualBlocks, CallbackInfoReturnable<BlockState> cir) {
        BlockState fill = Colonies.fillNow;
        if (fill != null) cir.setReturnValue(fill);
    }
}
