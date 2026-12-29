package dev.cld.autotest;

import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLPaths;

// Сценарий: по шагу на строку, шаг держится несколько тиков, пока не выполнится или не выйдет время
final class Script {
    record Step(int no, String text, String op, Map<String, String> opt, String rest) {}

    private static final Pattern TAIL = Pattern.compile("(^|\\s+)([a-z_]+)=(\\S*)\\s*$");
    private static final java.util.Set<String> TAIL_OPTS = java.util.Set.of("newworld", "surface", "shot", "measure", "use_entity", "attack", "pause", "wait_chunks", "view");
    private static final Pattern LINE = Pattern.compile("^(\\S+)((?:\\s+[a-z_]+=\\S*)*)\\s*(.*)$");
    // одинаковые условия для замера: день, ясно, без мобов, игрок-наблюдатель над точкой спавна
    private static final String SETUP = "difficulty peaceful;gamerule doDaylightCycle false;gamerule doWeatherCycle false;"
            + "gamerule doMobSpawning false;time set 6000;weather clear;gamemode spectator @a;tp @a ~ ~40 ~ 0 0";

    private final AutoTest at;
    private final List<Step> steps;
    private final boolean stopOnFail;
    private int idx = -1, st, ok, failed, wait;
    private long t0;
    private Object tmp;
    private long[] markPrev = new long[4], markCur = new long[4];
    private double spin, fly;
    private boolean measuring, pausing;
    private final List<Long> frames = new ArrayList<>(), pauseFrames = new ArrayList<>();
    private final List<String> samples = new ArrayList<>();
    private long gc0, gcMs0, cpu0;
    private jdk.jfr.Recording rec;

    // итог шага для отчёта
    static final class Result {
        int no;
        String text, op, info = "", shot = "";
        boolean ok;
        double sec;
    }

    final List<Result> results = new ArrayList<>();
    private Result cur;
    private String lastInfo = "";
    // скриншот после шага: какие шаги, как часто, какого размера и сколько всего
    private final boolean autoAll;
    private final java.util.Set<String> autoOps = new java.util.HashSet<>(), autoSkip = new java.util.HashSet<>();
    private final double autoEvery;
    private final int autoWidth, autoMax;
    private Step shotFor;
    private long shotT0, lastAuto;
    private int autoCount, shotSeq;
    private static final java.util.Set<String> MOVES = java.util.Set.of("tp", "surface", "open", "newworld", "use_entity", "attack", "leave");

    private Script(AutoTest at, List<String> lines, boolean stopOnFail) {
        this.at = at;
        this.stopOnFail = stopOnFail;
        this.steps = new ArrayList<>();
        String a = at.cfg.getProperty("autoshot", stopOnFail && at.cfg.getProperty("script", "").isBlank() ? "false" : "true").trim();
        autoAll = a.equals("true");
        if (!autoAll && !a.equals("false")) for (String x : a.split(",")) autoOps.add(x.trim());
        for (String x : at.cfg.getProperty("autoshot_skip", "log,mark,endmark,spin,fly,focus,jfr,quit,screen,shot,view,measure,pause").split(",")) autoSkip.add(x.trim());
        autoEvery = Double.parseDouble(at.cfg.getProperty("autoshot_every", "0").trim());
        autoWidth = at.num("autoshot_width", 640);
        autoMax = at.num("autoshot_max", 300);
        for (int i = 0; i < lines.size(); i++) {
            String s = lines.get(i).strip();
            if (s.isEmpty() || s.startsWith("#")) continue;
            steps.add(parse(s, i + 1));
        }
    }

    private static Step parse(String s, int no) {
        Matcher m = LINE.matcher(s);
        m.matches();
        Map<String, String> opt = new LinkedHashMap<>();
        for (String kv : m.group(2).trim().split("\\s+")) {
            int e = kv.indexOf('=');
            if (e > 0) opt.put(kv.substring(0, e), kv.substring(e + 1));
        }
        String op = m.group(1).toLowerCase(Locale.ROOT), rest = m.group(3);
        // у шагов без регулярки и команды ключи можно писать и в конце строки
        if (TAIL_OPTS.contains(op)) {
            Matcher t;
            while ((t = TAIL.matcher(rest)).find()) {
                opt.put(t.group(2), t.group(3));
                rest = rest.substring(0, t.start());
            }
        }
        return new Step(no, s, op, opt, rest.strip());
    }

    static Script load(AutoTest at) {
        String name = at.cfg.getProperty("script", "").trim();
        if (name.isEmpty()) {
            String world = at.cfg.getProperty("world", "").trim();
            if (world.isEmpty()) {
                at.line("world_missing=");
                return null;
            }
            return new Script(at, AutoTest.legacy(at.cfg), true);
        }
        Path p = Path.of(name);
        if (!p.isAbsolute()) {
            Path dir = FMLPaths.CONFIGDIR.get().resolve("cld_autotest");
            p = Files.exists(dir.resolve(name)) ? dir.resolve(name) : FMLPaths.GAMEDIR.get().resolve(name);
        }
        try {
            List<String> lines = Files.readAllLines(p, StandardCharsets.UTF_8);
            at.line("script " + p.getFileName() + " (" + lines.size() + " строк)");
            Script sc = new Script(at, lines, "quit".equals(at.cfg.getProperty("onfail", "continue").trim()));
            sc.resumeSetup(p.getFileName().toString());
            return sc;
        } catch (IOException e) {
            at.line("script_missing=" + p);
            return null;
        }
    }

    void frame(long dt) {
        if (measuring) frames.add(dt);
        if (pausing) pauseFrames.add(dt);
    }

    void summary() {
        if (rec != null) jfrStop();
        at.line("steps ok=" + ok + " fail=" + failed + " of=" + steps.size() + (deaths > 0 ? " deaths=" + deaths : ""));
    }

    // true когда сценарий кончился
    boolean tick(Minecraft mc) {
        move(mc);
        // пока игрок мёртв и возрождается, шаги ждут (не дольше 20 с)
        if (res != null && watch(mc)) return false;
        boolean next = false;
        if (shotFor != null) {
            if (!autoShot(mc)) return false;
            if (end(shotFor)) return true;
            next = true;
        }
        // мгновенные шаги идут подряд в одном тике
        for (int guard = 0; guard < 64; guard++) {
            if (!next && idx >= 0 && idx < steps.size()) {
                Step s = steps.get(idx);
                Boolean r;
                try {
                    r = run(mc, s);
                } catch (IllegalStateException e) {
                    if ("crash".equals(s.op)) throw e;
                    r = fail("ошибка " + e);
                } catch (Exception e) {
                    r = fail("ошибка " + e);
                }
                if (r == null) return false;
                if (r) ok++;
                else failed++;
                cur.ok = r;
                cur.sec = secs();
                cur.info = lastInfo + stepDeath;
                if (!r && res != null && s.no > 0 && res.get("first_fail").isEmpty()) {
                    res.put("first_fail", s.no);
                    res.put("first_fail_text", s.text);
                }
                if (wantShot(s)) {
                    // снимок на следующих тиках, когда кадр после шага нарисован
                    shotFor = s;
                    shotT0 = System.nanoTime();
                    wait = 0;
                    return false;
                }
                if (end(s)) return true;
            }
            next = false;
            idx++;
            if (idx >= steps.size()) return true;
            st = 0;
            tmp = null;
            wait = 0;
            lastInfo = "";
            t0 = System.nanoTime();
            markPrev = markCur;
            markCur = new long[] {at.probe.log.pos(), at.probe.chat.pos(), at.probe.titles.pos(), at.probe.replies.pos()};
            Step n = steps.get(idx);
            stepDeath = "";
            if (res != null && n.no > 0) {
                // шаг на диск до того, как он начнётся: если игра на нём упадёт или зависнет, продолжим с него
                res.put("step", n.no);
                res.put("text", n.text);
                res.put("status", "running");
                snap(mc);
                res.save();
            }
            cur = new Result();
            cur.no = n.no;
            cur.text = n.text;
            cur.op = n.op;
            results.add(cur);
            at.line("step " + n.no + ": " + n.text);
        }
        return false;
    }

