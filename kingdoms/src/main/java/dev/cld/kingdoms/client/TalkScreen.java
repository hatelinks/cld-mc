package dev.cld.kingdoms.client;

import dev.cld.kingdoms.net.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

// Окно разговора: сверху имя и занятие, под ним реплика, внизу темы кнопками.
public final class TalkScreen extends Screen {
    final int entity;
    private Net.TalkOpen data;
    private List<FormattedCharSequence> lines = List.of();
    private int boxX, boxY, boxW, boxH, textH;
    private int scroll;

    public TalkScreen(Net.TalkOpen data) {
        super(data.name());
        this.entity = data.entity();
        this.data = data;
    }

    public void update(Net.TalkOpen p) {
        this.data = p;
        this.scroll = 0;
        rebuildWidgets();
    }

    @Override
    protected void init() {
        int n = data.topics().size() + 1;
        // когда тем много, окно шире и выше, кнопки в три столбца: иначе тексту не остаётся места
        boolean many = n > 6;
        boxW = Math.min(width - 16, many ? 440 : 340);
        boxX = (width - boxW) / 2;
        // на узком экране кнопки в один столбец
        int cols = many && boxW >= 380 ? 3 : boxW >= 240 ? 2 : 1;
        int rows = (n + cols - 1) / cols;
        int bh = height < 220 || many ? 16 : 20;
        int buttonsH = rows * (bh + 2);
        boxH = many ? height - 12 : Math.min(height - 12, Math.max(120, height * 3 / 4));
        boxY = (height - boxH) / 2;
        textH = boxH - 30 - buttonsH - 6;
        lines = font.split(data.text(), boxW - 16);
        int bw = (boxW - 12 - (cols - 1) * 4) / cols;
        int by = boxY + boxH - buttonsH - 4;
        for (int i = 0; i < n; i++) {
            boolean bye = i == n - 1;
            String topic = bye ? "bye" : data.topics().get(i);
            Component label = topic.equals("pay") ? Component.translatable("cld_kingdoms.talk.topic.pay", data.debt())
                    : Component.translatable("cld_kingdoms.talk.topic." + topic);
            int x = boxX + 6 + (i % cols) * (bw + 4), y = by + (i / cols) * (bh + 2);
            addRenderableWidget(Button.builder(label, b -> {
                if (bye) onClose();
                else PacketDistributor.sendToServer(new Net.TalkAsk(entity, topic));
            }).bounds(x, y, bw, bh).build());
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        g.fill(boxX, boxY, boxX + boxW, boxY + boxH, 0xD0101014);
        g.fill(boxX, boxY, boxX + boxW, boxY + 1, 0xFFC8A040);
        g.fill(boxX, boxY + boxH - 1, boxX + boxW, boxY + boxH, 0xFFC8A040);
        g.fill(boxX, boxY, boxX + 1, boxY + boxH, 0xFFC8A040);
        g.fill(boxX + boxW - 1, boxY, boxX + boxW, boxY + boxH, 0xFFC8A040);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        g.drawString(font, data.name(), boxX + 8, boxY + 6, 0xFFE0B0);
        g.drawString(font, data.job(), boxX + 8, boxY + 17, 0xA0A0A0);
        int top = boxY + 30;
        int visible = Math.max(1, textH / 10);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, lines.size() - visible)));
        for (int i = 0; i < visible && i + scroll < lines.size(); i++) {
            g.drawString(font, lines.get(i + scroll), boxX + 8, top + i * 10, 0xFFFFFF);
        }
        if (lines.size() > visible) {
            g.drawString(font, scroll + visible < lines.size() ? "v" : "^", boxX + boxW - 12, top + (visible - 1) * 10, 0xC8A040);
        }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        scroll -= (int) Math.signum(dy);
        return true;
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
