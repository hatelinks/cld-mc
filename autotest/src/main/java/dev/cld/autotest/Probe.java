package dev.cld.autotest;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.lwjgl.glfw.GLFW;

// Что творится в игре: строки лога, чат, title, ответы команд, окна замера между метками, фокус окна
final class Probe {
    // лента строк с номерами, шаги ищут в ней по регулярке начиная с нужного номера
    static final class Feed {
        private final ArrayList<String> items = new ArrayList<>();
        private long base;

        synchronized void add(String s) {
            items.add(s);
            if (items.size() > 20000) {
                items.subList(0, 10000).clear();
                base += 10000;
            }
        }

        synchronized long pos() { return base + items.size(); }

        // последние n строк для отчёта об остановке
        synchronized List<String> tail(int n) { return new ArrayList<>(items.subList(Math.max(0, items.size() - n), items.size())); }

        synchronized String find(long from, Pattern p) {
            for (long i = Math.max(from, base); i < base + items.size(); i++) {
                String s = items.get((int) (i - base));
                if (p.matcher(s).find()) return s;
            }
            return null;
        }
    }

    // окно замера от метки до метки: кадры на клиенте, тики на сервере
    static final class Window {
        final String name;
        final long t0 = System.nanoTime();
        final List<Long> frames = new ArrayList<>();
        long frameMax, frameMaxAt;
        long ticks, tickSum, tickMax, tickMaxAt, tickOver;

        Window(String name) { this.name = name; }
    }

    final Feed log = new Feed(), chat = new Feed(), titles = new Feed(), replies = new Feed();
    private final AutoTest at;
    private volatile Window win;
    private long tickStart;
    final long hangNs;
    boolean focus;
    private boolean focusSaid;
    private Field fTitle, fSub, fOver;
    private Object lastTitle, lastSub, lastOver;

    Probe(AutoTest at, long hangMs, boolean focus) {
        this.at = at;
        this.hangNs = hangMs * 1_000_000L;
        this.focus = focus;
        hookLog();
        try {
            fTitle = Gui.class.getDeclaredField("title");
            fSub = Gui.class.getDeclaredField("subtitle");
            fOver = Gui.class.getDeclaredField("overlayMessageString");
            fTitle.setAccessible(true);
            fSub.setAccessible(true);
            fOver.setAccessible(true);
        } catch (Exception e) {
            at.line("title_hook_error " + e);
            fTitle = null;
        }
    }

    // свой appender в корневой логгер log4j: все строки лога игры попадают в ленту log
    private void hookLog() {
        try {
            // контекст берём у корневого логгера игры: у загрузчика мода может быть свой пустой контекст
            LoggerContext ctx = ((org.apache.logging.log4j.core.Logger) LogManager.getRootLogger()).getContext();
            AbstractAppender app = new AbstractAppender("cld_autotest", null, null, true, Property.EMPTY_ARRAY) {
                @Override
                public void append(LogEvent e) {
                    if ("cld_autotest".equals(e.getLoggerName())) return;
                    log.add(e.getMessage().getFormattedMessage());
                }
            };
            app.start();
            ctx.getConfiguration().getRootLogger().addAppender(app, Level.ALL, null);
            ctx.updateLoggers();
        } catch (Throwable t) {
            at.line("log_hook_error " + t);
        }
    }

    void chat(String kind, String text) {
        at.line(kind + ": " + text);
        chat.add(text);
    }

    // раз в тик клиента: title, subtitle и строка над хотбаром, потом фокус окна
    void clientTick(Minecraft mc, int ticks) {
        if (fTitle != null && mc.gui != null) {
            try {
                lastTitle = poll(fTitle, mc.gui, lastTitle, "title");
                lastSub = poll(fSub, mc.gui, lastSub, "subtitle");
                lastOver = poll(fOver, mc.gui, lastOver, "actionbar");
            } catch (Exception e) {
                fTitle = null;
            }
        }
        if (focus && ticks % 20 == 0 && !mc.isWindowActive()) {
            // окно не в фокусе: просим систему вернуть его, игра считает себя активной
            long h = mc.getWindow().getWindow();
            if (!focusSaid) {
                at.line("focus: окно потеряло фокус, возвращаю");
                GLFW.glfwRequestWindowAttention(h);
            }
            focusSaid = true;
            GLFW.glfwFocusWindow(h);
            mc.setWindowActive(true);
        }
    }

    private Object poll(Field f, Gui g, Object last, String kind) throws IllegalAccessException {
        Object v = f.get(g);
        // каждый пакет title создаёт новый текст, поэтому сравниваем по ссылке
        if (v != null && v != last) {
            String s = ((net.minecraft.network.chat.Component) v).getString();
            at.line(kind + ": " + s);
            titles.add(kind + ": " + s);
        }
        return v;
    }

    void mark(String name) {
        close();
        if (name != null) {
            win = new Window(name);
            at.line("mark " + name);
        }
    }

    // итог окна: кадры (среднее, худший кадр и когда он был) и тики сервера
    void close() {
        Window w = win;
        if (w == null) return;
        win = null;
        double sec = (System.nanoTime() - w.t0) / 1e9;
        at.stats("window " + w.name, w.frames);
        synchronized (w) {
            at.line(String.format("window %s sec=%.1f frame_max_ms=%.1f at=%.1fs ticks=%d tick_avg_ms=%.2f tick_max_ms=%.1f at=%.1fs ticks_over50=%d",
                    w.name, sec, w.frameMax / 1e6, (w.frameMaxAt - w.t0) / 1e9, w.ticks, w.ticks == 0 ? 0 : w.tickSum / 1e6 / w.ticks,
                    w.tickMax / 1e6, w.tickMax == 0 ? 0 : (w.tickMaxAt - w.t0) / 1e9, w.tickOver));
        }
    }

    void frame(long dt, long now) {
        Window w = win;
        if (w != null) {
            w.frames.add(dt);
            if (dt > w.frameMax) {
                w.frameMax = dt;
                w.frameMaxAt = now;
            }
        }
        if (dt > hangNs) at.line(String.format("hang frame %.0f ms mark=%s", dt / 1e6, w == null ? "-" : w.name));
    }

    void serverTickStart() { tickStart = System.nanoTime(); }

    void serverTickEnd() {
        if (tickStart == 0) return;
        long now = System.nanoTime(), d = now - tickStart;
        tickStart = 0;
        Window w = win;
        if (w != null) {
            synchronized (w) {
                w.ticks++;
                w.tickSum += d;
                if (d > 50_000_000L) w.tickOver++;
                if (d > w.tickMax) {
                    w.tickMax = d;
                    w.tickMaxAt = now;
                }
            }
        }
        if (d > hangNs) at.line(String.format("hang tick %.0f ms mark=%s", d / 1e6, w == null ? "-" : w.name));
    }
}
