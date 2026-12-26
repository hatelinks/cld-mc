package dev.cld.kingdoms.world;

import net.minecraft.nbt.CompoundTag;

// Королевство: нация, название, набор схем и столица.
public final class Kingdom {
    public int id;
    public Nation nation;
    public String name = "";
    public String pack = "";
    public long seed;
    public int capital = -1;

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("id", id);
        t.putString("nation", nation.key);
        t.putString("name", name);
        t.putString("pack", pack);
        t.putLong("seed", seed);
        t.putInt("capital", capital);
        return t;
    }

    public static Kingdom load(CompoundTag t) {
        Kingdom k = new Kingdom();
        k.id = t.getInt("id");
        k.nation = Nation.MIDLAND;
        for (Nation n : Nation.values()) if (n.key.equals(t.getString("nation"))) k.nation = n;
        k.name = t.getString("name");
        k.pack = t.getString("pack");
        k.seed = t.getLong("seed");
        k.capital = t.getInt("capital");
        return k;
    }
}
