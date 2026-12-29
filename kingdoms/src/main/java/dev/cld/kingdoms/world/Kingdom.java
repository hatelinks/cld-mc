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
    // казна в изумрудах, налог в процентах, отношения с другими державами (-100..100)
    public int treasury, tax = 10;
    public final java.util.Map<Integer, Integer> relations = new java.util.HashMap<>();
    // игрок на троне, пока нет: правит NPC
    public java.util.UUID player;
    // законы короля битами, см. war/Crown
    public int laws;
    // отделившаяся держава: вид отступников 1-4 и бывший сюзерен; gone значит мятеж подавлен и державы больше нет
    public int rebel, from = -1;
    public boolean gone;
    // династия: день начала нынешнего правления и номер правителя в роду
    public long crowned = Long.MIN_VALUE;
    public int gen;

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("id", id);
        t.putString("nation", nation.key);
        t.putString("name", name);
        t.putString("pack", pack);
        t.putLong("seed", seed);
        t.putInt("capital", capital);
        t.putInt("treasury", treasury);
        t.putInt("tax", tax);
        t.putInt("laws", laws);
        t.putInt("rebel", rebel);
        t.putInt("from", from);
        t.putBoolean("gone", gone);
        if (crowned != Long.MIN_VALUE) t.putLong("crowned", crowned);
        t.putInt("gen", gen);
        CompoundTag rel = new CompoundTag();
        for (var e : relations.entrySet()) rel.putInt(String.valueOf(e.getKey()), e.getValue());
        t.put("relations", rel);
        if (player != null) t.putUUID("player", player);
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
        k.treasury = t.getInt("treasury");
        k.tax = t.contains("tax") ? t.getInt("tax") : 10;
        k.laws = t.getInt("laws");
        k.rebel = t.getInt("rebel");
        k.from = t.contains("from") ? t.getInt("from") : -1;
        k.gone = t.getBoolean("gone");
        if (t.contains("crowned")) k.crowned = t.getLong("crowned");
        k.gen = t.getInt("gen");
        CompoundTag rel = t.getCompound("relations");
        for (String key : rel.getAllKeys()) k.relations.put(Integer.parseInt(key), rel.getInt(key));
        if (t.hasUUID("player")) k.player = t.getUUID("player");
        return k;
    }
}