    // шаг записан: конец сценария по quit или по первой ошибке при onfail=quit
    private boolean end(Step s) {
        shotFor = null;
        at.writeReport(false);
        if (!cur.ok && stopOnFail) stoppedOnFail = true;
        return "quit".equals(s.op) || (!cur.ok && stopOnFail);
    }

    private boolean wantShot(Step s) {
        String o = s.opt.get("auto");
        if (o != null) return Boolean.parseBoolean(o);
        return autoAll ? !autoSkip.contains(s.op) : autoOps.contains(s.op);
    }

    // true когда снимок сделан или пропущен
    private boolean autoShot(Minecraft mc) {
        double since = (System.nanoTime() - shotT0) / 1e9;
        // после перемещения ждём прорисовки чанков, но не дольше 5 с
        if (MOVES.contains(shotFor.op) && mc.level != null && mc.screen == null && since < 5 && !chunksReady(mc)) return false;
        if (since < 0.1 || ++wait < 3 && !MOVES.contains(shotFor.op)) return false;
        if (autoCount >= autoMax) {
            if (autoCount++ == autoMax) at.line("  autoshot: достигнут предел " + autoMax + " снимков");
            return true;
        }
        if ((System.nanoTime() - lastAuto) / 1e9 < autoEvery) return true;
        lastAuto = System.nanoTime();
        autoCount++;
        String name = String.format("%03d-%s.png", shotFor.no, shotFor.op);
        cur.shot = "shots/" + name;
        save(mc, at.runDir.resolve("shots").resolve(name), autoWidth);
        at.line("  shot " + cur.shot);
        return true;
    }

    // кадр в png, уменьшенный до ширины width (0 полный размер), запись в фоне
    private void save(Minecraft mc, Path file, int width) {
        com.mojang.blaze3d.platform.NativeImage img = Screenshot.takeScreenshot(mc.getMainRenderTarget());
        com.mojang.blaze3d.platform.NativeImage out = img;
        if (width > 0 && img.getWidth() > width) {
            out = new com.mojang.blaze3d.platform.NativeImage(width, Math.max(1, img.getHeight() * width / img.getWidth()), false);
            img.resizeSubRectTo(0, 0, img.getWidth(), img.getHeight(), out);
            img.close();
        }
        com.mojang.blaze3d.platform.NativeImage fin = out;
        net.minecraft.Util.ioPool().execute(() -> {
            try {
                Files.createDirectories(file.getParent());
                fin.writeToFile(file);
            } catch (Exception e) {
                AutoTest.LOG.warn("AUTOTEST не записать {}", file, e);
            } finally {
                fin.close();
            }
        });
    }

    private double secs() { return (System.nanoTime() - t0) / 1e9; }

    private Boolean fail(String why) {
        at.line("  FAIL " + why);
        lastInfo = "FAIL " + why;
        return false;
    }

    private Boolean done(String what) {
        at.line(String.format("  ok %.1fs%s", secs(), what == null || what.isEmpty() ? "" : " " + what));
        lastInfo = what == null ? "" : what;
        return true;
    }

    private static double dur(String s, double def) {
        if (s == null || s.isBlank()) return def;
        s = s.trim().toLowerCase(Locale.ROOT);
        double k = 1;
        if (s.endsWith("ms")) {
            k = 0.001;
            s = s.substring(0, s.length() - 2);
        } else if (s.endsWith("m")) {
            k = 60;
            s = s.substring(0, s.length() - 1);
        } else if (s.endsWith("s")) s = s.substring(0, s.length() - 1);
        return Double.parseDouble(s) * k;
    }

    private boolean late(Step s, double def) { return secs() > dur(s.opt.get("t"), def); }

    private boolean flag(Step s, String k, boolean def) { return Boolean.parseBoolean(s.opt.getOrDefault(k, String.valueOf(def))); }

