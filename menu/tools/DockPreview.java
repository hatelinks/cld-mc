import dev.cld.menu.dock.DockArt;
import java.nio.file.Files;
import java.nio.file.Path;

// Рисует иконки Dock в PNG: java -cp out DockPreview папка
public class DockPreview {
    public static void main(String[] a) throws Exception {
        Path dir = Path.of(a.length > 0 ? a[0] : "dock");
        Files.createDirectories(dir);
        for (int n : new int[] {1024, 512, 256}) {
            Files.write(dir.resolve("tc_" + n + ".png"), DockArt.png(DockArt.logo(n, false), n));
            Files.write(dir.resolve("tc_block_" + n + ".png"), DockArt.png(DockArt.logo(n, true), n));
        }
        Files.write(dir.resolve("ouroboros_1024.png"), DockArt.png(DockArt.ouroboros(1024, 0), 1024));
        // кадры вращения, как в Dock: 10 в секунду
        for (int i = 0; i < 105; i++)
            Files.write(dir.resolve(String.format("frame_%03d.png", i)), DockArt.png(DockArt.ouroboros(256, i * 0.06), 256));
    }
}
