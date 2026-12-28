package dev.cld.kingdoms.trade;

import dev.cld.kingdoms.quest.Quests;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Nation;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

// Рынок поселения (ответы 107, 113, 92): что город делает сам, то дёшево, привозное дорого.
// Окно ванильное, как у жителя деревни. Свой товар игрок продаёт там, где его не делают.
public final class Market {
    private Market() {}

    // виды товара: зерно, лес, камень, металл, рыба, шерсть и кожа, стекло, мясо
    public static final int KINDS = 8;
    // предмет, сколько штук идёт за изумруд, вид
    private static final Object[][] GOODS = {
            {Items.WHEAT, 12, 0}, {Items.BREAD, 6, 0}, {Items.CARROT, 12, 0},
            {Items.OAK_LOG, 8, 1}, {Items.CHARCOAL, 8, 1},
            {Items.STONE_BRICKS, 16, 2}, {Items.BRICKS, 8, 2},
            {Items.IRON_INGOT, 2, 3}, {Items.COAL, 8, 3},
            {Items.COD, 6, 4}, {Items.SALMON, 6, 4},
            {Items.WHITE_WOOL, 6, 5}, {Items.LEATHER, 3, 5},
            {Items.GLASS, 8, 6}, {Items.TERRACOTTA, 8, 6},
            {Items.COOKED_BEEF, 4, 7}, {Items.COOKED_MUTTON, 5, 7},
    };
    // что народ делает охотнее
    private static final int[][] LIKES = {{1, 4, 3, 5}, {0, 5, 7, 2}, {6, 2, 7, 3}};
    // товары и оружие народа за изумруды: предмет и цена
    private static final Object[][][] OWN = {
            {{Items.IRON_AXE, 8}, {Items.BOW, 5}, {Items.SHIELD, 5}, {Items.SWEET_BERRIES, 1}},
            {{Items.IRON_SWORD, 7}, {Items.CROSSBOW, 8}, {Items.SHIELD, 5}, {Items.HONEY_BOTTLE, 2}},
            {{Items.GOLDEN_SWORD, 6}, {Items.SPYGLASS, 6}, {Items.GOLDEN_APPLE, 12}, {Items.CACTUS, 1}},
    };
    private static final String[] SHIPS = {"spruce_drakkar", "oak_cog", "acacia_dhow"};

    // три вида товара, которые поселение делает само
    public static int[] local(Site site, Nation nation) {
        Random rnd = new Random(site.seed * 131 + 17);
        int[] likes = LIKES[nation.ordinal()];
        int a = likes[rnd.nextInt(likes.length)], b = a, c;
        while (b == a) b = likes[rnd.nextInt(likes.length)];
        c = a;
        while (c == a || c == b) c = rnd.nextInt(KINDS);
        return new int[]{a, b, c};
    }

    private static boolean has(int[] set, int kind) {
        for (int v : set) if (v == kind) return true;
        return false;
    }

    public static Item sample(Site site, Nation nation, Random rnd) {
        int[] loc = local(site, nation);
        List<Item> out = new ArrayList<>();
        for (Object[] g : GOODS) if (has(loc, (Integer) g[2])) out.add((Item) g[0]);
        return out.get(rnd.nextInt(out.size()));
    }

    // о чём рассказать игроку: что здесь дёшево
    public static Component about(Site site, Nation nation) {
        int[] loc = local(site, nation);
        return Component.translatable("cld_kingdoms.market.about", Component.translatable("cld_kingdoms.market.kind." + loc[0]),
                Component.translatable("cld_kingdoms.market.kind." + loc[1]), Component.translatable("cld_kingdoms.market.kind." + loc[2]));
    }

    // избыток товара вида kind на рынке поселения: больше нуля товара много и он дешёв, меньше нуля его не хватает
    public static int glut(Realm realm, Site site, int kind, int day) {
        String key = "stock|" + site.id + "|" + kind;
        int g = realm.flags.getOrDefault(key, 0), last = realm.flags.getOrDefault(key + "|d", day);
        // рынок сам приходит в равновесие: на единицу в день
        int back = Math.min(Math.abs(g), Math.max(0, day - last));
        g -= Integer.signum(g) * back;
        realm.flags.put(key, g);
        realm.flags.put(key + "|d", day);
        return dev.cld.kingdoms.Cfg.STOCK_PRICES.get() ? g : 0;
    }

