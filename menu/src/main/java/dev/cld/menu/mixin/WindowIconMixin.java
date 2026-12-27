package dev.cld.menu.mixin;

import com.mojang.blaze3d.platform.IconSet;
import com.mojang.blaze3d.platform.Window;
import dev.cld.menu.dock.DockIcon;
import net.minecraft.server.packs.PackResources;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// На macOS игра ставит в Dock блок травы, а у нас своя иконка: не даём её перебить.
@Mixin(Window.class)
public class WindowIconMixin {
    @Inject(method = "setIcon", at = @At("HEAD"), cancellable = true)
    private void cld_menu$keepDockIcon(PackResources pack, IconSet set, CallbackInfo ci) {
        if (DockIcon.active()) ci.cancel();
    }
}
