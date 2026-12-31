package dev.cld.perf.mixin;

import com.mojang.blaze3d.audio.Library;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// Игра каждый тик в потоке рендера спрашивает OpenAL, не отключилось ли звуковое устройство (alcGetInteger).
// Когда звук macOS подвисает (наушники, перехват звука), этот вызов ждёт CoreAudio около 30 с и игра стоит
// (прогон на Маке 31.12: кадр 30 с подряд). Теперь спрашивает свой фоновый поток раз в секунду, а тик берёт ответ.
// Выключить: -Dcld_perf.vanillaAudioCheck=true
@Mixin(SoundEngine.class)
public class SoundEngineMixin {
    @Shadow @Final private Library library;
    @Shadow private boolean loaded;

    @Unique private static volatile boolean cld$lost;
    @Unique private static volatile SoundEngineMixin cld$engine;
    @Unique private static Thread cld$thread;
    @Unique private static final boolean cld$VANILLA = Boolean.getBoolean("cld_perf.vanillaAudioCheck");

    @Redirect(method = "shouldChangeDevice", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/audio/Library;isCurrentDeviceDisconnected()Z"))
    private boolean cld$disconnected(Library lib) {
        if (cld$VANILLA) return lib.isCurrentDeviceDisconnected();
        cld$engine = this;
        if (cld$thread == null) {
            cld$thread = new Thread(SoundEngineMixin::cld$watch, "cld_perf-audio");
            cld$thread.setDaemon(true);
            cld$thread.start();
        }
        if (!cld$lost) return false;
        cld$lost = false;
        return true;
    }

    @Unique
    private static void cld$watch() {
        while (true) {
            try {
                Thread.sleep(1000);
                SoundEngineMixin e = cld$engine;
                if (e != null && e.loaded && !cld$lost && e.library.isCurrentDeviceDisconnected()) cld$lost = true;
            } catch (InterruptedException ex) {
                return;
            } catch (Throwable ignored) {
                // устройство как раз пересоздаётся: спросим через секунду
            }
        }
    }
}
