package dev.cld.kingdoms.trade;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.city.CityBuilder;
import dev.cld.kingdoms.law.Law;
import dev.cld.kingdoms.quest.Quests;
import dev.cld.kingdoms.squad.Soldier;
import dev.cld.kingdoms.squad.Squad;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

// Игры арены (ответы 86 и 133 анкеты механик): бои со зверями, состязание лучников, конная сшибка.
// Начинаются у капитана стражи столицы, раз в день одна игра.
public final class Games {
    private Games() {}

    private static final int BEAST = 1, ARCHERY = 2, JOUST = 3;
    private static final String TAG = "cld_kgame";
    private static final int DUMMIES = 5;
    // игрок: вид игры, поселение, круг, когда следующий шаг, когда конец, счёт соперника
    private static final Map<UUID, long[]> GAME = new HashMap<>();

    public static boolean playing(UUID id) { return id != null && GAME.containsKey(id); }

    private static MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms.talk." + key, args); }

    private static String key(UUID p, int kingdom) { return p + "|games" + kingdom; }

    public static void topics(List<String> out, String topic) {
        if (!Cfg.GAMES.get()) return;
        if (topic.equals("arena") || topic.equals("games")) out.add("games");
        if (topic.equals("games")) {
            out.add("game_beast");
            out.add("game_archery");
            out.add("game_joust");
        }
    }

    public static MutableComponent talk(String topic, ServerLevel level, Realm realm, ServerPlayer p, Site site, Kingdom k) {
        if (topic.equals("games")) return tr("games.offer", Cfg.ARENA_FEE.get(), Cfg.GAMES_PRIZE.get());
        int kind = topic.equals("game_beast") ? BEAST : topic.equals("game_archery") ? ARCHERY : topic.equals("game_joust") ? JOUST : 0;
        if (kind == 0) return null;
        UUID id = p.getUUID();
        int day = (int) (level.getDayTime() / 24000L) + 1;
        if (kind != ARCHERY && level.getDifficulty() == Difficulty.PEACEFUL) return tr("arena.peaceful");
        if (GAME.containsKey(id) || Estate.fighting(id)) return tr("arena.going");
        if (realm.flags.getOrDefault(key(id, k.id), 0) == day) return tr("games.later");
        if (Law.emeralds(p) < Cfg.ARENA_FEE.get()) return tr("arena.poor", Cfg.ARENA_FEE.get());
        Law.take(p, Cfg.ARENA_FEE.get());
        realm.flags.put(key(id, k.id), day);
        realm.setDirty();
        BlockPos pit = CityBuilder.arenaPit(level, site);
        if (pit != null) p.teleportTo(level, pit.getX() + 0.5, pit.getY(), pit.getZ() + 0.5, p.getYRot(), 0f);
        long now = level.getGameTime();
        Random rnd = new Random(site.seed * 31 + day * 7L + kind);
        GAME.put(id, new long[]{kind, site.id, 0, now + 60, 0, 2 + rnd.nextInt(3)});
        return tr(kind == BEAST ? "games.beast" : kind == ARCHERY ? "games.archery" : "games.joust");
    }

    public static void tick(ServerLevel level, Realm realm) {
        if (GAME.isEmpty()) return;
        long now = level.getGameTime();
        for (var it = GAME.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            long[] g = e.getValue();
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(e.getKey());
            Site site = realm.site((int) g[1]);
            boolean gone = p == null || site == null || !p.isAlive() || p.serverLevel() != level || site.dist(p.getX(), p.getZ()) > site.land() + 32;
            if (gone) {
                end(level, realm, p, site, e.getKey(), g, false);
                it.remove();
                continue;
            }
            Boolean won = switch ((int) g[0]) {
                case BEAST -> beasts(level, realm, p, site, g, now);
                case ARCHERY -> archery(level, p, g, now);
                default -> joust(level, realm, p, site, g, now);
            };
            if (won == null) continue;
            end(level, realm, p, site, e.getKey(), g, won);
            it.remove();
        }
    }

    private static AABB box(Entity p) { return p.getBoundingBox().inflate(48, 24, 48); }

