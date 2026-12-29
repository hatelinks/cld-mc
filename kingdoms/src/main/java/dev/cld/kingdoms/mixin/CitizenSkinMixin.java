package dev.cld.kingdoms.mixin;

import com.minecolonies.api.client.render.modeltype.IModelType;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// Житель колонии со стилем cld_... получает скин, собранный нашим художником, остальные жители как были.
@Mixin(value = AbstractEntityCitizen.class, remap = false)
public abstract class CitizenSkinMixin {
    @Redirect(method = "setTexture", at = @At(value = "INVOKE", target = "Lcom/minecolonies/api/client/render/modeltype/IModelType;getTexture(Lcom/minecolonies/api/entity/citizen/AbstractEntityCitizen;)Lnet/minecraft/resources/ResourceLocation;"), remap = false)
    private ResourceLocation cld$skin(IModelType type, AbstractEntityCitizen self) {
        return dev.cld.kingdoms.client.skin.Skins.texture(type, self);
    }
}