    private static void shift(Realm realm, Site site, int kind, int delta) {
        String key = "stock|" + site.id + "|" + kind;
        realm.flags.put(key, Math.max(-12, Math.min(12, realm.flags.getOrDefault(key, 0) + delta)));
    }

    private static int kindOf(ItemStack s) {
        for (Object[] g : GOODS) if (s.is((Item) g[0])) return (Integer) g[2];
        return -1;
    }

    public static void open(ServerPlayer p, Realm realm, Site site, Kingdom k, boolean caravan) {
        int[] loc = local(site, k.nation);
        int lvl = Math.max(0, Quests.level(realm.rep(p.getUUID(), site.id)));
        // чем лучше отношение, тем больше отвешивают за тот же изумруд (ответ 68)
        double bonus = 1 + 0.08 * lvl;
        if (dev.cld.kingdoms.Cfg.REP_EFFECTS.get()) {
            // кого не любят, тому отвешивают меньше (ответ 36), а честь правит цену в обе стороны (ответ 37)
            if (realm.rep(p.getUUID(), site.id) < 0) bonus = 0.75;
            bonus += Math.max(-20, Math.min(20, realm.honor(p.getUUID()))) * 0.005;
        }
        // купцу гильдии отвешивают щедрее: 3% за ранг
        bonus += 0.03 * Math.max(0, dev.cld.kingdoms.quest.Guilds.rank(realm, dev.cld.kingdoms.quest.Guilds.MERCHANTS, p.getUUID()));
        MerchantOffers offers = new MerchantOffers();
        Random rnd = new Random(site.seed * 7 + p.serverLevel().getDayTime() / 24000L);
        int day = (int) (p.serverLevel().getDayTime() / 24000L);
        // своё продают дёшево
        for (Object[] g : GOODS) {
            if (!has(loc, (Integer) g[2])) continue;
            int n = (int) Math.round((Integer) g[1] * (caravan ? 1.2 : 1.5) * bonus * (1 + 0.05 * glut(realm, site, (Integer) g[2], day)));
            offers.add(sell((Item) g[0], Math.max(1, Math.min(64, n)), 1));
        }
        if (!caravan) {
            // привозное дороже и не всё сразу
            // в порт товар соседних портов везут морем: он есть всегда и дешевле привозного (ответ 114)
            List<int[]> sea = new java.util.ArrayList<>();
            for (Site s : Sea.routes(realm, site)) {
                Kingdom sk = realm.kingdomOf(s);
                if (sk != null) sea.add(local(s, sk.nation));
            }
            for (Object[] g : GOODS) {
                if (has(loc, (Integer) g[2])) continue;
                boolean bySea = false;
                for (int[] set : sea) bySea |= has(set, (Integer) g[2]);
                if (!bySea && rnd.nextInt(3) != 0) continue;
                int n = (int) Math.round((Integer) g[1] * (bySea ? 1.25 : 1.0) * bonus * (1 + 0.05 * glut(realm, site, (Integer) g[2], day)));
                offers.add(sell((Item) g[0], Math.max(1, Math.min(64, n)), bySea ? 1 : 2));
            }
            for (Object[] o : OWN[k.nation.ordinal()]) offers.add(sell((Item) o[0], 1, Quests.price(realm, p.getUUID(), site, (Integer) o[1])));
            // карта к ближайшему ещё не найденному памятнику своего народа
            if (dev.cld.kingdoms.Cfg.MONUMENTS.get() && dev.cld.kingdoms.Cfg.MONUMENT_MAPS.get()) {
                var m = dev.cld.kingdoms.city.Monuments.unfound(realm, java.util.EnumSet.of(k.nation), p.getUUID(), site.x, site.z);
                if (m != null) offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, dev.cld.kingdoms.Cfg.MONUMENT_MAP_PRICE.get()),
                        dev.cld.kingdoms.city.Monuments.map(p.serverLevel(), m), 4, 0, 0));
            }
            // в порту продают корабль своего народа, если стоит мод Small Ships (ответ 114)
            if (site.port > 0) {
                Item ship = BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("smallships", SHIPS[k.nation.ordinal()])).orElse(null);
                if (ship != null) offers.add(sell(ship, 1, Quests.price(realm, p.getUUID(), site, 48)));
            }
        }
        // скупают: своё за бесценок, чужое охотно
        for (Object[] g : GOODS) {
            boolean own = has(loc, (Integer) g[2]);
            int n = own ? (Integer) g[1] * 3 : (Integer) g[1];
            // привёз много, цена упала: за изумруд просят больше товара (ответ 87)
            n = (int) Math.round(n * Math.max(0.6, 1 + 0.08 * glut(realm, site, (Integer) g[2], day)));
            if (n > 64) continue;
            offers.add(new MerchantOffer(new ItemCost((Item) g[0], n), new ItemStack(Items.EMERALD), 16, 0, 0));
        }
        Shop shop = new Shop(offers, realm, k);
        shop.site = site;
        shop.setTradingPlayer(p);
        shop.openTradingScreen(p, Component.translatable(caravan ? "cld_kingdoms.market.caravan" : "cld_kingdoms.market.title", site.name), 1);
    }

    // окно торговли без сущности для других продавцов мода
    public static void shop(ServerPlayer p, Realm realm, Kingdom k, MerchantOffers offers, Component title) {
        Shop shop = new Shop(offers, realm, k);
        shop.setTradingPlayer(p);
        shop.openTradingScreen(p, title, 1);
    }

    private static MerchantOffer sell(Item item, int count, int price) {
        return new MerchantOffer(new ItemCost(Items.EMERALD, Math.max(1, Math.min(64, price))), new ItemStack(item, count), 16, 0, 0);
    }

    // продавец без сущности: окно живёт, пока игрок его не закрыл
    private static final class Shop implements Merchant {
        private final MerchantOffers offers;
        private final Realm realm;
        private final Kingdom kingdom;
        private Player player;
        Site site;

        Shop(MerchantOffers offers, Realm realm, Kingdom kingdom) {
            this.offers = offers;
            this.realm = realm;
            this.kingdom = kingdom;
        }

        @Override
        public void setTradingPlayer(Player p) { player = p; }

        @Override
        public Player getTradingPlayer() { return player; }

        @Override
        public MerchantOffers getOffers() { return offers; }

        @Override
        public void overrideOffers(MerchantOffers o) {}

        @Override
        public void notifyTrade(MerchantOffer offer) {
            offer.increaseUses();
            boolean sold = offer.getResult().is(Items.EMERALD);
            if (site != null) {
                // продал игрок: товара на рынке больше; купил: меньше
                int kind = kindOf(sold ? offer.getBaseCostA() : offer.getResult());
                if (kind >= 0) shift(realm, site, kind, sold ? 1 : -1);
            }
            if (player instanceof ServerPlayer sp) dev.cld.kingdoms.quest.Guilds.turnover(realm, sp, sold ? offer.getResult().getCount() : offer.getBaseCostA().getCount());
            if (player instanceof ServerPlayer sp) Dues.trade(realm, sp, kingdom, sold ? offer.getResult().getCount() : offer.getBaseCostA().getCount());
            // рыночный сбор идёт в казну державы
            kingdom.treasury++;
            realm.setDirty();
        }

        @Override
        public void notifyTradeUpdated(ItemStack stack) {}

        @Override
        public int getVillagerXp() { return 0; }

        @Override
        public void overrideXp(int xp) {}

        @Override
        public boolean showProgressBar() { return false; }

        @Override
        public SoundEvent getNotifyTradeSound() { return SoundEvents.VILLAGER_YES; }

        @Override
        public boolean isClientSide() { return false; }
    }
}
