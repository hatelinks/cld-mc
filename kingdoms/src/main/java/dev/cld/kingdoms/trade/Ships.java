package dev.cld.kingdoms.trade;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.city.CityBuilder;
import dev.cld.kingdoms.squad.Soldier;
import dev.cld.kingdoms.squad.Squad;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Nation;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

// Корабли горожан (ответы 8, 108, 114): у пристани порта ходит грузовая лодка с лодочником.
// Появляется, только когда игрок рядом с портом, и уходит, когда рядом никого.
public final class Ships {
    private Ships() {}

    private static final String TAG = "cld_kship";
    private static final Random RND = new Random();
    private static final int RANGE = 56;

    public static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.SHIPS.get() || server.getTickCount() % 200 != 87) return;
        ServerLevel level = server.overworld();
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || RND.nextInt(100) >= Cfg.SHIP_CHANCE.get()) continue;
            for (Site s : realm.sites) {
                if (s.port == 0 || s.state != Site.BUILT || s.type == SiteType.RUIN) continue;
                if (s.dist(p.getX(), p.getZ()) > CityBuilder.reach(s) + 96) continue;
                spawn(level, realm, s);
                break;
            }
        }
    }

    // вода у пристани: от края земли наружу по стороне порта, нужно несколько блоков открытой воды подряд
    private static BlockPos water(ServerLevel level, Site s) {
        int dx = s.port == 2 ? -1 : s.port == 4 ? 1 : 0, dz = s.port == 1 ? 1 : s.port == 3 ? -1 : 0;
        int sea = level.getSeaLevel() - 1;
        int reach = CityBuilder.reach(s);
        for (int r = Math.max(8, reach - 24); r <= reach + 48; r += 2) {
            boolean ok = true;
            for (int i = 0; i < 6 && ok; i++) {
                BlockPos at = new BlockPos(s.x + dx * (r + i), sea, s.z + dz * (r + i));
                if (!dev.cld.kingdoms.world.Chunks.ready(level, at.getX() >> 4, at.getZ() >> 4)) return null;
                ok = level.getFluidState(at).is(FluidTags.WATER) && level.getBlockState(at.above()).isAir();
            }
            if (ok) return new BlockPos(s.x + dx * (r + 3), sea, s.z + dz * (r + 3));
        }
        return null;
    }

    // для проверок и для tick: лодка у порта, если её там ещё нет
    public static boolean spawn(ServerLevel level, Realm realm, Site s) {
        Kingdom k = realm.kingdomOf(s);
        BlockPos at = k == null ? null : water(level, s);
        if (at == null) return false;
        if (!level.getEntitiesOfClass(Boat.class, new net.minecraft.world.phys.AABB(at).inflate(RANGE + 24), b -> b.getPersistentData().contains(TAG)).isEmpty()) return false;
        Boat boat = EntityType.CHEST_BOAT.create(level);
        if (boat == null) return false;
        boat.setVariant(k.nation == Nation.NORTH ? Boat.Type.SPRUCE : k.nation == Nation.DESERT ? Boat.Type.ACACIA : Boat.Type.OAK);
        boat.moveTo(at.getX() + 0.5, at.getY() + 0.6, at.getZ() + 0.5, RND.nextFloat() * 360, 0);
        CompoundTag tag = boat.getPersistentData();
        tag.putInt(TAG, s.id);
        tag.putInt("cld_kx", at.getX());
        tag.putInt("cld_kz", at.getZ());
        tag.putFloat("cld_kang", RND.nextFloat() * 360);
        level.addFreshEntity(boat);
        Soldier sailor = Squad.spawn(level, at.above(), k, null, 1);
        if (sailor == null) {
            boat.discard();
            return false;
        }
        sailor.duty = Soldier.SAILOR;
        sailor.ref = s.id;
        sailor.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        sailor.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        sailor.setCustomName(Component.translatable("cld_kingdoms.ship.sailor", s.name));
        sailor.startRiding(boat, true);
        return true;
    }

    // каждый тик лодочника: лодка идёт своим курсом, у берега и вдали от пристани разворачивается
    public static void step(ServerLevel level, Soldier sailor) {
        if (!(sailor.getVehicle() instanceof Boat boat) || !boat.getPersistentData().contains(TAG)) {
            // лодку разбили или лодочник выпал: без лодки ему тут делать нечего
            if (sailor.tickCount % 100 == 50) sailor.discard();
            return;
        }
        CompoundTag tag = boat.getPersistentData();
        if (sailor.tickCount % 100 == 50 && level.getNearestPlayer(boat, 128) == null) {
            sailor.discard();
            boat.discard();
            return;
        }
        float ang = tag.getFloat("cld_kang");
        double vx = -Math.sin(Math.toRadians(ang)), vz = Math.cos(Math.toRadians(ang));
        if (sailor.tickCount % 10 == 0) {
            double hx = boat.getX() - tag.getInt("cld_kx"), hz = boat.getZ() - tag.getInt("cld_kz");
            BlockPos ahead = BlockPos.containing(boat.getX() + vx * 5, level.getSeaLevel() - 1, boat.getZ() + vz * 5);
            boolean far = hx * hx + hz * hz > RANGE * RANGE && hx * vx + hz * vz > 0;
            boolean blocked = !level.getFluidState(ahead).is(FluidTags.WATER) || !level.getBlockState(ahead.above()).isAir();
            if (far) ang = (float) Math.toDegrees(Math.atan2(hx, -hz)) + RND.nextInt(61) - 30;
            else if (blocked) ang += 100 + RND.nextInt(120);
            if (far || blocked) {
                tag.putFloat("cld_kang", ang);
                return;
            }
        }
        Vec3 v = boat.getDeltaMovement();
        boat.setYRot(ang);
        boat.setDeltaMovement(vx * 0.09, v.y, vz * 0.09);
    }
}
