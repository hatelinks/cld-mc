package dev.cld.kingdoms.quest;

import com.minecolonies.api.colony.ICitizenData;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.Words;
import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.law.Arrest;
import dev.cld.kingdoms.law.Law;
import dev.cld.kingdoms.talk.Favor;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// гильдии купцов, кузнецов и воров (ответ 94 анкеты механик): одна на весь мир, ранги по заслугам, заказы у старшины
public final class Guilds {
    private Guilds() {}

    public static final int MERCHANTS = 0, SMITHS = 1, THIEVES = 2;
    private static final String[] NAMES = {"merchants", "smiths", "thieves"};
    // сколько заслуг нужно на ранг: ученик, подмастерье, мастер, старшина
    private static final int[] STEPS = {0, 10, 30, 70};
    // что гильдия заказывает: предмет, сколько, плата. Чем выше ранг, тем дальше по списку
    private static final Object[][][] JOBS = {
            {{Items.WHEAT, 32, 6}, {Items.LEATHER, 12, 8}, {Items.WHITE_WOOL, 24, 8}, {Items.HONEY_BOTTLE, 6, 10}, {Items.GOLD_INGOT, 8, 14}, {Items.AMETHYST_SHARD, 12, 16}},
            {{Items.COAL, 32, 6}, {Items.IRON_INGOT, 16, 10}, {Items.COPPER_INGOT, 32, 8}, {Items.GOLD_INGOT, 10, 16}, {Items.DIAMOND, 3, 24}, {Items.BLAZE_ROD, 4, 20}},
    };

    private static String key(int g, UUID p) { return "guild|" + g + "|" + p; }

    // 0 не в гильдии, иначе заслуги плюс один
    private static int raw(Realm realm, int g, UUID p) { return realm.flags.getOrDefault(key(g, p), 0); }

    public static boolean member(Realm realm, int g, UUID p) { return Cfg.GUILDS.get() && raw(realm, g, p) > 0; }

    public static int rank(Realm realm, int g, UUID p) {
        if (!member(realm, g, p)) return -1;
        int pts = raw(realm, g, p) - 1, r = 0;
        for (int i = 0; i < STEPS.length; i++) if (pts >= STEPS[i]) r = i;
        return r;
    }

    // заслуги члену гильдии, о новом ранге говорим сразу
    public static void merit(Realm realm, ServerPlayer p, int g, int n) {
        if (n <= 0 || !member(realm, g, p.getUUID())) return;
        int before = rank(realm, g, p.getUUID());
        realm.flags.merge(key(g, p.getUUID()), n, Integer::sum);
        realm.setDirty();
        int after = rank(realm, g, p.getUUID());
        if (after > before) p.sendSystemMessage(Component.translatable("cld_kingdoms.guild.rise", Component.translatable("cld_kingdoms.guild." + NAMES[g]), Component.translatable("cld_kingdoms.guild.rank." + after)).withStyle(net.minecraft.ChatFormatting.GOLD));
    }

    // оборот на рынке и в лавке идёт купцу в заслуги: одна за каждые 20 изумрудов
    public static void turnover(Realm realm, ServerPlayer p, int emeralds) {
        if (!member(realm, MERCHANTS, p.getUUID())) return;
        String k = key(MERCHANTS, p.getUUID()) + "|turn";
        int sum = realm.flags.getOrDefault(k, 0) + emeralds;
        realm.flags.put(k, sum % 20);
        merit(realm, p, MERCHANTS, sum / 20);
    }

    // какую гильдию ведёт этот житель: купец, мастер или ночной скупщик
    private static int of(ServerLevel level, Site site, ICitizenData data, String role) {
        if (!Cfg.GUILDS.get() || site.type == SiteType.VILLAGE || site.type == SiteType.RUIN) return -1;
        // купца в поселении может не быть, поэтому за гильдию говорит и первый советник
        if (Residents.TRADE.equals(role) || "advisor1".equals(role)) return MERCHANTS;
        if (Residents.CRAFT.equals(role) || (!site.roles.containsKey(Residents.CRAFT) && "advisor2".equals(role))) return SMITHS;
        if (role == null && level.isNight() && Favor.fence(site, data, level.getDayTime() / 24000L)) return THIEVES;
        return -1;
    }

    public static void topics(List<String> topics, ServerLevel level, Realm realm, ServerPlayer p, Site site, ICitizenData data, String role, String topic) {
        int g = of(level, site, data, role);
        if (g < 0) return;
        topics.add("guild");
        if (!topic.startsWith("guild")) return;
        if (!member(realm, g, p.getUUID())) {
            topics.add("guild_join");
            return;
        }
        topics.add("guild_job");
        topics.add("guild_done");
        if (g == SMITHS && rank(realm, g, p.getUUID()) >= 1) topics.add("guild_repair");
    }

    // заказ дня: у купцов и кузнецов предмет из списка, у воров краденое на сумму
    private static Object[] job(Realm realm, int g, UUID p, Site site, int day) {
        int r = rank(realm, g, p);
        Random rnd = new Random(site.seed * 13 + day * 31L + g);
        Object[][] list = JOBS[g];
        return list[Math.min(list.length - 1, rnd.nextInt(3) + r)];
    }

