package dev.cld.kingdoms.mixin;

import com.minecolonies.core.colony.CitizenDataView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.time.LocalDate;
import java.time.Month;

// MineColonies в декабре рисует всем жителям без шлема новогоднюю шапку. Владелец велел убрать её совсем: для этой проверки декабря не бывает.
@Mixin(value = CitizenDataView.class, remap = false)
public abstract class SantaHatMixin {
    @Redirect(method = "getDisplayArmor", at = @At(value = "INVOKE", target = "Ljava/time/LocalDate;getMonth()Ljava/time/Month;"), remap = false, require = 0)
    private Month cld$noDecember(LocalDate date) {
        return Month.JANUARY;
    }
}
