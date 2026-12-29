package dev.cld.kingdoms.mixin;

import com.minecolonies.api.colony.claim.IChunkClaimData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// Карта JourneyMap у MineColonies читает записи о чанках колоний в потоке клиента, пока сервер одиночной игры их дописывает.
// Когда поселение растёт, запись на миг оказывается пустой и игра падала. Пустую запись считаем чанком без колонии.
@Pseudo
@Mixin(targets = "com.minecolonies.core.compatibility.journeymap.ColonyBorderMapping", remap = false)
public abstract class BorderMapMixin {
    @Redirect(method = "queueChunks", at = @At(value = "INVOKE", target = "Lcom/minecolonies/api/colony/claim/IChunkClaimData;getOwningColony()I"), remap = false, require = 0)
    private static int cld$owner(IChunkClaimData data) {
        return data == null ? 0 : data.getOwningColony();
    }
}
