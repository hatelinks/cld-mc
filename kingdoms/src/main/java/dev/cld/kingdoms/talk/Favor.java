package dev.cld.kingdoms.talk;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.Words;
import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.law.Arrest;
import dev.cld.kingdoms.quest.Quests;
import dev.cld.kingdoms.trade.Market;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Nation;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import java.util.List;
import java.util.Random;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

// что даёт отношение (ответы 35, 36, 44 анкеты механик) и скупщик краденого (38, 98)
public final class Favor {
    // любимые дары правителей по народам: предмет и сколько отношения за штуку
    private static final Object[][][] LIKES = {
            {{Items.HONEY_BOTTLE, 6}, {Items.GOLDEN_APPLE, 14}, {Items.DIAMOND, 12}, {Items.AMETHYST_SHARD, 4}, {Items.COOKED_SALMON, 2}},
            {{Items.CAKE, 8}, {Items.GOLDEN_APPLE, 14}, {Items.DIAMOND, 12}, {Items.BOOK, 3}, {Items.PAINTING, 4}},
            {{Items.GOLD_INGOT, 5}, {Items.LAPIS_LAZULI, 3}, {Items.DIAMOND, 12}, {Items.GLISTERING_MELON_SLICE, 6}, {Items.GOLDEN_APPLE, 14}},
    };

    private Favor() {}

    private static String key(ServerPlayer p, Site site, String what) { return p.getUUID() + ":" + site.id + "|" + what; }

    private static boolean ordinary(ICitizenData data, String role) {
        return role == null && !data.isChild() && !(data.getJob() != null && data.getJob().isGuard());
    }

    // с тем, кого в поселении не терпят, простые жители не говорят
    public static boolean shun(Realm realm, ServerPlayer p, Site site, ICitizenData data, String role) {
        return Cfg.REP_EFFECTS.get() && role == null && !(data.getJob() != null && data.getJob().isGuard()) && realm.rep(p.getUUID(), site.id) <= Cfg.REP_SHUN.get();
    }

    // в город не пускают: ворота для такого гостя закрыты и калитку не откроют
    public static boolean banned(Realm realm, ServerPlayer p, Site site) {
        return Cfg.REP_EFFECTS.get() && realm.rep(p.getUUID(), site.id) <= Cfg.REP_BAN.get();
    }

    public static boolean fence(Site site, ICitizenData data, long day) {
        return Math.floorMod(site.seed * 31 + data.getId() * 7919L + day / 3, 4) == 0;
    }

    private static boolean hasStolen(ServerPlayer p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (Arrest.stolen(inv.getItem(i))) return true;
        return false;
    }

    public static double worth(ItemStack s) {
        Item it = s.getItem();
        double unit = it == Items.EMERALD || it == Items.GOLD_INGOT ? 1 : it == Items.DIAMOND ? 6 : it == Items.NETHERITE_INGOT ? 24 : it == Items.IRON_INGOT ? 0.4
                : it == Items.EMERALD_BLOCK || it == Items.GOLD_BLOCK ? 9 : it == Items.DIAMOND_BLOCK ? 54
                : s.getRarity() == Rarity.COMMON ? 0.12 : s.getRarity() == Rarity.UNCOMMON ? 1.5 : 5;
        if (s.isEnchanted()) unit = unit * 3 + 4;
        if (s.getMaxStackSize() == 1) unit = Math.max(unit, 2);
        return unit * s.getCount();
    }

    public static void topics(List<String> topics, ServerLevel level, Realm realm, ServerPlayer p, Site site, ICitizenData data, String role, String topic) {
        if (!Cfg.REP_EFFECTS.get()) return;
        int lvl = Quests.level(realm.rep(p.getUUID(), site.id));
        if (ordinary(data, role) && lvl >= Cfg.REP_REST_LEVEL.get() && level.isNight() && !topic.equals("rest")) topics.add("rest");
        if (Residents.RULER.equals(role) && !topic.equals("gift")) topics.add("gift");
        if (Cfg.FENCE.get() && ordinary(data, role) && level.isNight() && site.type != SiteType.VILLAGE) {
            if (hasStolen(p) && !topic.equals("fence")) topics.add("fence");
            if (fence(site, data, level.getDayTime() / 24000L)) topics.add("fence_goods");
        }
    }

