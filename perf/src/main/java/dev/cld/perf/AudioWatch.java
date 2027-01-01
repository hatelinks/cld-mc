package dev.cld.perf;

import com.mojang.blaze3d.audio.Library;

// Проверка, не отключилось ли звуковое устройство, в своём потоке раз в секунду (см. SoundEngineMixin).
// Состояние здесь, а не в миксине: поля и лямбды миксина сливаются в SoundEngine и ломают загрузку.
public final class AudioWatch {
    public static final boolean VANILLA = Boolean.getBoolean("cld_perf.vanillaAudioCheck");
    private static volatile Library lib;
    private static volatile boolean loaded, lost;
    private static Thread thread;

    private AudioWatch() {}

    // зовётся из тика звука вместо Library.isCurrentDeviceDisconnected
    public static boolean disconnected(Library l, boolean isLoaded) {
        if (VANILLA) return l.isCurrentDeviceDisconnected();
        lib = l;
        loaded = isLoaded;
        if (thread == null) {
            thread = new Thread(AudioWatch::watch, "cld_perf-audio");
            thread.setDaemon(true);
            thread.start();
        }
        if (!lost) return false;
        lost = false;
        return true;
    }

    private static void watch() {
        while (true) {
            try {
                Thread.sleep(1000);
                Library l = lib;
                if (l != null && loaded && !lost && l.isCurrentDeviceDisconnected()) lost = true;
            } catch (InterruptedException e) {
                return;
            } catch (Throwable ignored) {
                // устройство как раз пересоздаётся: спросим через секунду
            }
        }
    }
}
