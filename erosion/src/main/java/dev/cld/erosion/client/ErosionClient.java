package dev.cld.erosion.client;

import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// Экран настроек NeoForge, его же открывает общий экран TC Моды.
public final class ErosionClient {
    private ErosionClient() {}

    public static void init(ModContainer c) {
        c.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
