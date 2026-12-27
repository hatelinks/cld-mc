package dev.cld.kingdoms.war;

import net.minecraft.nbt.CompoundTag;

// Война двух держав: кто начал, из-за чего, чего хочет и как идёт.
public final class War {
    public static final int TRIBUTE = 0, CAPTURE = 1;

    // a начал войну
    public int a, b;
    public int cause;
    public int goal;
    // поселение, которое хотят отнять, при цели CAPTURE
    public int target = -1;
    public long start, end;
    // перевес: больше нуля ведёт a
    public int score;
    // вклад игроков за день
    public int boostA, boostB;

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("a", a);
        t.putInt("b", b);
        t.putInt("cause", cause);
        t.putInt("goal", goal);
        t.putInt("target", target);
        t.putLong("start", start);
        t.putLong("end", end);
        t.putInt("score", score);
        t.putInt("boost_a", boostA);
        t.putInt("boost_b", boostB);
        return t;
    }

    public static War load(CompoundTag t) {
        War w = new War();
        w.a = t.getInt("a");
        w.b = t.getInt("b");
        w.cause = t.getInt("cause");
        w.goal = t.getInt("goal");
        w.target = t.getInt("target");
        w.start = t.getLong("start");
        w.end = t.getLong("end");
        w.score = t.getInt("score");
        w.boostA = t.getInt("boost_a");
        w.boostB = t.getInt("boost_b");
        return w;
    }
}
