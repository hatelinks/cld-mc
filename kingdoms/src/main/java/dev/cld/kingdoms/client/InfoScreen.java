package dev.cld.kingdoms.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

// Окно со сводкой на пергаменте: заголовок и строки, колесо листает. Сейчас это окно поселения.
public final class InfoScreen extends Screen {
    private static final int EDGE = 0xFF4A3A26, PAPER = 0xFFEFDDA8, PAGE = 0xFFF8EBC2, INK = 0x3A2A18, DIM = 0x8A7A5C;
    private final List<Component> lines;
    private final Screen back;
    private int x0, y0, w, h, scroll;

    public InfoScreen(Component title, List<Component> lines, Screen back) {
        super(title);
        this.lines = lines;
        this.back = back;
    }

    @Override
    protected void init() {
        w = Math.min(width - 16, 300);
        h = Math.min(height - 16, 200);
        x0 = (width - w) / 2;
        y0 = (height - h) / 2;
    }

    private List<FormattedCharSequence> rows() {
        List<FormattedCharSequence> all = new ArrayList<>();
        for (Component c : lines) {
            if (c.getString().isEmpty()) all.add(FormattedCharSequence.EMPTY);
            else all.addAll(font.split(c, w - 24));
        }
        return all;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, 0x90000000);
        g.fill(x0 - 2, y0 - 2, x0 + w + 2, y0 + h + 2, EDGE);
        g.fill(x0, y0, x0 + w, y0 + h, PAPER);
        g.fill(x0 + 4, y0 + 18, x0 + w - 4, y0 + h - 16, PAGE);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        g.drawString(font, title, x0 + (w - font.width(title)) / 2, y0 + 6, INK, false);
        List<FormattedCharSequence> all = rows();
        int y = y0 + 24, bottom = y0 + h - 18;
        for (int i = scroll; i < all.size() && y + 10 <= bottom; i++) {
            g.drawString(font, all.get(i), x0 + 12, y, INK, false);
            y += 10;
        }
        Component hint = Component.translatable("cld_kingdoms.almanac.site.close");
        g.drawString(font, hint, x0 + (w - font.width(hint)) / 2, y0 + h - 12, DIM, false);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        int visible = Math.max(1, (h - 42) / 10);
        scroll = Math.max(0, Math.min(Math.max(0, rows().size() - visible), scroll - (int) Math.signum(dy)));
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        onClose();
        return true;
    }

    @Override
    public void onClose() { minecraft.setScreen(back); }

    @Override
    public boolean isPauseScreen() { return false; }
}
