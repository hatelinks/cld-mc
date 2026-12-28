package dev.cld.kingdoms.quest;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.Words;
import dev.cld.kingdoms.law.Law;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

// Случай с моральным выбором (ответ 29 анкеты механик): бедняк или купец, выдать беглеца или укрыть.
// Житель рассказывает о нём сам, раз в день у одного-двух жителей поселения. Выбор меняет отношение, честь и кошелёк.
public final class Dilemma {
    private Dilemma() {}

    private static final String[] KINDS = {"poor", "run"};

    private static long day(ServerLevel level) { return level.getDayTime() / 24000L; }

    private static String key(ServerPlayer p, Site site) { return p.getUUID() + ":" + site.id + "|dilemma"; }

    // вид случая у этого жителя сегодня или null
    public static String kind(ServerLevel level, Realm realm, ServerPlayer p, Site site, int citizen, boolean child) {
        if (!Cfg.DILEMMAS.get() || child) return null;
        long d = day(level);
        // в поселении один случай в день: решил, до завтра тихо
        if (realm.flags.getOrDefault(key(p, site), -1) == (int) d) return null;
        long h = (site.seed * 31 + citizen * 7919L + d * 104729L) * 0x9E3779B97F4A7C15L;
        if (Math.floorMod(h >>> 20, 100) >= Cfg.DILEMMA_CHANCE.get()) return null;
        return KINDS[(int) Math.floorMod(h >>> 40, KINDS.length)];
    }

    // topic: dilemma, dilemma_<вид>_a или dilemma_<вид>_b
    public static MutableComponent ask(ServerLevel level, Realm realm, ServerPlayer p, Site site, int citizen, String kind, String topic) {
        if (kind == null) return Component.translatable("cld_kingdoms.talk.dilemma.none");
        if (topic.equals("dilemma")) return Component.translatable("cld_kingdoms.talk.dilemma." + kind);
        boolean a = topic.endsWith("_a");
        realm.flags.put(key(p, site), (int) day(level));
        realm.setDirty();
        int coin = Cfg.DILEMMA_COIN.get();
        if (kind.equals("poor")) {
            if (a) {
                // заплатить долг бедняка: дорого, зато люди запомнят
                if (Law.emeralds(p) < coin) {
                    realm.flags.remove(key(p, site));
                    return Component.translatable("cld_kingdoms.talk.dilemma.poor_short", Words.emeralds(coin));
                }
                Law.take(p, coin);
                realm.addRep(p.getUUID(), site.id, 12);
                realm.addHonor(p.getUUID(), 2);
                Quests.sync(p);
                return Component.translatable("cld_kingdoms.talk.dilemma.poor_a", Words.emeralds(coin));
            }
            // встать на сторону купца: он платит за помощь
            p.getInventory().placeItemBackInInventory(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, coin));
            realm.addRep(p.getUUID(), site.id, -4);
            realm.addHonor(p.getUUID(), -1);
            Quests.sync(p);
            return Component.translatable("cld_kingdoms.talk.dilemma.poor_b", Words.emeralds(coin));
        }
        if (a) {
            // выдать беглеца страже: награда от капитана
            p.getInventory().placeItemBackInInventory(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, coin * 2));
            realm.rank(p.getUUID(), site.kingdom)[1]++;
            realm.addRep(p.getUUID(), site.id, -3);
            Quests.sync(p);
            return Component.translatable("cld_kingdoms.talk.dilemma.run_a", Words.emeralds(coin * 2));
        }
        // укрыть: простой люд благодарен, казне это не по нраву
        realm.addRep(p.getUUID(), site.id, 10);
        realm.addHonor(p.getUUID(), 1);
        Quests.sync(p);
        return Component.translatable("cld_kingdoms.talk.dilemma.run_b");
    }
}
