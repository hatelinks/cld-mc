package dev.cld.menu;

import dev.cld.menu.scene.MenuConfig;
import dev.cld.menu.scene.Season;
import dev.cld.menu.scene.WeatherKind;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// Экран TC Моды: слева прокручиваемый список разделов по модам и датапакам сборки, справа их настройки.
// Открывается из настроек и из меню паузы. У каждой настройки своя кнопка по умолчанию.
public final class OurModsScreen extends Screen {
    private static final int ROW = 22;
    private static final int TOP = 32;
    private static final int BODY = 52;
    private static final int GAP = 2;
    private static final int BAR = 6;
    private static final ResourceLocation PLATE = ResourceLocation.withDefaultNamespace("widget/button");
    private static final ResourceLocation PLATE_HOVER = ResourceLocation.withDefaultNamespace("widget/button_highlighted");
    // раздел, который выделяется красной плашкой с жёлтым текстом
    private static final String MARKED = "cld_test_panel";
    private static String lastSection = "cld_menu";
    private static double scroll;
    private final Screen parent;
    private final List<Section> sections = new ArrayList<>();
    private Section current;
    private final List<Line> lines = new ArrayList<>();
    private boolean dragging;
    private double dragFrom;
    private double dragScroll;

    private record Section(String id, String title, Runnable build) {}

    private record Line(String text, int y, int color, boolean hint) {}

    // одна плашка списка: строки названия уже разбиты по ширине
    private record Entry(Section section, List<FormattedCharSequence> text, int y, int h) {}

    private final List<Entry> entries = new ArrayList<>();
    private int contentH;
    // при первом открытии список прокручивается к запомненному разделу
    private boolean reveal = true;