    private static boolean mine(Entity e, UUID id) { return id.toString().equals(e.getPersistentData().getString(TAG)); }

    // три круга: волки, белый медведь, разоритель
    private static Boolean beasts(ServerLevel level, Realm realm, ServerPlayer p, Site site, long[] g, long now) {
        UUID id = p.getUUID();
        if (g[3] > 0 && now >= g[3]) {
            g[3] = 0;
            g[2]++;
            g[4] = now + 20 * 180;
            int round = (int) g[2];
            EntityType<? extends Mob> type = round == 1 ? EntityType.WOLF : round == 2 ? EntityType.POLAR_BEAR : EntityType.RAVAGER;
            for (int i = 0; i < (round == 1 ? 2 : 1); i++) {
                Mob m = type.create(level);
                if (m == null) continue;
                BlockPos pos = Squad.free(level, p.blockPosition().offset(i == 0 ? 5 : -5, 0, round == 2 ? -5 : 5));
                m.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
                m.getPersistentData().putString(TAG, id.toString());
                m.setPersistenceRequired();
                m.setTarget(p);
                if (m instanceof NeutralMob n) {
                    n.setPersistentAngerTarget(id);
                    n.setRemainingPersistentAngerTime(20 * 200);
                }
                level.addFreshEntity(m);
            }
            p.sendSystemMessage(Component.translatable("cld_kingdoms.games.beast.round", round, 3, Component.translatable("cld_kingdoms.games.beast." + round)).withStyle(ChatFormatting.GOLD));
            return null;
        }
        if (g[3] > 0) return null;
        List<Mob> alive = level.getEntitiesOfClass(Mob.class, box(p), m -> m.isAlive() && mine(m, id));
        if (alive.isEmpty()) {
            if (g[2] >= 3) return true;
            g[3] = now + 80;
            return null;
        }
        // зверь отвлёкся на стражу или зрителей: возвращаем к бойцу
        for (Mob m : alive) if (m.getTarget() != p) m.setTarget(p);
        return now > g[4] ? Boolean.FALSE : null;
    }

