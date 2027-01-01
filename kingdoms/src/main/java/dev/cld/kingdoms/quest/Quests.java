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
    // с какого ранга повышение идёт через испытание (ответ 32)
    public static final int TRIAL_FROM = 3;

    private static Quest trialOf(Realm realm, UUID player, int kingdom) {
        for (Quest q : of(realm, player)) {
            Site s = realm.site(q.site);
            if (q.trial > 0 && s != null && s.kingdom == kingdom) return q;
        }
        return null;
    }

    // испытание на ранг: логово покрупнее или письмо в самое дальнее поселение державы
    private static Quest trial(ServerLevel level, Realm realm, ServerPlayer p, Site site, String giver, int rank) {
        Quest q = new Quest();
        q.player = p.getUUID();
        q.site = site.id;
        q.giver = giver;
        q.giverId = -1;
        q.day = day(level);
        q.trial = rank;
        Random rnd = new Random(site.seed * 17 + rank * 7919L + p.getUUID().getLeastSignificantBits());
        // рыцарем становятся через поединок с человеком капитана стражи (ответ 36)
        if (rank == 6) {
            q.kind = Quest.DUEL;
            q.need = 1;
            q.emeralds = 8 * rank;
            q.rep = 10 + rank * 3;
            return q;
        }
        Site far = null;
        if (rank % 3 == 1) {
            for (Site s : realm.sites) {
                if (s == site || s.kingdom != site.kingdom || s.type == SiteType.RUIN) continue;
                if (far == null || site.dist(s.x, s.z) > site.dist(far.x, far.z)) far = s;
            }
        }
        if (far != null) {
            q.kind = Quest.LETTER;
            q.target = far.id;
            q.need = 1;
        } else {
            lair(site, rnd, q, 5 + rank * 2);
        }
        q.emeralds = 8 * rank;
        q.rep = 10 + rank * 3;
        return q;
    }

    // поручение хроники заводится мимо предела заданий
    public static void add(Realm realm, ServerPlayer p, Quest q) {
        q.id = realm.nextQuest++;
        realm.quests.add(q);
        realm.setDirty();
        sync(p);
    }

    public static void lairFor(Site site, Random rnd, Quest q, int need) { lair(site, rnd, q, need); }

    // для проверок: логово обычным заданием от ратуши
    public static Quest debugLair(ServerLevel level, Realm realm, ServerPlayer p, Site site) {
        Quest q = new Quest();
        q.player = p.getUUID();
        q.site = site.id;
        q.giver = site.name;
        q.giverId = -1;
        q.day = day(level);
        lair(site, new Random(), q, 5);
        q.emeralds = 11;
        q.rep = 15;
        q.id = realm.nextQuest++;
        realm.quests.add(q);
        realm.setDirty();
        sync(p);
        return q;
    }

    private static void lair(Site site, Random rnd, Quest q, int need) {
        q.kind = Quest.LAIR;
        q.need = need;
        double a = rnd.nextDouble() * Math.PI * 2;
        int d = site.land() + 70 + rnd.nextInt(Math.max(1, Cfg.QUEST_HUNT_RANGE.get()));
        q.tx = site.x + (int) Math.round(Math.cos(a) * d);
        q.tz = site.z + (int) Math.round(Math.sin(a) * d);
    }

    public static MutableComponent rankTalk(ServerLevel level, Realm realm, ServerPlayer p, Kingdom k, Site site, String giver) {
        int[] r = realm.rank(p.getUUID(), k.id);
        MutableComponent now = Component.translatable("cld_kingdoms.rank." + r[0]);
        if (r[0] + 1 >= RANK_REP.length) return Component.translatable("cld_kingdoms.talk.rank.top", now);
        int rep = realm.kingdomRep(p.getUUID(), k.id);
        if (!canRise(realm, p.getUUID(), k.id)) {
            return Component.translatable("cld_kingdoms.talk.rank.wait", now, Component.translatable("cld_kingdoms.rank." + (r[0] + 1)),
                    rep, RANK_REP[r[0] + 1], r[1], RANK_DONE[r[0] + 1]);
        }
        if (r[0] + 1 >= TRIAL_FROM && Cfg.QUEST_TRIALS.get()) {
            Quest t = trialOf(realm, p.getUUID(), k.id);
            if (t != null) return Component.translatable("cld_kingdoms.talk.rank.trial_wait", describe(realm, t));
            t = trial(level, realm, p, site, giver, r[0] + 1);
            t.id = realm.nextQuest++;
            realm.quests.add(t);
            realm.setDirty();
            sync(p);
            return Component.translatable("cld_kingdoms.talk.rank.trial", Component.translatable("cld_kingdoms.rank." + (r[0] + 1)), describe(realm, t));
        }
        return rise(realm, p, k, r[0] + 1);
    }

    private static MutableComponent rise(Realm realm, ServerPlayer p, Kingdom k, int rank) {
        int[] r = realm.rank(p.getUUID(), k.id);
        r[0] = Math.max(r[0], rank);
        realm.setDirty();
        realm.addHonor(p.getUUID(), 5);
        sync(p);
        MutableComponent next = Component.translatable("cld_kingdoms.rank." + r[0]);
        p.sendSystemMessage(Component.translatable("cld_kingdoms.rank.up", k.name, next).withStyle(ChatFormatting.GOLD));
        Ranks.risen(realm, p, k, r[0]);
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

    // обычные задания игрока: испытания ранга и главы сюжета в предел не идут
    public static int load(Realm realm, UUID player) {
        int n = 0;
        for (Quest q : of(realm, player)) if (q.trial == 0 && q.story == 0) n++;
        return n;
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
        NeoForge.EVENT_BUS.addListener(Quests::onTick);
        NeoForge.EVENT_BUS.addListener(Quests::onDuelDamage);
        NeoForge.EVENT_BUS.addListener(Defence::onDeath);
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent e) -> Camps.onDeath(e));
        NeoForge.EVENT_BUS.addListener(dev.cld.kingdoms.war.Players::onDamage);
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && e.getSource().getEntity() instanceof dev.cld.kingdoms.squad.Soldier s) dev.cld.kingdoms.war.Sim.onPlayerDeath(p, s);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                sync(p);
                dev.cld.kingdoms.war.Sim.info(p);
            }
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
    private static final String[] ESSENCE = {"inferium", "prudentium", "tertium", "imperium", "supremium"};

    private static Item essence(Random rnd, int pick, int lvl) {
        if (!Cfg.QUEST_ESSENCE.get() || pick % 5 != 2 || !net.neoforged.fml.ModList.get().isLoaded("mysticalagriculture")) return null;
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("mysticalagriculture", ESSENCE[Math.max(0, Math.min(4, lvl))] + "_essence"));
        return item == Items.AIR ? null : item;
    }

    public static Quest offer(ServerLevel level, Realm realm, Site site, IColony colony, ICitizenData data, String role, UUID player) {
        if (!Cfg.QUESTS.get() || data.isChild()) return null;
        long day = day(level);
        // звено цепочки: другое задание в тот же день
        int link = chainStep(realm, player, site.id, data.getId());
        Random rnd = new Random(site.seed * 31 + data.getId() * 7919L + day * 104729L + link * 999983L);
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
            // то же письмо второй раз не даём
            if (to != null) {
                int id = to.id;
                for (Quest o : of(realm, player)) if (o.kind == Quest.LETTER && o.site == site.id && o.target == id) to = null;
            }
            if (role != null && Cfg.QUEST_BOARD.get() && realm.flags.getOrDefault(boardKey(player, site.id), -1) != (int) (day / 7)) {
                // раз в неделю у ратуши крупное дело (ответ 28): большое логово с вожаком, плата втрое
                lair(site, rnd, q, 12 + rnd.nextInt(5));
                q.item = "board";
                q.emeralds = 36 + q.need * 2;
                q.rep = 40;
            } else if (dev.cld.kingdoms.city.Residents.CAPTAIN.equals(role) && pick >= 40 && Cfg.QUEST_OUTLAWS.get()) {
                // капитан стражи: розыск беглого преступника с подручными (ответ 20 анкеты механик)
                lair(site, rnd, q, 2 + rnd.nextInt(3));
                q.item = "outlaw";
                q.emeralds = 10 + q.need * 3;
                q.rep = 12 + q.need * 2;
            } else if (Cfg.QUEST_RELIC.get() && pick % 7 == 3) {
                // реликвию державы стережёт нежить в старом месте (ответ 33): отбить и принести
                lair(site, rnd, q, 4 + rnd.nextInt(3));
                q.item = "relic";
                q.emeralds = 14 + q.need * 2;
                q.rep = 18;
                // если рядом есть памятник или его руины, реликвия лежит у его стен
                dev.cld.kingdoms.world.Monument near = null;
                double nd = Cfg.QUEST_RELIC_RANGE.get();
                for (dev.cld.kingdoms.world.Monument m : realm.monuments) {
                    double md = site.dist(m.x, m.z);
                    if (md < nd) {
                        nd = md;
                        near = m;
                    }
                }
                if (near != null) {
                    double a = rnd.nextDouble() * Math.PI * 2;
                    int r = 8;
                    while (r < 160 && near.inside(near.x + (int) Math.round(Math.cos(a) * r), near.z + (int) Math.round(Math.sin(a) * r), 10)) r += 6;
                    q.tx = near.x + (int) Math.round(Math.cos(a) * r);
                    q.tz = near.z + (int) Math.round(Math.sin(a) * r);
                    q.emeralds += (int) nd / 100;
                }
            } else if (envoy(realm, site, q, rnd, pick, role, player)) {
                // дело между державами (ответ 32): всё посчитано в envoy
            } else if (to != null) {
                q.kind = Quest.LETTER;
                q.target = to.id;
                q.need = 1;
                int dist = (int) site.dist(to.x, to.z);
                q.emeralds = 4 + dist / 250;
                q.rep = 8 + dist / 500;
                boolean high = realm.rank(player, site.kingdom)[0] >= Cfg.QUEST_TAX_RANK.get();
                boolean court = dev.cld.kingdoms.city.Residents.RULER.equals(role) || (role != null && role.startsWith(dev.cld.kingdoms.city.Residents.ADVISOR));
                if (Cfg.QUEST_TAX.get() && high && court && pick % 3 != 0) {
                    // высокий ранг: собрать налог с поселения и привезти в казну (ответ 30)
                    q.item = "tax";
                    q.need = 16 + rnd.nextInt(5) * 4;
                    q.emeralds = Math.max(4, q.need / 4) + dist / 250;
                    q.rep += 6;
                } else if (Cfg.QUEST_PARCEL.get() && pick % 2 == 1) {
                    // груз в другой город: платят больше, чем за письмо (ответ 21)
                    q.item = "parcel";
                    q.emeralds = q.emeralds * 2 + 2;
                    q.rep += 4;
                } else if (Cfg.QUEST_ESCORT.get() && pick % 4 == 0 && dev.cld.kingdoms.trade.Caravans.linked(realm, site, to)) {
                    // проводить караван по дороге до другого города (ответ 21)
                    q.item = "escort";
                    q.emeralds = 10 + dist / 60;
                    q.rep += 8;
                }
            } else if (pick % 3 == 0 && Cfg.QUEST_LAIRS.get()) {
                // логово нечисти в стороне от поселения (ответ 101)
                lair(site, rnd, q, 5 + rnd.nextInt(4));
                q.emeralds = 6 + q.need;
                q.rep = 10 + q.need;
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
            Item essence = essence(rnd, pick, level(realm.rep(player, site.id)));
            if (essence != null) {
                // городу нужны эссенции Mystical Agriculture, с отношением просят всё более редкие (ответ 26)
                q.item = BuiltInRegistries.ITEM.getKey(essence).toString();
                q.need = 8 + rnd.nextInt(3) * 4;
                cents = 30 + 30 * Math.max(0, Math.min(4, level(realm.rep(player, site.id))));
            } else if (!real.isEmpty()) {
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
        int known = Math.min(4, realm.friends.getOrDefault(giverKey(player, site, data.getId()), 0));
        q.emeralds = (int) Math.round(q.emeralds * (1 + 0.15 * lvl + 0.1 * rank + 0.05 * known + 0.25 * link) * Cfg.QUEST_REWARD.get());
        return q;
    }

    private static Site letterTarget(Realm realm, Site from, Random rnd) {
        List<Site> all = new ArrayList<>();
        for (Site s : realm.sites) {
            if (s == from || s.kingdom != from.kingdom || s.type == SiteType.RUIN) continue;
            if (from.dist(s.x, s.z) > Cfg.QUEST_LETTER_DIST.get()) continue;
            all.add(s);
        }
        // сначала туда, где уже есть жители: в непостроенном поселении сдать некому
        List<Site> built = new ArrayList<>();
        for (Site s : all) if (s.state == Site.BUILT && s.colonyId >= 0) built.add(s);
        if (!built.isEmpty()) all = built;
        return all.isEmpty() ? null : all.get(rnd.nextInt(all.size()));
    }

    // сколько раз игрок выручал этого жителя
    public static int known(Realm realm, UUID player, Site site, int citizen) {
        return realm.friends.getOrDefault(giverKey(player, site, citizen), 0);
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
        if (load(realm, p.getUUID()) >= maxActive(realm, p.getUUID())) return "many";
        return null;
    }

    public static void accept(ServerLevel level, Realm realm, ServerPlayer p, Site site, Quest q) {
        q.id = realm.nextQuest++;
        realm.quests.add(q);
        realm.offered.put(giverKey(p.getUUID(), site, q.giverId), day(level));
        if (q.kind == Quest.LETTER && (q.item.equals("parcel") || q.item.equals("gift"))) p.getInventory().placeItemBackInInventory(parcel(realm, q));
        if (q.item.equals("board")) realm.flags.put(boardKey(p.getUUID(), site.id), (int) (day(level) / 7));
        // старые отметки не копим
        long today = day(level);
        realm.offered.values().removeIf(d -> d < today);
        realm.setDirty();
        sync(p);
    }

    private static final String PARCEL = "cld_parcel";

    private static ItemStack parcel(Realm realm, Quest q) {
        ItemStack s = new ItemStack(q.item.equals("gift") ? Items.GOLDEN_APPLE : q.item.equals("relic") ? Items.HEART_OF_THE_SEA : Items.CHEST);
        Site to = realm.site(q.item.equals("relic") ? q.site : q.target);
        s.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.translatable(q.item.equals("gift") ? "cld_kingdoms.quest.gift_item" : q.item.equals("relic") ? "cld_kingdoms.quest.relic_item" : "cld_kingdoms.quest.parcel_item", to == null ? "?" : to.name).withStyle(st -> st.withItalic(false).withColor(ChatFormatting.GOLD)));
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA, s, t -> t.putInt(PARCEL, q.id));
        return s;
    }

    private static boolean isParcel(ItemStack s, Quest q) {
        var cd = s.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        return cd != null && cd.contains(PARCEL) && cd.copyTag().getInt(PARCEL) == q.id;
    }

    public static MutableComponent itemName(Quest q) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(q.item));
        return item.getDescription().copy();
    }

    // что надо сделать, одной строкой
    public static MutableComponent describe(Realm realm, Quest q) {
        Site s = realm.site(q.site);
        String where = s == null ? "?" : s.name;
        MutableComponent text = switch (q.kind) {
            case Quest.LAIR -> Component.translatable(q.item.equals("outlaw") ? "cld_kingdoms.quest.outlaw" : q.item.equals("board") ? "cld_kingdoms.quest.board" : q.item.equals("relic") ? "cld_kingdoms.quest.relic" : "cld_kingdoms.quest.lair", q.need, q.tx, q.tz, where);
            case Quest.DUEL -> Component.translatable("cld_kingdoms.quest.duel", where);
            case Quest.COUP -> Component.translatable("cld_kingdoms.quest.coup", where, q.need);
            case Quest.SIEGE -> {
                Kingdom foe = realm.kingdom(q.foe);
                yield Component.translatable("cld_kingdoms.quest.siege", foe == null ? "?" : foe.name, q.giver, q.need);
            }
            case Quest.BATTLE -> {
                Kingdom foe = realm.kingdom(q.foe);
                yield Component.translatable("cld_kingdoms.quest.battle", foe == null ? "?" : foe.name, where, q.need);
            }
            case Quest.VISIT -> {
                Site to = realm.site(q.target);
                yield Component.translatable(to != null && to.type == SiteType.RUIN ? "cld_kingdoms.story.visit" : "cld_kingdoms.story.visit_far", where, to == null ? "?" : to.name);
            }
            case Quest.HUNT -> Component.translatable("cld_kingdoms.quest.hunt", q.need, where);
            case Quest.LETTER -> {
                Site to = realm.site(q.target);
                if (q.item.equals("tax")) yield q.have == 0 ? Component.translatable("cld_kingdoms.quest.tax", dev.cld.kingdoms.Words.emeralds(q.need), to == null ? "?" : to.name, where) : Component.translatable("cld_kingdoms.quest.tax_back", dev.cld.kingdoms.Words.emeralds(q.need), where);
                if (q.item.equals("spy")) yield q.have == 0 ? Component.translatable("cld_kingdoms.quest.spy", to == null ? "?" : to.name, where) : Component.translatable("cld_kingdoms.quest.spy_back", where);
                if (q.item.equals("escort")) yield Component.translatable(q.have == 0 ? "cld_kingdoms.quest.escort" : "cld_kingdoms.quest.escort_pay", to == null ? "?" : to.name, where);
                if (q.item.equals("envoy") || q.item.equals("gift")) yield Component.translatable("cld_kingdoms.quest." + q.item, to == null ? "?" : to.name, where);
                yield Component.translatable(q.item.equals("parcel") ? "cld_kingdoms.quest.parcel" : "cld_kingdoms.quest.letter", to == null ? "?" : to.name, where);
            }
            default -> Component.translatable("cld_kingdoms.quest.deliver", itemName(q).withStyle(ChatFormatting.DARK_GREEN), q.need, where);
        };
        if (q.story > 0) return Component.translatable("cld_kingdoms.story.quest", text);
        return q.trial > 0 ? Component.translatable("cld_kingdoms.quest.trial", text) : text;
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
                if (q.target == here.id && (!q.item.equals("escort") || q.have > 0)) out.add(q);
            } else if (q.site == here.id && progress(p, q) >= q.need) out.add(q);
        }
        return out;
    }

    public static MutableComponent complete(ServerLevel level, Realm realm, ServerPlayer p, Quest q) { return complete(level, realm, p, q, 0); }

    // вещь вместо изумрудов: чуть дороже платы, чтобы выбор был настоящим
    private static final Object[][] GIFTS = {{Items.IRON_INGOT, 1}, {Items.EXPERIENCE_BOTTLE, 2}, {Items.ENDER_PEARL, 4}, {Items.GOLDEN_APPLE, 8}, {Items.NAME_TAG, 8}, {Items.SADDLE, 10}, {Items.DIAMOND, 12}};

    private static ItemStack gift(Quest q) {
        Random rnd = new Random(q.id * 7919L + q.site);
        List<Object[]> fit = new ArrayList<>();
        for (Object[] g : GIFTS) if ((Integer) g[1] <= Math.max(1, q.emeralds)) fit.add(g);
        Object[] g = fit.get(rnd.nextInt(fit.size()));
        int n = Math.max(1, Math.min(64, Math.round(q.emeralds * 1.25f / (Integer) g[1])));
        return new ItemStack((Item) g[0], n);
    }

    // mode: 0 изумруды, 1 вещь, 2 отношение вдвое (ответ 27 анкеты механик)
    public static MutableComponent complete(ServerLevel level, Realm realm, ServerPlayer p, Quest q, int mode) {
        if (q.kind == Quest.LETTER && q.item.equals("tax")) {
            Site home = realm.site(q.site);
            Kingdom tk = home == null ? null : realm.kingdomOf(home);
            if (q.have == 0) {
                // первая половина: налог на руках, теперь обратно в казну
                q.have = 1;
                q.target = q.site;
                p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, q.need));
                realm.setDirty();
                sync(p);
                return Component.translatable("cld_kingdoms.quest.tax_got", dev.cld.kingdoms.Words.emeralds(q.need), home == null ? "?" : home.name);
            }
            if (Law.emeralds(p) < q.need) return Component.translatable("cld_kingdoms.quest.tax_short", dev.cld.kingdoms.Words.emeralds(q.need));
            Law.take(p, q.need);
            if (tk != null) tk.treasury += q.need;
        }
        if (q.kind == Quest.LETTER && q.item.equals("spy") && q.have == 0) {
            // первая половина: осмотрелся в чужой столице, теперь назад с вестями
            q.have = 1;
            q.target = q.site;
            Site there = realm.site(q.target);
            realm.setDirty();
            sync(p);
            // чужака, который много спрашивает, могут и приметить
            Site cap = realm.kingdom(q.foe) == null ? null : realm.site(realm.kingdom(q.foe).capital);
            if (cap != null && level.random.nextInt(100) < Cfg.QUEST_SPY_SEEN.get()) {
                realm.addRep(p.getUUID(), cap.id, -15);
                return Component.translatable("cld_kingdoms.quest.spy_seen", there == null ? "?" : there.name);
            }
            return Component.translatable("cld_kingdoms.quest.spy_got", there == null ? "?" : there.name);
        }
        if ((q.kind == Quest.LETTER && (q.item.equals("parcel") || q.item.equals("gift"))) || (q.kind == Quest.LAIR && q.item.equals("relic"))) {
            var inv = p.getInventory();
            int slot = -1;
            for (int i = 0; i < inv.getContainerSize(); i++) if (isParcel(inv.getItem(i), q)) slot = i;
            if (slot < 0) return Component.translatable(q.item.equals("relic") ? "cld_kingdoms.quest.relic_lost" : "cld_kingdoms.quest.parcel_lost");
            inv.setItem(slot, ItemStack.EMPTY);
        }
        if (q.kind == Quest.LETTER && (q.item.equals("envoy") || q.item.equals("gift"))) {
            Site home0 = realm.site(q.site);
            Kingdom a0 = home0 == null ? null : realm.kingdomOf(home0), b0 = realm.kingdom(q.foe);
            if (a0 != null && b0 != null) dev.cld.kingdoms.war.Sim.shiftRel(a0, b0, q.item.equals("gift") ? 10 : 5);
        }
        if (!Cfg.QUEST_REWARD_CHOICE.get() || q.faith) mode = 0;
        ItemStack gift = mode == 1 ? gift(q) : ItemStack.EMPTY;
        if (mode == 2) q.rep *= 2;
        if (q.kind == Quest.DELIVER) {
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(q.item));
            p.getInventory().clearOrCountMatchingItems(s -> s.is(item), q.need, p.inventoryMenu.getCraftSlots());
        }
        realm.quests.remove(q);
        if (q.faith) dev.cld.kingdoms.trade.Estate.bless(p);
        // помощники, которые сейчас в игре, получают равную долю и то же отношение
        List<ServerPlayer> share = new ArrayList<>();
        share.add(p);
        for (UUID h : q.helpers) {
            ServerPlayer o = p.server.getPlayerList().getPlayer(h);
            if (o != null && o != p) share.add(o);
        }
        int each = Math.max(1, q.emeralds / share.size());
        for (ServerPlayer o : share) {
            int left = o == p && mode != 0 ? 0 : each;
            while (left > 0) {
                int n = Math.min(64, left);
                o.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, n));
                left -= n;
            }
            o.inventoryMenu.broadcastChanges();
            if (o != p) {
                realm.addRep(o.getUUID(), q.site, q.rep);
                realm.addHonor(o.getUUID(), 1);
                o.sendSystemMessage(Component.translatable("cld_kingdoms.quest.shared", p.getGameProfile().getName(), each, q.rep).withStyle(ChatFormatting.GREEN));
                sync(o);
            }
        }
        if (q.giverId >= 0 && realm.site(q.site) != null) realm.friends.merge(giverKey(p.getUUID(), realm.site(q.site), q.giverId), 1, Integer::sum);
        int before = level(realm.rep(p.getUUID(), q.site));
        realm.addRep(p.getUUID(), q.site, q.rep);
        // письмо поднимает отношение и там, куда его принесли
        if (q.kind == Quest.LETTER && q.target >= 0) realm.addRep(p.getUUID(), q.target, Math.max(2, q.rep / 2));
        realm.addHonor(p.getUUID(), 1);
        Site home = realm.site(q.site);
        if (home != null) {
            realm.rank(p.getUUID(), home.kingdom)[1]++;
            // заслужил следующий ранг: подсказка, к кому идти (ответ 44)
            if (q.trial == 0 && q.story == 0 && canRise(realm, p.getUUID(), home.kingdom)) {
                Kingdom k = realm.kingdomOf(home);
                Site cap = k == null ? null : realm.site(k.capital);
                p.sendSystemMessage(Component.translatable("cld_kingdoms.rank.ready", k == null ? "?" : k.name, cap == null ? "?" : cap.name).withStyle(ChatFormatting.GOLD));
            }
        }
        if (q.story > 0 && home != null) dev.cld.kingdoms.story.Story.onTaskDone(realm, p, home, q);
        if (q.kind == Quest.BATTLE && home != null) dev.cld.kingdoms.war.Sim.onBattleDone(realm, p, home, q);
        dev.cld.kingdoms.war.Court.onDone(realm, p, q);
        dev.cld.kingdoms.war.Players.onDone(realm, p, q, home);
        if (home != null) dev.cld.kingdoms.law.Law.workOff(realm, p, home.kingdom);
        // помощь игрока успокаивает людей (ответ 25)
        if (home != null && home.unrest > 0) home.unrest = Math.max(0, home.unrest - Cfg.HELP_CALM.get());
        if (home != null) dev.cld.kingdoms.city.Colonies.cheer(p.serverLevel(), home);
        // испытание пройдено: ранг сразу
        if (q.trial > 0 && home != null && realm.kingdomOf(home) != null) rise(realm, p, realm.kingdomOf(home), q.trial);
        int after = level(realm.rep(p.getUUID(), q.site));
        Site s = realm.site(q.site);
        if (after > before && s != null) {
            p.sendSystemMessage(Component.translatable("cld_kingdoms.rep.up", s.name, Component.translatable("cld_kingdoms.rep.level." + after)).withStyle(ChatFormatting.GREEN));
        }
        MutableComponent tail = chain(level, realm, p, q);
        sync(p);
        MutableComponent out;
        if (mode == 1) {
            MutableComponent name = gift.getHoverName().copy();
            int n = gift.getCount();
            p.getInventory().placeItemBackInInventory(gift);
            out = Component.translatable("cld_kingdoms.quest.done_item", n, name, q.rep);
        } else if (mode == 2) out = Component.translatable("cld_kingdoms.quest.done_rep", q.rep);
        else out = Component.translatable("cld_kingdoms.quest.done", dev.cld.kingdoms.Words.emeralds(each), q.rep);
        return tail == null ? out : out.append(" ").append(tail);
    }

    // посольское дело при дворе (ответ 32 анкеты механик): письмо, подарок или разведка в чужой столице
    private static boolean envoy(Realm realm, Site site, Quest q, Random rnd, int pick, String role, UUID player) {
        boolean court = dev.cld.kingdoms.city.Residents.RULER.equals(role) || (role != null && role.startsWith(dev.cld.kingdoms.city.Residents.ADVISOR));
        if (!Cfg.QUEST_ENVOY.get() || !court || pick % 5 != 2 || realm.rank(player, site.kingdom)[0] < Cfg.QUEST_ENVOY_RANK.get()) return false;
        Kingdom mine = realm.kingdomOf(site);
        if (mine == null) return false;
        Site best = null;
        Kingdom other = null;
        double bd = Double.MAX_VALUE;
        for (Kingdom k : realm.kingdoms) {
            Site cap = k.id == mine.id ? null : realm.site(k.capital);
            if (cap == null) continue;
            // к построенной столице идём охотнее, чем к далёкой записи в плане
            double d = site.dist(cap.x, cap.z) * (cap.state == Site.BUILT ? 1 : 3);
            if (d < bd) {
                bd = d;
                best = cap;
                other = k;
            }
        }
        if (best == null) return false;
        for (Quest o : of(realm, player)) if (o.kind == Quest.LETTER && o.target == best.id) return false;
        boolean foes = dev.cld.kingdoms.war.Sim.atWar(realm, mine.id, other.id) || dev.cld.kingdoms.war.Sim.rel(mine, other) < -30;
        int dist = (int) site.dist(best.x, best.z);
        q.kind = Quest.LETTER;
        q.target = best.id;
        q.need = 1;
        q.foe = other.id;
        // врагу подарков не шлют: к нему идут смотреть
        q.item = foes ? "spy" : rnd.nextBoolean() ? "gift" : "envoy";
        q.emeralds = 12 + dist / 150 + (q.item.equals("spy") ? 10 : 0);
        q.rep = 16 + dist / 400;
        return true;
    }

    private static String boardKey(UUID player, int site) { return player + ":" + site + "|board"; }

    private static String chainKey(UUID player, int site, int citizen) { return player + ":" + site + ":" + citizen + "|chain"; }

    // сколько звеньев цепочки у этого жителя уже сделано, 0 если цепочки нет
    private static int chainStep(Realm realm, UUID player, int site, int citizen) {
        return realm.flags.getOrDefault(chainKey(player, site, citizen), 0) / 10;
    }

    // цепочка из 3-5 заданий одного жителя (ответ 22): следующее звено сразу, плата растёт, в конце премия
    private static MutableComponent chain(ServerLevel level, Realm realm, ServerPlayer p, Quest q) {
        Site home = realm.site(q.site);
        if (!Cfg.QUEST_CHAINS.get() || home == null || q.giverId < 0 || q.trial > 0 || q.story > 0 || q.faith) return null;
        if (q.kind != Quest.DELIVER && q.kind != Quest.HUNT && q.kind != Quest.LETTER && q.kind != Quest.LAIR) return null;
        String key = chainKey(p.getUUID(), q.site, q.giverId);
        int c = realm.flags.getOrDefault(key, 0);
        String day = giverKey(p.getUUID(), home, q.giverId);
        if (c == 0) {
            Random rnd = new Random(home.seed * 17 + q.giverId * 7919L + q.id * 104729L);
            if (rnd.nextInt(100) >= Cfg.QUEST_CHAIN_CHANCE.get()) return null;
            int len = 3 + rnd.nextInt(3);
            realm.flags.put(key, 10 + len);
            realm.offered.remove(day);
            realm.setDirty();
            return Component.translatable("cld_kingdoms.quest.chain_start", len - 1);
        }
        int step = c / 10 + 1, len = c % 10;
        if (step < len) {
            realm.flags.put(key, step * 10 + len);
            realm.offered.remove(day);
            realm.setDirty();
            return Component.translatable("cld_kingdoms.quest.chain_next", len - step);
        }
        realm.flags.remove(key);
        int bonus = Math.max(4, q.emeralds);
        p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, Math.min(64, bonus)));
        p.inventoryMenu.broadcastChanges();
        realm.addRep(p.getUUID(), q.site, 10);
        realm.addHonor(p.getUUID(), 2);
        realm.setDirty();
        return Component.translatable("cld_kingdoms.quest.chain_end", dev.cld.kingdoms.Words.emeralds(Math.min(64, bonus)));
    }

    // отказ от задания: небольшой минус к отношению (ответ 67)
    public static void drop(Realm realm, ServerPlayer p, int id) {
        for (Quest q : of(realm, p.getUUID())) {
            if (q.id != id) continue;
            realm.quests.remove(q);
            // бросил сбор с налогом на руках: это кража у казны
            Site ts = realm.site(q.site);
            if (q.kind == Quest.LETTER && q.item.equals("tax") && q.have == 1 && ts != null) Law.fine(p, realm, ts, q.need * 2, "tax");
            int fee = Cfg.QUEST_DROP_REP.get();
            if (fee > 0) realm.addRep(p.getUUID(), q.site, -fee);
            Site s = realm.site(q.site);
            p.sendSystemMessage((fee > 0 ? Component.translatable("cld_kingdoms.quest.dropped", s == null ? "?" : s.name, fee) : Component.translatable("cld_kingdoms.quest.dropped_free")).withStyle(ChatFormatting.GRAY));
        }
        sync(p);
    }

    // закон и честь: штраф портит отношение в поселении и честь игрока (ответ 75)
    public static void onFine(Realm realm, ServerPlayer p, Site site, int amount) {
        realm.addRep(p.getUUID(), site.id, -Math.max(5, amount));
        realm.addHonor(p.getUUID(), -3);
        sync(p);
    }

    private static final String TAG = "cld_kq";
    private static final String DUEL_TAG = "cld_kduel";

    // задание-поединок игрока в этом поселении, если есть и ещё не выигран
    public static Quest duelOf(Realm realm, UUID player, Site site) {
        for (Quest q : of(realm, player)) if (q.kind == Quest.DUEL && q.site == site.id && q.have < q.need) return q;
        return null;
    }

    private static net.minecraft.world.entity.Entity duelist(ServerLevel level, Quest q) {
        for (net.minecraft.world.entity.Entity en : level.getAllEntities()) {
            if (en.isAlive() && en.getPersistentData().contains(DUEL_TAG) && en.getPersistentData().getInt(DUEL_TAG) == q.id) return en;
        }
        return null;
    }

    // капитан выставляет бойца: он бьётся только с этим игроком, остальным его не ранить
    public static MutableComponent duelStart(ServerLevel level, Realm realm, ServerPlayer p, Quest q, net.minecraft.world.entity.LivingEntity captain, String captainName) {
        if (level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) {
            q.have = q.need;
            realm.setDirty();
            sync(p);
            return Component.translatable("cld_kingdoms.talk.duel.peaceful");
        }
        if (duelist(level, q) != null) return Component.translatable("cld_kingdoms.talk.duel.going");
        net.minecraft.world.entity.monster.Vindicator v = net.minecraft.world.entity.EntityType.VINDICATOR.create(level);
        if (v == null) return Component.translatable("cld_kingdoms.talk.duel.going");
        net.minecraft.world.phys.Vec3 look = p.getLookAngle();
        net.minecraft.core.BlockPos pos = net.minecraft.core.BlockPos.containing(p.getX() + look.x * 7, p.getY(), p.getZ() + look.z * 7);
        pos = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos);
        if (Math.abs(pos.getY() - p.getBlockY()) > 4) pos = p.blockPosition();
        v.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, p.getYRot(), 0);
        v.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), net.minecraft.world.entity.MobSpawnType.EVENT, null);
        var hp = v.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
        if (hp != null) hp.setBaseValue(Cfg.DUEL_HEALTH.get());
        v.setHealth(v.getMaxHealth());
        // топор поборника убивал игрока без брони за два удара: меч послабее и свой урон
        var dmg = v.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        if (dmg != null) dmg.setBaseValue(Math.max(0, Cfg.DUEL_DAMAGE.get() - 3));
        v.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.world.item.Items.WOODEN_SWORD));
        v.setDropChance(net.minecraft.world.entity.EquipmentSlot.MAINHAND, 0);
        // соперник по службе выходит сам, на рыцаря по настройке бьётся сам капитан (ответы 36, 38)
        boolean rival = q.foe == dev.cld.kingdoms.story.Rival.MARK;
        boolean self = !rival && Cfg.DUEL_CAPTAIN.get() && captain != null;
        if (rival) v.setCustomName(Component.literal(dev.cld.kingdoms.story.Rival.name(realm, p.getUUID(), realm.site(q.site))));
        else if (self) {
            v.setCustomName(Component.translatable("cld_kingdoms.duel.captain", captainName));
            v.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
            v.setDropChance(net.minecraft.world.entity.EquipmentSlot.HEAD, 0);
            // сам житель на время боя не виден: бьётся он же, только в доспехе
            captain.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.INVISIBILITY, 1200, 0, false, false));
        } else v.setCustomName(Component.translatable("cld_kingdoms.duel.name"));
        v.setCustomNameVisible(true);
        v.setPersistenceRequired();
        v.setCanJoinRaid(false);
        v.getPersistentData().putInt(DUEL_TAG, q.id);
        v.setTarget(p);
        level.addFreshEntity(v);
        if (rival) return Component.translatable("cld_kingdoms.talk.rival.fight");
        return Component.translatable(self ? "cld_kingdoms.talk.duel.self" : "cld_kingdoms.talk.duel.start");
    }

    // в поединок никто не лезет: урон бойцу только от самого игрока, и боец не бьёт чужих
    private static void onDuelDamage(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent e) {
        if (!(e.getEntity().level() instanceof ServerLevel level)) return;
        var target = e.getEntity();
        var from = e.getSource().getEntity();
        // команду /kill и пустоту не отменяем, иначе бойца не убрать
        if (e.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (target.getPersistentData().contains(DUEL_TAG)) {
            Quest q = byId(Realm.get(level.getServer()), target.getPersistentData().getInt(DUEL_TAG));
            if (q == null || !(from instanceof ServerPlayer p) || !p.getUUID().equals(q.player)) e.setCanceled(true);
        } else if (from != null && from.getPersistentData().contains(DUEL_TAG)) {
            Quest q = byId(Realm.get(level.getServer()), from.getPersistentData().getInt(DUEL_TAG));
            if (q == null || !(target instanceof ServerPlayer p) || !p.getUUID().equals(q.player)) e.setCanceled(true);
        }
    }

    private static Quest byId(Realm realm, int id) {
        for (Quest q : realm.quests) if (q.id == id) return q;
        return null;
    }

    // игрок пал или ушёл: боец уходит, поединок можно начать заново
    private static void duelWatch(net.minecraft.server.MinecraftServer server, Realm realm) {
        ServerLevel level = server.overworld();
        for (net.minecraft.world.entity.Entity en : level.getAllEntities()) {
            if (!en.getPersistentData().contains(DUEL_TAG) || !en.isAlive()) continue;
            Quest q = byId(realm, en.getPersistentData().getInt(DUEL_TAG));
            ServerPlayer p = q == null ? null : server.getPlayerList().getPlayer(q.player);
            if (q == null || p == null || !p.isAlive() || p.serverLevel() != level || p.distanceToSqr(en) > 48 * 48) {
                en.discard();
                if (p != null) p.sendSystemMessage(Component.translatable("cld_kingdoms.duel.lost").withStyle(ChatFormatting.GRAY));
            }
        }
    }

    private static boolean duelDeath(LivingDeathEvent e) {
        if (!e.getEntity().getPersistentData().contains(DUEL_TAG) || !(e.getEntity().level() instanceof ServerLevel level)) return false;
        Realm realm = Realm.get(level.getServer());
        Quest q = byId(realm, e.getEntity().getPersistentData().getInt(DUEL_TAG));
        if (q == null) return true;
        q.have = q.need;
        realm.setDirty();
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(q.player);
        if (q.foe == dev.cld.kingdoms.story.Rival.MARK) dev.cld.kingdoms.story.Rival.won(level.getServer(), realm, q);
        if (p != null) {
            p.sendSystemMessage(Component.translatable("cld_kingdoms.duel.won").withStyle(ChatFormatting.GREEN));
            sync(p);
        }
        return true;
    }

    // нечисть логова выходит, когда игрок подошёл: до этого в мире ничего нет
    private static void onTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) {
        var server = e.getServer();
        dev.cld.kingdoms.trade.Caravans.turn();
        dev.cld.kingdoms.city.Monuments.tick(server);
        if (server.getTickCount() % 20 != 7) return;
        Realm realm = Realm.get(server);
        ServerLevel level = server.overworld();
        duelWatch(server, realm);
        dev.cld.kingdoms.trade.Bench.tick(server);
        dev.cld.kingdoms.story.Story.tick(server, realm);
        dev.cld.kingdoms.war.Almanac.tutor(server, realm);
        dev.cld.kingdoms.war.Sim.tick(server, realm);
        Bandits.tick(server, realm);
        dev.cld.kingdoms.trade.Caravans.tick(server, realm);
        dev.cld.kingdoms.trade.Ships.tick(server, realm);
        dev.cld.kingdoms.trade.Estate.tick(server, realm);
        dev.cld.kingdoms.squad.Watch.tick(server, realm);
        dev.cld.kingdoms.war.Oath.tick(server, realm);
        Defence.tick(server, realm);
        dev.cld.kingdoms.war.Culture.tick(server, realm);
        Ranks.tick(server, realm);
        Camps.tick(server, realm);
        dev.cld.kingdoms.war.Siege.tick(server, realm);
        dev.cld.kingdoms.war.Conquest.tick(server, realm);
        dev.cld.kingdoms.war.Breach.tick(server, realm);
        dev.cld.kingdoms.war.Treasury.tick(server, realm);
        dev.cld.kingdoms.war.Riot.tick(server, realm);
        dev.cld.kingdoms.war.Truce.tick(server, realm);
        dev.cld.kingdoms.war.Secede.tick(server, realm);
        dev.cld.kingdoms.war.Cannons.peace(server, realm);
        dev.cld.kingdoms.war.Dynasty.tick(server, realm);
        dev.cld.kingdoms.talk.Street.tick(server, realm);
        dev.cld.kingdoms.city.Decay.tick(server, realm);
        dev.cld.kingdoms.city.Pets.tick(server, realm);
        dev.cld.kingdoms.trade.Inn.tick(server, realm);
        dev.cld.kingdoms.city.Graves.tick(server, realm);
        Wayside.tick(server, realm);
        dev.cld.kingdoms.squad.Squad.tick(server, realm);
        dev.cld.kingdoms.trade.Dues.tick(server, realm);
        for (Quest q : realm.quests) {
            if (q.kind != Quest.LAIR || q.spawned) continue;
            ServerPlayer p = server.getPlayerList().getPlayer(q.player);
            if (p == null || p.serverLevel() != level || p.distanceToSqr(q.tx + 0.5, p.getY(), q.tz + 0.5) > 48 * 48) continue;
            if (!dev.cld.kingdoms.world.Chunks.ready(level, q.tx >> 4, q.tz >> 4)) continue;
            q.spawned = true;
            realm.setDirty();
            Site s = realm.site(q.site);
            if (level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) {
                // на мирной сложности нечисть не живёт: логово считается пустым
                q.have = q.need;
                p.sendSystemMessage(Component.translatable("cld_kingdoms.quest.lair_empty", s == null ? "?" : s.name).withStyle(ChatFormatting.GREEN));
                sync(p);
                continue;
            }
            Random rnd = new Random(q.id * 31L + q.tx);
            for (int i = 0; i < q.need; i++) {
                if (q.item.equals("outlaw")) outlaw(level, q, rnd, i == 0);
                else spawn(level, q, rnd);
            }
            if (!q.item.equals("outlaw") && Cfg.QUEST_BOSS.get() && (q.item.equals("board") || rnd.nextInt(100) < Cfg.QUEST_BOSS_CHANCE.get())) boss(level, q, rnd, p);
            p.sendSystemMessage(Component.translatable("cld_kingdoms.quest.lair_found").withStyle(ChatFormatting.RED));
        }
    }

    private static void spawn(ServerLevel level, Quest q, Random rnd) {
        net.minecraft.core.BlockPos pos = null;
        for (int t = 0; t < 8; t++) {
            int x = q.tx + rnd.nextInt(13) - 6, z = q.tz + rnd.nextInt(13) - 6;
            int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            pos = new net.minecraft.core.BlockPos(x, y, z);
            if (level.getFluidState(pos.below()).isEmpty()) break;
        }
        int r = rnd.nextInt(10);
        var type = r < 5 ? net.minecraft.world.entity.EntityType.ZOMBIE : r < 8 ? net.minecraft.world.entity.EntityType.SKELETON : net.minecraft.world.entity.EntityType.SPIDER;
        net.minecraft.world.entity.Mob mob = type.create(level);
        if (mob == null) return;
        mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, rnd.nextFloat() * 360, 0);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), net.minecraft.world.entity.MobSpawnType.EVENT, null);
        // шлем, чтобы днём не сгорели, и не пропадали без игрока
        if (type != net.minecraft.world.entity.EntityType.SPIDER) {
            mob.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
            mob.setDropChance(net.minecraft.world.entity.EquipmentSlot.HEAD, 0);
        }
        mob.setPersistenceRequired();
        mob.getPersistentData().putInt(TAG, q.id);
        level.addFreshEntity(mob);
    }

    // беглый преступник и его подручные: ждут у точки, в набеги не ходят
    private static void outlaw(ServerLevel level, Quest q, Random rnd, boolean chief) {
        int x = q.tx + rnd.nextInt(9) - 4, z = q.tz + rnd.nextInt(9) - 4;
        int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(x, y, z);
        net.minecraft.world.entity.Mob mob = dev.cld.kingdoms.squad.Squad.outlaw(level, pos, dev.cld.kingdoms.squad.Squad.nationAt(level, x, z), chief, false, rnd.nextInt(4));
        if (mob == null) return;
        mob.setCustomName(Component.translatable(chief ? "cld_kingdoms.quest.outlaw_chief" : "cld_kingdoms.quest.outlaw_man"));
        mob.setPersistenceRequired();
        mob.getPersistentData().putInt(TAG, q.id);
    }

    private static final String BOSS_TAG = "cld_kboss";

    // редкое именное чудовище у логова с особой добычей (ответ 31 анкеты механик)
    private static void boss(ServerLevel level, Quest q, Random rnd, ServerPlayer p) {
        int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, q.tx, q.tz);
        net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(q.tx, y, q.tz);
        net.minecraft.world.entity.Mob mob = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
        if (mob == null) return;
        mob.moveTo(q.tx + 0.5, y, q.tz + 0.5, rnd.nextFloat() * 360, 0);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), net.minecraft.world.entity.MobSpawnType.EVENT, null);
        if (mob instanceof net.minecraft.world.entity.monster.Zombie z) z.setBaby(false);
        mob.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        mob.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        mob.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
        for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) mob.setDropChance(slot, 0);
        var hp = mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
        if (hp != null) hp.setBaseValue(80);
        var scale = mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE);
        if (scale != null) scale.setBaseValue(1.4);
        mob.setHealth(mob.getMaxHealth());
        Component name = Component.translatable("cld_kingdoms.quest.boss." + rnd.nextInt(6)).withStyle(ChatFormatting.DARK_RED);
        mob.setCustomName(name);
        mob.setCustomNameVisible(true);
        mob.setPersistenceRequired();
        mob.getPersistentData().putInt(BOSS_TAG, q.id);
        level.addFreshEntity(mob);
        p.sendSystemMessage(Component.translatable("cld_kingdoms.quest.boss_here", name).withStyle(ChatFormatting.RED));
    }

    private static boolean bossDeath(LivingDeathEvent e) {
        if (!e.getEntity().getPersistentData().contains(BOSS_TAG) || !(e.getEntity().level() instanceof ServerLevel level)) return false;
        var mob = e.getEntity();
        mob.spawnAtLocation(new ItemStack(Items.DIAMOND, 2 + level.random.nextInt(3)));
        mob.spawnAtLocation(new ItemStack(Items.GOLDEN_APPLE, 2));
        mob.spawnAtLocation(new ItemStack(Items.EMERALD, 12 + level.random.nextInt(9)));
        if (e.getSource().getEntity() instanceof ServerPlayer killer) {
            Realm realm = Realm.get(level.getServer());
            realm.addHonor(killer.getUUID(), 3);
            killer.sendSystemMessage(Component.translatable("cld_kingdoms.quest.boss_dead", mob.getName()).withStyle(ChatFormatting.GOLD));
            sync(killer);
        }
        return true;
    }

    // гибель нечисти из логова засчитывается, кто бы её ни убил
    private static boolean lairDeath(LivingDeathEvent e) {
        if (bossDeath(e)) return true;
        if (!e.getEntity().getPersistentData().contains(TAG) || !(e.getEntity().level() instanceof ServerLevel level)) return false;
        int id = e.getEntity().getPersistentData().getInt(TAG);
        Realm realm = Realm.get(level.getServer());
        for (Quest q : realm.quests) {
            if (q.id != id || q.kind != Quest.LAIR) continue;
            q.have++;
            if (e.getSource().getEntity() instanceof ServerPlayer killer && !killer.getUUID().equals(q.player)) q.helpers.add(killer.getUUID());
            realm.setDirty();
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(q.player);
            if (p != null) {
                Site s = realm.site(q.site);
                if (q.have >= q.need && q.item.equals("relic") && q.have - 1 < q.need) {
                    // стража перебита: реликвия в руках
                    p.getInventory().placeItemBackInInventory(parcel(realm, q));
                    p.sendSystemMessage(Component.translatable("cld_kingdoms.quest.relic_found", s == null ? "?" : s.name).withStyle(ChatFormatting.GOLD));
                } else if (q.have >= q.need) p.sendSystemMessage(Component.translatable("cld_kingdoms.quest.hunt_ready", s == null ? "?" : s.name).withStyle(ChatFormatting.GREEN));
                sync(p);
            }
        }
        return true;
    }

    private static void onDeath(LivingDeathEvent e) {
        if (lairDeath(e) || duelDeath(e)) return;
        if (!(e.getEntity() instanceof Enemy) || !(e.getSource().getEntity() instanceof ServerPlayer p)) return;
        if (p.serverLevel().dimension() != net.minecraft.world.level.Level.OVERWORLD) return;
        Realm realm = Realm.get(p.server);
        Bandits.onKill(realm, p, e.getEntity());
        for (Quest q : realm.quests) {
            if (q.kind != Quest.HUNT || q.have >= q.need) continue;
            ServerPlayer owner = q.player.equals(p.getUUID()) ? p : p.server.getPlayerList().getPlayer(q.player);
            // чужая охота засчитывается, если хозяин задания рядом: делают вместе (ответ 65)
            if (owner == null || (owner != p && (!Cfg.QUEST_SHARED.get() || owner.distanceToSqr(p) > 48 * 48))) continue;
            Site s = realm.site(q.site);
            if (s == null || s.dist(e.getEntity().getX(), e.getEntity().getZ()) > s.land() + Cfg.QUEST_HUNT_RANGE.get()) continue;
            q.have++;
            if (owner != p) q.helpers.add(p.getUUID());
            realm.setDirty();
            if (q.have >= q.need) owner.sendSystemMessage(Component.translatable("cld_kingdoms.quest.hunt_ready", s.name).withStyle(ChatFormatting.GREEN));
            sync(owner);
        }
    }

    // журнал игроку: задания, отношение поселений, честь
    public static void sync(ServerPlayer p) {
        Realm realm = Realm.get(p.server);
        List<Net.JournalQuest> qs = new ArrayList<>();
        for (Quest q : of(realm, p.getUUID())) {
            Site s = realm.site(q.site);
            Site to = q.kind == Quest.LETTER || (q.kind == Quest.VISIT && q.have < q.need) ? realm.site(q.target) : s;
            // логово, пока не разорено, ведёт к себе, потом обратно в поселение
            boolean atLair = (q.kind == Quest.LAIR || q.kind == Quest.BATTLE || q.kind == Quest.COUP || q.kind == Quest.SIEGE) && q.have < q.need;
            qs.add(new Net.JournalQuest(q.id, describe(realm, q), q.kind == Quest.DELIVER ? -1 : q.have, q.item.equals("tax") ? 2 : q.need, q.kind == Quest.DELIVER ? q.item : "",
                    q.emeralds, q.rep, q.giver, atLair ? q.tx : to == null ? 0 : to.x, atLair ? q.tz : to == null ? 0 : to.z));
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
            ranks.add(new Net.JournalRank(p.getUUID().equals(k.player) ? k.name + " \u265B" : k.name, cap == null ? "" : cap.name, p.getUUID().equals(k.player) ? 8 : r[0], rep, RANK_REP[next], r[1], RANK_DONE[next], r[0] + 1 >= RANK_REP.length));
        }
        Net.send(p, new Net.Journal(realm.honor(p.getUUID()), maxActive(realm, p.getUUID()) + of(realm, p.getUUID()).size() - load(realm, p.getUUID()), qs, reps, ranks, dev.cld.kingdoms.story.Story.chronicle(realm, p)));
    }

    // цена для игрока с учётом отношения: друзьям города дешевле (ответ 71)
    public static int price(Realm realm, UUID player, Site site, int base) {
        int lvl = Math.max(0, level(realm.rep(player, site.id)));
        double k = 1 - 0.08 * lvl;
        if (Cfg.REP_EFFECTS.get()) {
            if (realm.rep(player, site.id) < 0) k = 1.3;
            k -= Math.max(-20, Math.min(20, realm.honor(player))) * 0.005;
        }
        // твёрдые цены короля: наценки чужакам и недругам нет
        if (k > 1 && dev.cld.kingdoms.war.Crown.law(realm, site, dev.cld.kingdoms.war.Crown.PRICES)) k = 1;
        return Math.max(1, (int) Math.round(base * k));
    }

    public static int emeralds(ServerPlayer p) { return Law.emeralds(p); }
}
