package dev.cld.erosion;

// Счётчики для проверки, печатаются в лог раз в 200 тиков только с ключом -Dcld_erosion.debug=true.
final class Stats {
    private Stats() {}

    static final boolean ON = Boolean.getBoolean("cld_erosion.debug");
    static long runs, area, changes, tcw, colony, ticks;

    static void tick() {
        if (!ON || ++ticks % 200 != 0) return;
        org.slf4j.LoggerFactory.getLogger("cld_erosion").info("тики воды {}, вне зоны {}, изменений {}, защита tcw {}, колоний {}", runs, area, changes, tcw, colony);
        runs = area = changes = tcw = colony = 0;
    }
}
