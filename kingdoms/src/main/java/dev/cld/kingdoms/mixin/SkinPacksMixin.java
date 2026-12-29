package dev.cld.kingdoms.mixin;

import com.minecolonies.core.event.TextureReloadListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Наборы трёх народов в списке ратуши: игрок может выбрать их своей колонии.
@Mixin(value = TextureReloadListener.class, remap = false)
public abstract class SkinPacksMixin {
    @Inject(method = "apply(Lcom/minecolonies/core/event/TextureReloadListener$TexturePacks;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("TAIL"), remap = false, require = 0)
    private void cld$packs(CallbackInfo ci) {
        for (String s : new String[]{"cld_north", "cld_mid", "cld_desert"}) if (!TextureReloadListener.TEXTURE_PACKS.contains(s)) TextureReloadListener.TEXTURE_PACKS.add(s);
    }
}
