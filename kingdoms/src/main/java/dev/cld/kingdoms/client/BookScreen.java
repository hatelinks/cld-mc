package dev.cld.kingdoms.client;

import dev.cld.kingdoms.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

// Окно книги квестов: игрок выбирает, смотреть квесты сборки или дела королевств.
// Слева сводка по королевствам, справа список, как в книге на пергаменте.
public final class BookScreen extends Screen {
    private static final int EDGE = 0xFF4A3A26, PAPER = 0xFFEFDDA8, PAGE = 0xFFF8EBC2, ROW = 0xFFE9D7A2, HOT = 0xFFFFF6D8, INK = 0x3A2A18, DIM = 0x8A7A5C;
    private static final String[] ROWS = {"pack", "quests", "rep", "rank", "story", "realm", "close"};
    private int x0, y0, w, h, mid;

    public BookScreen() { super(Component.translatable("cld_kingdoms.book.title")); }

    @Override
    protected void init() {
        w = Math.min(width - 16, 420);
        h = Math.min(height - 16, 230);
        x0 = (width - w) / 2;
        y0 = (height - h) / 2;
        mid = x0 + w * 3 / 8;
    }

    private int rowY(int i) { return y0 + 34 + i * 13; }

    private int rowAt(double mx, double my) {
        if (mx < mid + 6 || mx > x0 + w - 6) return -1;
        for (int i = 0; i < ROWS.length; i++) if (my >= rowY(i) && my < rowY(i) + 12) return i;
        return -1;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, 0x90000000);
        g.fill(x0 - 2, y0 - 2, x0 + w + 2, y0 + h + 2, EDGE);
        g.fill(x0, y0, x0 + w, y0 + h, PAPER);
        g.fill(x0 + 4, y0 + 16, mid - 2, y0 + h - 18, PAGE);
        g.fill(mid + 2, y0 + 16, x0 + w - 4, y0 + h - 18, PAGE);
        g.fill(x0 + 4, y0 + h - 15, x0 + w - 4, y0 + h - 3, PAGE);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        Net.Journal j = KingdomsClient.journal;
        g.drawString(font, title, x0 + (w - font.width(title)) / 2, y0 + 4, INK, false);
        // слева сводка
        int lw = mid - x0 - 14;
        List<FormattedCharSequence> left = new ArrayList<>();
        left.addAll(font.split(Component.translatable("cld_kingdoms.book.overview"), lw));
        left.addAll(font.split(Component.translatable("cld_kingdoms.book.honor", j.honor()), lw));
        left.addAll(font.split(Component.translatable("cld_kingdoms.book.tasks", j.quests().size(), j.max()), lw));
        for (Net.JournalQuest q : j.quests()) {
            int have = KingdomsClient.have(q);
            left.addAll(font.split(Component.literal((have >= q.need() ? " \u2714 " : " \u2718 ")).append(q.text()).append(" " + have + "/" + q.need()), lw));
        }
        for (Net.JournalRank r : j.ranks()) {
            left.addAll(font.split(Component.literal(r.kingdom() + ":"), lw));
            left.addAll(font.split(Component.literal(" ").append(Component.translatable("cld_kingdoms.rank." + r.rank())), lw));
        }
        int max = (h - 40) / 10;
        for (int i = 0; i < left.size() && i < max; i++) g.drawString(font, left.get(i), x0 + 8, y0 + 20 + i * 10, INK, false);
        // справа выбор
        g.drawString(font, Component.translatable("cld_kingdoms.book.ask"), mid + 6, y0 + 20, INK, false);
        int hot = rowAt(mx, my);
        for (int i = 0; i < ROWS.length; i++) {
            g.fill(mid + 6, rowY(i), x0 + w - 8, rowY(i) + 12, i == hot ? HOT : ROW);
            g.drawString(font, Component.translatable("cld_kingdoms.book.row." + ROWS[i]), mid + 10, rowY(i) + 2, INK, false);
        }
        g.drawString(font, Component.translatable("cld_kingdoms.book.row.close"), x0 + 8, y0 + h - 13, DIM, false);
        Minecraft mc = Minecraft.getInstance();
        int em = 0;
        if (mc.player != null) for (var st : mc.player.getInventory().items) if (st.is(Items.EMERALD)) em += st.getCount();
        Component money = Component.translatable("cld_kingdoms.book.emeralds", em);
        g.drawString(font, money, x0 + w - 8 - font.width(money), y0 + h - 13, INK, false);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int i = rowAt(mx, my);
        if (i < 0) {
            if (my >= y0 + h - 15 && mx >= x0 + 4 && mx < x0 + 80) onClose();
            return super.mouseClicked(mx, my, button);
        }
        Minecraft mc = Minecraft.getInstance();
        if (i == 0) {
            onClose();
            KingdomsClient.openPackQuests();
        } else if (i == ROWS.length - 1) {
            onClose();
        } else {
            mc.setScreen(new JournalScreen(i - 1));
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
