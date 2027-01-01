package dev.cld.kingdoms.squad;

import dev.cld.kingdoms.war.Sim;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;

// Воин державы. С хозяином это дружинник игрока (ответы 94-97), без хозяина и с raid это вражеский отряд у ворот.
public class Soldier extends PathfinderMob {
    public static final byte FOLLOW = 0, STAY = 1, GUARD = 2;
    private static final EntityDataAccessor<Integer> KINGDOM = SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LEVEL = SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> NATION = SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.INT);
    // вид для скина на клиенте: служба, род войск, наёмник, мятежник, цвета державы
    private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> ORDER = SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.OPTIONAL_UUID);

    // номер задания боя у ворот, -1 у дружинника
    public int raid = -1;
    public int kills;
    private BlockPos post;
    // поручение: идёт к точке и на пост пока не возвращается
    public BlockPos errand;
    // служба: 0 воин, караванщик, охрана каравана, боец арены
    public static final int CARAVAN = 1, CARAVAN_GUARD = 2, ARENA = 3, WATCH = 4, PATROL = 5, SAILOR = 6, MONUMENT = 7, JAILER = 8, SIEGE = 9, RIOT = 10, ENVOY = 11, BANDIT = 12, HUNTER = 13, ROAD = 14;
    // за кем идёт дозорный
    Soldier follow;
    public int duty;
    // поселение каравана, дорога, точка на ней и куда идём
    public int ref = -1, road = -1, vert, dir = 1;
    // часовой на башне бьёт из арбалета
    public boolean ranged;
    // с кем бьётся боец арены
    public UUID foe;
    // сторонник игрока в перевороте: в дружину не входит, после боя уходит
    public boolean rebel;
    // наёмник: нанят за изумруды
    public boolean merc;
    // род войск дружинника и его имя (ответы 79 и 84 анкеты механик)
    public static final int SWORD = 0, ARCHER = 1, SPEAR = 2, HEALER = 3, RIDER = 4;
    public int kind;
    // особый вид для скина: командир, сапёр, пушкарь, гонец, рыцарь турнира, отступники четырёх видов, зачинщик бунта
    public static final int G_CHIEF = 1, G_SAPPER = 2, G_GUNNER = 3, G_RUNNER = 4, G_KNIGHT = 5, G_REBEL = 6, G_LEAD = 10, G_HOST = 11;
    public int garb;
    public String callName = "";
    private static final String[][] NAMES = {
            {"Бьорн", "Ульф", "Эйнар", "Торвальд", "Сигурд", "Хакон", "Рагнар", "Ивар", "Гуннар", "Лейф", "Астрид", "Хельга"},
            {"Готфрид", "Бертран", "Конрад", "Роланд", "Освальд", "Гийом", "Эдмунд", "Лотар", "Тибо", "Арно", "Матильда", "Ода"},
            {"Рашид", "Тарик", "Юсуф", "Карим", "Халид", "Назир", "Саид", "Фарух", "Джафар", "Омар", "Лейла", "Зара"}};

    public void setKind(int k) {
        kind = Math.max(0, Math.min(4, k));
        ranged = kind == ARCHER;
        if (kind == ARCHER) setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOW));
        if (kind == SPEAR) setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TRIDENT));
        if (kind == HEALER) setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK));
        // копейщик бьёт сильнее и стоит крепче, знахарь слабее в бою
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(3 + soldierLevel() + (kind == SPEAR ? 2 : kind == HEALER ? -2 : 0));
        getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(kind == SPEAR ? 0.6 : 0);
        if (callName.isEmpty()) callName = NAMES[Math.floorMod(nation(), 3)][Math.floorMod(getUUID().hashCode(), 12)];
        name();
    }

    public void callByIndex(int i) {
        String[] row = NAMES[Math.floorMod(nation(), 3)];
        callName = row[Math.floorMod(Math.floorMod(getUUID().hashCode(), 12) / 5 * 5 + i, row.length)];
    }

    // всадник знатного хозяина (ответ 80): своя лошадь под седлом, боец правит ею сам
    public void mount(ServerLevel level) {
        var horse = net.minecraft.world.entity.EntityType.HORSE.create(level);
        if (horse == null) return;
        horse.moveTo(getX(), getY(), getZ(), getYRot(), 0);
        horse.setTamed(true);
        horse.setAge(0);
        horse.equipSaddle(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SADDLE), null);
        horse.setPersistenceRequired();
        horse.getPersistentData().putBoolean("cld_khorse", true);
        level.addFreshEntity(horse);
        startRiding(horse, true);
    }

    @Override
    public void remove(RemovalReason reason) {
        // боец ушёл или пал: его лошадь без хозяина не остаётся
        if ((reason == RemovalReason.KILLED || reason == RemovalReason.DISCARDED) && getVehicle() != null && getVehicle().getPersistentData().getBoolean("cld_khorse")) getVehicle().discard();
        super.remove(reason);
    }

    // знахарь раз в пять секунд лечит раненого своего рядом: бойца или хозяина
    private void heal() {
        UUID own = owner();
        if (own == null) return;
        LivingEntity best = null;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(8), e -> e.isAlive() && e.getHealth() < e.getMaxHealth() - 1
                && (e.getUUID().equals(own) || (e instanceof Soldier o && own.equals(o.owner()))))) {
            if (best == null || e.getHealth() / e.getMaxHealth() < best.getHealth() / best.getMaxHealth()) best = e;
        }
        if (best == null) return;
        best.heal(2 + soldierLevel());
        if (level() instanceof ServerLevel sl) sl.sendParticles(net.minecraft.core.particles.ParticleTypes.HEART, best.getX(), best.getY() + best.getBbHeight() + 0.3, best.getZ(), 2, 0.2, 0.1, 0.2, 0);
    }

    public Soldier(EntityType<? extends Soldier> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attrs() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 24).add(Attributes.ATTACK_DAMAGE, 4)
                .add(Attributes.MOVEMENT_SPEED, 0.32).add(Attributes.FOLLOW_RANGE, 32).add(Attributes.ARMOR, 4);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(KINGDOM, -1);
        b.define(LEVEL, 1);
        b.define(NATION, 1);
        b.define(LOOK, 0);
        b.define(ORDER, FOLLOW);
        b.define(OWNER, Optional.empty());
    }

    public int kingdom() { return entityData.get(KINGDOM); }

    public void setKingdom(int id, int nation) {
        entityData.set(KINGDOM, id);
        entityData.set(NATION, nation);
    }

    public int nation() { return entityData.get(NATION); }

    public int look() { return entityData.get(LOOK); }

    public int soldierLevel() { return entityData.get(LEVEL); }

    public byte order() { return entityData.get(ORDER); }

    public void setOrder(byte o) {
        entityData.set(ORDER, o);
        post = blockPosition();
        if (o != FOLLOW) getNavigation().stop();
    }

    public UUID owner() { return entityData.get(OWNER).orElse(null); }

    public void setOwner(UUID id) { entityData.set(OWNER, Optional.ofNullable(id)); }

    private Player ownerPlayer() {
        UUID id = owner();
        return id == null ? null : level().getPlayerByUUID(id);
    }

    // уровень бойца: здоровье и удар растут (ответ 97)
    public void setSoldierLevel(int lvl) {
        lvl = Math.max(1, Math.min(5, lvl));
        entityData.set(LEVEL, lvl);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(20 + lvl * 4);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(3 + lvl);
        getAttribute(Attributes.ARMOR).setBaseValue(2 + lvl * 2);
        setHealth(getMaxHealth());
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.15, true));
        goalSelector.addGoal(2, new Follow());
        goalSelector.addGoal(3, new Post());
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8) {
            @Override
            public boolean canUse() { return duty == 0 && (owner() == null || order() == GUARD) && super.canUse(); }
        });
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
        targetSelector.addGoal(1, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() { return super.canUse() && !friend(mob.getLastHurtByMob()); }
        });
        targetSelector.addGoal(2, new OwnerFight());
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false, this::enemy));
    }

    public boolean outlaw() { return duty == BANDIT || duty == HUNTER; }

    private boolean friend(LivingEntity e) {
        if (e == null) return false;
        UUID own = owner();
        if (own != null && e.getUUID().equals(own)) return true;
        return e instanceof Soldier s && ((own != null && own.equals(s.owner())) || (raid >= 0 && s.raid == raid) || (outlaw() && s.outlaw()));
    }

    private boolean enemy(LivingEntity e) {
        if (friend(e) || !e.isAlive()) return false;
        // послы и гонец под белым знаменем: не бьются и их не трогают
        if (duty == ENVOY || e instanceof Soldier v && v.duty == ENVOY) return false;
        // хозяева дворов, трактирщики и паромщики люди мирные: сами в драку не лезут (пильщик гонялся за зомби и погибал)
        if (garb == G_HOST) return false;
        // бунтовщик бьётся только со стражей своего города, игрока сам не трогает
        if (duty == RIOT) return e instanceof Soldier g && g.duty != RIOT && g.owner() == null && g.kingdom() == kingdom() && g.duty != CARAVAN && g.duty != SAILOR;
        // разбойники и охотники за головами: против игрока и всех чужих воинов, между собой не бьются
        boolean out = outlaw();
        if (e instanceof Soldier s && s.outlaw() != out) return duty != CARAVAN && duty != SAILOR && duty != ARENA && s.duty != ARENA && duty != RIOT && s.duty != RIOT;
        if (out) return !(e instanceof Soldier) && e instanceof Player p && !p.isCreative() && !p.isSpectator() && (duty == BANDIT || p.getUUID().equals(foe));
        if (e instanceof Soldier s) {
            if (s.duty == RIOT) return owner() == null && s.kingdom() == kingdom() && duty != CARAVAN && duty != SAILOR && duty != CARAVAN_GUARD;
            if (s.kingdom() == kingdom() && raid < 0 && s.raid < 0) return false;
            // отряд у ворот бьётся с дружиной игрока и наоборот
            if (raid >= 0 || s.raid >= 0) return raid != s.raid;
            return level() instanceof ServerLevel sl && Sim.atWar(Realm.get(sl.getServer()), kingdom(), s.kingdom());
        }
        if (duty == ARENA) return e instanceof Player pl && pl.getUUID().equals(foe);
        if (duty == CARAVAN || duty == SAILOR) return false;
        // стража памятника бьёт того, кто в розыске у её державы
        if ((duty == MONUMENT || duty == JAILER) && e instanceof Player p && !p.isCreative() && !p.isSpectator() && level() instanceof ServerLevel sl
                && dev.cld.kingdoms.law.Arrest.fighting(Realm.get(sl.getServer()), p.getUUID(), kingdom())) return true;
        if (e instanceof Player p) return raid >= 0 && !p.isCreative() && !p.isSpectator();
        return raid < 0 && e instanceof Enemy && !(e instanceof Creeper);
    }

    @Override
    public boolean hurt(DamageSource src, float amount) {
        // свои своих не ранят
        if (src.getEntity() instanceof LivingEntity e && friend(e)) return false;
        // мирного хозяина двора нечисть не ранит, только игрок
        if (garb == G_HOST && src.getEntity() instanceof LivingEntity e && !(e instanceof Player)) return false;
        // в бой на арене чужие не лезут
        if (duty == ARENA && src.getEntity() instanceof LivingEntity e && !e.getUUID().equals(foe)) return false;
        if ((duty == CARAVAN || duty == CARAVAN_GUARD) && src.getEntity() instanceof ServerPlayer pl && !pl.isCreative()) dev.cld.kingdoms.trade.Caravans.alarm(this, pl);
        return super.hurt(src, amount);
    }

    @Override
    public boolean doHurtTarget(net.minecraft.world.entity.Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit && target instanceof LivingEntity le && !le.isAlive() && owner() != null) {
            kills++;
            int next = 1 + kills / 4;
            if (next > soldierLevel() && soldierLevel() < 5) {
                setSoldierLevel(next);
                name();
                Player p = ownerPlayer();
                if (p != null) p.displayClientMessage(Component.translatable("cld_kingdoms.squad.level", soldierLevel()), true);
            }
        }
        return hit;
    }

    public void name() {
        if (owner() == null || merc || rebel) return;
        if (callName.isEmpty()) setCustomName(Component.translatable("cld_kingdoms.squad.name", soldierLevel()));
        else setCustomName(Component.translatable("cld_kingdoms.squad.named", callName, Component.translatable("cld_kingdoms.squad.kind." + kind), soldierLevel()));
    }

    @Override
    public void die(DamageSource src) {
        super.die(src);
        if (!(level() instanceof ServerLevel level)) return;
        if (raid >= 0) Sim.onRaidDeath(this, src.getEntity());
        if (duty == CARAVAN) dev.cld.kingdoms.trade.Caravans.onDeath(level, this, src.getEntity());
        if (duty == ARENA) dev.cld.kingdoms.trade.Estate.arenaDeath(level, this);
        if (duty == WATCH || duty == PATROL) Watch.onDeath(level, this);
        if (duty == MONUMENT) dev.cld.kingdoms.city.Monuments.onDeath(level, this);
        if (duty == SIEGE) dev.cld.kingdoms.war.Siege.onDeath(level, this, src.getEntity());
        if (duty == RIOT) dev.cld.kingdoms.war.Riot.onDeath(level, this, src.getEntity());
        if (duty == ENVOY) dev.cld.kingdoms.war.Truce.onDeath(level, this, src.getEntity());
        if (duty == ROAD) dev.cld.kingdoms.quest.Wayside.onDeath(level, this);
        UUID own = owner();
        // гвардеец короля в счёт дружины не идёт
        if (own != null && !rebel && !dev.cld.kingdoms.war.Guard.fallen(level, this)) Squad.lost(level, own, this);
        // с разбойника падает немного изумрудов, с атамана больше
        if (outlaw() && src.getEntity() instanceof Player) spawnAtLocation(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, garb == G_CHIEF ? 3 + random.nextInt(3) : random.nextInt(3)));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        // отряд распущен, а этот боец был далеко: уходит сам
        if (tickCount % 100 == 0 && owner() != null && !rebel && level() instanceof ServerLevel sl && Squad.count(Realm.get(sl.getServer()), owner()) == 0) discard();
        // боец арены без боя остался после перезапуска сервера
        if (tickCount % 100 == 50 && duty == ARENA && !level().isClientSide && !dev.cld.kingdoms.trade.Estate.fighting(foe)) discard();
        if (tickCount % 40 == 3 && level() instanceof ServerLevel sl) {
            dev.cld.kingdoms.world.Kingdom k = Realm.get(sl.getServer()).kingdom(kingdom());
            int[] d = k == null ? new int[]{7, 8} : dev.cld.kingdoms.war.Conquest.dyes(k);
            // дружина ходит в цветах герба игрока: поле знамени и первый узор
            if (owner() != null && !rebel && sl.getPlayerByUUID(owner()) instanceof net.minecraft.server.level.ServerPlayer op) {
                net.minecraft.world.item.ItemStack crest = dev.cld.kingdoms.trade.Estate.crest(op);
                if (crest.getItem() instanceof net.minecraft.world.item.BannerItem banner) {
                    d = new int[]{banner.getColor().getId(), d[1]};
                    var layers = crest.get(net.minecraft.core.component.DataComponents.BANNER_PATTERNS);
                    if (layers != null && !layers.layers().isEmpty()) d[1] = layers.layers().get(0).color().getId();
                }
            }
            int look = (duty & 31) | (kind & 7) << 5 | (merc ? 1 << 8 : 0) | (rebel ? 1 << 9 : 0) | (owner() != null ? 1 << 10 : 0) | d[0] << 12 | d[1] << 16 | 1 << 20 | (garb & 15) << 21 | (getHealth() < getMaxHealth() * 0.5F ? 1 << 25 : 0);
            if (look != entityData.get(LOOK)) entityData.set(LOOK, look);
        }
        if (tickCount % 40 == 9 && duty == PATROL && level() instanceof ServerLevel sl) Watch.step(sl, this);
        if (ranged && tickCount % 40 == 5) shoot();
        if (kind == HEALER && owner() != null && tickCount % 100 == 11) heal();
        if (tickCount % 40 == 9 && duty == JAILER && level() instanceof ServerLevel sl) dev.cld.kingdoms.law.Arrest.jailerStep(sl, this);
        if (duty == SAILOR && level() instanceof ServerLevel sl) dev.cld.kingdoms.trade.Ships.step(sl, this);
        if (tickCount % 20 == 3 && (duty == CARAVAN || duty == CARAVAN_GUARD) && level() instanceof ServerLevel sl) dev.cld.kingdoms.trade.Caravans.step(sl, this);
    }

    // у караванщика можно купить товар его города
    @Override
    protected net.minecraft.world.InteractionResult mobInteract(Player player, net.minecraft.world.InteractionHand hand) {
        if (duty == CARAVAN && player instanceof ServerPlayer sp && hand == net.minecraft.world.InteractionHand.MAIN_HAND && getTarget() == null) {
            dev.cld.kingdoms.trade.Caravans.trade(sp, this);
            return net.minecraft.world.InteractionResult.SUCCESS;
        }
        if (duty == ENVOY && player instanceof ServerPlayer sp && hand == net.minecraft.world.InteractionHand.MAIN_HAND && dev.cld.kingdoms.war.Truce.talk(sp, this)) return net.minecraft.world.InteractionResult.SUCCESS;
        if (duty == RIOT && player instanceof ServerPlayer sp && hand == net.minecraft.world.InteractionHand.MAIN_HAND && dev.cld.kingdoms.war.Riot.talk(sp, this)) return net.minecraft.world.InteractionResult.SUCCESS;
        if (duty == MONUMENT && player instanceof ServerPlayer sp && hand == net.minecraft.world.InteractionHand.MAIN_HAND && getTarget() == null && dev.cld.kingdoms.city.Wonders.talk(sp, this)) return net.minecraft.world.InteractionResult.SUCCESS;
        if (duty == ROAD && player instanceof ServerPlayer sp && hand == net.minecraft.world.InteractionHand.MAIN_HAND && getTarget() == null && dev.cld.kingdoms.quest.Wayside.talk(sp, this)) return net.minecraft.world.InteractionResult.SUCCESS;
        // свой боец отвечает хозяину по характеру (ответ 84)
        if (player instanceof ServerPlayer sp && ownedBy(sp) && !callName.isEmpty() && hand == net.minecraft.world.InteractionHand.MAIN_HAND && getTarget() == null) {
            int trait = Math.floorMod(getUUID().hashCode() / 12, 3), line = sp.getRandom().nextInt(3);
            sp.sendSystemMessage(Component.translatable("cld_kingdoms.squad.say", callName, Component.translatable("cld_kingdoms.squad.line." + trait + "." + line)));
            return net.minecraft.world.InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public boolean removeWhenFarAway(double d) { return false; }

    // часовые и дозор в мир не пишутся: их ставит Watch, пока игрок рядом
    private void shoot() {
        var t = getTarget();
        if (t == null || !t.isAlive() || distanceToSqr(t) > 28 * 28 || distanceToSqr(t) < 9 || !hasLineOfSight(t)) return;
        var a = new net.minecraft.world.entity.projectile.Arrow(level(), this, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), getMainHandItem());
        double dx = t.getX() - getX(), dz = t.getZ() - getZ(), dy = t.getY(0.4) - a.getY();
        a.shoot(dx, dy + Math.sqrt(dx * dx + dz * dz) * 0.2, dz, 1.6f, 6f);
        a.pickup = net.minecraft.world.entity.projectile.AbstractArrow.Pickup.DISALLOWED;
        level().addFreshEntity(a);
        playSound(net.minecraft.sounds.SoundEvents.CROSSBOW_SHOOT, 1f, 1f);
    }

    @Override
    public boolean shouldBeSaved() { return duty != WATCH && duty != PATROL && duty != MONUMENT && duty != JAILER && duty != RIOT && !rebel && super.shouldBeSaved(); }

    @Override
    protected boolean shouldDespawnInPeaceful() { return false; }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource src, boolean byPlayer) {}

    @Override
    public void addAdditionalSaveData(CompoundTag t) {
        super.addAdditionalSaveData(t);
        t.putInt("kingdom", kingdom());
        t.putInt("nation", nation());
        t.putInt("soldier_level", soldierLevel());
        t.putByte("order", order());
        t.putInt("raid", raid);
        t.putInt("kills", kills);
        if (owner() != null) t.putUUID("owner", owner());
        t.putInt("duty", duty);
        t.putBoolean("merc", merc);
        t.putInt("kind", kind);
        t.putInt("garb", garb);
        t.putString("call", callName);
        t.putInt("ref", ref);
        t.putInt("road", road);
        t.putInt("vert", vert);
        t.putInt("dir", dir);
        if (foe != null) t.putUUID("foe", foe);
        if (post != null) t.putLong("post", post.asLong());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        setKingdom(t.getInt("kingdom"), t.getInt("nation"));
        entityData.set(LEVEL, Math.max(1, t.getInt("soldier_level")));
        entityData.set(ORDER, t.getByte("order"));
        raid = t.contains("raid") ? t.getInt("raid") : -1;
        kills = t.getInt("kills");
        if (t.hasUUID("owner")) setOwner(t.getUUID("owner"));
        duty = t.getInt("duty");
        merc = t.getBoolean("merc");
        kind = t.getInt("kind");
        garb = t.getInt("garb");
        callName = t.getString("call");
        if (kind == ARCHER) ranged = true;
        ref = t.contains("ref") ? t.getInt("ref") : -1;
        road = t.contains("road") ? t.getInt("road") : -1;
        vert = t.getInt("vert");
        dir = t.getInt("dir") < 0 ? -1 : 1;
        if (t.hasUUID("foe")) foe = t.getUUID("foe");
        if (t.contains("post")) post = BlockPos.of(t.getLong("post"));
    }

    // идти за хозяином, далеко отстал: перенестись к нему
    private final class Follow extends Goal {
        private int wait;

        Follow() { setFlags(EnumSet.of(Flag.MOVE)); }

        @Override
        public boolean canUse() {
            Player p = ownerPlayer();
            return p != null && order() == FOLLOW && getTarget() == null && distanceToSqr(p) > 49;
        }

        @Override
        public boolean canContinueToUse() {
            Player p = ownerPlayer();
            return p != null && order() == FOLLOW && getTarget() == null && distanceToSqr(p) > 16;
        }

        @Override
        public void tick() {
            Player p = ownerPlayer();
            if (p == null || --wait > 0) return;
            wait = 10;
            if (distanceToSqr(p) > 28 * 28 && p.onGround()) {
                // только в свободную клетку: иначе боец попадал в стену и задыхался
                BlockPos to = level() instanceof ServerLevel sl ? Squad.free(sl, p.blockPosition()) : p.blockPosition();
                teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
                getNavigation().stop();
            } else {
                getNavigation().moveTo(p, 1.2);
            }
        }

        @Override
        public void stop() { getNavigation().stop(); }
    }

    // стоять или охранять: вернуться на место, если увели боем
    private final class Post extends Goal {
        Post() { setFlags(EnumSet.of(Flag.MOVE)); }

        @Override
        public boolean canUse() {
            return order() != FOLLOW && post != null && errand == null && getTarget() == null && post.distSqr(blockPosition()) > (order() == GUARD ? 144 : 4);
        }

        @Override
        public void start() { getNavigation().moveTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, 1.0); }

        @Override
        public boolean canContinueToUse() { return !getNavigation().isDone() && getTarget() == null; }
    }

    // бить того, кого бьёт хозяин, и того, кто бьёт хозяина
    private final class OwnerFight extends Goal {
        private LivingEntity pick;

        OwnerFight() { setFlags(EnumSet.of(Flag.TARGET)); }

        @Override
        public boolean canUse() {
            Player p = ownerPlayer();
            if (p == null || order() == STAY) return false;
            LivingEntity a = p.getLastHurtByMob(), b = p.getLastHurtMob();
            pick = a != null && a.isAlive() && !friend(a) ? a : b != null && b.isAlive() && !friend(b) && !(b instanceof Player) ? b : null;
            // жителей поселений дружина не трогает, даже если хозяин ударил
            if (pick instanceof com.minecolonies.api.entity.citizen.AbstractEntityCitizen) pick = null;
            return pick != null && distanceToSqr(pick) < 32 * 32;
        }

        @Override
        public void start() { setTarget(pick); }

        @Override
        public boolean canContinueToUse() { return false; }
    }

    public static Component title(Kingdom k) {
        return Component.translatable("cld_kingdoms.squad.foe_name", k == null ? "?" : k.name);
    }

    public boolean ownedBy(ServerPlayer p) { return p.getUUID().equals(owner()); }
}
