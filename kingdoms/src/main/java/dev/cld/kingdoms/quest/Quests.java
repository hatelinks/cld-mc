package dev.cld.kingdoms.quest;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.core.colony.buildings.AbstractBuilding;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.law.Law;
import dev.cld.kingdoms.net.Net;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

// Задания жителей и ратуши, репутация в поселении и честь игрока.
// Задание на день у каждого жителя одно и то же для всех (считается от дня и жителя), взять его можно раз в день.
public final class Quests {
    private Quests() {}

    // пороги ступеней репутации: чужак, знакомый, свой, уважаемый, почётный гость, друг города
    public static final int[] LEVELS = {0, 50, 150, 300, 600, 1000};

    public static int level(int rep) {
        int l = 0;
        for (int i = 0; i < LEVELS.length; i++) if (rep >= LEVELS[i]) l = i;
        return rep < 0 ? -1 : l;
    }

    // Ранги в державе (ответы 31, 32): нужны и отношение державы, и сделанные для неё задания.
    // Последний ранг советник: дальше только корона, она придёт с сюжетом.
    public static final int[] RANK_REP = {0, 40, 120, 250, 450, 700, 1000, 1400};
    public static final int[] RANK_DONE = {0, 2, 5, 10, 16, 24, 34, 46};

    // можно ли подняться на ранг выше прямо сейчас
    public static boolean canRise(Realm realm, UUID player, int kingdom) {
        int[] r = realm.rank(player, kingdom);
        if (r[0] + 1 >= RANK_REP.length) return false;
        return realm.kingdomRep(player, kingdom) >= RANK_REP[r[0] + 1] && r[1] >= RANK_DONE[r[0] + 1];
    }

    // разговор с правителем или его людьми о ранге: повышает, если заслужил, иначе говорит, чего не хватает
    public static MutableComponent rankTalk(Realm realm, ServerPlayer p, Kingdom k) {
        int[] r = realm.rank(p.getUUID(), k.id);
        MutableComponent now = Component.translatable("cld_kingdoms.rank." + r[0]);
        if (r[0] + 1 >= RANK_REP.length) return Component.translatable("cld_kingdoms.talk.rank.top", now);
        int rep = realm.kingdomRep(p.getUUID(), k.id);
        if (!canRise(realm, p.getUUID(), k.id)) {
            return Component.translatable("cld_kingdoms.talk.rank.wait", now, Component.translatable("cld_kingdoms.rank." + (r[0] + 1)),
                    rep, RANK_REP[r[0] + 1], r[1], RANK_DONE[r[0] + 1]);
        }
        r[0]++;
        realm.setDirty();
        realm.addHonor(p.getUUID(), 5);
        sync(p);
        MutableComponent next = Component.translatable("cld_kingdoms.rank." + r[0]);
        p.sendSystemMessage(Component.translatable("cld_kingdoms.rank.up", k.name, next).withStyle(ChatFormatting.GOLD));
        return Component.translatable("cld_kingdoms.talk.rank.up", next, k.name);
    }

    // розыск срывает ранг на ступень (ответ 35)
    public static void onWanted(Realm realm, ServerPlayer p, Kingdom k) {
        int[] r = realm.rank(p.getUUID(), k.id);
        if (r[0] <= 0) return;
        r[0]--;
        realm.setDirty();
        p.sendSystemMessage(Component.translatable("cld_kingdoms.rank.down", k.name, Component.translatable("cld_kingdoms.rank." + r[0])).withStyle(ChatFormatting.RED));
        sync(p);
    }

