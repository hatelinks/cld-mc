package dev.cld.kingdoms.quest;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

// Одно взятое задание игрока. Сроков нет (ответ анкеты 60).
public final class Quest {
    public static final int DELIVER = 0, HUNT = 1, LETTER = 2, LAIR = 3, DUEL = 4, VISIT = 5, BATTLE = 6, COUP = 7, SIEGE = 8;

    public int id;
    public UUID player;
    // поселение, где задание выдано
    public int site;
    public int kind;
    // что принести (id предмета), пусто у охоты и письма
    public String item = "";
    public int need, have;
    // куда нести письмо
    public int target = -1;
    public int emeralds, rep;
    public String giver = "";
    public int giverId;
    public long day;
    // логово: где оно и вышла ли уже нечисть
    public int tx, tz;
    public boolean spawned;
    // испытание на ранг: какой ранг даст, 0 у обычного задания
    public int trial;
    // поручение хроники: номер главы с единицы, 0 у обычного задания
    public int story;
    // бой у ворот: с какой державой
    public int foe = -1;
    // задание жреца: вместо платы благословение
    public boolean faith;
    // кто помогал: с ними делится награда (ответ 65)
    public final java.util.Set<UUID> helpers = new java.util.HashSet<>();

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("id", id);
        t.putUUID("player", player);
        t.putInt("site", site);
        t.putInt("kind", kind);
        t.putString("item", item);
        t.putInt("need", need);
        t.putInt("have", have);
        t.putInt("target", target);
        t.putInt("emeralds", emeralds);
        t.putInt("rep", rep);
        t.putString("giver", giver);
        t.putInt("giver_id", giverId);
        t.putLong("day", day);
        t.putInt("tx", tx);
        t.putInt("tz", tz);
        t.putBoolean("spawned", spawned);
        t.putInt("trial", trial);
        t.putInt("story", story);
        t.putInt("foe", foe);
        t.putBoolean("faith", faith);
        net.minecraft.nbt.ListTag hs = new net.minecraft.nbt.ListTag();
        for (UUID h : helpers) hs.add(net.minecraft.nbt.NbtUtils.createUUID(h));
        t.put("helpers", hs);
        return t;
    }

    public static Quest load(CompoundTag t) {
        Quest q = new Quest();
        q.id = t.getInt("id");
        q.player = t.getUUID("player");
        q.site = t.getInt("site");
        q.kind = t.getInt("kind");
        q.item = t.getString("item");
        q.need = t.getInt("need");
        q.have = t.getInt("have");
        q.target = t.getInt("target");
        q.emeralds = t.getInt("emeralds");
        q.rep = t.getInt("rep");
        q.giver = t.getString("giver");
        q.giverId = t.getInt("giver_id");
        q.day = t.getLong("day");
        q.tx = t.getInt("tx");
        q.tz = t.getInt("tz");
        q.spawned = t.getBoolean("spawned");
        q.trial = t.getInt("trial");
        q.story = t.getInt("story");
        q.foe = t.contains("foe") ? t.getInt("foe") : -1;
        q.faith = t.getBoolean("faith");
        for (net.minecraft.nbt.Tag h : t.getList("helpers", net.minecraft.nbt.Tag.TAG_INT_ARRAY)) q.helpers.add(net.minecraft.nbt.NbtUtils.loadUUID(h));
        return q;
    }
}
