package dev.cld.kingdoms.mixin;

import com.minecolonies.core.entity.citizen.EntityCitizen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

// Клиент MineColonies сбрасывает набор жителя на первый из списка, если набора нет среди папок текстур. Наши наборы cld_... рисуются кодом, папок у них нет.
@Mixin(value = EntityCitizen.class, remap = false)
public abstract class CitizenStyleMixin {
    @Redirect(method = "onSyncedDataUpdated", at = @At(value = "INVOKE", target = "Ljava/util/List;contains(Ljava/lang/Object;)Z"), remap = false, require = 0)
    private boolean cld$known(List<?> packs, Object style) {
        return (style instanceof String s && s.startsWith("cld_")) || packs.contains(style);
    }
}
