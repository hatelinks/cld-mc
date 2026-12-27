package dev.cld.kingdoms.story;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.quest.Quest;
import dev.cld.kingdoms.quest.Quests;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Names;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Random;
import java.util.UUID;

// Соперник (ответ 38): житель державы, который служит рядом с игроком и растёт в рангах сам.
// В мире его нет, пока дело не дойдёт до поединка: только имя, ранг и вести о нём.
public final class Rival {
    private Rival() {}

    // пометка поединка с соперником в поле foe задания
    public static final int MARK = -2;
    private static final int TOP = 6;
    private static final Random RND = new Random();

    private static String key(UUID p, String what, int k) { return p + "|" + what + k; }

    private static int flag(Realm realm, UUID p, String what, int k) { return realm.flags.getOrDefault(key(p, what, k), 0); }

    public static String name(Realm realm, UUID p, Site site) {
        Kingdom k = site == null ? null : realm.kingdomOf(site);
        if (k == null) return "?";
        return Names.person(k.nation, k.seed * 31 + p.getLeastSignificantBits(), false);
    }

    private static String name(Kingdom k, UUID p) { return Names.person(k.nation, k.seed * 31 + p.getLeastSignificantBits(), false); }

    // раз в день: соперник появляется, когда игрок дослужился до второго ранга, и дальше растёт сам
    public static void day(MinecraftServer server, Realm realm) {
        if (!Cfg.RIVALS.get()) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            UUID id = p.getUUID();
            for (Kingdom k : realm.kingdoms) {
                if (flag(realm, id, "rivalwon", k.id) != 0 || id.equals(k.player)) continue;
                int mine = realm.rank(id, k.id)[0], his = flag(realm, id, "rival", k.id);
                if (his == 0) {
                    if (mine < 2) continue;
                    realm.flags.put(key(id, "rival", k.id), mine);
                    realm.setDirty();
                    p.sendSystemMessage(Component.translatable("cld_kingdoms.rival.meet", name(k, id), k.name).withStyle(ChatFormatting.YELLOW));
                    continue;
                }
                if (his >= TOP || RND.nextInt(100) >= Cfg.RIVAL_CHANCE.get()) continue;
                his++;
                realm.flags.put(key(id, "rival", k.id), his);
                realm.setDirty();
                p.sendSystemMessage(Component.translatable(his > mine ? "cld_kingdoms.rival.ahead" : "cld_kingdoms.rival.up", name(k, id), Component.translatable("cld_kingdoms.rank." + his), k.name).withStyle(ChatFormatting.YELLOW));
            }
        }
    }

    // для проверок: соперник появляется сразу, рангом с игрока
    public static String debug(Realm realm, ServerPlayer p, Site site) {
        Kingdom k = realm.kingdomOf(site);
        if (k == null) return null;
        realm.flags.put(key(p.getUUID(), "rival", k.id), Math.max(1, realm.rank(p.getUUID(), k.id)[0]));
        realm.flags.remove(key(p.getUUID(), "rivalwon", k.id));
        realm.setDirty();
        return name(k, p.getUUID());
    }

    public static void topics(List<String> out, Realm realm, ServerPlayer p, Kingdom k, String role, String topic) {
        if (!Cfg.RIVALS.get() || k == null || !Residents.CAPTAIN.equals(role)) return;
        UUID id = p.getUUID();
        if (flag(realm, id, "rival", k.id) == 0 || flag(realm, id, "rivalwon", k.id) != 0) return;
        if (topic.equals("rival") && realm.rank(id, k.id)[0] >= 3 && duel(realm, id) == null) out.add("rival_duel");
        else if (!topic.startsWith("rival")) out.add("rival");
    }

    private static Quest duel(Realm realm, UUID id) {
        for (Quest q : Quests.of(realm, id)) if (q.kind == Quest.DUEL && q.foe == MARK) return q;
        return null;
    }

    public static MutableComponent talk(String topic, Realm realm, ServerPlayer p, Site site, Kingdom k, String giver, long day) {
        if (!Cfg.RIVALS.get() || k == null || !topic.startsWith("rival")) return null;
        UUID id = p.getUUID();
        int his = flag(realm, id, "rival", k.id), mine = realm.rank(id, k.id)[0];
        if (his == 0 || flag(realm, id, "rivalwon", k.id) != 0) return null;
        String who = name(k, id);
        if (topic.equals("rival")) {
            String state = his > mine ? "ahead" : his < mine ? "behind" : "even";
            return Component.translatable("cld_kingdoms.talk.rival." + state, who, Component.translatable("cld_kingdoms.rank." + his));
        }
        if (mine < 3) return Component.translatable("cld_kingdoms.talk.rival.early", who);
        if (duel(realm, id) != null) return Component.translatable("cld_kingdoms.talk.rival.set", who);
        Quest q = new Quest();
        q.player = id;
        q.site = site.id;
        q.giver = giver;
        q.giverId = -1;
        q.day = day;
        q.kind = Quest.DUEL;
        q.foe = MARK;
        q.need = 1;
        q.emeralds = 10 + his * 4;
        q.rep = 10 + his * 2;
        Quests.add(realm, p, q);
        return Component.translatable("cld_kingdoms.talk.rival.set", who);
    }

    // соперник побит: он признаёт игрока и больше не мешает, в городах об этом говорят
    public static void won(MinecraftServer server, Realm realm, Quest q) {
        Site site = realm.site(q.site);
        Kingdom k = site == null ? null : realm.kingdomOf(site);
        if (k == null) return;
        realm.flags.put(key(q.player, "rivalwon", k.id), 1);
        realm.addHonor(q.player, 3);
        realm.setDirty();
        ServerPlayer p = server.getPlayerList().getPlayer(q.player);
        if (p == null) return;
        Component line = Component.translatable("cld_kingdoms.rival.news", p.getGameProfile().getName(), name(k, q.player), k.name).withStyle(ChatFormatting.GOLD);
        for (ServerPlayer o : server.getPlayerList().getPlayers()) o.sendSystemMessage(line);
    }
}