    // сколько заданий игрок может вести: ранг даёт ещё по одному за каждые две ступени лучшего ранга
    public static int maxActive(Realm realm, UUID player) {
        int best = 0;
        var m = realm.ranks.get(player);
        if (m != null) for (int[] r : m.values()) best = Math.max(best, r[0]);
        return Cfg.QUEST_MAX.get() + best / 2;
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener(Quests::onDeath);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) sync(p);
        });
    }

    // что по ремеслу просит житель: предмет, сколько, цена штуки в сотых изумруда
    private static final Object[][] POOL = {
            {"baker", Items.WHEAT, 24, 12}, {"cook", Items.COAL, 16, 20}, {"chef", Items.SUGAR, 12, 20},
            {"farmer", Items.BONE_MEAL, 16, 15}, {"planter", Items.BONE_MEAL, 16, 15}, {"florist", Items.BONE_MEAL, 12, 15},
            {"builder", Items.COBBLESTONE, 64, 4}, {"miner", Items.TORCH, 32, 8}, {"quarrier", Items.TORCH, 32, 8},
            {"lumberjack", Items.IRON_AXE, 1, 300}, {"fisherman", Items.STRING, 12, 25}, {"smelter", Items.COAL, 24, 20},
            {"blacksmith", Items.IRON_INGOT, 12, 60}, {"mechanic", Items.REDSTONE, 16, 30}, {"stonemason", Items.STONE, 48, 6},
            {"sawmill", Items.OAK_LOG, 32, 10}, {"fletcher", Items.FEATHER, 16, 25}, {"glassblower", Items.SAND, 32, 6},
            {"dyer", Items.BONE_MEAL, 12, 15}, {"crusher", Items.COBBLESTONE, 64, 4}, {"sifter", Items.GRAVEL, 32, 6},
            {"knight", Items.IRON_INGOT, 8, 60}, {"ranger", Items.ARROW, 32, 12}, {"archer", Items.ARROW, 32, 12}, {"druid", Items.GLASS_BOTTLE, 12, 15},
            {"healer", Items.HONEY_BOTTLE, 4, 150}, {"teacher", Items.PAPER, 16, 15}, {"pupil", Items.PAPER, 8, 15},
            {"researcher", Items.BOOK, 6, 80}, {"student", Items.PAPER, 16, 15}, {"enchanter", Items.LAPIS_LAZULI, 12, 40},
            {"shepherd", Items.SHEARS, 1, 200}, {"cowboy", Items.WHEAT, 24, 12}, {"swineherd", Items.CARROT, 24, 12},
            {"chickenherder", Items.WHEAT_SEEDS, 32, 6}, {"rabbitherder", Items.CARROT, 24, 12}, {"beekeeper", Items.GLASS_BOTTLE, 12, 15},
            {"deliveryman", Items.LEATHER, 6, 60}, {"composter", Items.WHEAT_SEEDS, 32, 6}, {"undertaker", Items.STONE_BRICKS, 32, 8},
            {"alchemist", Items.NETHER_WART, 8, 100}, {"concretemixer", Items.GRAVEL, 32, 6}, {"netherworker", Items.OBSIDIAN, 10, 100},
    };
    private static final Object[][] COMMON = {{Items.BREAD, 12, 25}, {Items.TORCH, 32, 8}, {Items.COAL, 16, 20}, {Items.OAK_LOG, 24, 10}, {Items.COOKED_BEEF, 8, 40}};

    private static long day(ServerLevel level) { return level.getDayTime() / 24000L; }

    private static String jobKey(ICitizenData data) {
        if (data.getJob() == null) return "";
        ResourceLocation id = data.getJob().getJobRegistryEntry().getKey();
        return id == null ? "" : id.getPath();
    }

    // настоящая нужда города: первый подходящий открытый запрос мастерских
    private static ItemStack need(IColony colony, Random rnd) {
        List<ItemStack> want = new ArrayList<>();
        for (IBuilding b : colony.getServerBuildingManager().getBuildings().values()) {
            if (!(b instanceof AbstractBuilding ab)) continue;
            List<Integer> ids = new ArrayList<>();
            ids.add(-1);
            for (ICitizenData c : b.getAllAssignedCitizen()) ids.add(c.getId());
            for (int id : ids) {
                for (IRequest<?> req : ab.getOpenRequests(id)) {
                    List<ItemStack> shown = req.getDisplayStacks();
                    if (shown.isEmpty() || shown.get(0).isEmpty()) continue;
                    ItemStack st = shown.get(0);
                    // инструмент и доспех с прочностью просить не будем: запрос на них уровнем, а не предметом
                    if (st.isDamageableItem() || st.getMaxStackSize() == 1) continue;
                    want.add(st);
                    if (want.size() >= 12) break;
                }
            }
        }
        return want.isEmpty() ? ItemStack.EMPTY : want.get(rnd.nextInt(want.size()));
    }

    // Задание, которое этот житель предлагает сегодня. Одно и то же, пока день не сменится.
    public static Quest offer(ServerLevel level, Realm realm, Site site, IColony colony, ICitizenData data, String role, UUID player) {
        if (!Cfg.QUESTS.get() || data.isChild()) return null;
        long day = day(level);
        Random rnd = new Random(site.seed * 31 + data.getId() * 7919L + day * 104729L);
        Quest q = new Quest();
        q.player = player;
        q.site = site.id;
        q.giver = data.getName();
        q.giverId = data.getId();
        q.day = day;
        boolean guard = data.getJob() != null && data.getJob().isGuard();
        int pick = rnd.nextInt(100);
        if (role != null || (guard && pick < 60)) {
            // ратуша и стража: охота на нечисть в округе или письмо в другое поселение державы
            Site to = role != null && pick < 45 ? letterTarget(realm, site, rnd) : null;
            if (to != null) {
                q.kind = Quest.LETTER;
                q.target = to.id;
                q.need = 1;
                int dist = (int) site.dist(to.x, to.z);
                q.emeralds = 4 + dist / 250;
                q.rep = 8 + dist / 500;
            } else {
                q.kind = Quest.HUNT;
                q.need = 8 + rnd.nextInt(9);
                q.emeralds = 3 + q.need / 2;
                q.rep = 6 + q.need / 2;
            }
        } else {
            q.kind = Quest.DELIVER;
            ItemStack real = colony != null && pick < Cfg.QUEST_REAL.get() ? need(colony, rnd) : ItemStack.EMPTY;
            int cents;
            if (!real.isEmpty()) {
                q.item = BuiltInRegistries.ITEM.getKey(real.getItem()).toString();
                q.need = Math.max(4, Math.min(32, real.getMaxStackSize() / 2));
                cents = 20;
            } else {
                Object[] row = null;
                String job = jobKey(data);
                for (Object[] r : POOL) if (job.contains((String) r[0])) row = new Object[]{r[1], r[2], r[3]};
                if (row == null || pick % 4 == 0) row = COMMON[rnd.nextInt(COMMON.length)];
                q.item = BuiltInRegistries.ITEM.getKey((Item) row[0]).toString();
                q.need = (Integer) row[1];
                cents = (Integer) row[2];
            }
            q.emeralds = Math.max(2, q.need * cents / 100);
            q.rep = 5 + q.emeralds / 2;
        }
        // награда растёт с репутацией в этом поселении (ответ 62)
        int lvl = Math.max(0, level(realm.rep(player, site.id)));
        int rank = realm.rank(player, site.kingdom)[0];
        q.emeralds = (int) Math.round(q.emeralds * (1 + 0.15 * lvl + 0.1 * rank) * Cfg.QUEST_REWARD.get());
        return q;
    }

    private static Site letterTarget(Realm realm, Site from, Random rnd) {
        List<Site> all = new ArrayList<>();
        for (Site s : realm.sites) {
            if (s == from || s.kingdom != from.kingdom || s.type == SiteType.RUIN) continue;
            if (from.dist(s.x, s.z) > Cfg.QUEST_LETTER_DIST.get()) continue;
            all.add(s);
        }
        return all.isEmpty() ? null : all.get(rnd.nextInt(all.size()));
    }

    private static String giverKey(UUID player, Site site, int citizen) { return player + ":" + site.id + ":" + citizen; }

    public static boolean takenToday(ServerLevel level, Realm realm, UUID player, Site site, int citizen) {
        Long d = realm.offered.get(giverKey(player, site, citizen));
        return d != null && d == day(level);
    }

    public static List<Quest> of(Realm realm, UUID player) {
        List<Quest> out = new ArrayList<>();
        for (Quest q : realm.quests) if (q.player.equals(player)) out.add(q);
        return out;
    }

    // null если взять можно, иначе причина отказа
    public static String refusal(ServerLevel level, Realm realm, ServerPlayer p, Site site, int citizen) {
        if (realm.debt(p.getUUID(), site.kingdom) >= Cfg.WANTED_DEBT.get()) return "wanted";
        if (realm.rep(p.getUUID(), site.id) < 0) return "hated";
        if (takenToday(level, realm, p.getUUID(), site, citizen)) return "today";
        if (of(realm, p.getUUID()).size() >= maxActive(realm, p.getUUID())) return "many";
        return null;
    }

    public static void accept(ServerLevel level, Realm realm, ServerPlayer p, Site site, Quest q) {
        q.id = realm.nextQuest++;
        realm.quests.add(q);
        realm.offered.put(giverKey(p.getUUID(), site, q.giverId), day(level));
        // старые отметки не копим
        long today = day(level);
        realm.offered.values().removeIf(d -> d < today);
        realm.setDirty();
        sync(p);
    }

    public static MutableComponent itemName(Quest q) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(q.item));
        return item.getDescription().copy();
    }

    // что надо сделать, одной строкой
    public static MutableComponent describe(Realm realm, Quest q) {
        Site s = realm.site(q.site);
        String where = s == null ? "?" : s.name;
        return switch (q.kind) {
            case Quest.HUNT -> Component.translatable("cld_kingdoms.quest.hunt", q.need, where);
            case Quest.LETTER -> {
                Site to = realm.site(q.target);
                yield Component.translatable("cld_kingdoms.quest.letter", to == null ? "?" : to.name, where);
            }
            default -> Component.translatable("cld_kingdoms.quest.deliver", itemName(q).withStyle(ChatFormatting.YELLOW), q.need, where);
        };
    }

    private static int count(ServerPlayer p, Item item) {
        int n = 0;
        for (ItemStack st : p.getInventory().items) if (st.is(item)) n += st.getCount();
        return n;
    }

    // сколько сделано сейчас: у доставки это предметы в рюкзаке
    public static int progress(ServerPlayer p, Quest q) {
        if (q.kind == Quest.DELIVER) return Math.min(q.need, count(p, BuiltInRegistries.ITEM.get(ResourceLocation.parse(q.item))));
        return Math.min(q.need, q.have);
    }

    // задания, которые можно сдать жителю этого поселения прямо сейчас
    public static List<Quest> ready(Realm realm, ServerPlayer p, Site here) {
        List<Quest> out = new ArrayList<>();
        for (Quest q : of(realm, p.getUUID())) {
            if (q.kind == Quest.LETTER) {
                if (q.target == here.id) out.add(q);
            } else if (q.site == here.id && progress(p, q) >= q.need) out.add(q);
        }
        return out;
    }

    public static MutableComponent complete(ServerLevel level, Realm realm, ServerPlayer p, Quest q) {
        if (q.kind == Quest.DELIVER) {
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(q.item));
            p.getInventory().clearOrCountMatchingItems(s -> s.is(item), q.need, p.inventoryMenu.getCraftSlots());
        }
        realm.quests.remove(q);
        int left = q.emeralds;
        while (left > 0) {
            int n = Math.min(64, left);
            p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, n));
            left -= n;
        }
        p.inventoryMenu.broadcastChanges();
        int before = level(realm.rep(p.getUUID(), q.site));
        realm.addRep(p.getUUID(), q.site, q.rep);
        // письмо поднимает отношение и там, куда его принесли
        if (q.kind == Quest.LETTER && q.target >= 0) realm.addRep(p.getUUID(), q.target, Math.max(2, q.rep / 2));
        realm.addHonor(p.getUUID(), 1);
        Site home = realm.site(q.site);
        if (home != null) {
            realm.rank(p.getUUID(), home.kingdom)[1]++;
            // заслужил следующий ранг: подсказка, к кому идти (ответ 44)
            if (canRise(realm, p.getUUID(), home.kingdom)) {
                Kingdom k = realm.kingdomOf(home);
                Site cap = k == null ? null : realm.site(k.capital);
                p.sendSystemMessage(Component.translatable("cld_kingdoms.rank.ready", k == null ? "?" : k.name, cap == null ? "?" : cap.name).withStyle(ChatFormatting.GOLD));
            }
        }
        int after = level(realm.rep(p.getUUID(), q.site));
        Site s = realm.site(q.site);
        if (after > before && s != null) {
            p.sendSystemMessage(Component.translatable("cld_kingdoms.rep.up", s.name, Component.translatable("cld_kingdoms.rep.level." + after)).withStyle(ChatFormatting.GREEN));
        }
        sync(p);
        return Component.translatable("cld_kingdoms.quest.done", q.emeralds, q.rep);
    }

    // отказ от задания: небольшой минус к отношению (ответ 67)
    public static void drop(Realm realm, ServerPlayer p, int id) {
        for (Quest q : of(realm, p.getUUID())) {
            if (q.id != id) continue;
            realm.quests.remove(q);
            realm.addRep(p.getUUID(), q.site, -Cfg.QUEST_DROP_REP.get());
            Site s = realm.site(q.site);
            p.sendSystemMessage(Component.translatable("cld_kingdoms.quest.dropped", s == null ? "?" : s.name, Cfg.QUEST_DROP_REP.get()).withStyle(ChatFormatting.GRAY));
        }
        sync(p);
    }

    // закон и честь: штраф портит отношение в поселении и честь игрока (ответ 75)
    public static void onFine(Realm realm, ServerPlayer p, Site site, int amount) {
        realm.addRep(p.getUUID(), site.id, -Math.max(5, amount));
        realm.addHonor(p.getUUID(), -3);
        sync(p);
    }

    private static void onDeath(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof Enemy) || !(e.getSource().getEntity() instanceof ServerPlayer p)) return;
        if (p.serverLevel().dimension() != net.minecraft.world.level.Level.OVERWORLD) return;
        Realm realm = Realm.get(p.server);
        boolean changed = false;
        for (Quest q : of(realm, p.getUUID())) {
            if (q.kind != Quest.HUNT || q.have >= q.need) continue;
            Site s = realm.site(q.site);
            if (s == null || s.dist(e.getEntity().getX(), e.getEntity().getZ()) > s.land() + Cfg.QUEST_HUNT_RANGE.get()) continue;
            q.have++;
            changed = true;
            if (q.have >= q.need) p.sendSystemMessage(Component.translatable("cld_kingdoms.quest.hunt_ready", s.name).withStyle(ChatFormatting.GREEN));
        }
        if (changed) {
            realm.setDirty();
            sync(p);
        }
    }

    // журнал игроку: задания, отношение поселений, честь
    public static void sync(ServerPlayer p) {
        Realm realm = Realm.get(p.server);
        List<Net.JournalQuest> qs = new ArrayList<>();
        for (Quest q : of(realm, p.getUUID())) {
            Site s = realm.site(q.site);
            Site to = q.kind == Quest.LETTER ? realm.site(q.target) : s;
            qs.add(new Net.JournalQuest(q.id, describe(realm, q), q.kind == Quest.DELIVER ? -1 : q.have, q.need, q.kind == Quest.DELIVER ? q.item : "",
                    q.emeralds, q.rep, q.giver, to == null ? 0 : to.x, to == null ? 0 : to.z));
        }
        List<Net.JournalRep> reps = new ArrayList<>();
        var map = realm.rep.get(p.getUUID());
        if (map != null) {
            for (var e : map.entrySet()) {
                Site s = realm.site(e.getKey());
                if (s == null) continue;
                Kingdom k = realm.kingdomOf(s);
                reps.add(new Net.JournalRep(s.name, k == null ? "" : k.name, e.getValue(), level(e.getValue())));
            }
        }
        reps.sort((a, b) -> Integer.compare(b.rep(), a.rep()));
        List<Net.JournalRank> ranks = new ArrayList<>();
        for (Kingdom k : realm.kingdoms) {
            int rep = realm.kingdomRep(p.getUUID(), k.id);
            var mine = realm.ranks.get(p.getUUID());
            int[] r = mine == null ? null : mine.get(k.id);
            if (r == null && rep == 0) continue;
            if (r == null) r = new int[2];
            int next = Math.min(RANK_REP.length - 1, r[0] + 1);
            Site cap = realm.site(k.capital);
            ranks.add(new Net.JournalRank(k.name, cap == null ? "" : cap.name, r[0], rep, RANK_REP[next], r[1], RANK_DONE[next], r[0] + 1 >= RANK_REP.length));
        }
        Net.send(p, new Net.Journal(realm.honor(p.getUUID()), maxActive(realm, p.getUUID()), qs, reps, ranks));
    }

    // цена для игрока с учётом отношения: друзьям города дешевле (ответ 71)
    public static int price(Realm realm, UUID player, Site site, int base) {
        int lvl = Math.max(0, level(realm.rep(player, site.id)));
        return Math.max(1, (int) Math.round(base * (1 - 0.08 * lvl)));
    }

    public static int emeralds(ServerPlayer p) { return Law.emeralds(p); }
}
