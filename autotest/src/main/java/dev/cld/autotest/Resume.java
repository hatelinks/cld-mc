package dev.cld.autotest;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;
import net.neoforged.fml.loading.FMLPaths;

// Страховка прогона: текущий шаг и где стоял игрок лежат на диске в cld_autotest/resume/<сценарий>.properties.
// Если игра упала, зависла или шаг провалился при onfail=quit, следующий запуск продолжает с этого шага.
// Отчёт о причине остановки пишется в stop.md в папке прогона и копией в cld_autotest/last_stop.md.
final class Resume {
    final Path file;
    private final Properties p = new Properties();

    Resume(String script) {
        String name = Path.of(script).getFileName().toString().replaceAll("[^A-Za-z0-9_.-]", "_");
        file = FMLPaths.GAMEDIR.get().resolve("cld_autotest").resolve("resume").resolve(name + ".properties");
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                p.load(r);
            } catch (IOException e) {
                AutoTest.LOG.warn("AUTOTEST не прочитать {}", file, e);
            }
        }
    }

    synchronized String get(String k) { return p.getProperty(k, ""); }

    synchronized int num(String k) {
        try {
            return Integer.parseInt(get(k).trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    synchronized void put(String k, Object v) { p.setProperty(k, String.valueOf(v)); }

    synchronized void remove(String k) { p.remove(k); }

    // прошлый прогон не дошёл до конца
    synchronized boolean unfinished() {
        String s = get("status");
        return !s.isEmpty() && !s.equals("finished");
    }

    synchronized void reset() {
        p.clear();
    }

    // пишем через временный файл: если игра упадёт посреди записи, старый файл останется целым
    synchronized void save() {
        try {
            Files.createDirectories(file.getParent());
            put("saved_ms", System.currentTimeMillis());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                p.store(w, "cld_autotest: шаг для продолжения прогона");
            }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            AutoTest.LOG.warn("AUTOTEST не записать {}", file, e);
        }
    }

    // stop.md: что случилось, на каком шаге, где был игрок, хвост отчёта и лога, стеки или начало краша
    static void writeStop(Path runDir, String kind, String reason, Resume r, List<String> report, List<String> log, String extra) {
        StringBuilder b = new StringBuilder("# Автотест остановился\n\n");
        b.append("- что: ").append(kind).append('\n');
        b.append("- причина: ").append(reason).append('\n');
        if (r != null) {
            b.append("- сценарий: ").append(r.get("script")).append('\n');
            b.append("- шаг ").append(r.get("step")).append(": ").append(r.get("text")).append('\n');
            if (!r.get("world").isEmpty())
                b.append("- игрок: мир ").append(r.get("world")).append(", ").append(r.get("dim")).append(' ').append(r.get("x")).append(' ').append(r.get("y")).append(' ')
                        .append(r.get("z")).append(", режим ").append(r.get("gamemode")).append(", здоровье ").append(r.get("health")).append('\n');
            if (!r.get("screen").isEmpty()) b.append("- экран: ").append(r.get("screen")).append('\n');
            if (!r.get("deaths").isEmpty()) b.append("- смертей игрока за прогон: ").append(r.get("deaths")).append('\n');
            b.append("- продолжение: следующий запуск с тем же сценарием начнёт с шага ").append(r.get("step"))
                    .append(" (resume=auto). Начать сначала: resume=false; с другого шага: resume_step=N\n");
            b.append("- файл шага: ").append(r.file).append('\n');
        }
        if (runDir != null) b.append("- папка прогона: ").append(runDir).append('\n');
        if (report != null && !report.isEmpty()) {
            b.append("\n## Последние строки отчёта\n```\n");
            for (String s : report) b.append(s).append('\n');
            b.append("```\n");
        }
        if (log != null && !log.isEmpty()) {
            b.append("\n## Последние строки лога игры\n```\n");
            for (String s : log) b.append(s).append('\n');
            b.append("```\n");
        }
        if (extra != null && !extra.isBlank()) b.append("\n## Подробности\n```\n").append(extra.strip()).append("\n```\n");
        try {
            if (runDir != null) {
                Files.createDirectories(runDir);
                Files.writeString(runDir.resolve("stop.md"), b, StandardCharsets.UTF_8);
            }
            Path last = FMLPaths.GAMEDIR.get().resolve("cld_autotest").resolve("last_stop.md");
            Files.createDirectories(last.getParent());
            Files.writeString(last, b, StandardCharsets.UTF_8);
        } catch (IOException e) {
            AutoTest.LOG.warn("AUTOTEST не записать stop.md", e);
        }
    }

    // самый свежий файл в папке игры с этим началом имени, новее since (краш-репорт, hs_err)
    static Path newest(Path dir, String prefix, long since) {
        if (!Files.isDirectory(dir)) return null;
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(f -> f.getFileName().toString().startsWith(prefix)).filter(f -> {
                try {
                    return Files.getLastModifiedTime(f).toMillis() >= since;
                } catch (IOException e) {
                    return false;
                }
            }).max((a, c) -> {
                try {
                    return Files.getLastModifiedTime(a).compareTo(Files.getLastModifiedTime(c));
                } catch (IOException e) {
                    return 0;
                }
            }).orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    // начало краш-репорта: описание и первые строки стека
    static String crashHead(Path f) {
        try {
            List<String> all = Files.readAllLines(f, StandardCharsets.UTF_8);
            return f + "\n" + String.join("\n", all.subList(0, Math.min(45, all.size())));
        } catch (IOException e) {
            return f + " (не прочитать: " + e + ")";
        }
    }

    // из hs_err сбоя JVM: строка про сбой, проблемный кадр и стек Java упавшего потока
    static String hsErrHead(Path f) {
        try {
            List<String> all = Files.readAllLines(f, StandardCharsets.ISO_8859_1);
            List<String> out = new ArrayList<>();
            out.add(f.toString());
            boolean java = false;
            for (String s : all) {
                if (s.startsWith("#  SIGSEGV") || s.startsWith("#  EXCEPTION") || s.startsWith("#  Internal Error") || s.startsWith("# Problematic frame") || s.startsWith("# C ") || s.startsWith("# J ")
                        || s.startsWith("Current thread")) out.add(s);
                if (s.startsWith("Java frames")) java = true;
                else if (java && s.isBlank()) break;
                else if (java && out.size() < 40) out.add(s);
            }
            return String.join("\n", out);
        } catch (IOException e) {
            return f + " (не прочитать: " + e + ")";
        }
    }
}