    public OurModsScreen(Screen parent) {
        super(Component.translatable("cld_menu.ourmods.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        sections.clear();
        sections.add(new Section("cld_menu", Component.translatable("cld_menu.ourmods.menu").getString(), this::menuSection));
        for (var info : ModList.get().getMods()) {
            String id = info.getModId();
            if (id.equals("cld_menu") || !(id.startsWith("cld_") || id.equals("tcw") || id.equals("sable_android"))) continue;
            sections.add(new Section(id, info.getDisplayName(), () -> modSection(id)));
        }
        sections.add(new Section("startup", Component.translatable("cld_menu.ourmods.startup_title").getString(), this::startupSection));
        sections.add(new Section("datapacks", Component.translatable("cld_menu.ourmods.datapacks").getString(), this::datapackSection));
        current = sections.stream().filter(s -> s.id.equals(lastSection)).findFirst().orElse(sections.get(0));
        layoutList();
        if (reveal) {
            reveal = false;
            for (Entry e : entries) {
                if (e.section != current) continue;
                int view = listBottom() - listTop();
                if (e.y < scroll || e.y + e.h > scroll + view) scroll = clampScroll(e.y - (view - e.h) / 2.0);
            }
        }
        lines.clear();
        current.build.run();
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(width / 2 - 100, height - 26, 200, 20).build());
    }

    // длинные названия переносятся на вторую строку, плашка становится выше
    private void layoutList() {
        entries.clear();
        int textW = listW() - BAR - 12;
        int y = 0;
        for (Section s : sections) {
            List<FormattedCharSequence> text = new ArrayList<>(font.split(Component.literal(s.title), textW));
            if (text.size() > 2) {
                String rest = s.title.substring(Math.min(s.title.length(), lineLength(text.get(0))));
                text = new ArrayList<>(List.of(text.get(0),
                        Language.getInstance().getVisualOrder(FormattedText.of(ellipsize(rest.trim(), textW)))));
            }
            int h = text.size() > 1 ? 28 : 20;
            entries.add(new Entry(s, text, y, h));
            y += h + GAP;
        }
        contentH = y - GAP;
        scroll = clampScroll(scroll);
    }

    private static int lineLength(FormattedCharSequence seq) {
        int[] n = {0};
        seq.accept((idx, style, cp) -> {
            n[0] += Character.charCount(cp);
            return true;
        });
        return n[0];
    }

    private String ellipsize(String text, int w) {
        if (font.width(text) <= w) return text;
        return font.plainSubstrByWidth(text, w - font.width("...")).trim() + "...";
    }

    private void select(Section s) {
        lastSection = s.id;
        rebuildWidgets();
    }

    // при крупном интерфейсе (guiScale 6) экран узкий, колонки сжимаются
    private int leftW() {
        return width < 480 ? 112 : 140;
    }

    private int listX() {
        return 8;
    }

    private int listW() {
        return leftW();
    }

    private int listTop() {
        return TOP + 4;
    }

    private int listBottom() {
        return height - 36;
    }

    private int rightX() {
        return listX() + leftW() + 14;
    }

    private int rightW() {
        return Math.min(380, width - rightX() - 10);
    }

    private double maxScroll() {
        return Math.max(0, contentH - (listBottom() - listTop()));
    }

    private double clampScroll(double v) {
        return Math.max(0, Math.min(maxScroll(), v));
    }

    private boolean inList(double mx, double my) {
        return mx >= listX() && mx < listX() + listW() && my >= listTop() && my < listBottom();
    }

    // полоса прокрутки: ползунок по доле видимой части списка
    private int[] thumb() {
        int track = listBottom() - listTop();
        int h = Math.max(16, (int) (track * (double) track / Math.max(1, contentH)));
        int y = listTop() + (int) ((track - h) * (maxScroll() == 0 ? 0 : scroll / maxScroll()));
        return new int[] {y, h};
    }

    private int barX() {
        return listX() + listW() - BAR;
    }

    private Entry entryAt(double mx, double my) {
        if (!inList(mx, my) || mx >= barX() - 1) return null;
        double cy = my - listTop() + scroll;
        for (Entry e : entries) if (cy >= e.y && cy < e.y + e.h) return e;
        return null;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && maxScroll() > 0 && mx >= barX() && mx < barX() + BAR && my >= listTop() && my < listBottom()) {
            int[] t = thumb();
            // клик мимо ползунка переносит его под курсор
            if (my < t[0] || my >= t[0] + t[1]) {
                double track = listBottom() - listTop() - t[1];
                scroll = clampScroll((my - listTop() - t[1] / 2.0) / Math.max(1, track) * maxScroll());
            }
            dragging = true;
            dragFrom = my;
            dragScroll = scroll;
            return true;
        }
        Entry e = button == 0 ? entryAt(mx, my) : null;
        if (e != null) {
            if (e.section != current) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                select(e.section);
            }
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging) {
            int[] t = thumb();
            double track = listBottom() - listTop() - t[1];
            scroll = clampScroll(dragScroll + (my - dragFrom) / Math.max(1, track) * maxScroll());
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (inList(mx, my)) {
            scroll = clampScroll(scroll - sy * 20);
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    // строка настройки: подпись слева, элемент справа, кнопка сброса в конце
    private void row(int i, String label, AbstractWidget control, Runnable reset) {
        int y = BODY + i * ROW;
        int cw = controlW();
        control.setX(rightX() + rightW() - cw - 56);
        control.setY(y);
        control.setWidth(cw);
        addRenderableWidget(control);
        addRenderableWidget(Button.builder(Component.translatable("cld_menu.ourmods.reset"), b -> {
            reset.run();
            rebuildWidgets();
        }).bounds(rightX() + rightW() - 52, y, 52, 20).build());
        lines.add(new Line(label, y + 6, 0xFFFFFF, false));
    }

    private int controlW() {
        return Math.max(90, Math.min(170, rightW() - 150));
    }

    private void menuSection() {
        MenuConfig c = Landscape.config();
        MenuConfig d = new MenuConfig();
        List<String> weathers = new ArrayList<>(List.of("auto"));
        for (WeatherKind k : WeatherKind.values()) weathers.add(k.name().toLowerCase());
        row(0, tr("weather"), cycle(weathers, c.weather, v -> v.equals("auto") ? tr("auto_weather") : WeatherKind.parse(v).title,
                v -> { c.weather = v; Landscape.applyConfig(true); }), () -> { c.weather = d.weather; Landscape.applyConfig(true); });
        List<String> seasons = new ArrayList<>(List.of("auto"));
        for (Season s : Season.values()) seasons.add(s.name().toLowerCase());
        row(1, tr("season"), cycle(seasons, c.season, v -> v.equals("auto") ? tr("auto_calendar") : Season.parse(v, Season.SUMMER).title,
                v -> { c.season = v; Landscape.applyConfig(true); }), () -> { c.season = d.season; Landscape.applyConfig(true); });
        List<String> times = List.of("auto", "06:00", "09:00", "12:00", "15:00", "18:00", "20:30", "23:00", "03:00");
        row(2, tr("time"), cycle(times, times.contains(c.time) ? c.time : "auto", v -> v.equals("auto") ? tr("auto_clock") : v,
                v -> { c.time = v; Landscape.applyConfig(false); }), () -> { c.time = d.time; Landscape.applyConfig(false); });
        row(3, tr("sounds"), slider(() -> c.sounds, v -> { c.sounds = v; Landscape.applyConfig(false); }),
                () -> { c.sounds = d.sounds; Landscape.applyConfig(false); });
        row(4, tr("music_storm"), slider(() -> c.musicInStorm, v -> { c.musicInStorm = v; Landscape.applyConfig(false); }),
                () -> { c.musicInStorm = d.musicInStorm; Landscape.applyConfig(false); });
        List<Integer> fps = List.of(20, 30, 60, 120);
        row(5, tr("fps"), cycle(fps, fps.contains(c.fps) ? c.fps : 60, v -> v + " " + tr("per_second"),
                v -> { c.fps = v; Landscape.applyConfig(false); }), () -> { c.fps = d.fps; Landscape.applyConfig(false); });
        // одна кнопка на включение и вид логотипа
        String dockNow = !c.dockIcon ? "off" : c.dockLogo;
        row(6, tr("dock"), cycle(List.of("block", "letters", "off"), dockNow, v -> tr("dock_" + v),
                v -> { c.dockIcon = !v.equals("off"); if (c.dockIcon) c.dockLogo = v; Landscape.applyConfig(false); }),
                () -> { c.dockIcon = d.dockIcon; c.dockLogo = d.dockLogo; Landscape.applyConfig(false); });
        hint(7, tr("hint_f9"));
        if (StartupTimer.summary() != null) hint(8, tr("startup") + " " + StartupTimer.summary());
    }

    private void modSection(String id) {
        ModContainer mod = ModList.get().getModContainerById(id).orElse(null);
        if (mod == null) return;
        var info = mod.getModInfo();
        hint(0, tr("version") + " " + info.getVersion());
        String desc = info.getDescription().replace('\n', ' ').trim();
        int y = BODY + ROW + 6;
        int last = height - 36 - 20 - 2 * ROW;
        for (var part : font.split(Component.literal(desc), rightW())) {
            if (y > last) break;
            StringBuilder sb = new StringBuilder();
            part.accept((idx, style, cp) -> {
                sb.appendCodePoint(cp);
                return true;
            });
            lines.add(new Line(sb.toString(), y, 0xC8CCD0, true));
            y += 11;
        }
        y += 10;
        var factory = mod.getCustomExtension(IConfigScreenFactory.class);
        if (factory.isPresent()) {
            addRenderableWidget(Button.builder(Component.translatable("cld_menu.ourmods.open"),
                    b -> minecraft.setScreen(factory.get().createScreen(mod, this))).bounds(rightX(), y, 200, 20).build());
            y += 26;
        } else {
            lines.add(new Line(tr("no_settings"), y + 6, 0xA0A4A8, true));
            y += ROW;
        }
        if (id.equals("cld_far")) lines.add(new Line(tr("hint_far"), y + 6, 0xC8CCD0, true));
    }

    private void startupSection() {
        List<String> h = StartupTimer.history(8);
        if (h.isEmpty()) hint(0, tr("startup_none"));
        for (int i = 0; i < h.size(); i++) hint(i, h.get(i));
        hint(Math.max(1, h.size()) + 1, tr("startup_file"));
        hint(Math.max(1, h.size()) + 2, tr("hint_file"));
    }

    private void datapackSection() {
        var server = minecraft.getSingleplayerServer();
        if (server == null) {
            hint(0, tr("datapacks_world"));
            return;
        }
        int i = 0;
        for (var pack : server.getPackRepository().getAvailablePacks()) {
            String id = pack.getId();
            if (!(id.contains("pack_fixes") || id.contains("colony_guard") || id.contains("cld"))) continue;
            boolean on = server.getPackRepository().getSelectedIds().contains(id);
            hint(i++, (on ? tr("on") : tr("off")) + "  " + pack.getTitle().getString());
        }
        if (i == 0) hint(0, tr("datapacks_none"));
        hint(i + 1, tr("datapacks_later"));
    }

    private void hint(int i, String text) {
        lines.add(new Line(text, BODY + i * ROW + 6, 0xC8CCD0, true));
    }

    private static String tr(String key) {
        return Component.translatable("cld_menu.ourmods." + key).getString();
    }

    private static <T> CycleButton<T> cycle(List<T> values, T initial, java.util.function.Function<T, String> name, Consumer<T> set) {
        return CycleButton.<T>builder(v -> Component.literal(name.apply(v))).withValues(values).withInitialValue(initial)
                .displayOnlyValue().create(0, 0, 150, 20, Component.empty(), (b, v) -> set.accept(v));
    }

    private static AbstractSliderButton slider(Supplier<Float> get, Consumer<Float> set) {
        return new AbstractSliderButton(0, 0, 150, 20, Component.empty(), get.get()) {
            {
                updateMessage();
            }

            @Override
            protected void updateMessage() {
                setMessage(Component.literal(value <= 0 ? tr("off") : Math.round(value * 100) + "%"));
            }

            @Override
            protected void applyValue() {
                set.accept((float) value);
            }
        };
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
        renderList(g, mouseX, mouseY);
        g.drawString(font, font.plainSubstrByWidth(current.title, rightW()), rightX(), TOP + 6, current.id.equals(MARKED) ? 0xFFFF55 : 0x8FE3A8);
        g.fill(rightX(), TOP + 17, rightX() + rightW(), TOP + 18, 0x40FFFFFF);
        for (Line l : lines) {
            // подписи настроек не залезают на кнопки, подсказки обрезаются по ширине колонки
            int max = l.hint ? rightW() : rightW() - controlW() - 60;
            g.drawString(font, font.plainSubstrByWidth(l.text, max), rightX(), l.y, l.color);
        }
    }

    // подложки рисуются до кнопок, иначе закроют их
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        panel(g, listX() - 3, TOP, listX() + listW() + 3, listBottom() + 4);
        panel(g, rightX() - 6, TOP, rightX() + rightW() + 6, listBottom() + 4);
    }

    // тёмная подложка колонки с тонкой рамкой
    private static void panel(GuiGraphics g, int x0, int y0, int x1, int y1) {
        g.fill(x0, y0, x1, y1, 0x90101014);
        g.fill(x0, y0, x1, y0 + 1, 0x30FFFFFF);
        g.fill(x0, y1 - 1, x1, y1, 0x30FFFFFF);
        g.fill(x0, y0, x0 + 1, y1, 0x30FFFFFF);
        g.fill(x1 - 1, y0, x1, y1, 0x30FFFFFF);
    }

    private void renderList(GuiGraphics g, int mouseX, int mouseY) {
        int x = listX();
        int w = listW() - (maxScroll() > 0 ? BAR + 2 : 0);
        Entry hover = dragging ? null : entryAt(mouseX, mouseY);
        g.enableScissor(x, listTop(), x + listW(), listBottom());
        for (Entry e : entries) {
            int y = listTop() + e.y - (int) Math.round(scroll);
            if (y + e.h < listTop() || y > listBottom()) continue;
            boolean marked = e.section.id.equals(MARKED);
            boolean selected = e.section == current;
            if (marked) g.setColor(1.0F, 0.32F, 0.28F, 1.0F);
            g.blitSprite(e == hover || selected ? PLATE_HOVER : PLATE, x, y, w, e.h);
            g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            if (selected) {
                // выбранный раздел: зелёная полоска слева
                g.fill(x + 1, y + 1, x + 3, y + e.h - 1, 0xFF8FE3A8);
            }
            int color = marked ? 0xFFFF55 : selected ? 0x8FE3A8 : 0xFFFFFF;
            int ty = y + (e.h - e.text.size() * 10) / 2 + 1;
            for (FormattedCharSequence line : e.text) {
                g.drawCenteredString(font, line, x + w / 2, ty, color);
                ty += 10;
            }
        }
        g.disableScissor();
        // тень сверху и снизу, если список уходит за край
        if (scroll > 0) g.fillGradient(x, listTop(), x + listW(), listTop() + 6, 0x90000000, 0x00000000);
        if (scroll < maxScroll()) g.fillGradient(x, listBottom() - 6, x + listW(), listBottom(), 0x00000000, 0x90000000);
        if (maxScroll() > 0) {
            int[] t = thumb();
            g.fill(barX(), listTop(), barX() + BAR, listBottom(), 0x80000000);
            boolean hot = dragging || (mouseX >= barX() && mouseX < barX() + BAR && mouseY >= t[0] && mouseY < t[0] + t[1]);
            g.fill(barX(), t[0], barX() + BAR, t[0] + t[1], hot ? 0xFFC0C0C0 : 0xFF808080);
            g.fill(barX(), t[0], barX() + BAR - 1, t[0] + t[1] - 1, hot ? 0xFFFFFFFF : 0xFFC0C0C0);
        }
        // полное название в подсказке, если пришлось сократить
        if (hover != null && hover.text.size() > 1 && font.width(hover.section.title) > (listW() - BAR - 12) * 2) {
            setTooltipForNextRenderPass(Component.literal(hover.section.title));
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    static void open() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new OurModsScreen(mc.screen));
    }
}
