package dev.cld.kingdoms.client;

import dev.cld.kingdoms.net.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

// Меню приказов дружине (ответ 96): за мной, стоять, охранять место, распустить.
public final class SquadScreen extends Screen {
    public SquadScreen() {
        super(Component.translatable("cld_kingdoms.squad.title"));
    }

    @Override
    protected void init() {
        int w = 150, x = (width - w) / 2, y = height / 2 - 40;
        for (int i = 0; i < 4; i++) {
            int order = i;
            addRenderableWidget(Button.builder(Component.translatable("cld_kingdoms.squad.button." + i), b -> {
                PacketDistributor.sendToServer(new Net.SquadOrder(order));
                onClose();
            }).bounds(x, y + i * 22, w, 20).build()).active = KingdomsClient.realm.squad() > 0;
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        g.drawCenteredString(font, title, width / 2, height / 2 - 70, 0xFFC8A040);
        Component line = KingdomsClient.realm.squadMax() == 0 ? Component.translatable("cld_kingdoms.squad.none")
                : Component.translatable("cld_kingdoms.squad.count", KingdomsClient.realm.squad(), KingdomsClient.realm.squadMax());
        g.drawCenteredString(font, line, width / 2, height / 2 - 56, 0xE0E0E0);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (KingdomsClient.SQUAD_KEY.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
