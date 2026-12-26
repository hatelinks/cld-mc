package dev.cld.autotest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

// Отчёт прогона рядом со скринами: report.json для разбора и index.html, чтобы смотреть шаги глазами
final class Report {
    private Report() {}

    static void write(Path dir, String text, List<Script.Result> results, boolean finished, long startedMs) throws IOException {
        StringBuilder j = new StringBuilder("{\n  \"steps\": [\n");
        int ok = 0;
        for (int i = 0; i < results.size(); i++) {
            Script.Result r = results.get(i);
            if (r.ok) ok++;
            j.append(String.format(Locale.ROOT, "    {\"no\": %d, \"op\": %s, \"text\": %s, \"ok\": %b, \"sec\": %.2f, \"info\": %s, \"shot\": %s}%s\n",
                    r.no, js(r.op), js(r.text), r.ok, r.sec, js(r.info), js(r.shot), i + 1 < results.size() ? "," : ""));
        }
        j.append("  ],\n  \"finished\": ").append(finished).append(",\n  \"started_ms\": ").append(startedMs).append(",\n  \"ok\": ").append(ok).append(",\n  \"fail\": ").append(results.size() - ok).append(",\n  \"report\": ").append(js(text)).append("\n}\n");
        Files.writeString(dir.resolve("report.json"), j, StandardCharsets.UTF_8);

        StringBuilder h = new StringBuilder("<!DOCTYPE html><html lang=\"ru\"><head><meta charset=\"utf-8\"><title>cld_autotest ")
                .append(esc(dir.getFileName().toString())).append("</title><style>")
                .append("body{font:14px sans-serif;margin:16px;background:#f4f4f4}table{border-collapse:collapse;background:#fff}")
                .append("td{border:1px solid #ccc;padding:6px;vertical-align:top}.f{background:#fde2e2}img{max-width:480px;display:block}")
                .append("pre{background:#fff;padding:8px;white-space:pre-wrap}</style></head><body>")
                .append("<h2>").append(esc(dir.getFileName().toString())).append(": шагов ").append(results.size())
                .append(", ok ").append(ok).append(", fail ").append(results.size() - ok).append(finished ? "" : ", сценарий не закончен")
                .append("</h2><p>Разбор логов и крашей: <a href=\"logs.html\">logs.html</a> (появляется после autotest/tools/collect_run.sh)</p><table>");
        for (Script.Result r : results) {
            h.append("<tr").append(r.ok ? "" : " class=\"f\"").append("><td>").append(r.no).append("</td><td><b>").append(esc(r.text)).append("</b><br>")
                    .append(r.ok ? "ok " : "FAIL ").append(String.format(Locale.ROOT, "%.1f с", r.sec)).append("<br>").append(esc(r.info)).append("</td><td>");
            if (!r.shot.isEmpty()) h.append("<a href=\"").append(esc(r.shot)).append("\"><img loading=\"lazy\" src=\"").append(esc(r.shot)).append("\"></a>");
            h.append("</td></tr>");
        }
        h.append("</table><h3>Полный отчёт</h3><pre>").append(esc(text)).append("</pre></body></html>\n");
        Files.writeString(dir.resolve("index.html"), h, StandardCharsets.UTF_8);
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String js(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                default -> {
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
                }
            }
        }
        return b.append('"').toString();
    }
}
