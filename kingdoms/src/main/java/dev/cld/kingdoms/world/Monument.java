package dev.cld.kingdoms.world;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

// Памятник у земли королевства: знаменитое здание своего народа, целое или руины.
// До подхода игрока это только запись в плане, как поселение. Шаблоны лежат в data/mmb/structure (их делает скилл).
public final class Monument {
    public static final int PLAN = 0, BUILDING = 1, BUILT = 2;

    // вид памятника: имя шаблона, народ, размер шаблона и слой, где верх подложки участка
    public record Kind(String key, Nation nation, int w, int h, int d, int ground) {}

    public static final Kind[] KINDS = {
            new Kind("notre_dame_de_paris", Nation.MIDLAND, 153, 97, 61, 0),
            new Kind("bodiam_castle", Nation.MIDLAND, 78, 26, 96, 3),
            new Kind("colosseum", Nation.MIDLAND, 139, 50, 119, 0),
            new Kind("djenne_mosque", Nation.DESERT, 87, 32, 82, 1),
            new Kind("alhambra", Nation.DESERT, 83, 31, 77, 2),
            new Kind("stave_church", Nation.NORTH, 63, 54, 53, 2),
    };

    // пещерные версии: свод под землёй, ground это слой пола входа (его ставим на уровень земли),
    // ex и ez место входа в шаблоне. У собора пещеры нет: слишком высокий
    public record Cave(String key, int w, int h, int d, int surface, int ex, int ez) {}

    public static final Cave[] CAVES = {
            new Cave("bodiam_castle", 118, 57, 275, 46, 58, 5),
            new Cave("colosseum", 191, 84, 357, 73, 95, 5),
            new Cave("djenne_mosque", 129, 64, 261, 54, 64, 5),
            new Cave("alhambra", 123, 62, 293, 52, 61, 5),
            new Cave("stave_church", 99, 86, 251, 75, 49, 5),
    };

    public static Cave cave(String key) {
        for (Cave c : CAVES) if (c.key.equals(key)) return c;
        return null;
    }

    public static Kind kind(String key) {
        for (Kind k : KINDS) if (k.key.equals(key)) return k;
        return null;
    }

    public int id;
    public String kind = "";
    public int kingdom;
    public boolean ruin;
    // пещерная версия: вход с поверхности, сам памятник в своде под землёй
    public boolean cave;
    // середина участка
    public int x, z;
    // высота земли под памятником, 0 пока не мерили в мире
    public int y;
    public int state = PLAN;
    // сколько блоков шаблона уже поставлено
    public int placed;
    // кто из игроков уже нашёл памятник
    public final Set<UUID> found = new HashSet<>();

    // размеры участка: у пещеры свои, слой земли у неё это пол входа
    public Kind kind() {
        Kind k = kind(kind);
        if (!cave || k == null) return k;
        Cave c = cave(kind);
        return c == null ? null : new Kind(k.key, k.nation, c.w, c.h, c.d, c.surface);
    }

    public String template() { return cave ? kind + "_cave" : ruin ? kind + "_ruin" : kind; }

    public int x0() { return x - kind().w / 2; }

    public int z0() { return z - kind().d / 2; }

    public double dist(double px, double pz) { return Math.hypot(px - x, pz - z); }

    // точка внутри участка с запасом m
    public boolean inside(double px, double pz, int m) {
        Kind k = kind();
        return k != null && px >= x0() - m && px < x0() + k.w + m && pz >= z0() - m && pz < z0() + k.d + m;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("id", id);
        t.putString("kind", kind);
        t.putInt("kingdom", kingdom);
        t.putBoolean("ruin", ruin);
        t.putBoolean("cave", cave);
        t.putInt("x", x);
        t.putInt("y", y);
        t.putInt("z", z);
        t.putInt("state", state);
        t.putInt("placed", placed);
        ListTag f = new ListTag();
        for (UUID u : found) f.add(NbtUtils.createUUID(u));
        t.put("found", f);
        return t;
    }

    public static Monument load(CompoundTag t) {
        Monument m = new Monument();
        m.id = t.getInt("id");
        m.kind = t.getString("kind");
        m.kingdom = t.getInt("kingdom");
        m.ruin = t.getBoolean("ruin");
        m.cave = t.getBoolean("cave");
        m.x = t.getInt("x");
        m.y = t.getInt("y");
        m.z = t.getInt("z");
        m.state = t.getInt("state");
        m.placed = t.getInt("placed");
        for (Tag u : t.getList("found", Tag.TAG_INT_ARRAY)) m.found.add(NbtUtils.loadUUID(u));
        return m;
    }
}
