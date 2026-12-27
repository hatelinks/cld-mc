package dev.cld.autotest;

import java.io.IOException;
import java.io.InputStream;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// Автотест: ждёт главное меню и идёт по сценарию (script) или по старой схеме (world, warmup, measure).
// Работает только при наличии config/cld_autotest.properties.
@Mod(value = "cld_autotest", dist = Dist.CLIENT)
public final class AutoTest {
    static final Logger LOG = LoggerFactory.getLogger("cld_autotest");

    final Properties cfg = new Properties();
    private final StringBuilder out = new StringBuilder();
    Probe probe;
    private Script script;
    private boolean started, done;
    private long lastFrame, quitAt;
    private int ticks;
    boolean sparkUsed;
    // папка прогона: отчёт, json, страница со скринами, сами скрины
    Path runDir;
    private boolean busy, hadLevel, stacksDumped;
    private long leftAt;

    public AutoTest() {
        Path p = FMLPaths.CONFIGDIR.get().resolve("cld_autotest.properties");
        if (!Files.exists(p)) return;
        try (InputStream in = Files.newInputStream(p)) {
            cfg.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            LOG.error("не прочитать {}", p, e);
            return;
        }
        if (!Boolean.parseBoolean(cfg.getProperty("enabled", "true"))) return;
        LOG.info("AUTOTEST включён: {}", cfg);
        runDir = FMLPaths.GAMEDIR.get().resolve("cld_autotest").resolve("run-" + new java.text.SimpleDateFormat("yyyyMMdd-HHmmss").format(new java.util.Date()));
        probe = new Probe(this, num("hang_ms", 250), Boolean.parseBoolean(cfg.getProperty("focus", "false")));
        // игра закрылась до конца сценария (окно закрыли или сбой с выходом JVM): дописываем отчёт
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (started && !done) {
                line("game_closed: игра закрылась до конца сценария");
                // краш игры пишет краш-репорт и потом закрывает JVM: берём его в отчёт об остановке
                Path cr = Resume.newest(FMLPaths.GAMEDIR.get().resolve("crash-reports"), "crash-", startedMs);
                if (script != null) script.markStatus("closed");
                stop(cr != null ? "crash" : "closed", cr != null ? "краш игры, краш-репорт " + cr.getFileName() : "игра закрылась до конца сценария (окно закрыли или процесс остановили)",
                        cr == null ? null : Resume.crashHead(cr));
                writeReport(false);
            }
        }, "cld_autotest-shutdown"));
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener(this::frame);
        NeoForge.EVENT_BUS.addListener(this::chat);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre e) -> probe.serverTickStart());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> probe.serverTickEnd());
    }

    int num(String k, int def) { return Integer.parseInt(cfg.getProperty(k, String.valueOf(def)).trim()); }

    synchronized void line(String s) {
        LOG.info("AUTOTEST {}", s);
        out.append(s).append('\n');
    }

    private void frame(RenderFrameEvent.Post e) {
        long now = System.nanoTime();
        // при загрузке мира игра рисует кадры без тиков: живой считается и по кадрам
        lastTick = now;
        if (lastFrame != 0) {
            long dt = now - lastFrame;
            probe.frame(dt, now);
            if (script != null) script.frame(dt);
        }
        lastFrame = now;
    }

    private void chat(ClientChatReceivedEvent e) {
        // строка над хотбаром приходит и сюда, и в Gui: её пишет Probe по полю Gui
        if (e instanceof ClientChatReceivedEvent.System s && s.isOverlay()) return;
        probe.chat(e.isSystem() ? "system" : "chat", e.getMessage().getString());
    }

    private void tick(ClientTickEvent.Post e) {
        lastTick = System.nanoTime();
        // выход из мира (disconnect) сам крутит тики игры, пока ждёт сервер: вложенный тик пропускаем
        if (busy) return;
        busy = true;
        try {
            tickInner();
        } finally {
            busy = false;
        }
    }

    private void tickInner() {
        Minecraft mc = Minecraft.getInstance();
        ticks++;
        watchLeave(mc);
        probe.clientTick(mc, ticks);
        if (!started) {
            // первый запуск на чистой папке показывает окно специальных возможностей вместо меню
            if (mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen s && mc.getOverlay() == null) s.onClose();
            if (ticks % 600 == 0) LOG.info("AUTOTEST жду главное меню, сейчас {}", mc.screen == null ? "none" : mc.screen.getClass().getName());
            if (!(mc.screen instanceof TitleScreen) || mc.getOverlay() != null) return;
            started = true;
            line("startup_ms=" + ManagementFactory.getRuntimeMXBean().getUptime());
            line("heap_menu_mb=" + usedMb());
            // окно может быть не в фокусе, пусть игра не уходит в паузу сама
            mc.options.pauseOnLostFocus = false;
            int fps = num("maxfps", 0);
            if (fps > 0) {
                // только на этот запуск: options.txt не сохраняется, пока не открыть настройки
                mc.options.framerateLimit().set(fps);
                mc.getWindow().setFramerateLimit(fps);
                line("maxfps=" + fps);
            }
            script = Script.load(this);
            if (script == null) finish();
            else hangDog();
            return;
        }
        if (!done) {
            if (script.tick(mc)) finish();
            return;
        }
        quit();
    }

    // мир закрывается дольше 30 с: пишем стеки потоков, чтобы было видно, кто держит сервер
    private void watchLeave(Minecraft mc) {
        if (mc.level != null) {
            hadLevel = true;
            leftAt = 0;
            return;
        }
        if (!hadLevel || mc.getSingleplayerServer() == null) {
            leftAt = 0;
            return;
        }
        if (leftAt == 0) leftAt = System.nanoTime();
        if (!stacksDumped && System.nanoTime() - leftAt > 30_000_000_000L) {
            stacksDumped = true;
            LOG.warn(stacks("AUTOTEST мир закрывается дольше 30 с, стеки потоков:\n"));
        }
    }

    final long startedMs = System.currentTimeMillis();

    // отчёт пишется после каждого шага: если игра упадёт, в папке прогона останется всё до сбоя
    synchronized void writeReport(boolean finished) {
        try {
            Files.createDirectories(runDir);
            String text = out.toString();
            Files.writeString(runDir.resolve("report.txt"), text, StandardCharsets.UTF_8);
            List<Script.Result> res = script == null ? List.of() : new ArrayList<>(script.results);
            Report.write(runDir, text, res, finished, startedMs);
        } catch (Exception ex) {
            LOG.error("не записать результат", ex);
        }
    }

    static String stacks(String head) {
        StringBuilder sb = new StringBuilder(head);
        for (var en : Thread.getAllStackTraces().entrySet()) {
            sb.append(en.getKey().getName()).append(" ").append(en.getKey().getState()).append('\n');
            for (StackTraceElement el : en.getValue()) sb.append("    at ").append(el).append('\n');
        }
        return sb.toString();
    }

    void stats(String name, List<Long> f) {
        if (f.isEmpty()) {
            line(name + (name.contains(" ") ? " frames=0" : "_frames=0"));
            return;
        }
        long[] a = f.stream().mapToLong(Long::longValue).sorted().toArray();
        long sum = Arrays.stream(a).sum();
        double avg = a.length / (sum / 1e9);
        // 1% low: средний FPS по худшему проценту кадров
        int n = Math.max(1, a.length / 100);
        long worst = 0;
        for (int i = a.length - n; i < a.length; i++) worst += a[i];
        line(String.format("%s%sframes=%d fps_avg=%.1f fps_1low=%.1f ms_p50=%.2f ms_p99=%.2f ms_max=%.1f", name, name.contains(" ") ? " " : "_", a.length, avg, n / (worst / 1e9),
                a[a.length / 2] / 1e6, a[(int) (a.length * 0.99)] / 1e6, a[a.length - 1] / 1e6));
    }

    private void finish() {
        done = true;
        probe.close();
        if (script != null) {
            script.summary();
            script.finishState(Minecraft.getInstance());
        }
        // после сценария окно больше не держим в фокусе, игрок может играть дальше
        probe.focus = false;
        writeReport(true);
        LOG.info("AUTOTEST результат: {}", runDir.resolve("index.html"));
        if (!Boolean.parseBoolean(cfg.getProperty("quit", "true"))) return;
        // Spark после остановки ещё выгружает отчёт, даём ему время
        quitAt = System.nanoTime() + (sparkUsed ? 15_000_000_000L : 0);
        // если игра не закрылась сама, пишем стеки потоков в лог и завершаем процесс
        Thread dog = new Thread(() -> {
            try {
                Thread.sleep("exit".equals(cfg.getProperty("quit_mode", "leave").trim()) ? 120_000 : 240_000);
            } catch (InterruptedException ignored) {}
            LOG.warn(stacks("AUTOTEST игра не закрылась, стеки потоков:\n"));
            Runtime.getRuntime().halt(0);
        }, "cld_autotest-watchdog");
        dog.setDaemon(true);
        dog.start();
    }

    // выход: по умолчанию сначала обычный выход из мира с сохранением (quit_mode=leave), exit закрывает игру сразу
    private void quit() {
        if (quitAt == 0 || System.nanoTime() < quitAt) return;
        quitAt = 0;
        Minecraft mc = Minecraft.getInstance();
        if (!"exit".equals(cfg.getProperty("quit_mode", "leave").trim()) && mc.level != null) {
            // из тика мир не закрываем: выход идёт следующей задачей главного потока, как по кнопке
            mc.tell(() -> {
                leaveWorld(mc);
                exit();
            });
            return;
        }
        exit();
    }

    private void exit() {
        line("quit: закрываю игру");
        writeReport(true);
        Thread t = new Thread(() -> System.exit(0), "cld_autotest-exit");
        t.setDaemon(true);
        t.start();
    }

    // то же, что PauseScreen.onDisconnect, но вызывать только вне тика игры (через mc.tell).
    // Если сервер отпустил игрока, но сам не остановился, останавливаем его сами: при остановке он сохраняет мир.
    boolean leaveWorld(Minecraft mc) {
        if (mc.level == null) return true;
        long t0 = System.nanoTime();
        long from = probe.log.pos();
        IntegratedServer srv = mc.getSingleplayerServer();
        line("leave: выхожу из мира, клиент " + (mc.isPaused() ? "на паузе" : "идёт") + ", сервер "
                + (srv == null ? "не локальный" : srv.isPaused() ? "на паузе" : "идёт") + ", экран " + (mc.screen == null ? "none" : mc.screen.getClass().getSimpleName()));
        Thread guard = null;
        if (srv != null) {
            guard = new Thread(() -> guardServer(srv, from), "cld_autotest-leave");
            guard.setDaemon(true);
            guard.start();
        }
        mc.level.disconnect();
        if (srv != null) mc.disconnect(new GenericMessageScreen(Component.translatable("menu.savingLevel")));
        else mc.disconnect();
        mc.setScreen(new TitleScreen());
        if (guard != null) guard.interrupt();
        long ms = (System.nanoTime() - t0) / 1_000_000;
        if (srv == null) {
            line("leave: вышел за " + ms + " мс");
            return true;
        }
        boolean saved = probe.log.find(from, SAVED) != null;
        line("leave: мир закрыт за " + ms + " мс, " + (saved ? "сохранён" : "строки о сохранении в логе нет"));
        return saved;
    }

    static final java.util.regex.Pattern SAVED = java.util.regex.Pattern.compile("All dimensions are saved|Saving worlds");
    static final java.util.regex.Pattern STOPPING = java.util.regex.Pattern.compile("Stopping server|Stopping singleplayer server");

    private void guardServer(IntegratedServer srv, long from) {
        try {
            // ждём, пока сервер отпустит игрока (долгий тик может задержать это на десятки секунд), потом 5 с на остановку
            int gone = -1;
            for (int i = 0; i < 1200 && srv.isRunning(); i++) {
                Thread.sleep(100);
                if (probe.log.find(from, STOPPING) != null) break;
                if (gone < 0 && srv.getPlayerCount() == 0) gone = i;
                if (gone >= 0 && i - gone >= 50) break;
            }
            if (srv.isRunning() && probe.log.find(from, STOPPING) == null) {
                LOG.warn("AUTOTEST сервер не начал остановку после выхода игрока (игроков {}, пауза сервера {}, клиента {}), останавливаю сам",
                        srv.getPlayerCount(), srv.isPaused(), Minecraft.getInstance().isPaused());
                srv.halt(false);
            }
            for (int i = 0; i < 900 && !srv.isShutdown(); i++) Thread.sleep(100);
            if (!srv.isShutdown()) LOG.warn(stacks("AUTOTEST сервер не остановился за 90 с после halt, стеки потоков:\n"));
        } catch (InterruptedException ignored) {}
    }

    private volatile long lastTick = System.nanoTime();

    // сторож зависаний: тики клиента стоят hang_s секунд, значит игра зависла. Пишем отчёт со стеками потоков,
    // шаг остаётся на диске, через hang_exit_s секунд закрываем процесс, чтобы следующий запуск продолжил с этого шага
    private void hangDog() {
        int hangS = num("hang_s", 120), exitS = num("hang_exit_s", 120);
        if (hangS <= 0) return;
        Thread t = new Thread(() -> {
            boolean said = false;
            while (!done) {
                try {
                    Thread.sleep(5000);
                } catch (InterruptedException ex) {
                    return;
                }
                if (done) return;
                long idle = (System.nanoTime() - lastTick) / 1_000_000_000L;
                if (idle < hangS) {
                    if (said) {
                        line("hang: игра снова отвечает");
                        script.markStatus("running");
                        said = false;
                    }
                    continue;
                }
                if (!said) {
                    said = true;
                    script.markStatus("hang");
                    stop("hang", "игра не отвечает " + idle + " с: тики клиента стоят", stacks("Стеки потоков:\n"));
                    writeReport(false);
                }
                if (exitS > 0 && idle >= hangS + exitS) {
                    line("hang: игра так и не ответила, закрываю процесс");
                    writeReport(false);
                    Runtime.getRuntime().halt(3);
                }
            }
        }, "cld_autotest-hang");
        t.setDaemon(true);
        t.start();
    }

    // отчёт об остановке: stop.md в папке прогона и копия cld_autotest/last_stop.md
    void stop(String kind, String why, String extra) {
        List<String> tail;
        synchronized (this) {
            String[] all = out.toString().split("\n");
            tail = new ArrayList<>(Arrays.asList(all).subList(Math.max(0, all.length - 40), all.length));
        }
        Resume.writeStop(runDir, kind, why, script == null ? null : script.res, tail, probe.log.tail(30), extra);
        line("stop: " + kind + ": " + why + ", подробности в " + runDir.resolve("stop.md"));
    }

    static long usedMb() {
        Runtime r = Runtime.getRuntime();
        return (r.totalMemory() - r.freeMemory()) / 1048576;
    }

    static List<String> legacy(Properties cfg) {
        // старая схема без сценария: открыть мир, разогрев, замер, пауза
        List<String> s = new ArrayList<>();
        s.add("open " + cfg.getProperty("world", "").trim());
        s.add("setup");
        double fly = Double.parseDouble(cfg.getProperty("fly", "0"));
        s.add(fly > 0 ? "fly " + fly : "spin " + cfg.getProperty("yaw", "0.5"));
        s.add("wait " + cfg.getProperty("warmup", "40"));
        s.add("measure " + cfg.getProperty("measure", "60"));
        int pause = Integer.parseInt(cfg.getProperty("pause", "15").trim());
        if (pause > 0) s.add("pause " + pause);
        return s;
    }
}