    private static int count(ServerPlayer p, Item item) {
        int n = 0;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(item) && !Arrest.stolen(inv.getItem(i))) n += inv.getItem(i).getCount();
        return n;
    }

    private static void take(ServerPlayer p, Item item, int n) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize() && n > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (!s.is(item) || Arrest.stolen(s)) continue;
            int d = Math.min(n, s.getCount());
            s.shrink(d);
            n -= d;
        }
    }

    public static MutableComponent ask(String topic, ServerLevel level, Realm realm, ServerPlayer p, Site site, ICitizenData data, String role) {
        int g = of(level, site, data, role);
        if (g < 0) return Component.translatable("cld_kingdoms.talk.guild.no");
        UUID id = p.getUUID();
        Component name = Component.translatable("cld_kingdoms.guild." + NAMES[g]);
        int day = (int) (level.getDayTime() / 24000L);
        if (!member(realm, g, id)) {
            int fee = Cfg.GUILD_FEE.get();
            if (!topic.equals("guild_join")) return Component.translatable("cld_kingdoms.talk.guild.offer." + NAMES[g], fee);
            // ворам нужна дурная слава, остальным доброе имя в городе
            if (g == THIEVES && realm.honor(id) > 0) return Component.translatable("cld_kingdoms.talk.guild.clean");
            if (g != THIEVES && Quests.level(realm.rep(id, site.id)) < 1) return Component.translatable("cld_kingdoms.talk.guild.stranger");
            if (Law.emeralds(p) < fee) return Component.translatable("cld_kingdoms.talk.guild.poor", fee);
            Law.take(p, fee);
            realm.flags.put(key(g, id), 1);
            realm.setDirty();
            Quests.sync(p);
            return Component.translatable("cld_kingdoms.talk.guild.joined", name);
        }
        int r = rank(realm, g, id), pts = raw(realm, g, id) - 1;
        String done = key(g, id) + "|job";
        switch (topic) {
            case "guild_job", "guild_done" -> {
                if (realm.flags.getOrDefault(done, -1) == day) return Component.translatable("cld_kingdoms.talk.guild.later");
                if (g == THIEVES) {
                    int need = 6 + 4 * r;
                    double sum = 0;
                    var inv = p.getInventory();
                    for (int i = 0; i < inv.getContainerSize(); i++) if (Arrest.stolen(inv.getItem(i))) sum += Favor.worth(inv.getItem(i));
                    if (topic.equals("guild_job") || sum < need) return Component.translatable("cld_kingdoms.talk.guild.job.thieves", need, dev.cld.kingdoms.Words.num(sum));
                    for (int i = 0; i < inv.getContainerSize(); i++) if (Arrest.stolen(inv.getItem(i))) inv.setItem(i, ItemStack.EMPTY);
                    int pay = Math.max(1, (int) Math.round(sum * (Cfg.FENCE_RATE.get() + 10 + 10 * r) / 100.0));
                    return paid(realm, p, g, done, day, pay, 3);
                }
                Object[] j = job(realm, g, id, site, day);
                Item item = (Item) j[0];
                int need = (Integer) j[1], have = count(p, item);
                Component what = new ItemStack(item).getHoverName();
                if (topic.equals("guild_job") || have < need) return Component.translatable("cld_kingdoms.talk.guild.job", what, need, (Integer) j[2], have);
                take(p, item, need);
                return paid(realm, p, g, done, day, (Integer) j[2], 3);
            }
            case "guild_repair" -> {
                if (g != SMITHS || r < 1) return Component.translatable("cld_kingdoms.talk.guild.no");
                ItemStack hand = p.getItemInHand(InteractionHand.MAIN_HAND);
                if (hand.isEmpty() || !hand.isDamaged()) return Component.translatable("cld_kingdoms.talk.guild.repair.none");
                // мастеру дешевле, старшине даром
                int cost = r >= 3 ? 0 : Math.max(1, hand.getDamageValue() * (4 - r) / 200);
                if (Law.emeralds(p) < cost) return Component.translatable("cld_kingdoms.talk.guild.poor", cost);
                if (cost > 0) Law.take(p, cost);
                hand.setDamageValue(0);
                Quests.sync(p);
                return Component.translatable("cld_kingdoms.talk.guild.repair.done", hand.getHoverName(), cost);
            }
            default -> {
                int next = r + 1 < STEPS.length ? STEPS[r + 1] : -1;
                MutableComponent out = Component.translatable("cld_kingdoms.talk.guild.info", name, Component.translatable("cld_kingdoms.guild.rank." + r), pts);
                if (next > 0) out.append(" ").append(Component.translatable("cld_kingdoms.talk.guild.next", next));
                return out.append(" ").append(Component.translatable("cld_kingdoms.talk.guild.perk." + NAMES[g]));
            }
        }
    }

    private static MutableComponent paid(Realm realm, ServerPlayer p, int g, String done, int day, int pay, int merit) {
        realm.flags.put(done, day);
        for (int left = pay; left > 0; left -= 64) p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, Math.min(64, left)));
        merit(realm, p, g, merit);
        realm.setDirty();
        Quests.sync(p);
        return Component.translatable("cld_kingdoms.talk.guild.paid", Words.emeralds(pay), merit);
    }
}
