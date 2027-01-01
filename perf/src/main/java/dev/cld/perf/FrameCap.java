package dev.cld.perf;

import net.minecraft.client.Minecraft;

// Лишние кадры только греют: экран MacBook Air 60 Гц, а лимит в настройках 90, треть кадров никто не видит.
// Поэтому лимит не выше частоты экрана, а в меню паузы 30 кадров (мир за меню стоит).
// Выключить: -Dcld_perf.screenCap=false, -Dcld_perf.pauseFps=0. Безлимит (260 и больше) игра сюда не передаёт.
public final class FrameCap {
    static final boolean SCREEN = !"false".equals(System.getProperty("cld_perf.screenCap"));
    static final int PAUSE = Integer.getInteger("cld_perf.pauseFps", 30);
    private static int refresh;
    private static long checked;

    private FrameCap() {}

    public static int cap(int fps) {
        Minecraft mc = Minecraft.getInstance();
        if (SCREEN) {
            // монитор может смениться (внешний экран), поэтому раз в 5 секунд спрашиваем заново
            long now = System.nanoTime();
            if (now - checked > 5_000_000_000L) {
                checked = now;
                try { refresh = mc.getWindow().getRefreshRate(); } catch (Throwable e) { refresh = 0; }
            }
            if (refresh >= 30 && fps > refresh) fps = refresh;
        }
        if (PAUSE > 0 && fps > PAUSE && mc.level != null && mc.screen != null && mc.screen.isPauseScreen()) fps = PAUSE;
        return Math.max(1, fps);
    }
}