    public static MutableComponent ask(String topic, ServerLevel level, Realm realm, ServerPlayer p, Site site, Kingdom k, IColony colony, ICitizenData data, String role) {
        long day = level.getDayTime() / 24000L;
        switch (topic) {
            case "rest" -> {
                if (!level.isNight() || Quests.level(realm.rep(p.getUUID(), site.id)) < Cfg.REP_REST_LEVEL.get()) return Component.translatable("cld_kingdoms.talk.rest.no");
                // ночлег у друзей: сыт, здоров, выспался, а если игрок на сервере один, наступает утро
                p.heal(p.getMaxHealth());
                p.getFoodData().eat(8, 0.8f);
                p.resetStat(net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.TIME_SINCE_REST));
                p.setRespawnPosition(level.dimension(), p.blockPosition(), p.getYRot(), true, false);
                if (level.getServer().getPlayerCount() == 1) level.setDayTime((day + 1) * 24000L + 200);
                return Component.translatable("cld_kingdoms.talk.rest.done");
            }
            case "gift" -> {
                ItemStack hand = p.getMainHandItem();
                Object[][] likes = LIKES[k.nation.ordinal() % LIKES.length];
                int per = 0;
                for (Object[] l : likes) if (hand.is((Item) l[0])) per = (Integer) l[1];
                if (per == 0 || Arrest.stolen(hand)) {
                    MutableComponent list = Component.empty();
                    for (int i = 0; i < likes.length; i++) list.append(i == 0 ? "" : ", ").append(((Item) likes[i][0]).getDescription());
                    return Component.translatable(Arrest.stolen(hand) ? "cld_kingdoms.talk.gift.stolen" : "cld_kingdoms.talk.gift.what", list);
                }
                String flag = key(p, site, "gift");
                if (realm.flags.getOrDefault(flag, -1) == (int) day) return Component.translatable("cld_kingdoms.talk.gift.later");
                realm.flags.put(flag, (int) day);
                Component name = hand.getHoverName();
                hand.shrink(1);
                realm.addRep(p.getUUID(), site.id, per);
                realm.setDirty();
                Quests.sync(p);
                return Component.translatable("cld_kingdoms.talk.gift.done", name, per);
            }
            case "fence" -> {
                if (!level.isNight()) return Component.translatable("cld_kingdoms.talk.fence.day");
                if (!fence(site, data, day)) {
                    // не скупщик: подскажет, к кому идти
                    for (ICitizenData o : colony.getCitizenManager().getCitizens()) {
                        if (ordinary(o, Residents.roleOf(site, o.getId())) && fence(site, o, day)) return Component.translatable("cld_kingdoms.talk.fence.other", o.getName());
                    }
                    return Component.translatable("cld_kingdoms.talk.fence.none");
                }
                double sum = 0;
                int stacks = 0;
                var inv = p.getInventory();
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    ItemStack s = inv.getItem(i);
                    if (!Arrest.stolen(s)) continue;
                    sum += worth(s);
                    stacks++;
                    inv.setItem(i, ItemStack.EMPTY);
                }
                if (stacks == 0) return Component.translatable("cld_kingdoms.talk.fence.empty");
                // вору гильдии скупщик даёт больше: 10% цены за ранг
                int thief = Math.max(0, dev.cld.kingdoms.quest.Guilds.rank(realm, dev.cld.kingdoms.quest.Guilds.THIEVES, p.getUUID()));
                int pay = Math.max(1, (int) Math.round(sum * Math.min(100, Cfg.FENCE_RATE.get() + 10 * thief) / 100.0));
                dev.cld.kingdoms.quest.Guilds.merit(realm, p, dev.cld.kingdoms.quest.Guilds.THIEVES, 1);
                for (int left = pay; left > 0; left -= 64) p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, Math.min(64, left)));
                realm.addHonor(p.getUUID(), -Cfg.FENCE_HONOR.get());
                realm.setDirty();
                Quests.sync(p);
                return Component.translatable("cld_kingdoms.talk.fence.done", Words.emeralds(pay), Cfg.FENCE_HONOR.get());
            }
            case "fence_goods" -> {
                if (!level.isNight() || !fence(site, data, day)) return Component.translatable("cld_kingdoms.talk.fence.day");
                MerchantOffers offers = new MerchantOffers();
                offers.add(sell(PotionContents.createItemStack(Items.POTION, Potions.INVISIBILITY), 12));
                offers.add(sell(PotionContents.createItemStack(Items.SPLASH_POTION, Potions.POISON), 8));
                offers.add(sell(PotionContents.createItemStack(Items.POTION, Potions.NIGHT_VISION), 6));
                offers.add(sell(new ItemStack(Items.TNT, 4), 10));
                offers.add(sell(new ItemStack(Items.ENDER_PEARL, 2), 8));
                offers.add(sell(new ItemStack(Items.CARVED_PUMPKIN), 3));
                offers.add(sell(new ItemStack(Items.SPYGLASS), 5));
                Market.shop(p, realm, k, offers, Component.translatable("cld_kingdoms.fence.title"));
                return Component.translatable("cld_kingdoms.talk.fence.goods");
            }
            default -> {
                return Component.empty();
            }
        }
    }

    private static MerchantOffer sell(ItemStack s, int price) { return new MerchantOffer(new ItemCost(Items.EMERALD, price), s, 4, 0, 0); }

    // добрый друг поселения раз в день получает от жителя гостинец
    public static MutableComponent present(ServerLevel level, Realm realm, ServerPlayer p, Site site, Kingdom k, ICitizenData data, String role) {
        if (!Cfg.REP_EFFECTS.get() || !ordinary(data, role) || Quests.level(realm.rep(p.getUUID(), site.id)) < Cfg.REP_GIFT_LEVEL.get()) return null;
        int day = (int) (level.getDayTime() / 24000L);
        String flag = key(p, site, "present");
        if (realm.flags.getOrDefault(flag, -1) == day) return null;
        Random rnd = new Random(site.seed + data.getId() * 31L + day);
        if (rnd.nextInt(100) >= Cfg.REP_GIFT_CHANCE.get()) return null;
        realm.flags.put(flag, day);
        realm.setDirty();
        ItemStack gift = new ItemStack(Market.sample(site, k.nation, rnd), 2 + rnd.nextInt(4));
        Component name = gift.getHoverName();
        p.getInventory().placeItemBackInInventory(gift);
        return Component.translatable("cld_kingdoms.talk.present", name);
    }
}
