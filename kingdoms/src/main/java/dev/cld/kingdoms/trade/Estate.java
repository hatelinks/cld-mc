package dev.cld.kingdoms.trade;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.law.Law;
import dev.cld.kingdoms.quest.Quest;
import dev.cld.kingdoms.quest.Quests;
import dev.cld.kingdoms.squad.Soldier;
import dev.cld.kingdoms.squad.Squad;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

// Дела игрока в поселении: заём, доля в мастерской, свой дом, задания жреца, арена, герб, звуки города
// (ответы 111, 112, 151, 158, 159, 163, 170). Всё хранится отметками в Realm.flags, ключ игрок|что.
public final class Estate {
    private Estate() {}

    private static final Random RND = new Random();
    // арена: игрок и {круг, поселение, тик следующего круга, тик конца}
    private static final Map<UUID, long[]> ARENA = new HashMap<>();
    private static final Map<Integer, Long> BELL = new HashMap<>();
    private static final String CREST = "cld_kcrest";

    public static void clear() {
        ARENA.clear();
        BELL.clear();
    }

    private static String key(UUID p, String what, int id) { return p + "|" + what + id; }

    private static int flag(Realm realm, UUID p, String what, int id) { return realm.flags.getOrDefault(key(p, what, id), 0); }

    static void give(ServerPlayer p, int emeralds) {
        while (emeralds > 0) {
            int n = Math.min(64, emeralds);
            p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, n));
            emeralds -= n;
        }
        p.inventoryMenu.broadcastChanges();
    }

    private static MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms.talk." + key, args); }

    // есть ли в поселении жрец: без него о вере говорит советник
    private static boolean priestHere(Site site) { return site.roles.containsKey(Residents.PRIEST); }

    // темы этого жителя
    public static void topics(List<String> out, Realm realm, ServerPlayer p, Site site, Kingdom k, String role, String topic) {
        UUID id = p.getUUID();
        boolean official = role != null;
        if (Cfg.MARKET.get() && (Residents.TRADE.equals(role) || (official && !site.roles.containsKey(Residents.TRADE) && !Residents.CAPTAIN.equals(role)))) out.add("market");
        if (Cfg.LOANS.get() && (Residents.TRADE.equals(role) || (role != null && role.startsWith(Residents.ADVISOR)))) out.add(flag(realm, id, "loan", k.id) > 0 ? "loan_pay" : "loan");
        if (Cfg.WORKSHOPS.get() && Residents.CRAFT.equals(role)) out.add("workshop");
        if (Cfg.HOMES.get() && (Residents.RULER.equals(role) || (role != null && role.startsWith(Residents.ADVISOR)))) {
            if (flag(realm, id, "home", site.id) == 0) out.add(topic.equals("home") ? "home_yes" : "home");
            else {
                out.add("home_here");
                if (Cfg.HOME_BUILD.get() > 0 && flag(realm, id, "homebuilt", site.id) == 0) out.add("home_build");
            }
        }
        if (Cfg.FAITH.get() && (Residents.PRIEST.equals(role) || (!priestHere(site) && role != null && role.startsWith(Residents.ADVISOR)))) out.add("faith");
        if (Cfg.ARENA.get() && Residents.CAPTAIN.equals(role) && site.type == SiteType.CAPITAL) {
            out.add(topic.equals("arena") ? "arena_yes" : "arena");
            if (topic.equals("arena") && Cfg.ARENA_BET.get() > 0) out.add("arena_bet");
            Games.topics(out, topic);
            // поединок чести (ответ 85 анкеты механик): без брони, оружие на выбор, ставка
            if (Cfg.HONOR_DUEL.get() && topic.equals("arena")) out.add("hduel");
            if (Cfg.HONOR_DUEL.get() && topic.startsWith("hduel")) {
                out.add("hduel_sword");
                out.add("hduel_axe");
                out.add("hduel_spear");
            }
        }
        if (Cfg.CRESTS.get() && Residents.CAPTAIN.equals(role)) out.add("crest");
    }

    // ответ на тему или null, если тема не наша. Для рынка окно открывается само, ответ пустой
    public static MutableComponent talk(String topic, ServerLevel level, Realm realm, ServerPlayer p, Site site, Kingdom k, String giver, int giverId) {
        UUID id = p.getUUID();
        switch (topic) {
            case "market" -> {
                Market.open(p, realm, site, k, false);
                return Component.empty();
            }
            case "loan" -> {
                if (flag(realm, id, "loan", k.id) > 0) return tr("loan.have", flag(realm, id, "loan", k.id));
                if (Quests.level(realm.rep(id, site.id)) < 1) return tr("loan.stranger");
                int sum = Cfg.LOAN.get();
                int back = sum + Math.max(1, sum * Cfg.LOAN_RATE.get() / 100);
                realm.flags.put(key(id, "loan", k.id), back);
                realm.flags.put(key(id, "loanday", k.id), (int) Math.max(0, realm.simDay) + Cfg.LOAN_DAYS.get());
                realm.setDirty();
                give(p, sum);
                return tr("loan.given", sum, back, Cfg.LOAN_DAYS.get());
            }
            case "loan_pay" -> {
                int owe = flag(realm, id, "loan", k.id);
                if (owe <= 0) return tr("loan.none");
                if (Law.emeralds(p) < owe) return tr("loan.poor", owe);
                Law.take(p, owe);
                k.treasury += owe;
                realm.flags.remove(key(id, "loan", k.id));
                realm.flags.remove(key(id, "loanday", k.id));
                realm.addRep(id, site.id, 5);
                realm.setDirty();
                Quests.sync(p);
                return tr("loan.paid", owe);
            }
            case "workshop" -> {
                if (flag(realm, id, "shop", site.id) == 0) {
                    int price = Quests.price(realm, id, site, Cfg.WORKSHOP_PRICE.get());
                    if (Quests.level(realm.rep(id, site.id)) < 2) return tr("workshop.stranger", price);
                    if (Law.emeralds(p) < price) return tr("workshop.poor", price);
                    Law.take(p, price);
                    k.treasury += price / 2;
                    realm.flags.put(key(id, "shop", site.id), 1);
                    realm.setDirty();
                    return tr("workshop.bought", price, income(site));
                }
                int inc = flag(realm, id, "shopinc", site.id);
                if (inc <= 0) return tr("workshop.empty", income(site));
                realm.flags.remove(key(id, "shopinc", site.id));
                realm.setDirty();
                give(p, inc);
                return tr("workshop.income", inc);
            }
            case "home" -> {
                return tr("home.offer", Quests.price(realm, id, site, Cfg.HOME_PRICE.get()));
            }
            case "home_yes" -> {
                int price = Quests.price(realm, id, site, Cfg.HOME_PRICE.get());
                if (flag(realm, id, "home", site.id) > 0) return tr("home.have");
                if (Law.emeralds(p) < price) return tr("home.poor", price);
                Law.take(p, price);
                k.treasury += price / 2;
                realm.flags.put(key(id, "home", site.id), 1);
                realm.setDirty();
                return tr("home.bought");
            }
            case "home_here" -> {
                if (flag(realm, id, "home", site.id) == 0) return tr("home.offer", Quests.price(realm, id, site, Cfg.HOME_PRICE.get()));
                if (realm.at(p.getX(), p.getZ()) != site) return tr("home.outside");
                BlockPos at = p.blockPosition();
                realm.flags.put(key(id, "homex", site.id), at.getX());
                realm.flags.put(key(id, "homey", site.id), at.getY());
                realm.flags.put(key(id, "homez", site.id), at.getZ());
                realm.flags.put(key(id, "home", site.id), 2);
                realm.setDirty();
                p.setRespawnPosition(level.dimension(), at, p.getYRot(), true, false);
                return tr("home.set", at.getX(), at.getY(), at.getZ(), Cfg.HOME_RADIUS.get());
            }
            case "home_build" -> {
                // готовый дом (ответ 158): город сам ставит дом там, где стоит игрок
                if (flag(realm, id, "home", site.id) == 0 || Cfg.HOME_BUILD.get() == 0) return tr("home.offer", Quests.price(realm, id, site, Cfg.HOME_PRICE.get()));
                if (flag(realm, id, "homebuilt", site.id) != 0) return tr("home.have");
                int price = Quests.price(realm, id, site, Cfg.HOME_BUILD.get());
                if (Law.emeralds(p) < price) return tr("home.poor", price);
                if (realm.at(p.getX(), p.getZ()) != site) return tr("home.outside");
                dev.cld.kingdoms.city.CityPlan plan = dev.cld.kingdoms.city.CityBuilder.planIfReady(site.id);
                int hx = p.getBlockX(), hz = p.getBlockZ();
                int floor = dev.cld.kingdoms.city.House.fit(level, plan, hx, hz);
                int why = dev.cld.kingdoms.city.House.why;
                // место под ногами не годится: строители сами ищут пустырь рядом
                for (int r = 4; r <= 160 && floor == Integer.MIN_VALUE; r += 4) {
                    int n = Math.max(16, r / 2);
                    for (int i = 0; i < n && floor == Integer.MIN_VALUE; i++) {
                        int x = p.getBlockX() + (int) Math.round(Math.cos(i * Math.PI * 2 / n) * r), z = p.getBlockZ() + (int) Math.round(Math.sin(i * Math.PI * 2 / n) * r);
                        if (realm.at(x, z) != site || !dev.cld.kingdoms.world.Chunks.ready(level, x >> 4, z >> 4)) continue;
                        floor = dev.cld.kingdoms.city.House.fit(level, plan, x, z);
                        if (floor != Integer.MIN_VALUE) {
                            hx = x;
                            hz = z;
                        }
                    }
                }
                if (floor == Integer.MIN_VALUE) return tr("home.nofit" + why);
                Law.take(p, price);
                k.treasury += price / 2;
                BlockPos at = dev.cld.kingdoms.city.House.build(level, k.nation, hx, floor, hz);
                // снег и трава у дома под цвет земли вокруг
                dev.cld.kingdoms.city.Stamp.blend(level, hx - dev.cld.kingdoms.city.House.RX, hz - dev.cld.kingdoms.city.House.RZ, hx + dev.cld.kingdoms.city.House.RX, hz + dev.cld.kingdoms.city.House.RZ, 4, false);
                realm.flags.put(key(id, "homex", site.id), at.getX());
                realm.flags.put(key(id, "homey", site.id), at.getY());
                realm.flags.put(key(id, "homez", site.id), at.getZ());
                realm.flags.put(key(id, "home", site.id), 2);
                realm.flags.put(key(id, "homebuilt", site.id), 1);
                realm.setDirty();
                p.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, p.getYRot(), 0f);
                p.setRespawnPosition(level.dimension(), at, p.getYRot(), true, false);
                // окно разговора закрывается при переносе, ответ дублируем в чат
                p.sendSystemMessage(tr("home.built", price));
                return tr("home.built", price);
            }
            case "faith" -> {
                int today = (int) (level.getDayTime() / 24000L) + 1;
                if (flag(realm, id, "faithday", site.id) == today) return tr("faith.later");
                int count = 0;
                for (Quest q : Quests.of(realm, id)) if (q.faith) count++;
                if (count > 0) return tr("faith.busy");
                Quest q = new Quest();
                q.player = id;
                q.site = site.id;
                q.giver = giver;
                // без номера жителя: его обычная работа в этот день не занята
                q.giverId = -1;
                q.day = level.getDayTime() / 24000L;
                q.kind = Quest.DELIVER;
                q.faith = true;
                realm.flags.put(key(id, "faithday", site.id), today);
                Object[][] alms = {{Items.BREAD, 8}, {Items.CANDLE, 4}, {Items.HONEY_BOTTLE, 2}, {Items.BAKED_POTATO, 8}, {Items.WHITE_WOOL, 6}};
                Object[] a = alms[new Random(site.seed + q.day * 31 + giverId).nextInt(alms.length)];
                q.item = BuiltInRegistries.ITEM.getKey((Item) a[0]).toString();
                q.need = (Integer) a[1];
                q.emeralds = 1;
                q.rep = 16;
                Quests.accept(level, realm, p, site, q);
                return tr("faith.task", q.need, Quests.itemName(q));
            }
            case "games", "game_beast", "game_archery", "game_joust" -> {
                if (!Cfg.GAMES.get() || site.type != SiteType.CAPITAL) return tr("arena.later");
                return Games.talk(topic, level, realm, p, site, k);
            }
            case "arena" -> {
                if (level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return tr("arena.peaceful");
                if (flag(realm, id, "arena", k.id) == (int) (level.getDayTime() / 24000L) + 1) return tr("arena.later");
                return tr(tourney(level) ? "arena.offer_tourney" : "arena.offer", Cfg.ARENA_FEE.get(), Cfg.ARENA_PRIZE.get() * (tourney(level) ? 3 : 1), Cfg.ARENA_BET.get());
            }
            case "arena_yes", "arena_bet" -> {
                if (level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return tr("arena.peaceful");
                if (ARENA.containsKey(id) || Games.playing(id)) return tr("arena.going");
                if (flag(realm, id, "arena", k.id) == (int) (level.getDayTime() / 24000L) + 1) return tr("arena.later");
                if (Law.emeralds(p) < Cfg.ARENA_FEE.get()) return tr("arena.poor", Cfg.ARENA_FEE.get());
                // ставка на себя (ответ 165): при победе возвращается вдвое
                int bet = topic.equals("arena_bet") ? Cfg.ARENA_BET.get() : 0;
                if (Law.emeralds(p) < Cfg.ARENA_FEE.get() + bet) return tr("arena.poor", Cfg.ARENA_FEE.get() + bet);
                Law.take(p, Cfg.ARENA_FEE.get() + bet);
                realm.flags.put(key(id, "arena", k.id), (int) (level.getDayTime() / 24000L) + 1);
                realm.setDirty();
                ARENA.put(id, new long[]{0, site.id, level.getGameTime() + 60, 0, tourney(level) ? 1 : 0, bet, 0});
                // если в столице стоит арена, бой идёт на её поле
                BlockPos pit = dev.cld.kingdoms.city.CityBuilder.arenaPit(level, site);
                if (pit != null) p.teleportTo(level, pit.getX() + 0.5, pit.getY(), pit.getZ() + 0.5, p.getYRot(), 0f);
                return tr(bet > 0 ? "arena.start_bet" : "arena.start", bet);
            }
            case "hduel" -> {
                return tr("hduel.offer", Cfg.DUEL_STAKE.get());
            }
            case "hduel_sword", "hduel_axe", "hduel_spear" -> {
                if (!Cfg.HONOR_DUEL.get() || site.type != SiteType.CAPITAL) return tr("arena.later");
                if (level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return tr("arena.peaceful");
                if (ARENA.containsKey(id) || Games.playing(id)) return tr("arena.going");
                if (armored(p)) {
                    // окно разговора закрывается само, отказ дублируем в чат
                    p.sendSystemMessage(tr("hduel.armor").withStyle(net.minecraft.ChatFormatting.YELLOW));
                    return tr("hduel.armor");
                }
                int stake = Cfg.DUEL_STAKE.get();
                if (Law.emeralds(p) < stake) return tr("arena.poor", stake);
                Law.take(p, stake);
                int weapon = topic.equals("hduel_sword") ? 1 : topic.equals("hduel_axe") ? 2 : 3;
                // оружие обоим одинаковое, своё игрок убирает сам
                ItemStack lent = new ItemStack(weaponOf(weapon));
                net.minecraft.nbt.CompoundTag mark = new net.minecraft.nbt.CompoundTag();
                mark.putBoolean("cld_kduel", true);
                lent.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(mark));
                p.getInventory().placeItemBackInInventory(lent);
                ARENA.put(id, new long[]{0, site.id, level.getGameTime() + 100, 0, 0, stake, weapon});
                BlockPos pit = dev.cld.kingdoms.city.CityBuilder.arenaPit(level, site);
                if (pit != null) p.teleportTo(level, pit.getX() + 0.5, pit.getY(), pit.getZ() + 0.5, p.getYRot(), 0f);
                return tr("hduel.start", stake);
            }
            case "crest" -> {
                ItemStack hand = p.getMainHandItem();
                CompoundTag keep = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
                if (!(hand.getItem() instanceof BannerItem)) return tr(keep.contains(CREST) ? "crest.have" : "crest.none");
                keep.put(CREST, hand.copyWithCount(1).save(level.registryAccess()));
                p.getPersistentData().put(Player.PERSISTED_NBT_TAG, keep);
                // знамя сразу получает один из дружины
                for (Soldier s : level.getEntitiesOfClass(Soldier.class, p.getBoundingBox().inflate(48), o -> o.ownedBy(p))) {
                    s.setItemSlot(EquipmentSlot.HEAD, hand.copyWithCount(1));
                    break;
                }
                return tr("crest.set");
            }
            default -> {
                return null;
            }
        }
    }

    // знамя игрока или пусто
    public static ItemStack crest(ServerPlayer p) {
        CompoundTag keep = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!keep.contains(CREST)) return ItemStack.EMPTY;
        return ItemStack.parse(p.registryAccess(), keep.getCompound(CREST)).orElse(ItemStack.EMPTY);
    }

    private static int income(Site site) {
        return switch (site.type) {
            case CAPITAL -> 6;
            case CITY -> 4;
            case CASTLE -> 3;
            default -> 2;
        };
    }

    // свой дом: сундуки рядом с ним не считаются городскими
    public static boolean atHome(Realm realm, UUID player, Site site, BlockPos pos) {
        if (flag(realm, player, "home", site.id) < 2) return false;
        int r = Cfg.HOME_RADIUS.get();
        return Math.abs(pos.getX() - flag(realm, player, "homex", site.id)) <= r && Math.abs(pos.getZ() - flag(realm, player, "homez", site.id)) <= r
                && Math.abs(pos.getY() - flag(realm, player, "homey", site.id)) <= r + 4;
    }

    // благословение жреца вместо платы
    public static void bless(ServerPlayer p) {
        p.addEffect(new MobEffectInstance(MobEffects.LUCK, 20 * 60 * 10, 0));
        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 30, 0));
        p.sendSystemMessage(Component.translatable("cld_kingdoms.faith.blessed").withStyle(ChatFormatting.AQUA));
    }

    // день держав: доход мастерских и просроченные займы
    public static void day(MinecraftServer server, Realm realm, long day) {
        List<String> keys = new ArrayList<>(realm.flags.keySet());
        for (String key : keys) {
            int bar = key.indexOf('|');
            if (bar < 0) continue;
            String what = key.substring(bar + 1);
            UUID player;
            try {
                player = UUID.fromString(key.substring(0, bar));
            } catch (IllegalArgumentException e) {
                continue;
            }
            if (what.startsWith("shop") && !what.startsWith("shopinc")) {
                Site s = realm.site(num(what, 4));
                // в бунтующем городе мастерская стоит
                if (s == null || s.unrest >= 60) continue;
                realm.flags.merge(key(player, "shopinc", s.id), income(s), (a, b) -> Math.min(Cfg.WORKSHOP_PRICE.get() * 2, a + b));
            } else if (what.startsWith("loanday") && realm.flags.get(key) < day) {
                int kid = num(what, 7);
                Kingdom k = realm.kingdom(kid);
                int owe = flag(realm, player, "loan", kid);
                realm.flags.remove(key);
                realm.flags.remove(key(player, "loan", kid));
                if (k == null || owe <= 0) continue;
                // просрочка: заём становится долгом перед законом, отношение падает
                realm.setDebt(player, kid, realm.debt(player, kid) + owe);
                if (realm.site(k.capital) != null) realm.addRep(player, k.capital, -20);
                ServerPlayer p = server.getPlayerList().getPlayer(player);
                if (p != null) {
                    p.sendSystemMessage(Component.translatable("cld_kingdoms.loan.overdue", k.name, owe).withStyle(ChatFormatting.RED));
                    Law.sync(p, realm, kid);
                }
            }
        }
    }

    private static int num(String s, int from) {
        try {
            return Integer.parseInt(s.substring(from));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    // зовётся раз в секунду
    public static void tick(MinecraftServer server, Realm realm) {
        ServerLevel level = server.overworld();
        arenaTick(level, realm);
        Games.tick(level, realm);
        if (Cfg.CITY_SOUNDS.get()) sounds(level, realm);
    }

    public static boolean fighting(UUID id) { return id != null && (ARENA.containsKey(id) || Games.playing(id)); }

    private static void arenaTick(ServerLevel level, Realm realm) {
        if (ARENA.isEmpty()) return;
        long now = level.getGameTime();
        for (var it = ARENA.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            long[] a = e.getValue();
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(e.getKey());
            Site site = realm.site((int) a[1]);
            boolean out = p == null || site == null || !p.isAlive() || p.serverLevel() != level || site.dist(p.getX(), p.getZ()) > site.land() + 32 || (a[3] > 0 && now > a[3]);
            // надел броню посреди поединка чести: бой проигран, чести убыло
            boolean shame = a[6] > 0 && !out && a[0] > 0 && armored(p);
            if (shame) {
                realm.addHonor(p.getUUID(), -3);
                realm.setDirty();
                p.sendSystemMessage(Component.translatable("cld_kingdoms.hduel.shame").withStyle(ChatFormatting.RED));
                out = true;
            }
            if (out) {
                if (a[6] > 0 && p != null) takeLent(p);
                for (Soldier s : level.getEntitiesOfClass(Soldier.class, new net.minecraft.world.phys.AABB(site == null ? BlockPos.ZERO : site.center()).inflate(site == null ? 1 : site.land() + 64, 400, site == null ? 1 : site.land() + 64),
                        o -> o.duty == Soldier.ARENA && e.getKey().equals(o.foe))) s.discard();
                if (p != null) p.sendSystemMessage(Component.translatable("cld_kingdoms.arena.out").withStyle(ChatFormatting.GRAY));
                it.remove();
                continue;
            }
            if (a[2] > 0 && now >= a[2]) {
                a[2] = 0;
                a[0]++;
                a[3] = now + 20 * 180;
                net.minecraft.world.phys.Vec3 look = p.getLookAngle();
                BlockPos pos = BlockPos.containing(p.getX() + look.x * 5, p.getY(), p.getZ() + look.z * 5);
                pos = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos);
                // под крышей карта высот даёт кровлю: тогда свободная клетка рядом с игроком
                if (Math.abs(pos.getY() - p.getBlockY()) > 4) pos = Squad.free(level, p.blockPosition());
                Soldier s = Squad.spawn(level, pos, realm.kingdomOf(site), null, (int) a[0] * 2 - 1);
                if (s == null) continue;
                s.duty = Soldier.ARENA;
                s.foe = p.getUUID();
                s.setCustomName(Component.translatable("cld_kingdoms.arena.fighter", a[0]));
                s.setTarget(p);
                if (a[6] > 0) {
                    // соперник тоже без брони и с тем же оружием
                    for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[]{net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) s.setItemSlot(slot, ItemStack.EMPTY);
                    s.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(weaponOf((int) a[6])));
                    s.setSoldierLevel(2);
                    s.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);
                    Component foe = knight(realm, site, e.getKey().hashCode() + now);
                    s.setCustomName(foe);
                    p.sendSystemMessage(Component.translatable("cld_kingdoms.hduel.go", foe).withStyle(ChatFormatting.GOLD));
                    continue;
                }
                if (a[4] > 0) {
                    // турнирная сетка (ответ 86): у каждого круга свой рыцарь и своё название
                    Component foe = knight(realm, site, site.seed + level.getDayTime() / 24000L * 31 + a[0]);
                    s.setCustomName(foe);
                    p.sendSystemMessage(Component.translatable("cld_kingdoms.arena.bracket", Component.translatable("cld_kingdoms.arena.stage." + Math.min(5, a[0])), foe).withStyle(ChatFormatting.GOLD));
                    continue;
                }
                p.sendSystemMessage(Component.translatable("cld_kingdoms.arena.round", a[0], rounds(a)).withStyle(ChatFormatting.GOLD));
            }
        }
    }

    // оружие, выданное на поединок чести, после боя возвращается капитану
    static void takeLent(ServerPlayer p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            var cd = inv.getItem(i).get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
            if (cd != null && cd.contains("cld_kduel")) inv.setItem(i, ItemStack.EMPTY);
        }
    }

    private static boolean armored(ServerPlayer p) {
        for (ItemStack st : p.getArmorSlots()) if (!st.isEmpty()) return true;
        return false;
    }

    private static net.minecraft.world.item.Item weaponOf(int w) { return w == 1 ? Items.IRON_SWORD : w == 2 ? Items.IRON_AXE : Items.TRIDENT; }

    // имена соперников турнира и поединка: рыцари других городов державы
    private static final String[] KNIGHTS = {"Альрик", "Бруно", "Вальтер", "Гуго", "Дитрих", "Зигмар", "Ингвар", "Корвин", "Людвиг", "Маркус", "Норберт", "Отто", "Рихард", "Стефан", "Ульрих", "Эрик"};

    static Component knight(Realm realm, Site site, long seed) {
        Random rnd = new Random(seed);
        String name = KNIGHTS[rnd.nextInt(KNIGHTS.length)];
        List<Site> homes = new ArrayList<>();
        for (Site o : realm.sites) if (o.kingdom == site.kingdom && o.type != SiteType.RUIN) homes.add(o);
        return Component.translatable("cld_kingdoms.arena.knight", name, homes.isEmpty() ? site.name : homes.get(rnd.nextInt(homes.size())).name);
    }

    private static final int ROUNDS = 3;

    // турнир раз в несколько дней (ответ 164): кругов больше, приз втрое
    public static boolean tourney(ServerLevel level) {
        int every = Cfg.TOURNEY_DAYS.get();
        return every > 0 && (level.getDayTime() / 24000L) % every == 0;
    }

    private static int rounds(long[] a) { return a[6] > 0 ? 1 : a[4] > 0 ? 5 : ROUNDS; }

    public static void arenaDeath(ServerLevel level, Soldier s) {
        if (s.foe == null) return;
        long[] a = ARENA.get(s.foe);
        if (a == null) return;
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(s.foe);
        if (a[0] < rounds(a)) {
            a[2] = level.getGameTime() + 80;
            a[3] = 0;
            return;
        }
        ARENA.remove(s.foe);
        if (p == null) return;
        Realm realm = Realm.get(level.getServer());
        if (a[6] > 0) {
            // поединок чести: ставка возвращается вдвое, чести прибыло
            takeLent(p);
            give(p, (int) a[5] * 2);
            realm.addHonor(p.getUUID(), 4);
            realm.setDirty();
            Quests.sync(p);
            p.sendSystemMessage(Component.translatable("cld_kingdoms.hduel.won", dev.cld.kingdoms.Words.emeralds((int) a[5] * 2)).withStyle(ChatFormatting.GREEN));
            return;
        }
        int prize = Cfg.ARENA_PRIZE.get() * (a[4] > 0 ? 3 : 1) + (int) a[5] * 2;
        give(p, prize);
        realm.addHonor(p.getUUID(), a[4] > 0 ? 6 : 3);
        realm.addRep(p.getUUID(), (int) a[1], 15);
        realm.setDirty();
        Quests.sync(p);
        level.playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1, 1);
        if (a[4] > 0) dev.cld.kingdoms.story.Story.deed(p, "tourney");
        p.sendSystemMessage(Component.translatable(a[4] > 0 ? "cld_kingdoms.arena.won_tourney" : "cld_kingdoms.arena.won", prize).withStyle(ChatFormatting.GREEN));
    }

    // звуки города там, где стоят его здания: колокол у ратуши, молот у кузницы, говор на рынке
    private static void sounds(ServerLevel level, Realm realm) {
        long t = level.getDayTime() % 24000L;
        boolean day = t < 12500;
        for (ServerPlayer p : level.players()) {
            Site site = realm.at(p.getX(), p.getZ());
            if (site == null || site.state != Site.BUILT || site.colonyId < 0) continue;
            // колокол: на рассвете, в полдень и на закате, один раз на поселение
            if (t < 20 || (t >= 6000 && t < 6020) || (t >= 12000 && t < 12020)) {
                Long last = BELL.get(site.id);
                if (last == null || level.getGameTime() - last > 200) {
                    BELL.put(site.id, level.getGameTime());
                    level.playSound(null, site.center().above(6), SoundEvents.BELL_BLOCK, SoundSource.AMBIENT, 4f, 0.8f);
                }
            }
            if (!day || RND.nextInt(5) != 0) continue;
            if (site.dist(p.getX(), p.getZ()) < 40 && site.type != SiteType.CASTLE && RND.nextBoolean()) {
                BlockPos at = site.center().offset(RND.nextInt(13) - 6, 1, RND.nextInt(13) - 6);
                level.playSound(null, at, RND.nextInt(3) == 0 ? SoundEvents.VILLAGER_TRADE : SoundEvents.VILLAGER_AMBIENT, SoundSource.AMBIENT, 0.9f, 0.9f + RND.nextFloat() * 0.3f);
                continue;
            }
            IColony colony = dev.cld.kingdoms.city.Colonies.byId(level, site.colonyId);
            if (colony == null) continue;
            for (IBuilding b : colony.getServerBuildingManager().getBuildings().values()) {
                if (b.getPosition().distSqr(p.blockPosition()) > 40 * 40) continue;
                String type = b.getBuildingType().getRegistryName().getPath();
                SoundEvent ev = type.contains("blacksmith") ? SoundEvents.ANVIL_USE : type.contains("smeltery") ? SoundEvents.BLASTFURNACE_FIRE_CRACKLE
                        : type.contains("sawmill") || type.contains("lumberjack") ? SoundEvents.AXE_STRIP : type.contains("stonemason") ? SoundEvents.STONE_BREAK : null;
                if (ev == null) continue;
                level.playSound(null, b.getPosition(), ev, SoundSource.AMBIENT, 0.7f, 0.8f + RND.nextFloat() * 0.4f);
                break;
            }
        }
    }
}
