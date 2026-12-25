package dev.cld.far.gen;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

// Посещённые чанки: верх каждого столбца, как он был в игре (постройки, настоящие деревья, вырубки).
// Пост-режимы рисуют эти столбцы вместо расчётных. Хранится областями 32 на 32 чанка, на диске по файлу на область.
public final class Seen {
    // флаги в старшем байте цвета: столбец записан, бока цветом верха (листва, постройки)
    public static final int HAVE = 0x01000000, PLAIN = 0x02000000;
    public static final short DRY = Short.MIN_VALUE;
    // больше областей в памяти не держим: давно не нужные сохраняются и выгружаются
    private static final int MAX_REGIONS = 48;

    // Один чанк: верх земли или дна, уровень воды (DRY, сухо), цвет с флагами.
    public static final class Chunk {
        public final short[] y = new short[256], w = new short[256];
        public final int[] c = new int[256];
    }

    private static final class Region {
        final Chunk[] chunks = new Chunk[1024];
        volatile boolean dirty;
        volatile long used;
    }

    private final ConcurrentHashMap<Long, Region> regions = new ConcurrentHashMap<>();
    private volatile File dir;
    private volatile long clock;

    // Папка мира; null, ничего не хранить на диске. При смене мира всё из памяти сбрасывается.
    public synchronized void open(File d) {
        if (d != null && d.equals(dir)) return;
        save();
        regions.clear();
        dir = d;
        if (d != null) d.mkdirs();
    }

    private static long key(int rx, int rz) { return (long) rx << 32 | rz & 0xFFFFFFFFL; }

    private Region region(int rx, int rz) {
        long k = key(rx, rz);
        Region r = regions.get(k);
        if (r == null) r = regions.computeIfAbsent(k, kk -> load(rx, rz));
        r.used = ++clock;
        return r;
    }

    // Записанный чанк или null.
    public Chunk chunk(int cx, int cz) {
        return region(cx >> 5, cz >> 5).chunks[(cz & 31) << 5 | cx & 31];
    }

    // Записать чанк (поток игры).
    public void put(int cx, int cz, Chunk c) {
        Region r = region(cx >> 5, cz >> 5);
        r.chunks[(cz & 31) << 5 | cx & 31] = c;
        r.dirty = true;
    }

    private Region load(int rx, int rz) {
        Region r = new Region();
        File d = dir;
        File f = d == null ? null : new File(d, "r." + rx + "." + rz + ".bin");
        if (f == null || !f.isFile()) return r;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(new java.io.FileInputStream(f))))) {
            int n = in.readInt();
            if (n < 0 || n > 1024) throw new java.io.IOException("bad region");
            for (int k = 0; k < n; k++) {
                int idx = in.readShort() & 1023;
                Chunk c = new Chunk();
                for (int i = 0; i < 256; i++) c.y[i] = in.readShort();
                for (int i = 0; i < 256; i++) c.w[i] = in.readShort();
                for (int i = 0; i < 256; i++) c.c[i] = in.readInt();
                r.chunks[idx] = c;
            }
        } catch (Exception e) {
            f.delete();
        }
        return r;
    }

    // Сохранить изменённые области и выгрузить лишние. Вызывать из фонового потока или при выходе из мира.
    public synchronized void save() {
        File d = dir;
        for (var en : regions.entrySet()) {
            Region r = en.getValue();
            if (!r.dirty) continue;
            r.dirty = false;
            if (d == null) continue;
            int rx = (int) (en.getKey() >> 32), rz = (int) (long) en.getKey();
            File f = new File(d, "r." + rx + "." + rz + ".bin"), tmp = new File(d, f.getName() + ".tmp");
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(new java.io.FileOutputStream(tmp))))) {
                int n = 0;
                for (Chunk c : r.chunks) if (c != null) n++;
                out.writeInt(n);
                for (int idx = 0; idx < 1024; idx++) {
                    Chunk c = r.chunks[idx];
                    if (c == null) continue;
                    out.writeShort(idx);
                    for (short v : c.y) out.writeShort(v);
                    for (short v : c.w) out.writeShort(v);
                    for (int v : c.c) out.writeInt(v);
                }
            } catch (Exception e) {
                tmp.delete();
                r.dirty = true;
                continue;
            }
            f.delete();
            if (!tmp.renameTo(f)) tmp.delete();
        }
        if (regions.size() > MAX_REGIONS) {
            long old = clock - MAX_REGIONS * 4L;
            regions.entrySet().removeIf(en -> !en.getValue().dirty && en.getValue().used < old);
        }
    }

    public int regions() { return regions.size(); }

    // Удалить всё записанное для этого мира.
    public synchronized void wipe() {
        regions.clear();
        File d = dir;
        File[] fs = d == null ? null : d.listFiles();
        if (fs != null) for (File f : fs) f.delete();
    }
}
