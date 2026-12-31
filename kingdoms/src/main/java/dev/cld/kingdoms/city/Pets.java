package dev.cld.kingdoms.city;

import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.UUID;

// Животные в поселениях (ответ 111 анкеты механик): кошки, собаки и куры на улицах. Лошади стоят в конюшнях замков.
// Ставятся один раз, когда игрок впервые рядом с построенным поселением.
public final class Pets {
    private Pets() {}

    // кошки, собаки, куры по виду поселения
    private static int[] want(SiteType t) {
        return switch (t) {
            case CAPITAL -> new int[]{3, 2, 4};
            case CITY -> new int[]{2, 1, 3};
            case CASTLE -> new int[]{1, 1, 0};
            case VILLAGE -> new int[]{1, 0, 3};
            default -> new int[]{0, 0, 0};
        };
    }

    public static void tick(MinecraftServer server, Realm realm) {
        if (server.getTickCount() % 200 != 127) return;
        ServerLevel level = server.overworld();
        for (Site site : realm.sites) {
            if (site.state != Site.BUILT || !site.populated || site.type == SiteType.RUIN || realm.flags.containsKey("pets|" + site.id)) continue;
            if (!dev.cld.kingdoms.world.Chunks.ready(level, site.x >> 4, site.z >> 4)) continue;
            boolean near = false;
            for (ServerPlayer p : level.players()) if (site.dist(p.getX(), p.getZ()) < site.land() + 32) near = true;
            if (!near) continue;
            int[] w = want(site.type);
            int n = 0;
            for (int i = 0; i < w[0]; i++) n += put(level, site, EntityType.CAT);
            for (int i = 0; i < w[1]; i++) n += put(level, site, EntityType.WOLF);
            for (int i = 0; i < w[2]; i++) n += put(level, site, EntityType.CHICKEN);
            realm.flags.put("pets|" + site.id, n + 1);
            realm.setDirty();
        }
    }

    private static int put(ServerLevel level, Site site, EntityType<? extends Mob> type) {
        for (int i = 0; i < 12; i++) {
            int x = site.x + level.random.nextInt(49) - 24, z = site.z + level.random.nextInt(49) - 24;
            if (!dev.cld.kingdoms.world.Chunks.ready(level, x >> 4, z >> 4)) continue;
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
            // только на земле под открытым небом: не на крыше и не в воде
            if (Math.abs(top.getY() - site.y) > 3 || !level.getFluidState(top.below()).isEmpty() || !level.getBlockState(top).isAir() || !level.getBlockState(top.above()).isAir()) continue;
            if (!level.getBlockState(top.below()).isFaceSturdy(level, top.below(), net.minecraft.core.Direction.UP)) continue;
            Mob m = type.create(level);
            if (m == null) return 0;
            m.moveTo(top.getX() + 0.5, top.getY(), top.getZ() + 0.5, level.random.nextFloat() * 360f, 0);
            m.finalizeSpawn(level, level.getCurrentDifficultyAt(top), MobSpawnType.STRUCTURE, null);
            m.setPersistenceRequired();
            // городская собака ручная: на кур и овец не бросается
            if (m instanceof Wolf wolf) {
                wolf.setTame(true, false);
                wolf.setOwnerUUID(new UUID(0x636C64L, site.id + 1L));
            }
            level.addFreshEntity(m);
            return 1;
        }
        return 0;
    }
}