    // null: шаг ещё идёт, true: выполнен, false: не выполнен
    private Boolean run(Minecraft mc, Step s) throws Exception {
        String a = s.rest;
        switch (s.op) {
            case "log" -> { return done(null); }
            case "quit" -> { return done(null); }
            case "wait" -> { return secs() < dur(a, 1) ? null : done(null); }
            case "open" -> { return open(mc, s); }
            case "newworld" -> { return newWorld(mc, s); }
            case "setup" -> {
                if (st == 0) {
                    String all = at.cfg.getProperty("setup", SETUP);
                    List<CompletableFuture<?>> fs = new ArrayList<>();
                    for (String c : all.split(";")) if (!c.isBlank()) fs.add(command(mc, c.trim()));
                    if (fs.contains(null)) return fail("нет мира");
                    tmp = CompletableFuture.allOf(fs.toArray(new CompletableFuture[0]));
                    st = 1;
                }
                return ((CompletableFuture<?>) tmp).isDone() ? done(null) : late(s, 30) ? fail("команды не выполнились") : null;
            }
            case "cmd", "tp" -> {
                if (st == 0) {
                    tmp = command(mc, s.op.equals("tp") ? "tp @s " + a : a);
                    if (tmp == null) return fail("нет мира");
                    st = 1;
                }
                return ((CompletableFuture<?>) tmp).isDone() ? done(null) : late(s, 30) ? fail("команда не выполнилась") : null;
            }
            case "ccmd" -> {
                if (mc.player == null) return fail("нет мира");
                mc.player.connection.sendCommand(a.startsWith("/") ? a.substring(1) : a);
                return done(null);
            }
            case "chat" -> {
                if (mc.player == null) return fail("нет мира");
                mc.player.connection.sendChat(a);
                return done(null);
            }
            case "wait_log", "wait_chat", "wait_title", "wait_reply" -> {
                int k = switch (s.op) { case "wait_log" -> 0; case "wait_chat" -> 1; case "wait_title" -> 2; default -> 3; };
                Probe.Feed f = k == 0 ? at.probe.log : k == 1 ? at.probe.chat : k == 2 ? at.probe.titles : at.probe.replies;
                if (tmp == null) tmp = Pattern.compile(a);
                // ищем с начала прошлого шага: строка могла прийти сразу после команды
                // since=start: с самого запуска игры (строка могла пройти, пока грузился мир)
                String since = s.opt.getOrDefault("since", "");
                long from = "start".equals(since) ? 0 : "step".equals(since) ? markCur[k] : markPrev[k];
                String hit = f.find(from, (Pattern) tmp);
                if (hit != null) return done("\"" + cut(hit) + "\"");
                return late(s, 120) ? fail("не дождался") : null;
            }
            case "wait_screen" -> {
                String now = mc.screen == null ? "none" : mc.screen.getClass().getName() + " " + mc.screen.getTitle().getString();
                if (Pattern.compile(a).matcher(now).find()) return done(now);
                return late(s, 30) ? fail("экран " + now) : null;
            }
            case "wait_chunks" -> {
                if (mc.level == null) return fail("нет мира");
                if (chunksReady(mc)) return done("sections " + mc.levelRenderer.countRenderedSections());
                return late(s, 120) ? fail("секции не собрались") : null;
            }
            case "look" -> {
                if (mc.player == null) return fail("нет мира");
                String[] p = a.split("\\s+");
                // держим поворот несколько тиков: пакет телепорта от сервера мог прийти позже и вернуть старый
                mc.player.setYRot(Float.parseFloat(p[0]));
                if (p.length > 1) mc.player.setXRot(Float.parseFloat(p[1]));
                mc.player.yRotO = mc.player.getYRot();
                mc.player.xRotO = mc.player.getXRot();
                return ++wait < 5 ? null : done(null);
            }
            case "surface" -> { return surface(mc, s); }
            case "shot" -> { return shot(mc, s); }
            case "view" -> { return view(mc, s); }
            case "use_entity" -> { return useEntity(mc, s); }
            case "attack" -> { return attack(mc, s); }
            case "use_block" -> {
                if (mc.player == null || mc.gameMode == null) return fail("нет мира");
                String[] p = a.split("\\s+");
                BlockPos pos = new BlockPos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
                Direction face = p.length > 3 ? Direction.byName(p[3]) : Direction.UP;
                InteractionResult r = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(pos), face == null ? Direction.UP : face, pos, false));
                return done(r.toString());
            }
            case "click" -> { return click(mc, s); }
            case "click_at" -> {
                if (mc.screen == null) return late(s, 10) ? fail("нет экрана") : null;
                String[] p = a.split("\\s+");
                double x = Double.parseDouble(p[0]), y = Double.parseDouble(p[1]);
                mc.screen.mouseClicked(x, y, 0);
                mc.screen.mouseReleased(x, y, 0);
                return done(null);
            }
            case "type" -> {
                if (mc.screen == null) return fail("нет экрана");
                // пробел в конце строки сценария теряется, его пишут как \s
                for (char c : a.replace("\\s", " ").toCharArray()) mc.screen.charTyped(c, 0);
                return done(null);
            }
            case "press" -> {
                if (mc.screen == null) return fail("нет экрана");
                int code = switch (a.trim().toLowerCase(Locale.ROOT)) {
                    case "escape", "esc" -> 256;
                    case "enter" -> 257;
                    case "tab" -> 258;
                    case "backspace" -> 259;
                    case "up" -> 265;
                    case "down" -> 264;
                    case "left" -> 263;
                    case "right" -> 262;
                    default -> Integer.parseInt(a.trim());
                };
                mc.screen.keyPressed(code, 0, 0);
                return done(null);
            }
            case "key" -> {
                for (KeyMapping km : mc.options.keyMappings) {
                    if (km.getName().equals(a) || Component.translatable(km.getName()).getString().equalsIgnoreCase(a)) {
                        Field f = KeyMapping.class.getDeclaredField("clickCount");
                        f.setAccessible(true);
                        f.setInt(km, f.getInt(km) + 1);
                        return done(km.getName());
                    }
                }
                return fail("нет клавиши " + a);
            }
            case "hold" -> {
                // клавиша зажата до шага hold <клавиша> off: приседание, бег, зажатая атака
                String[] p = a.split("\\s+");
                boolean down = p.length < 2 || !p[1].equals("off");
                for (KeyMapping km : mc.options.keyMappings) {
                    if (km.getName().equals(p[0]) || Component.translatable(km.getName()).getString().equalsIgnoreCase(p[0])) {
                        km.setDown(down);
                        return done(km.getName() + (down ? " зажата" : " отпущена"));
                    }
                }
                return fail("нет клавиши " + p[0]);
            }
            case "close" -> {
                if (mc.screen != null) mc.screen.onClose();
                return done(null);
            }
            case "screen" -> {
                dumpScreen(mc);
                return done(null);
            }
            case "mark" -> {
                at.probe.mark(a.isBlank() ? "mark" + s.no : a);
                return done(null);
            }
            case "endmark" -> {
                at.probe.close();
                return done(null);
            }
            case "spin" -> {
                spin = Double.parseDouble(a.isBlank() ? "0.5" : a);
                fly = 0;
                return done(null);
            }
            case "fly" -> {
                fly = Double.parseDouble(a.isBlank() ? "1" : a);
                return done(null);
            }
            case "respawn" -> {
                respawn = !a.trim().equals("off");
                return done(null);
            }
            case "focus" -> {
                at.probe.focus = !a.trim().equals("off");
                return done(null);
            }
            case "jfr" -> {
                if (a.trim().equals("stop")) jfrStop();
                else jfrStart();
                return done(null);
            }
            case "save" -> {
                MinecraftServer srv = mc.getSingleplayerServer();
                if (srv == null) return fail("нет мира");
                if (st == 0) {
                    // как save-all flush: чанки, игроки и данные мира на диск
                    tmp = srv.submit(() -> srv.saveEverything(false, true, true));
                    st = 1;
                }
                return ((CompletableFuture<?>) tmp).isDone() ? done(null) : late(s, 300) ? fail("не сохранился") : null;
            }
            case "measure" -> { return measure(mc, s); }
            case "crash" -> {
                // нарочный сбой игры, чтобы проверить разбор крашей
                at.writeReport(false);
                throw new IllegalStateException("cld_autotest: шаг crash, нарочный сбой");
            }
            case "menu" -> {
                if (mc.level == null) return fail("нет мира");
                mc.pauseGame(false);
                return done(null);
            }
            case "leave" -> {
                // как кнопка Сохранить и выйти в меню паузы, но не из тика: задачей главного потока после тика
                if (st == 0) {
                    if (mc.level == null) return fail("нет мира");
                    st = 1;
                    leaveSaved = null;
                    mc.tell(() -> leaveSaved = at.leaveWorld(mc));
                }
                if (leaveSaved != null && mc.level == null && mc.getSingleplayerServer() == null) {
                    return leaveSaved ? done(null) : fail("мир закрыт, но строки о сохранении в логе нет");
                }
                return late(s, 120) ? fail("не вышел из мира, экран " + (mc.screen == null ? "none" : mc.screen.getClass().getName())) : null;
            }
            case "pause" -> {
                if (st == 0) {
                    mc.pauseGame(false);
                    pauseFrames.clear();
                    pausing = true;
                    st = 1;
                }
                if (secs() < dur(a, 15)) return null;
                pausing = false;
                at.stats("pause", pauseFrames);
                if (mc.screen instanceof PauseScreen) mc.setScreen(null);
                return done(null);
            }
            default -> { return fail("нет такого шага " + s.op); }
        }
    }

    // ---- страховка: шаг на диске, возрождение, продолжение прогона

    Resume res;
    private boolean respawn, dead, stoppedOnFail;
    private int deaths, deadTicks;
    private String stepDeath = "";
    // где игрок стоял живым в последний раз: туда возвращаем после возрождения
    private String aliveDim;
    private double ax, ay, az;
    private float ayaw, apitch;

    // настройки resume и resume_step, поиск шага прошлого прогона, шаги восстановления перед ним
    private void resumeSetup(String script) {
        respawn = Boolean.parseBoolean(at.cfg.getProperty("respawn", "true").trim());
        res = new Resume(script);
        String mode = at.cfg.getProperty("resume", "auto").trim();
        int manual = at.num("resume_step", 0);
        String status = res.get("status");
        if (!status.isEmpty()) at.line("resume: прошлый прогон " + res.get("run") + ": " + status + ", шаг " + res.get("step") + ": " + res.get("text"));
        if (status.equals("running")) aborted();
        int target = -1;
        if (mode.equals("false") || mode.equals("off")) {
            if (res.unfinished()) at.line("resume: resume=false, начинаю сначала");
        } else if (manual > 0) {
            target = find(manual, null);
        } else if (res.unfinished()) {
            target = find(res.num("step"), res.get("text"));
        } else if (mode.equals("fail") && res.num("first_fail") > 0) {
            target = find(res.num("first_fail"), res.get("first_fail_text"));
        }
        Resume old = new Resume(script);
        res.reset();
        res.put("script", script);
        res.put("run", at.runDir);
        res.put("started_ms", at.startedMs);
        res.put("status", "running");
        if (target <= 0) {
            res.save();
            return;
        }
        Step ts = steps.get(target);
        List<Step> pre = new ArrayList<>();
        String world = old.get("world");
        if (!world.isEmpty() && !ts.op.equals("open") && !ts.op.equals("newworld")) {
            pre.add(pre("open " + world));
            if (!old.get("gamemode").isEmpty()) pre.add(pre("cmd gamemode " + old.get("gamemode")));
            if (!old.get("x").isEmpty())
                pre.add(pre("cmd execute in " + old.get("dim") + " run tp @s " + old.get("x") + " " + old.get("y") + " " + old.get("z") + " " + old.get("yaw") + " " + old.get("pitch")));
        }
        // шаги с ключом resume=true (режим, правила, эффекты) повторяются перед продолжением
        for (int i = 0; i < target; i++) if (flag(steps.get(i), "resume", false)) pre.add(steps.get(i));
        at.line("resume: продолжаю с шага " + ts.no + ": " + ts.text + " (шагов восстановления " + pre.size() + ", пропущено " + target + ")");
        res.put("resumed_from", old.get("run"));
        steps.subList(0, target).clear();
        steps.addAll(0, pre);
        res.save();
    }

    private static Step pre(String text) {
        Step s = parse(text, 0);
        return new Step(0, "(resume) " + text, s.op(), s.opt(), s.rest());
    }

    // шаг прошлого прогона в сценарии: та же строка с тем же текстом, иначе ближайшая с тем же текстом
    // (сценарий могли поправить), иначе первая строка не раньше номера
    private int find(int no, String text) {
        if (text != null && !text.isEmpty()) {
            for (int i = 0; i < steps.size(); i++) if (steps.get(i).no == no && steps.get(i).text.equals(text)) return i;
            int best = -1;
            for (int i = 0; i < steps.size(); i++)
                if (steps.get(i).text.equals(text) && (best < 0 || Math.abs(steps.get(i).no - no) < Math.abs(steps.get(best).no - no))) best = i;
            if (best >= 0) {
                at.line("resume: сценарий изменён, шаг \"" + text + "\" теперь на строке " + steps.get(best).no);
                return best;
            }
            at.line("resume: шага \"" + text + "\" в сценарии больше нет, беру строку " + no);
        }
        for (int i = 0; i < steps.size(); i++) if (steps.get(i).no >= no) return i;
        return -1;
    }

    // прошлый прогон оборвался без отчёта (сбой JVM, kill, выключение): stop.md в его папку по hs_err и краш-репорту
    private void aborted() {
        long since = 0;
        try {
            since = Long.parseLong(res.get("started_ms"));
        } catch (NumberFormatException ignored) {}
        Path game = FMLPaths.GAMEDIR.get();
        StringBuilder extra = new StringBuilder();
        Path hs = Resume.newest(game, "hs_err_pid", since);
        Path cr = Resume.newest(game.resolve("crash-reports"), "crash-", since);
        if (hs != null) extra.append(Resume.hsErrHead(hs)).append("\n\n");
        if (cr != null) extra.append(Resume.crashHead(cr));
        String why = hs != null ? "сбой JVM (hs_err), игра закрылась без отчёта" : cr != null ? "краш игры без отчёта автотеста" : "игра оборвалась без отчёта (закрыли процесс, сбой или выключение)";
        at.line("resume: прошлый прогон оборвался на шаге " + res.get("step") + ": " + why);
        res.put("status", "aborted");
        String run = res.get("run");
        Resume.writeStop(run.isEmpty() ? null : Path.of(run), "aborted", why, res, null, null, extra.toString());
    }

    // каждый тик: где стоит игрок (на диск при следующем шаге), смерть и возрождение. true: шаги ждут
    private boolean watch(Minecraft mc) {
        if (mc.player == null) return false;
        if (mc.screen instanceof net.minecraft.client.gui.screens.DeathScreen ds) {
            if (!dead) {
                dead = true;
                deadTicks = 0;
                deaths++;
                res.put("deaths", deaths);
                String why = deathText(ds);
                at.line("death: " + why + (respawn ? ", возрождаю" : ", respawn off"));
                stepDeath = " (смерть игрока: " + why + ")";
            }
            if (!respawn) return false;
            // возрождение как кнопкой; если ответа нет, повторяем раз в 2 с
            if (mc.player.isAlive()) mc.setScreen(null);
            else if (deadTicks % 40 == 0) mc.player.respawn();
            return deadTicks++ < 400;
        }
        if (dead && mc.player.isAlive()) {
            dead = false;
            if (aliveDim != null && Boolean.parseBoolean(at.cfg.getProperty("respawn_back", "true").trim())) {
                at.line("death: возрождён, возвращаю на место смерти");
                command(mc, String.format(Locale.ROOT, "execute in %s run tp @s %.2f %.2f %.2f %.1f %.1f", aliveDim, ax, ay, az, ayaw, apitch));
            }
            return false;
        }
        if (!dead && mc.player.isAlive() && mc.player.tickCount % 10 == 0) {
            aliveDim = mc.player.level().dimension().location().toString();
            ax = mc.player.getX();
            ay = mc.player.getY();
            az = mc.player.getZ();
            ayaw = mc.player.getYRot();
            apitch = mc.player.getXRot();
        }
        return false;
    }

    private static String deathText(net.minecraft.client.gui.screens.DeathScreen ds) {
        try {
            Field f = net.minecraft.client.gui.screens.DeathScreen.class.getDeclaredField("causeOfDeath");
            f.setAccessible(true);
            Object c = f.get(ds);
            if (c instanceof Component comp && !comp.getString().isBlank()) return comp.getString();
        } catch (Exception ignored) {}
        return ds.getTitle().getString();
    }

    // где игрок сейчас: мир, измерение, место, режим, здоровье, экран
    void snap(Minecraft mc) {
        if (res == null) return;
        res.put("screen", mc.screen == null ? "none" : mc.screen.getClass().getName() + " " + mc.screen.getTitle().getString());
        MinecraftServer srv = mc.getSingleplayerServer();
        if (srv == null || mc.player == null || mc.gameMode == null) return;
        Path w = srv.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize().getFileName();
        if (w != null) res.put("world", w.toString());
        boolean useAlive = (dead || !mc.player.isAlive()) && aliveDim != null;
        res.put("dim", useAlive ? aliveDim : mc.player.level().dimension().location().toString());
        res.put("x", String.format(Locale.ROOT, "%.2f", useAlive ? ax : mc.player.getX()));
        res.put("y", String.format(Locale.ROOT, "%.2f", useAlive ? ay : mc.player.getY()));
        res.put("z", String.format(Locale.ROOT, "%.2f", useAlive ? az : mc.player.getZ()));
        res.put("yaw", String.format(Locale.ROOT, "%.1f", useAlive ? ayaw : mc.player.getYRot()));
        res.put("pitch", String.format(Locale.ROOT, "%.1f", useAlive ? apitch : mc.player.getXRot()));
        res.put("gamemode", mc.gameMode.getPlayerMode().getName());
        res.put("health", String.format(Locale.ROOT, "%.1f", mc.player.getHealth()));
    }

    // конец сценария: дошёл до конца или остановился на проваленном шаге (onfail=quit), тогда следующий запуск начнёт с него
    void finishState(Minecraft mc) {
        if (res == null) return;
        snap(mc);
        if (stoppedOnFail) {
            res.put("status", "failed");
            res.save();
            at.stop("fail", "шаг не выполнен, onfail=quit: " + (cur == null ? "" : cur.text + ": " + cur.info), null);
        } else {
            res.put("status", "finished");
            res.save();
        }
    }

    // шаг и состояние на диск, когда что-то случилось не в тике (зависание, закрытие игры)
    void markStatus(String status) {
        if (res == null) return;
        res.put("status", status);
        res.save();
    }

    private int lastSections = -1;

    // чанки у игрока пришли, секции собраны, и их число не меняется секунду
    private boolean chunksReady(Minecraft mc) {
        int n = mc.levelRenderer.countRenderedSections();
        boolean ok = mc.player != null && mc.level.hasChunk(mc.player.getBlockX() >> 4, mc.player.getBlockZ() >> 4)
                && mc.levelRenderer.hasRenderedAllSections() && n > 0 && n == lastSections && secs() > 1;
        lastSections = n;
        wait = ok ? wait + 1 : 0;
        return wait >= 20;
    }

    private volatile Boolean leaveSaved;

    private static String cut(String s) { return s.length() > 200 ? s.substring(0, 200) + "..." : s; }

    // поворот камеры или полёт на север, пока идут шаги
    private void move(Minecraft mc) {
        if (mc.player == null) return;
        if (fly > 0) {
            mc.player.setYRot(180);
            mc.player.setPos(mc.player.getX(), mc.player.getY(), mc.player.getZ() - fly);
        } else if (spin != 0) mc.player.setYRot(mc.player.getYRot() + (float) spin);
    }

    // команда на встроенном сервере от имени игрока (уровень прав 4), ответы в ленту replies
    private CompletableFuture<?> command(Minecraft mc, String cmd) {
        MinecraftServer srv = mc.getSingleplayerServer();
        if (srv == null) return null;
        String c = cmd.startsWith("/") ? cmd.substring(1) : cmd;
        at.line("cmd: " + c);
        CommandSource src = new CommandSource() {
            @Override
            public void sendSystemMessage(Component m) {
                at.line("reply: " + m.getString());
                at.probe.replies.add(m.getString());
            }

            @Override
            public boolean acceptsSuccess() { return true; }

            @Override
            public boolean acceptsFailure() { return true; }

            @Override
            public boolean shouldInformAdmins() { return false; }
        };
        var uuid = mc.player == null ? null : mc.player.getUUID();
        return srv.submit(() -> {
            ServerPlayer sp = uuid == null ? null : srv.getPlayerList().getPlayer(uuid);
            CommandSourceStack stack = (sp != null ? sp.createCommandSourceStack() : srv.createCommandSourceStack()).withSource(src).withPermission(4);
            srv.getCommands().performPrefixedCommand(stack, c);
            return null;
        });
    }

    private boolean inWorld(Minecraft mc) { return mc.level != null && mc.player != null && mc.screen == null; }

    // экран подтверждения при открытии или создании мира (экспериментальные настройки): соглашаемся
    private void confirm(Minecraft mc) throws Exception {
        if (mc.screen instanceof ConfirmScreen cs) {
            Field f = ConfirmScreen.class.getDeclaredField("callback");
            f.setAccessible(true);
            at.line("  confirm: " + cs.getTitle().getString());
            ((it.unimi.dsi.fastutil.booleans.BooleanConsumer) f.get(cs)).accept(true);
        }
        // окно с тремя кнопками у мира с другого сервера: идём без копии
        if (mc.screen instanceof net.minecraft.client.gui.screens.BackupConfirmScreen bs) {
            Field f = net.minecraft.client.gui.screens.BackupConfirmScreen.class.getDeclaredField("onProceed");
            f.setAccessible(true);
            at.line("  confirm: " + bs.getTitle().getString());
            ((net.minecraft.client.gui.screens.BackupConfirmScreen.Listener) f.get(bs)).proceed(false, false);
        }
    }

    private Boolean worldLoaded(Minecraft mc, Step s) throws Exception {
        confirm(mc);
        if (!inWorld(mc)) return late(s, 600) ? fail("мир не загрузился") : null;
        at.line("world_load_ms=" + (long) (secs() * 1000));
        return done(mc.getSingleplayerServer() == null ? "" : mc.getSingleplayerServer().getWorldData().getLevelName());
    }

    private Boolean open(Minecraft mc, Step s) throws Exception {
        if (st == 0) {
            String w = s.rest.trim();
            if (mc.level != null) return fail("уже в мире");
            if (w.isEmpty() || !mc.getLevelSource().levelExists(w)) {
                at.line("world_missing=" + w);
                return fail("нет мира " + w);
            }
            st = 1;
            mc.createWorldOpenFlows().openWorld(w, () -> at.line("world_open_cancelled"));
            return null;
        }
        return worldLoaded(mc, s);
    }

    // новый мир через обычный экран создания: моды, которые его меняют (тип tcw по умолчанию), работают как у игрока
    private Boolean newWorld(Minecraft mc, Step s) throws Exception {
        switch (st) {
            case 0 -> {
                if (mc.level != null) return fail("уже в мире");
                String name = s.opt.getOrDefault("name", "autotest");
                // replace удаляет только тестовые миры, чьё имя начинается с autotest
                if (flag(s, "replace", false) && name.startsWith("autotest") && mc.getLevelSource().levelExists(name)) {
                    try (var acc = mc.getLevelSource().createAccess(name)) {
                        acc.deleteLevel();
                    }
                    at.line("  удалён старый мир " + name);
                }
                CreateWorldScreen.openFresh(mc, mc.screen);
                st = 1;
                return null;
            }
            case 1 -> {
                if (!(mc.screen instanceof CreateWorldScreen cws)) return late(s, 60) ? fail("экран создания мира не открылся") : null;
                WorldCreationUiState u = cws.getUiState();
                u.setName(s.opt.getOrDefault("name", "autotest"));
                String mode = s.opt.get("mode");
                if (mode != null) u.setGameMode(WorldCreationUiState.SelectedGameMode.valueOf(mode.toUpperCase(Locale.ROOT)));
                String diff = s.opt.get("difficulty");
                if (diff != null && Difficulty.byName(diff) != null) u.setDifficulty(Difficulty.byName(diff));
                u.setAllowCommands(flag(s, "cheats", true));
                if (s.opt.containsKey("seed")) u.setSeed(s.opt.get("seed"));
                if (s.opt.containsKey("structures")) u.setGenerateStructures(flag(s, "structures", true));
                String type = s.opt.get("type");
                if (type != null) {
                    String want = switch (type) {
                        case "tcw", "telipailo" -> "tcw:telipailo";
                        case "islands" -> "tcw:islands";
                        case "normal", "flat", "amplified", "large_biomes", "single_biome_surface" -> "minecraft:" + type;
                        default -> type;
                    };
                    WorldCreationUiState.WorldTypeEntry found = null;
                    List<WorldCreationUiState.WorldTypeEntry> all = new ArrayList<>(u.getNormalPresetList());
                    all.addAll(u.getAltPresetList());
                    for (var en : all) {
                        String id = en.preset().unwrapKey().map(k -> k.location().toString()).orElse("");
                        if (id.equals(want) || en.describePreset().getString().equalsIgnoreCase(type)) found = en;
                    }
                    if (found == null) {
                        st = 9;
                        cws.onClose();
                        return fail("нет типа мира " + type);
                    }
                    u.setWorldType(found);
                }
                WorldCreationUiState.WorldTypeEntry wt = u.getWorldType();
                at.line("  world=" + u.getTargetFolder() + " type=" + (wt == null ? "?" : wt.preset().unwrapKey().map(k -> k.location().toString()).orElse("?"))
                        + " mode=" + u.getGameMode() + " cheats=" + u.isAllowCommands() + " seed=" + u.getSeed());
                Method m = CreateWorldScreen.class.getDeclaredMethod("onCreate");
                m.setAccessible(true);
                m.invoke(cws);
                st = 2;
                return null;
            }
            default -> { return worldLoaded(mc, s); }
        }
    }

    // точка на поверхности: x z (можно ~ и ~N) или random R, dry=true только суша, up=N над землёй
    private Boolean surface(Minecraft mc, Step s) throws Exception {
        MinecraftServer srv = mc.getSingleplayerServer();
        if (srv == null || mc.player == null) return fail("нет мира");
        if (st == 0) {
            String[] p = s.rest.trim().split("\\s+");
            boolean dry = flag(s, "dry", false);
            double up = Double.parseDouble(s.opt.getOrDefault("up", "1"));
            double px = mc.player.getX(), pz = mc.player.getZ();
            boolean random = p[0].equals("random");
            int r = random ? Integer.parseInt(p.length > 1 ? p[1] : "1000") : 0;
            float yaw = !random && p.length > 2 ? Float.parseFloat(p[2]) : mc.player.getYRot();
            float pitch = !random && p.length > 3 ? Float.parseFloat(p[3]) : mc.player.getXRot();
            int x0 = random ? 0 : (int) Math.floor(coord(p[0], px)), z0 = random ? 0 : (int) Math.floor(coord(p[1], pz));
            var uuid = mc.player.getUUID();
            long seed = Long.parseLong(s.opt.getOrDefault("seed", String.valueOf(System.nanoTime())));
            tmp = srv.submit(() -> {
                ServerPlayer sp = srv.getPlayerList().getPlayer(uuid);
                ServerLevel lvl = sp.serverLevel();
                java.util.Random rnd = new java.util.Random(seed);
                for (int i = 0; i < (random ? 64 : 1); i++) {
                    int x = random ? (int) px + rnd.nextInt(2 * r + 1) - r : x0;
                    int z = random ? (int) pz + rnd.nextInt(2 * r + 1) - r : z0;
                    lvl.getChunk(x >> 4, z >> 4);
                    int y = lvl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    if (dry && !lvl.getFluidState(new BlockPos(x, y - 1, z)).isEmpty()) continue;
                    sp.teleportTo(lvl, x + 0.5, y + up, z + 0.5, yaw, pitch);
                    // в творческом зависаем в воздухе, а не падаем
                    if (sp.getAbilities().mayfly && up > 1) {
                        sp.getAbilities().flying = true;
                        sp.onUpdateAbilities();
                    }
                    return x + " " + y + " " + z + " " + lvl.getBiome(new BlockPos(x, y, z)).unwrapKey().map(k -> k.location().toString()).orElse("?");
                }
                return null;
            });
            st = 1;
        }
        CompletableFuture<?> f = (CompletableFuture<?>) tmp;
        if (!f.isDone()) return late(s, 120) ? fail("долго ищу точку") : null;
        Object r = f.get();
        return r == null ? fail("не нашёл сухой точки") : done("surface " + r);
    }

    private static double coord(String s, double cur) {
        if (s.startsWith("~")) return cur + (s.length() > 1 ? Double.parseDouble(s.substring(1)) : 0);
        return Double.parseDouble(s);
    }

    // Облёт точки: n снимков с круга радиуса r на высоте h над землёй, камера смотрит в центр, и один снимок сверху с высоты top.
    // view x z [r=70] [h=35] [n=4] [top=120] имя. Файлы screenshots/<шаг>-<имя>-<номер или top>.png в папке прогона
    private Boolean view(Minecraft mc, Step s) throws Exception {
        MinecraftServer srv = mc.getSingleplayerServer();
        if (srv == null || mc.player == null) return fail("нет мира");
        // ключи k=v могут стоять где угодно в строке, остальное по порядку: x, z, имя
        List<String> pos = new ArrayList<>();
        for (String tok : s.rest.trim().split("\\s+")) {
            int e = tok.indexOf('=');
            if (e > 0) s.opt.put(tok.substring(0, e), tok.substring(e + 1));
            else if (!tok.isEmpty()) pos.add(tok);
        }
        String[] p = pos.toArray(new String[0]);
        if (p.length < 2) return fail("нужны x и z");
        int n = Integer.parseInt(s.opt.getOrDefault("n", "4"));
        double rad = Double.parseDouble(s.opt.getOrDefault("r", "70")), h = Double.parseDouble(s.opt.getOrDefault("h", "35"));
        double top = Double.parseDouble(s.opt.getOrDefault("top", "120"));
        String name = p.length > 2 ? p[2].replaceAll("[^A-Za-z0-9_.-]", "_") : "view" + s.no;
        // st: номер снимка * 3 + фаза (0 телепорт, 1 ждём сервер, 2 ждём чанки и снимаем)
        int shot = st / 3, phase = st % 3;
        if (shot > n) return done(name + " снимков " + (n + 1));
        if (phase == 0) {
            int x0 = (int) Math.floor(coord(p[0], mc.player.getX())), z0 = (int) Math.floor(coord(p[1], mc.player.getZ()));
            var uuid = mc.player.getUUID();
            boolean fromTop = shot == n;
            double ang = Math.PI * 2 * shot / Math.max(1, n);
            tmp = srv.submit(() -> {
                ServerPlayer sp = srv.getPlayerList().getPlayer(uuid);
                ServerLevel lvl = sp.serverLevel();
                lvl.getChunk(x0 >> 4, z0 >> 4);
                int y = lvl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x0, z0);
                double x = fromTop ? x0 + 0.5 : x0 + 0.5 + Math.cos(ang) * rad, z = fromTop ? z0 + 0.5 : z0 + 0.5 + Math.sin(ang) * rad;
                double cy = fromTop ? y + top : y + h;
                if (!fromTop) {
                    // точка круга может попасть в склон: поднимаем камеру над землёй под ней
                    int cx = (int) Math.floor(x), cz = (int) Math.floor(z);
                    lvl.getChunk(cx >> 4, cz >> 4);
                    cy = Math.max(cy, lvl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz) + 3);
                }
                float yaw = fromTop ? 180 : (float) Math.toDegrees(Math.atan2(-(x0 + 0.5 - x), z0 + 0.5 - z));
                float pitch = fromTop ? 90 : (float) Math.toDegrees(Math.atan2(cy + 1.6 - y, rad));
                sp.teleportTo(lvl, x, cy, z, yaw, pitch);
                if (sp.getAbilities().mayfly) {
                    sp.getAbilities().flying = true;
                    sp.onUpdateAbilities();
                }
                return null;
            });
            saved = mc.options.hideGui;
            mc.options.hideGui = !flag(s, "hud", false);
            if (mc.options.hideGui) mc.getToasts().clear();
            st++;
            wait = 0;
            viewT = System.nanoTime();
            return null;
        }
        if (phase == 1) {
            if (!((CompletableFuture<?>) tmp).isDone()) return (System.nanoTime() - viewT) / 1e9 > 60 ? fail("телепорт не прошёл") : null;
            st++;
            wait = 0;
            return null;
        }
        // после телепорта даём секциям собраться, но не дольше 30 с на снимок
        if (++wait < 20) return null;
        if (!chunksReady(mc) && (System.nanoTime() - viewT) / 1e9 < 30) return null;
        String file = String.format("screenshots/%03d-%s-%s.png", s.no, name, shot == n ? "top" : String.valueOf(shot + 1));
        save(mc, at.runDir.resolve(file), Integer.parseInt(s.opt.getOrDefault("width", "0")));
        if (cur.shot.isEmpty() || shot == n) cur.shot = file;
        at.line("  shot " + file);
        mc.options.hideGui = saved;
        st++;
        return null;
    }

    private boolean saved;
    private long viewT;

    // скриншот без HUD (hud=true оставить), сначала ждёт прорисовки чанков (chunks=false не ждать), имя в screenshots/autotest-<имя>-<время>.png
    private Boolean shot(Minecraft mc, Step s) {
        if (st == 0) {
            tmp = mc.options.hideGui;
            mc.options.hideGui = !flag(s, "hud", false);
            // всплывающие подсказки рисуются и без HUD, убираем их с кадра
            if (mc.options.hideGui) mc.getToasts().clear();
            st = 1;
            return null;
        }
        // ждём, пока соберутся секции вокруг (после телепорта), и ещё пару тиков, чтобы кадр без HUD нарисовался
        if (st == 1) {
            boolean ready = mc.level == null || !flag(s, "chunks", true) || chunksReady(mc);
            if (!ready && !late(s, 30)) return null;
            st = 2;
            wait = 0;
        }
        if (++wait < 3) return null;
        String name = s.rest.isBlank() ? "step" + s.no : s.rest.trim().replaceAll("[^A-Za-z0-9_.-]", "_");
        String file = String.format("%03d-%s.png", s.no, name);
        cur.shot = "screenshots/" + file;
        save(mc, at.runDir.resolve("screenshots").resolve(file), Integer.parseInt(s.opt.getOrDefault("width", "0")));
        mc.options.hideGui = (Boolean) tmp;
        return done(cur.shot);
    }

    // правый клик по ближайшей сущности, у которой id типа или имя подходят под регулярку; r радиус поиска
    // ближайшая живая сущность в радиусе r, у которой id типа или имя подходят под регулярку
    private Entity nearest(Minecraft mc, Step s) {
        Pattern p = Pattern.compile(s.rest);
        double r = Double.parseDouble(s.opt.getOrDefault("r", "16"));
        Entity best = null;
        double bd = r * r;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e == mc.player || !e.isAlive()) continue;
            double d = e.distanceToSqr(mc.player);
            if (d > bd) continue;
            String id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString();
            if (p.matcher(id).find() || p.matcher(e.getName().getString()).find()) {
                best = e;
                bd = d;
            }
        }
        return best;
    }

    private int hits;

    // удар игрока по сущности (левый клик), раз в 12 тиков, пока она не падёт или не будет n ударов.
    // Урон идёт от игрока, поэтому засчитывается там, где /kill не проходит (боец поединка cld_kingdoms)
    private Boolean attack(Minecraft mc, Step s) {
        if (mc.player == null || mc.gameMode == null) return fail("нет мира");
        int n = Integer.parseInt(s.opt.getOrDefault("n", "1"));
        Entity best = nearest(mc, s);
        if (st == 0) hits = 0;
        if (best == null) {
            if (hits > 0) return done("пала после ударов: " + hits);
            return late(s, 10) ? fail("нет сущности рядом") : null;
        }
        if (best.distanceToSqr(mc.player) > 9) {
            if (st != 1) {
                Vec3 to = best.position().add(mc.player.position().subtract(best.position()).normalize().scale(2));
                command(mc, String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", to.x, best.getY(), to.z));
                st = 1;
                wait = 0;
            }
            return ++wait > 200 ? fail("не подойти к сущности") : null;
        }
        if (st != 2) {
            st = 2;
            wait = 0;
        }
        if (wait++ % 12 != 0) return late(s, 60) ? fail("не пала за отведённое время, ударов " + hits) : null;
        if (hits >= n) return done(String.format(Locale.ROOT, "ударов %d, %s жива", hits, best.getName().getString()));
        mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, best.getEyePosition());
        mc.gameMode.attack(mc.player, best);
        mc.player.swing(InteractionHand.MAIN_HAND);
        hits++;
        return null;
    }

    private Boolean useEntity(Minecraft mc, Step s) throws Exception {
        if (mc.player == null || mc.gameMode == null) return fail("нет мира");
        Entity best = nearest(mc, s);
        double bd = best == null ? 0 : best.distanceToSqr(mc.player);
        if (best == null) return late(s, 10) ? fail("нет сущности рядом") : null;
        if (st == 0 && bd > 9) {
            // далеко для клика: подходим вплотную на сервере и ждём полсекунды
            Vec3 to = best.position().add(mc.player.position().subtract(best.position()).normalize().scale(2));
            command(mc, String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", to.x, best.getY(), to.z));
            st = 1;
            return null;
        }
        if (st == 1 && ++wait < 10) return null;
        mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, best.getEyePosition());
        InteractionResult res = mc.gameMode.interactAt(mc.player, best, new EntityHitResult(best, best.getBoundingBox().getCenter()), InteractionHand.MAIN_HAND);
        if (!res.consumesAction()) res = mc.gameMode.interact(mc.player, best, InteractionHand.MAIN_HAND);
        mc.player.swing(InteractionHand.MAIN_HAND);
        return done(BuiltInRegistries.ENTITY_TYPE.getKey(best.getType()) + " \"" + best.getName().getString() + "\" " + res);
    }

    private static void widgets(GuiEventListener l, List<AbstractWidget> out) {
        if (l instanceof AbstractWidget w) out.add(w);
        if (l instanceof ContainerEventHandler c) for (GuiEventListener ch : c.children()) widgets(ch, out);
    }

    private static List<AbstractWidget> widgets(Screen sc) {
        List<AbstractWidget> out = new ArrayList<>();
        for (GuiEventListener ch : sc.children()) widgets(ch, out);
        return out;
    }

    // клик по кнопке открытого экрана, текст кнопки по регулярке; n=2 вторая подходящая
    private Boolean click(Minecraft mc, Step s) {
        if (mc.screen != null) {
            Pattern p = Pattern.compile(s.rest);
            int n = Integer.parseInt(s.opt.getOrDefault("n", "1"));
            for (AbstractWidget w : widgets(mc.screen)) {
                if (!w.visible || !w.active || !p.matcher(w.getMessage().getString()).find() || --n > 0) continue;
                double x = w.getX() + w.getWidth() / 2.0, y = w.getY() + w.getHeight() / 2.0;
                Screen sc = mc.screen;
                sc.mouseClicked(x, y, 0);
                sc.mouseReleased(x, y, 0);
                return done("\"" + w.getMessage().getString() + "\"");
            }
        }
        if (late(s, 10)) {
            dumpScreen(mc);
            return fail("нет кнопки");
        }
        return null;
    }

    private void dumpScreen(Minecraft mc) {
        if (mc.screen == null) {
            at.line("  screen none");
            return;
        }
        at.line("  screen " + mc.screen.getClass().getName() + " \"" + mc.screen.getTitle().getString() + "\" " + mc.screen.width + "x" + mc.screen.height);
        for (AbstractWidget w : widgets(mc.screen))
            at.line(String.format("    %s \"%s\" x=%d y=%d w=%d h=%d%s%s", w.getClass().getSimpleName(), w.getMessage().getString(), w.getX(), w.getY(),
                    w.getWidth(), w.getHeight(), w.active ? "" : " off", w.visible ? "" : " hidden"));
    }

    // замер как в 0.1: кадры, раз в секунду fps, память, чанки, MSPT; скриншот на середине; JFR и Spark по настройкам
    private Boolean measure(Minecraft mc, Step s) {
        if (mc.level == null) return fail("нет мира");
        double len = dur(s.rest, at.num("measure", 60));
        if (st == 0) {
            st = 1;
            frames.clear();
            samples.clear();
            gc0 = gcCount();
            gcMs0 = gcTime();
            cpu0 = cpuNs();
            if (flag(s, "jfr", Boolean.parseBoolean(at.cfg.getProperty("jfr", "false")))) jfrStart();
            if (flag(s, "spark", Boolean.parseBoolean(at.cfg.getProperty("spark", "true")))) {
                at.sparkUsed = true;
                command(mc, "spark profiler start --thread * --timeout " + (int) Math.ceil(len));
            }
            measuring = true;
            return null;
        }
        double t = secs();
        if (++wait % 20 == 0) {
            MinecraftServer srv = mc.getSingleplayerServer();
            samples.add(String.format(Locale.ROOT, "t=%.0f fps=%d heap=%d chunks=%s entities=%d mspt=%.1f active=%b", t, mc.getFps(), AutoTest.usedMb(),
                    mc.level.getChunkSource().getLoadedChunksCount(), mc.level.getEntityCount(),
                    srv == null ? 0 : srv.getAverageTickTimeNanos() / 1e6, mc.isWindowActive()));
        }
        if (st == 1 && t > len / 2 && flag(s, "shot", true)) {
            st = 2;
            String file = String.format("screenshots/%03d-measure.png", s.no);
            cur.shot = file;
            save(mc, at.runDir.resolve(file), 0);
            at.line("screenshot " + file);
        }
        if (t < len) return null;
        measuring = false;
        long wall = System.nanoTime() - t0;
        jfrStop();
        at.line("window_active=" + mc.isWindowActive());
        at.line("render_distance=" + mc.options.getEffectiveRenderDistance());
        at.stats("world", frames);
        at.line(String.format("cpu_load=%.2f (ядер в среднем)", (double) (cpuNs() - cpu0) / wall));
        at.line("gc_count=" + (gcCount() - gc0) + " gc_ms=" + (gcTime() - gcMs0));
        at.line("heap_world_mb=" + AutoTest.usedMb() + " heap_max_mb=" + Runtime.getRuntime().maxMemory() / 1048576);
        at.line("sections " + mc.levelRenderer.getSectionStatistics());
        at.line("entities " + mc.levelRenderer.getEntityStatistics());
        for (String x : samples) at.line("  " + x);
        return done(null);
    }

    // JFR на время замера: потом qa/jfr_top.py разбирает, где тратится CPU
    private void jfrStart() {
        if (rec != null) return;
        try {
            rec = new jdk.jfr.Recording(jdk.jfr.Configuration.getConfiguration("profile"));
            rec.start();
            at.line("jfr start");
        } catch (Exception ex) {
            at.line("jfr error " + ex);
        }
    }

    private void jfrStop() {
        if (rec == null) return;
        try {
            Path p = FMLPaths.GAMEDIR.get().resolve("cld_autotest").resolve("rec-" + System.currentTimeMillis() + ".jfr");
            Files.createDirectories(p.getParent());
            rec.stop();
            rec.dump(p);
            at.line("jfr " + p);
        } catch (Exception ex) {
            at.line("jfr error " + ex);
        }
        rec.close();
        rec = null;
    }

    private static long gcCount() {
        long n = 0;
        for (GarbageCollectorMXBean b : ManagementFactory.getGarbageCollectorMXBeans()) n += Math.max(0, b.getCollectionCount());
        return n;
    }

    private static long gcTime() {
        long n = 0;
        for (GarbageCollectorMXBean b : ManagementFactory.getGarbageCollectorMXBeans()) n += Math.max(0, b.getCollectionTime());
        return n;
    }

    private static long cpuNs() {
        if (ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os) return os.getProcessCpuTime();
        return 0;
    }
}
