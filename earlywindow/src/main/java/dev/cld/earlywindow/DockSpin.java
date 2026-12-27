package dev.cld.earlywindow;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicReference;

// Вращающийся уроборос в Dock, пока идёт загрузка (только macOS).
// Кадр рисуется в потоке экрана загрузки, а ставится в главном потоке: в periodicTick
// до передачи окна игре и сразу, если кадр рисуется уже в главном потоке (оверлей NeoForge).
// Выключается строкой dockIcon=false в config/cld_menu.properties.
final class DockSpin {
    static final int SIZE = 256;
    static final long STEP = 100_000_000L; // 10 кадров в секунду
    static final double SPEED = 0.6; // радиан в секунду, как на экране загрузки

    private static Thread main;
    private static long start, last;
    private static final AtomicReference<byte[]> pending = new AtomicReference<>();

    private DockSpin() {}

    static boolean begin() {
        if (!MacDock.MAC || !enabled()) return false;
        main = Thread.currentThread();
        start = System.nanoTime();
        // cld_menu видит, что вращение ведёт экран загрузки, и не мешает
        System.setProperty("cld.earlywindow.dock", "1");
        MacDock.set(DockArt.png(DockArt.ouroboros(SIZE, 0), SIZE));
        return true;
    }

    // из отрисовки уробороса
    static void frame() {
        if (main == null) return;
        long now = System.nanoTime();
        if (now - last < STEP) return;
        last = now;
        try {
            byte[] png = DockArt.png(DockArt.ouroboros(SIZE, (now - start) / 1e9 * SPEED), SIZE);
            if (Thread.currentThread() == main) MacDock.set(png);
            else pending.set(png);
        } catch (Throwable t) {
            main = null;
        }
    }

    // из periodicTick, главный поток
    static void pump() {
        byte[] png = pending.getAndSet(null);
        if (png != null) MacDock.set(png);
    }

    private static boolean enabled() {
        Path file = Path.of("config", "cld_menu.properties");
        try {
            file = net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve("cld_menu.properties");
        } catch (Throwable ignored) {}
        if (!Files.isRegularFile(file)) return true;
        Properties p = new Properties();
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            p.load(in);
        } catch (Exception e) {
            return true;
        }
        return !"false".equalsIgnoreCase(p.getProperty("dockIcon", "true").trim());
    }
}
