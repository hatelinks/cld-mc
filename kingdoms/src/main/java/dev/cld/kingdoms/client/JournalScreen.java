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
        boxH = Math.min(height - 12, 258);
        boxX = (width - boxW) / 2;
        boxY = (height - boxH) / 2;
        int bw = (boxW - 28) / 5;
        // девять вкладок в два ряда: дела игрока сверху, сведения о мире снизу
        for (int i = 0; i < TABS.length; i++) {
            int t = i;
            int col = i % 5, row = i / 5;
            addRenderableWidget(Button.builder(Component.translatable("cld_kingdoms.journal.tab." + TABS[i]), b -> {
                tab = t;
                scroll = 0;
                rebuildWidgets();
            }).bounds(boxX + 6 + col * (bw + 4), boxY + 18 + row * 18, bw, 16).build()).active = tab != t;
        }
        if (tab == 0) {
            List<Net.JournalQuest> qs = KingdomsClient.journal.quests();
            int y = boxY + TOP - scroll * ROW;
            for (Net.JournalQuest q : qs) {
                if (y >= boxY + TOP && y + ROW <= boxY + boxH - 4) {
                    addRenderableWidget(Button.builder(Component.literal("x"), b -> PacketDistributor.sendToServer(new Net.QuestDrop(q.id())))
                            .bounds(boxX + boxW - 22, y + 2, 14, 14)
                            .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("cld_kingdoms.journal.drop"))).build());
                }
                y += ROW;
            }
        }
    }

    private static final int ROW = 44, TOP = 58;
    private static final String[] TABS = {"quests", "rep", "rank", "story", "realm", "people", "rumors", "calendar", "map"};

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
            int top = boxY + TOP, h = boxH - TOP - 6;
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
        int top = boxY + TOP, bottom = boxY + boxH - 4;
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
        } else if (tab == 8) {
            drawMap(g, mx, my);
        } else if (tab >= 3) {
            List<FormattedCharSequence> all = lines();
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

    // текстовые вкладки: хроника, державы, люди, слухи, календарь
    private List<FormattedCharSequence> lines() {
        if (tab == 3) return storyLines();
        if (tab == 4) return realmLines();
        List<Component> src = tab == 5 ? KingdomsClient.almanac.people() : tab == 6 ? KingdomsClient.almanac.rumors() : KingdomsClient.almanac.calendar();
        if (src.isEmpty()) return font.split(Component.translatable("cld_kingdoms.journal.no_realm"), boxW - 20);
        List<FormattedCharSequence> all = new java.util.ArrayList<>();
        for (Component c : src) {
            if (c.getString().isEmpty()) all.add(FormattedCharSequence.EMPTY);
            else all.addAll(font.split(c, boxW - 20));
        }
        return all;
    }

    // цвет державы на карте: по месту имени в общем списке, шаг золотого угла, соседние цвета не сливаются
    private static int tint(List<String> names, String kingdom) {
        int i = Math.max(0, names.indexOf(kingdom));
        float hue = (i * 137.5f % 360f) / 360f;
        return 0xFF000000 | java.awt.Color.HSBtoRGB(hue, i % 2 == 0 ? 0.6f : 0.45f, i % 3 == 0 ? 0.9f : 0.7f) & 0xFFFFFF;
    }

    private int mapX0, mapZ0, mapPx, mapPy, mapW, mapH;
    private double mapScale;

    // политическая карта: каждая клетка красится в цвет державы ближайшего открытого поселения
    private void drawMap(GuiGraphics g, int mx, int my) {
        List<Net.MapSite> sites = new java.util.ArrayList<>();
        for (Net.MapSite s : KingdomsClient.map.sites()) if (s.type() < 16) sites.add(s);
        mapPx = boxX + 8;
        mapPy = boxY + TOP;
        mapW = boxW - 16;
        mapH = boxH - TOP - 18;
        g.fill(mapPx - 1, mapPy - 1, mapPx + mapW + 1, mapPy + mapH + 1, 0xFFC8A040);
        g.fill(mapPx, mapPy, mapPx + mapW, mapPy + mapH, 0xFF20242C);
        if (sites.isEmpty()) {
            g.drawString(font, Component.translatable("cld_kingdoms.journal.no_realm"), mapPx + 4, mapPy + 4, 0xC0C0C0);
            return;
        }
        List<String> names = new java.util.ArrayList<>();
        for (Net.MapSite s : sites) if (!names.contains(s.kingdom())) names.add(s.kingdom());
        java.util.Collections.sort(names);
        var me = net.minecraft.client.Minecraft.getInstance().player;
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        for (Net.MapSite s : sites) {
            minX = Math.min(minX, s.x()); maxX = Math.max(maxX, s.x());
            minZ = Math.min(minZ, s.z()); maxZ = Math.max(maxZ, s.z());
        }
        if (me != null) {
            minX = Math.min(minX, (int) me.getX()); maxX = Math.max(maxX, (int) me.getX());
            minZ = Math.min(minZ, (int) me.getZ()); maxZ = Math.max(maxZ, (int) me.getZ());
        }
        int pad = 900;
        minX -= pad; maxX += pad; minZ -= pad; maxZ += pad;
        mapScale = Math.max((maxX - minX) / (double) mapW, (maxZ - minZ) / (double) mapH);
        mapX0 = (minX + maxX) / 2 - (int) (mapW * mapScale / 2);
        mapZ0 = (minZ + maxZ) / 2 - (int) (mapH * mapScale / 2);
        int cell = 4;
        double reach = 1600;
        for (int py = 0; py < mapH; py += cell) {
            for (int px = 0; px < mapW; px += cell) {
                double wx = mapX0 + (px + cell / 2.0) * mapScale, wz = mapZ0 + (py + cell / 2.0) * mapScale;
                Net.MapSite best = null;
                double bd = reach * reach;
                for (Net.MapSite s : sites) {
                    if (s.type() == 4) continue;
                    double d = (s.x() - wx) * (s.x() - wx) + (s.z() - wz) * (s.z() - wz);
                    if (d < bd) { bd = d; best = s; }
                }
                if (best != null) g.fill(mapPx + px, mapPy + py, Math.min(mapPx + mapW, mapPx + px + cell), Math.min(mapPy + mapH, mapPy + py + cell), tint(names, best.kingdom()) & 0x90FFFFFF);
            }
        }
        Net.MapSite hot = null;
        for (Net.MapSite s : sites) {
            int sx = mapPx + (int) ((s.x() - mapX0) / mapScale), sy = mapPy + (int) ((s.z() - mapZ0) / mapScale);
            int r = s.type() == 0 ? 3 : 2;
            g.fill(sx - r - 1, sy - r - 1, sx + r + 1, sy + r + 1, 0xFF101014);
            g.fill(sx - r, sy - r, sx + r, sy + r, s.type() == 4 ? 0xFF808080 : s.type() == 0 ? 0xFFFFE080 : 0xFFFFFFFF);
            if (Math.abs(mx - sx) <= 4 && Math.abs(my - sy) <= 4) hot = s;
        }
        // имя державы один раз, под первой её столицей; подписи не лезут друг на друга
        List<int[]> taken = new java.util.ArrayList<>();
        List<String> named = new java.util.ArrayList<>();
        for (Net.MapSite s : sites) {
            if (s.type() != 0 || named.contains(s.kingdom())) continue;
            named.add(s.kingdom());
            int sx = mapPx + (int) ((s.x() - mapX0) / mapScale), sy = mapPy + (int) ((s.z() - mapZ0) / mapScale);
            int tw = font.width(s.kingdom());
            int tx = Math.max(mapPx + 2, Math.min(mapPx + mapW - tw - 2, sx - tw / 2));
            int ty = sy + 6;
            for (int k = 0; k < 8; k++) {
                boolean hit = false;
                for (int[] t : taken) if (tx < t[0] + t[2] + 4 && t[0] < tx + tw + 4 && Math.abs(ty - t[1]) < 10) hit = true;
                if (!hit) break;
                ty += 10;
            }
            if (ty > mapPy + mapH - 10) ty = sy - 16;
            taken.add(new int[]{tx, ty, tw});
            g.fill(tx - 1, ty - 1, tx + tw + 1, ty + 9, 0x90101014);
            g.drawString(font, s.kingdom(), tx, ty, 0xFFF0E0B0);
        }
        if (me != null) {
            int sx = mapPx + (int) ((me.getX() - mapX0) / mapScale), sy = mapPy + (int) ((me.getZ() - mapZ0) / mapScale);
            g.fill(sx - 1, sy - 3, sx + 1, sy + 3, 0xFFFF4040);
            g.fill(sx - 3, sy - 1, sx + 3, sy + 1, 0xFFFF4040);
        }
        g.drawString(font, Component.translatable("cld_kingdoms.journal.map_hint"), mapPx, mapPy + mapH + 4, 0x909090);
        if (hot != null) g.renderTooltip(font, List.of(Component.literal(hot.name()), Component.literal(hot.kingdom()).withStyle(net.minecraft.ChatFormatting.GRAY)), java.util.Optional.empty(), mx, my);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (tab == 8 && mapScale > 0) {
            for (Net.MapSite s : KingdomsClient.map.sites()) {
                if (s.type() >= 16) continue;
                int sx = mapPx + (int) ((s.x() - mapX0) / mapScale), sy = mapPy + (int) ((s.z() - mapZ0) / mapScale);
                if (Math.abs(mx - sx) <= 4 && Math.abs(my - sy) <= 4) {
                    PacketDistributor.sendToServer(new Net.SiteAsk(s.id()));
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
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
        if (tab == 8) return 0;
        if (tab >= 3) return lines().size();
        return tab == 0 ? KingdomsClient.journal.quests().size() : tab == 1 ? KingdomsClient.journal.reps().size() : KingdomsClient.journal.ranks().size();
    }

    private int visible() {
        if (tab >= 3) return Math.max(1, (boxH - TOP - 6) / 10);
        return Math.max(1, (boxH - TOP - 4) / (tab == 1 ? 22 : ROW));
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
