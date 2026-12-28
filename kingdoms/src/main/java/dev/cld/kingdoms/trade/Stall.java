package dev.cld.kingdoms.trade;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.Words;
import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.law.Arrest;
import dev.cld.kingdoms.law.Law;
import dev.cld.kingdoms.quest.Quests;
import dev.cld.kingdoms.talk.Favor;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// лавка игрока в городе (ответ 93 анкеты механик): товар сдаётся приказчику, горожане раскупают его по дням
public final class Stall {
    private Stall() {}

    private static String key(UUID p, Site site) { return "stall|" + site.id + "|" + p; }

    public static boolean here(Site site, String role) {
        return Cfg.STALLS.get() && (Residents.TRADE.equals(role) || (role != null && role.startsWith(Residents.ADVISOR))) && site.type != SiteType.VILLAGE && site.type != SiteType.RUIN;
    }

    // сколько изумрудов товара горожане берут за день: в столице больше, доброму знакомому охотнее
    private static int demand(Realm realm, UUID p, Site site) {
        double k = site.type == SiteType.CAPITAL ? 2 : site.type == SiteType.CITY ? 1.5 : 1;
        return (int) Math.round(Cfg.STALL_DEMAND.get() * k * (1 + 0.1 * Math.max(0, Quests.level(realm.rep(p, site.id))) + 0.15 * Math.max(0, dev.cld.kingdoms.quest.Guilds.rank(realm, dev.cld.kingdoms.quest.Guilds.MERCHANTS, p))));
    }

    // продажи за прошедшие дни: товар в сотых долях изумруда уходит, выручка с наценкой копится за вычетом налога
    private static void sell(Realm realm, UUID p, Site site, Kingdom k, int day) {
        String key = key(p, site);
        int last = realm.flags.getOrDefault(key + "|day", day), stock = realm.flags.getOrDefault(key + "|stock", 0);
        realm.flags.put(key + "|day", day);
        if (day <= last || stock <= 0) return;
        int sold = (int) Math.min(stock, (long) demand(realm, p, site) * 100L * (day - last));
        int tax = k == null || !Cfg.TRADE_TAX.get() || (k.player != null && k.player.equals(p)) ? 0 : Math.max(0, k.tax);
        long gain = (long) sold * Cfg.STALL_MARGIN.get() / 100L;
        long due = gain * tax / 100L;
        int parts = realm.flags.getOrDefault(key + "|part", 0) + (int) (gain - due);
        if (k != null) k.treasury += (int) (due / 100L);
        realm.flags.put(key + "|stock", stock - sold);
        realm.flags.merge(key + "|cash", parts / 100, Integer::sum);
        realm.flags.put(key + "|part", parts % 100);
        realm.setDirty();
    }

    public static void topics(List<String> topics, Realm realm, ServerPlayer p, Site site, String role, String topic) {
        if (!here(site, role)) return;
        topics.add("stall");
        if (!topic.startsWith("stall")) return;
        if (realm.flags.getOrDefault(key(p.getUUID(), site), 0) == 0) {
            topics.add("stall_open");
            return;
        }
        topics.add("stall_put");
        topics.add("stall_take");
    }

    public static MutableComponent ask(String topic, ServerLevel level, Realm realm, ServerPlayer p, Site site, Kingdom k, String role) {
        if (!here(site, role)) return Component.translatable("cld_kingdoms.talk.stall.no");
        UUID id = p.getUUID();
        String key = key(id, site);
        int day = (int) (level.getDayTime() / 24000L);
        boolean open = realm.flags.getOrDefault(key, 0) > 0;
        int price = Quests.price(realm, id, site, Cfg.STALL_PRICE.get());
        if (!open) {
            if (!topic.equals("stall_open")) return Component.translatable("cld_kingdoms.talk.stall.offer", price, demand(realm, id, site));
            if (Quests.level(realm.rep(id, site.id)) < 2) return Component.translatable("cld_kingdoms.talk.stall.stranger");
            if (Law.emeralds(p) < price) return Component.translatable("cld_kingdoms.talk.stall.poor", price);
            Law.take(p, price);
            if (k != null) k.treasury += price / 2;
            realm.flags.put(key, 1);
            realm.flags.put(key + "|day", day);
            realm.setDirty();
            Quests.sync(p);
            return Component.translatable("cld_kingdoms.talk.stall.opened", site.name);
        }
        sell(realm, id, site, k, day);
        int stock = realm.flags.getOrDefault(key + "|stock", 0), cash = realm.flags.getOrDefault(key + "|cash", 0);
        switch (topic) {
            case "stall_put" -> {
                ItemStack hand = p.getItemInHand(InteractionHand.MAIN_HAND);
                if (hand.isEmpty() || hand.is(Items.EMERALD)) return Component.translatable("cld_kingdoms.talk.stall.hand");
                // краденое на прилавок не кладут: это дело скупщика
                if (Arrest.stolen(hand)) return Component.translatable("cld_kingdoms.talk.stall.stolen");
                int worth = (int) Math.round(Favor.worth(hand) * 100);
                if (stock + worth > Cfg.STALL_STOCK.get() * 100) return Component.translatable("cld_kingdoms.talk.stall.full", Cfg.STALL_STOCK.get());
                Component name = hand.getHoverName();
                int n = hand.getCount();
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                realm.flags.put(key + "|stock", stock + worth);
                realm.setDirty();
                return Component.translatable("cld_kingdoms.talk.stall.put", name, n, String.format("%.1f", worth / 100.0), String.format("%.1f", (stock + worth) / 100.0));
            }
            case "stall_take" -> {
                if (cash <= 0) return Component.translatable("cld_kingdoms.talk.stall.empty");
                realm.flags.remove(key + "|cash");
                realm.setDirty();
                for (int left = cash; left > 0; left -= 64) p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, Math.min(64, left)));
                dev.cld.kingdoms.quest.Guilds.turnover(realm, p, cash);
                Quests.sync(p);
                return Component.translatable("cld_kingdoms.talk.stall.took", Words.emeralds(cash));
            }
            default -> {
                return Component.translatable("cld_kingdoms.talk.stall.info", String.format("%.1f", stock / 100.0), Words.emeralds(cash), demand(realm, id, site), Cfg.STALL_MARGIN.get() - 100);
            }
        }
    }
}
