package dev.cld.menu.dock;

import com.mojang.blaze3d.platform.IconSet;
import com.mojang.blaze3d.platform.MacosUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;

// Иконка игры в Dock на macOS: пока что-то грузится (запуск, загрузка и сохранение мира) крутится уроборос,
// в остальное время логотип TC (с блоком травы в углу или только буквы). Во время первой загрузки уроборос крутит cld_earlywindow, если он стоит.
public final class DockIcon {
    private enum State { NONE, SPIN, LOGO }

    private static final long STEP = 100_000_000L;
    private static final long T0 = System.nanoTime();
    // считаем, что иконку уже взяли (экран загрузки или миксин), тогда выключение вернёт обычную
    private static State state = State.SPIN;
    private static long last;
    private static byte[] logo;
    private static Boolean enabled;
    private static boolean block = true;

    private DockIcon() {}

    public static boolean active() {
        return MacDock.MAC && enabled();
    }

    // setIcon зовётся раньше конструктора мода, поэтому файл читаем сами
    private static boolean enabled() {
        if (enabled == null) {
            enabled = true;
            try {
                java.util.Properties p = new java.util.Properties();
                java.nio.file.Path f = net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve("cld_menu.properties");
                if (java.nio.file.Files.isRegularFile(f)) {
                    try (var in = java.nio.file.Files.newBufferedReader(f, java.nio.charset.StandardCharsets.UTF_8)) {
                        p.load(in);
                    }
                    enabled = !"false".equalsIgnoreCase(p.getProperty("dockIcon", "true").trim());
                    block = !"letters".equalsIgnoreCase(p.getProperty("dockLogo", "block").trim());
                }
            } catch (Exception ignored) {}
        }
        return enabled;
    }

    public static void setEnabled(boolean on, boolean withBlock) {
        enabled = on;
        if (block != withBlock) {
            block = withBlock;
            logo = null;
            if (state == State.LOGO) state = State.SPIN;
        }
    }

    // каждый кадр, главный поток
    public static void frame() {
        if (!MacDock.MAC) return;
        Minecraft mc = Minecraft.getInstance();
        if (!enabled()) {
            if (state != State.NONE) {
                state = State.NONE;
                restoreVanilla(mc);
            }
            return;
        }
        if (loading(mc)) {
            if (earlyOwns(mc)) {
                state = State.SPIN;
                return;
            }
            long now = System.nanoTime();
            if (state == State.SPIN && now - last < STEP) return;
            last = now;
            state = State.SPIN;
            MacDock.set(DockArt.png(DockArt.ouroboros(256, (now - T0) / 1e9 * 0.6), 256));
        } else if (state != State.LOGO) {
            state = State.LOGO;
            if (logo == null) logo = DockArt.png(DockArt.logo(512, block), 512);
            MacDock.set(logo);
        }
    }

    private static boolean loading(Minecraft mc) {
        if (mc.getOverlay() != null) return true;
        Screen s = mc.screen;
        return s instanceof LevelLoadingScreen || s instanceof ReceivingLevelScreen || s instanceof ConnectScreen
                || s instanceof ProgressScreen || s instanceof GenericMessageScreen;
    }

    // экран загрузки NeoForge рисует элементы cld_earlywindow, он и крутит иконку
    private static boolean earlyOwns(Minecraft mc) {
        return System.getProperty("cld.earlywindow.dock") != null && mc.getOverlay() != null
                && mc.getOverlay().getClass().getName().endsWith("NeoForgeLoadingOverlay");
    }

    private static void restoreVanilla(Minecraft mc) {
        try {
            MacosUtil.loadIcon(IconSet.RELEASE.getMacIcon(mc.getVanillaPackResources()));
        } catch (Throwable t) {
            MacDock.set(null);
        }
    }
}
