package dev.cld.kingdoms.mixin;

import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.util.ChunkDataHelper;
import dev.cld.kingdoms.world.Realms;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Tuple;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Каждая постройка MineColonies записывает за колонией чанки вокруг себя и ради этого загружает их на потоке сервера.
// У поселения NPC вся территория записана заранее, поэтому эту работу пропускаем: иначе при появлении города игра встаёт.
@Mixin(value = ChunkDataHelper.class, remap = false)
public abstract class ClaimMixin {
    @Inject(method = "claimBuildingChunks", at = @At("HEAD"), cancellable = true, remap = false)
    private static void cld$skipNpc(Colony colony, boolean add, BlockPos center, int range, Tuple<BlockPos, BlockPos> corners, CallbackInfo ci) {
        if (colony != null && Realms.isNpcColony(colony.getID())) ci.cancel();
    }

    // то же при создании колонии: MineColonies грузит 81 чанк вокруг ратуши, а территорию мы записываем сами без загрузки
    @Inject(method = "claimColonyChunks", at = @At("HEAD"), cancellable = true, remap = false)
    private static void cld$skipCreate(net.minecraft.server.level.ServerLevel world, boolean add, Colony colony, BlockPos center, CallbackInfo ci) {
        if (add && dev.cld.kingdoms.city.Colonies.creating) ci.cancel();
    }
}
