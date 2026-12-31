package dev.cld.perf.mixin;

import com.mojang.blaze3d.audio.Library;
import dev.cld.perf.AudioWatch;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// Игра каждый тик в потоке рендера спрашивает OpenAL, не отключилось ли звуковое устройство (alcGetInteger).
// Когда звук macOS подвисает (наушники, перехват звука), этот вызов ждёт CoreAudio около 30 с и игра стоит
// (прогон на Маке 31.12: кадр 30 с подряд). Теперь спрашивает фоновый поток AudioWatch, а тик берёт ответ.
@Mixin(SoundEngine.class)
public class SoundEngineMixin {
    @Shadow private boolean loaded;

    @Redirect(method = "shouldChangeDevice", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/audio/Library;isCurrentDeviceDisconnected()Z"))
    private boolean cld$disconnected(Library lib) {
        return AudioWatch.disconnected(lib, loaded);
    }
}
