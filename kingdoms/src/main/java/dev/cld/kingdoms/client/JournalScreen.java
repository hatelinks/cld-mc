package dev.cld.kingdoms.client;

import dev.cld.kingdoms.net.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

// Журнал: взятые задания с ходом и наградой, отношение поселений, честь. Открывается клавишей (по умолчанию N).
public final class JournalScreen extends Screen {
    private int boxX, boxY, boxW, boxH;
    private int scroll;
    // вкладка: 0 задания, 1 отношение
    private int tab;

    public JournalScreen() {
        super(Component.translatable("cld_kingdoms.journal.title"));
    }

    // сразу на нужной вкладке (из книги квестов)
    public JournalScreen(int tab) {
        this();
        this.tab = tab;
    }

    @Override
    protected void init() {
        boxW = Math.min(width - 16, 360);
        boxH = Math.min(height - 12, 240);
        boxX = (width - boxW) / 2;
        boxY = (height - boxH) / 2;
        int bw = (boxW - 28) / 5;
        addRenderableWidget(Button.builder(Component.translatable("cld_kingdoms.journal.tab.quests"), b -> {
            tab = 0;
            scroll = 0;
            rebuildWidgets();
        }).bounds(boxX + 6, boxY + 18, bw, 16).build()).active = tab != 0;
        addRenderableWidget(Button.builder(Component.translatable("cld_kingdoms.journal.tab.rep"), b -> {
            tab = 1;
            scroll = 0;
            rebuildWidgets();
        }).bounds(boxX + 10 + bw, boxY + 18, bw, 16).build()).active = tab != 1;
        addRenderableWidget(Button.builder(Component.translatable("cld_kingdoms.journal.tab.rank"), b -> {
            tab = 2;
            scroll = 0;
            rebuildWidgets();
        }).bounds(boxX + 14 + bw * 2, boxY + 18, bw, 16).build()).active = tab != 2;
        addRenderableWidget(Button.builder(Component.translatable("cld_kingdoms.journal.tab.story"), b -> {
            tab = 3;
            scroll = 0;
            rebuildWidgets();
        }).bounds(boxX + 18 + bw * 3, boxY + 18, bw, 16).build()).active = tab != 3;
        addRenderableWidget(Button.builder(Component.translatable("cld_kingdoms.journal.tab.realm"), b -> {
            tab = 4;
            scroll = 0;
            rebuildWidgets();
        }).bounds(boxX + 22 + bw * 4, boxY + 18, bw, 16).build()).active = tab != 4;
        if (tab == 0) {
            List<Net.JournalQuest> qs = KingdomsClient.journal.quests();
            int y = boxY + 40 - scroll * ROW;
            for (Net.JournalQuest q : qs) {
                if (y >= boxY + 40 && y + ROW <= boxY + boxH - 4) {
                    addRenderableWidget(Button.builder(Component.literal("x"), b -> PacketDistributor.sendToServer(new Net.QuestDrop(q.id())))
                            .bounds(boxX + boxW - 22, y + 2, 14, 14)
                            .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("cld_kingdoms.journal.drop"))).build());
                }
                y += ROW;
            }
        }
    }

    private static final int ROW = 44;

    // журнал обновился на сервере, пока окно открыто
    public void refresh() { rebuildWidgets(); }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        g.fill(boxX, boxY, boxX + boxW, boxY + boxH, 0xD0101014);
        g.fill(boxX, boxY, boxX + boxW, boxY + 1, 0xFFC8A040);
        g.fill(boxX, boxY + boxH - 1, boxX + boxW, boxY + boxH, 0xFFC8A040);
        g.fill(boxX, boxY, boxX + 1, boxY + boxH, 0xFFC8A040);
        g.fill(boxX + boxW - 1, boxY, boxX + boxW, boxY + boxH, 0xFFC8A040);
        // полоска прокрутки, когда строк больше, чем влезает
        int rows = rows(), visible = visible();
        if (rows > visible) {
            int top = boxY + 40, h = boxH - 46;
            int bar = Math.max(10, h * visible / rows);
            int at = top + (h - bar) * scroll / Math.max(1, rows - visible);
            g.fill(boxX + boxW - 5, top, boxX + boxW - 3, top + h, 0x60FFFFFF);
            g.fill(boxX + boxW - 5, at, boxX + boxW - 3, at + bar, 0xFFC8A040);
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        Net.Journal j = KingdomsClient.journal;
        g.drawString(font, title, boxX + 8, boxY + 6, 0xFFE0B0);
        Component honor = Component.translatable("cld_kingdoms.journal.honor", j.honor());
        g.drawString(font, honor, boxX + boxW - 8 - font.width(honor), boxY + 6, j.honor() < 0 ? 0xE06060 : 0xA0D0A0);
        int top = boxY + 40, bottom = boxY + boxH - 4;
        if (tab == 0) {
            if (j.quests().isEmpty()) {
                int y = top;
                for (FormattedCharSequence l : font.split(Component.translatable("cld_kingdoms.journal.empty", j.max()), boxW - 16)) {
                    g.drawString(font, l, boxX + 8, y, 0xC0C0C0);
                    y += 10;
                }
                return;
            }
            int y = top - scroll * ROW;
            for (Net.JournalQuest q : j.quests()) {
                if (y >= top && y + ROW <= bottom) {
                    List<FormattedCharSequence> lines = font.split(q.text(), boxW - 40);
                    for (int i = 0; i < Math.min(2, lines.size()); i++) g.drawString(font, lines.get(i), boxX + 8, y + i * 10, 0xFFFFFF);
                    int have = KingdomsClient.have(q);
                    boolean done = have >= q.need();
                    Component line = Component.translatable(done ? "cld_kingdoms.journal.ready" : "cld_kingdoms.journal.progress", have, q.need(), q.giver());
                    g.drawString(font, line, boxX + 8, y + 21, done ? 0x80E080 : 0xC8A040);
                    g.drawString(font, Component.translatable("cld_kingdoms.journal.reward", q.emeralds(), q.rep(), q.x(), q.z()), boxX + 8, y + 31, 0x909090);
                }
                y += ROW;
            }
        } else if (tab == 3 || tab == 4) {
            List<FormattedCharSequence> all = tab == 3 ? storyLines() : realmLines();
            int y = top;
            for (int i = scroll; i < all.size() && y + 10 <= bottom; i++) {
                g.drawString(font, all.get(i), boxX + 8, y, 0xE0D8C0);
                y += 10;
            }
        } else if (tab == 2) {
            if (j.ranks().isEmpty()) {
                int y = top;
                for (FormattedCharSequence l : font.split(Component.translatable("cld_kingdoms.journal.no_rank"), boxW - 16)) {
                    g.drawString(font, l, boxX + 8, y, 0xC0C0C0);
                    y += 10;
                }
                return;
            }
            int y = top - scroll * 44;
            for (Net.JournalRank r : j.ranks()) {
                if (y >= top && y + 44 <= bottom) {
                    g.drawString(font, r.kingdom(), boxX + 8, y, 0xFFFFFF);
                    g.drawString(font, Component.translatable("cld_kingdoms.journal.rank", Component.translatable("cld_kingdoms.rank." + r.rank())), boxX + 8, y + 10, 0xC8A040);
                    boolean ready = !r.top() && r.rep() >= r.needRep() && r.done() >= r.needDone();
                    Component hint = r.top() ? Component.translatable("cld_kingdoms.journal.rank_top")
                            : ready ? Component.translatable("cld_kingdoms.journal.rank_ready", r.capital())
                            : Component.translatable("cld_kingdoms.journal.rank_next", Component.translatable("cld_kingdoms.rank." + (r.rank() + 1)), r.rep(), r.needRep(), r.done(), r.needDone());
                    int yy = y + 20;
                    for (FormattedCharSequence l : font.split(hint, boxW - 16)) {
                        if (yy > y + 32) break;
                        g.drawString(font, l, boxX + 8, yy, ready ? 0x80E080 : 0x909090);
                        yy += 10;
                    }
                }
                y += 44;
            }
        } else {
            if (j.reps().isEmpty()) {
                g.drawString(font, Component.translatable("cld_kingdoms.journal.no_rep"), boxX + 8, top, 0xC0C0C0);
                return;
            }
            int y = top - scroll * 22;
            for (Net.JournalRep r : j.reps()) {
                if (y >= top && y + 22 <= bottom) {
                    g.drawString(font, r.site() + ", " + r.kingdom(), boxX + 8, y, 0xFFFFFF);
                    Component lvl = Component.translatable("cld_kingdoms.rep.level." + r.level());
                    g.drawString(font, Component.translatable("cld_kingdoms.journal.rep", lvl, r.rep()), boxX + 8, y + 10, r.rep() < 0 ? 0xE06060 : 0xC8A040);
                }
                y += 22;
            }
        }
    }

    // хроника строками по ширине окна, между записями пустая строка
    private List<FormattedCharSequence> storyLines() {
        List<FormattedCharSequence> all = new java.util.ArrayList<>();
        List<Component> story = KingdomsClient.journal.story();
        if (story.isEmpty()) return font.split(Component.translatable("cld_kingdoms.journal.no_story"), boxW - 20);
        for (Component c : story) {
            all.addAll(font.split(c, boxW - 20));
            all.add(FormattedCharSequence.EMPTY);
        }
        return all;
    }

    private List<FormattedCharSequence> realmLines() {
        List<FormattedCharSequence> all = new java.util.ArrayList<>();
        List<Component> lines = KingdomsClient.realm.lines();
        if (lines.isEmpty()) return font.split(Component.translatable("cld_kingdoms.journal.no_realm"), boxW - 20);
        for (Component c : lines) {
            if (c.getString().isEmpty()) all.add(FormattedCharSequence.EMPTY);
            else all.addAll(font.split(c, boxW - 20));
        }
        return all;
    }

    private int rows() {
        if (tab == 3) return storyLines().size();
        if (tab == 4) return realmLines().size();
        return tab == 0 ? KingdomsClient.journal.quests().size() : tab == 1 ? KingdomsClient.journal.reps().size() : KingdomsClient.journal.ranks().size();
    }

    private int visible() {
        if (tab >= 3) return Math.max(1, (boxH - 46) / 10);
        return Math.max(1, (boxH - 44) / (tab == 1 ? 22 : ROW));
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        int rows = rows(), visible = visible();
        scroll = Math.max(0, Math.min(Math.max(0, rows - visible), scroll - (int) Math.signum(dy)));
        rebuildWidgets();
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (KingdomsClient.JOURNAL_KEY.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
