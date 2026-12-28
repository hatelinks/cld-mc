package dev.cld.kingdoms.client;

import dev.cld.kingdoms.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

// Окно разговора на пергаменте: слева имя, занятие и реплика, справа темы списком.
// Тем бывает больше десяти, поэтому они в своей колонке и не отнимают место у текста.
public final class TalkScreen extends Screen {
    private static final int EDGE = 0xFF4A3A26, PAPER = 0xFFEFDDA8, PAGE = 0xFFF8EBC2, ROW = 0xFFE9D7A2, HOT = 0xFFFFF6D8, INK = 0x3A2A18, DIM = 0x8A7A5C;
    final int entity;
    private Net.TalkOpen data;
    private List<FormattedCharSequence> lines = List.of();
    private int x0, y0, w, h, mid;
    private int scroll, first;

    public TalkScreen(Net.TalkOpen data) {
        super(data.name());
        this.entity = data.entity();
        this.data = data;
    }

    public void update(Net.TalkOpen p) {
        this.data = p;
        this.scroll = 0;
        // страница тем остаётся той же: лавка и гильдия лежат на второй
        rebuildWidgets();
    }

    @Override
    protected void init() {
        w = Math.min(width - 12, 440);
        h = Math.min(height - 12, 236);
        x0 = (width - w) / 2;
        y0 = (height - h) / 2;
        // на узком экране темам хватит трети
        mid = x0 + w / 2;
        lines = font.split(data.text(), mid - x0 - 16);
        int n = data.topics().size() + 1;
        int paneH = h - 24;
        int rw = x0 + w - mid - 12, room = rw - 7;
        // длинная тема занимает строку двойной высоты и идёт в две строки обычным шрифтом
        Component[] labels = new Component[n];
        int[] hs = new int[n];
        int total = 0;
        for (int i = 0; i < n; i++) {
            String topic = i == n - 1 ? "bye" : data.topics().get(i);
            labels[i] = topic.equals("pay") ? Component.translatable("cld_kingdoms.talk.topic.pay", data.debt())
                    : topic.indexOf(':') > 0 ? Component.translatable("cld_kingdoms.talk.topic." + topic.substring(0, topic.lastIndexOf('_', topic.indexOf(':'))) + "_go", topic.substring(topic.indexOf(':') + 1))
                    : Component.translatable("cld_kingdoms.talk.topic." + topic);
            hs[i] = font.width(labels[i]) > room ? 22 : 13;
            total += hs[i];
        }
        // не влезли: последней строкой идёт переход к следующим темам
        boolean paged = total > paneH;
        if (first >= n || first < 0 || !paged) first = 0;
        int y = y0 + 20, bottom = y0 + 20 + paneH - (paged ? 13 : 0);
        int i = first;
        for (; i < n && (y + hs[i] <= bottom || i == first); i++) {
            boolean bye = i == n - 1;
            String topic = bye ? "bye" : data.topics().get(i);
            addRenderableWidget(new Row(mid + 6, y, rw, hs[i] - 1, labels[i], b -> {
                if (bye) onClose();
                else PacketDistributor.sendToServer(new Net.TalkAsk(entity, topic));
            }));
            y += hs[i];
        }
        if (paged) {
            int next = i >= n ? 0 : i;
            addRenderableWidget(new Row(mid + 6, y0 + 20 + paneH - 13, rw, 12, Component.translatable("cld_kingdoms.talk.topic.more"), b -> {
                first = next;
                rebuildWidgets();
            }));
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        g.fill(x0 - 2, y0 - 2, x0 + w + 2, y0 + h + 2, EDGE);
        g.fill(x0, y0, x0 + w, y0 + h, PAPER);
        g.fill(x0 + 4, y0 + 16, mid - 2, y0 + h - 4, PAGE);
        g.fill(mid + 2, y0 + 16, x0 + w - 4, y0 + h - 4, PAGE);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        // в имени правителя и советника цвет таблички над головой: на пергаменте жёлтый не читается
        g.drawString(font, net.minecraft.ChatFormatting.stripFormatting(data.name().getString()), x0 + 8, y0 + 4, INK, false);
        g.drawString(font, data.job(), x0 + w - 8 - font.width(data.job()), y0 + 4, DIM, false);
        int top = y0 + 20;
        int visible = Math.max(1, (h - 28) / 10);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, lines.size() - visible)));
        for (int i = 0; i < visible && i + scroll < lines.size(); i++) g.drawString(font, lines.get(i + scroll), x0 + 8, top + i * 10, INK, false);
        if (lines.size() > visible) g.drawString(font, scroll + visible < lines.size() ? "v" : "^", mid - 12, top + (visible - 1) * 10, DIM, false);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (mx >= mid) {
            // темы прокручиваются, только если не влезли (init сам вернёт к началу, если влезли)
            int n = data.topics().size() + 1;
            first = Math.max(0, Math.min(n - 1, first - (int) Math.signum(dy)));
            rebuildWidgets();
        } else {
            scroll -= (int) Math.signum(dy);
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    // собеседник ушёл или игрок отошёл: окно закрывается само
    @Override
    public void tick() {
        super.tick();
        // прощальный ответ без тем (после плавания собеседник за морем) игрок закрывает сам
        if (minecraft == null || minecraft.player == null || minecraft.level == null || data.topics().isEmpty()) return;
        net.minecraft.world.entity.Entity e = minecraft.level.getEntity(entity);
        if (e == null || !e.isAlive() || e.distanceToSqr(minecraft.player) > 12 * 12) onClose();
    }

    // тема строкой на пергаменте вместо серой кнопки
    private static final class Row extends Button {
        Row(int x, int y, int w, int h, Component label, OnPress press) { super(x, y, w, h, label, press, DEFAULT_NARRATION); }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float pt) {
            g.fill(getX(), getY(), getX() + width, getY() + height, isHoveredOrFocused() ? HOT : ROW);
            var font = Minecraft.getInstance().font;
            String s = getMessage().getString();
            int room = width - 7, need = font.width(s);
            if (need <= room) {
                g.drawString(font, s, getX() + 4, getY() + (height - 8) / 2, INK, false);
                return;
            }
            // длинная тема не режется: в высокой строке идёт в две строки, в низкой буквы мельче
            var two = font.split(getMessage(), room);
            if (height >= 19 && two.size() == 2) {
                g.drawString(font, two.get(0), getX() + 4, getY() + height / 2 - 9, INK, false);
                g.drawString(font, two.get(1), getX() + 4, getY() + height / 2, INK, false);
                return;
            }
            float k = Math.max(0.6f, room / (float) need);
            if (need * k > room) s = font.plainSubstrByWidth(s, (int) (room / k) - font.width("..")) + "..";
            g.pose().pushPose();
            g.pose().translate(getX() + 4, getY() + (height - 8 * k) / 2f, 0);
            g.pose().scale(k, k, 1);
            g.drawString(font, s, 0, 0, INK, false);
            g.pose().popPose();
        }
    }
}