    // пять чучел вокруг поля, лук и стрелы от капитана, минута на всё; соперник из рыцарей выбил своё заранее
    private static Boolean archery(ServerLevel level, ServerPlayer p, long[] g, long now) {
        UUID id = p.getUUID();
        if (g[3] > 0 && now >= g[3]) {
            g[3] = 0;
            g[4] = now + 20 * 60;
            for (int i = 0; i < DUMMIES; i++) {
                double ang = Math.PI * 2 * i / DUMMIES + 0.3;
                BlockPos pos = Squad.free(level, p.blockPosition().offset((int) Math.round(Math.cos(ang) * 7), 0, (int) Math.round(Math.sin(ang) * 7)));
                ArmorStand st = EntityType.ARMOR_STAND.create(level);
                if (st == null) continue;
                st.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, (float) Math.toDegrees(ang) + 90, 0);
                st.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
                st.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
                st.getPersistentData().putString(TAG, id.toString());
                level.addFreshEntity(st);
            }
            p.getInventory().placeItemBackInInventory(lent(new ItemStack(Items.BOW)));
            p.getInventory().placeItemBackInInventory(lent(new ItemStack(Items.ARROW, DUMMIES + 3)));
            p.sendSystemMessage(Component.translatable("cld_kingdoms.games.archery.go", DUMMIES, g[5]).withStyle(ChatFormatting.GOLD));
            return null;
        }
        if (g[3] > 0) return null;
        int left = level.getEntitiesOfClass(ArmorStand.class, box(p), s -> s.isAlive() && mine(s, id)).size();
        if (left > 0 && now <= g[4]) return null;
        g[2] = DUMMIES - left;
        return g[2] >= g[5];
    }

    // сшибка: оба верхом, рыцарь с копьём. Кто потерял половину здоровья или седло, тот выбит.
    private static Boolean joust(ServerLevel level, Realm realm, ServerPlayer p, Site site, long[] g, long now) {
        UUID id = p.getUUID();
        if (g[3] > 0 && now >= g[3]) {
            g[3] = 0;
            g[4] = now + 20 * 180;
            Horse horse = EntityType.HORSE.create(level);
            if (horse != null) {
                horse.moveTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), 0);
                horse.setTamed(true);
                horse.setOwnerUUID(id);
                horse.equipSaddle(new ItemStack(Items.SADDLE), null);
                horse.getPersistentData().putString(TAG, id.toString());
                horse.setPersistenceRequired();
                level.addFreshEntity(horse);
                p.startRiding(horse, true);
            }
            BlockPos pos = Squad.free(level, p.blockPosition().offset(0, 0, 8));
            Soldier s = Squad.spawn(level, pos, realm.kingdomOf(site), null, 3);
            if (s == null) return false;
            s.duty = Soldier.ARENA;
            s.garb = Soldier.G_KNIGHT;
            s.foe = id;
            s.setKind(Soldier.SPEAR);
            Component foe = Estate.knight(realm, site, site.seed + now);
            s.setCustomName(foe);
            s.getPersistentData().putString(TAG, id.toString());
            s.mount(level);
            // уровень поднимает предел здоровья, а само здоровье остаётся прежним: без этого рыцарь выбит с первой секунды
            s.setHealth(s.getMaxHealth());
            s.setTarget(p);
            g[2] = 1;
            p.sendSystemMessage(Component.translatable("cld_kingdoms.games.joust.go", foe).withStyle(ChatFormatting.GOLD));
            return null;
        }
        if (g[3] > 0) return null;
        List<Soldier> foes = level.getEntitiesOfClass(Soldier.class, box(p), s -> s.isAlive() && mine(s, id));
        if (foes.isEmpty()) return true;
        Soldier s = foes.get(0);
        if (s.getHealth() <= s.getMaxHealth() / 2 || s.getVehicle() == null) return true;
        // секунда на то, чтобы сесть в седло после начала
        boolean down = now > g[4] - 20 * 177 && !(p.getVehicle() instanceof Horse);
        return down || p.getHealth() <= p.getMaxHealth() / 2 || now > g[4] ? Boolean.FALSE : null;
    }

    private static ItemStack lent(ItemStack st) {
        CompoundTag mark = new CompoundTag();
        mark.putBoolean("cld_kduel", true);
        st.set(DataComponents.CUSTOM_DATA, CustomData.of(mark));
        return st;
    }

    private static void end(ServerLevel level, Realm realm, ServerPlayer p, Site site, UUID id, long[] g, boolean won) {
        // звери, чучела, лошадь и соперник уходят с поля
        if (p != null) {
            if (p.getVehicle() != null && mine(p.getVehicle(), id)) p.stopRiding();
            for (Entity e : level.getEntities(p, box(p), o -> mine(o, id))) e.discard();
            Estate.takeLent(p);
        } else if (site != null) {
            for (Entity e : level.getEntities((Entity) null, new AABB(site.center()).inflate(site.land() + 64, 400, site.land() + 64), o -> mine(o, id))) e.discard();
        }
        if (p == null) return;
        int kind = (int) g[0];
        String name = kind == BEAST ? "beast" : kind == ARCHERY ? "archery" : "joust";
        dev.cld.kingdoms.KingdomsMod.LOG.info("Игра арены {} у {}: {}, счёт {} против {}", name, site == null ? "?" : site.name, won ? "победа" : "поражение", g[2], g[5]);
        if (!won) {
            p.sendSystemMessage(Component.translatable("cld_kingdoms.games." + name + ".lost", g[2], g[5]).withStyle(ChatFormatting.GRAY));
            return;
        }
        int prize = Cfg.GAMES_PRIZE.get();
        Estate.give(p, prize);
        realm.addHonor(id, 2);
        realm.addRep(id, (int) g[1], 8);
        realm.setDirty();
        Quests.sync(p);
        level.playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1, 1);
        p.sendSystemMessage(Component.translatable("cld_kingdoms.games." + name + ".won", prize, g[2], g[5]).withStyle(ChatFormatting.GREEN));
    }
}
