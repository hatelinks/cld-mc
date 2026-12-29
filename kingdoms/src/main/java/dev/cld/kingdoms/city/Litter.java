package dev.cld.kingdoms.city;

import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import java.util.HashMap;
import java.util.Map;

// Мусор на стройке: трава, цветы и листва под постройками ломаются и сыплют семена и саженцы.
// Пока поселение строится и ещё немного после, такие предметы на его земле не появляются.
public final class Litter {
    private Litter() {}

    // поселение и до какого тика игры на нём тихо
    private static final Map<Integer, Long> QUIET = new HashMap<>();
    private static final int PAD = 24;

    // места вне поселений (лагеря, шатры): x, z, радиус, до какого тика тихо
    private static final java.util.List<long[]> SPOTS = new java.util.ArrayList<>();

    public static void clear() {
        QUIET.clear();
        SPOTS.clear();
    }

    public static void spot(ServerLevel level, int x, int z, int r, int ticks) {
        SPOTS.add(new long[]{x, z, r, level.getGameTime() + ticks});
    }

    public static void quiet(ServerLevel level, Site site, int ticks) {
        QUIET.merge(site.id, level.getGameTime() + ticks, Math::max);
    }

    // стройка кончилась: убрать то, что успело выпасть, и подержать тишину, пока оседают соседние блоки
    public static void done(ServerLevel level, Site site) {
        quiet(level, site, 200);
        int r = CityBuilder.reach(site) + PAD;
        AABB box = new AABB(site.x - r, level.getMinBuildHeight(), site.z - r, site.x + r, level.getMaxBuildHeight(), site.z + r);
        for (ItemEntity it : level.getEntitiesOfClass(ItemEntity.class, box, e -> e.getOwner() == null)) it.discard();
    }

    // предмет появился сам, без игрока: на земле стройки его не пускаем в мир
    public static void onJoin(EntityJoinLevelEvent e) {
        if (!(e.getEntity() instanceof ItemEntity it) || !(e.getLevel() instanceof ServerLevel level)) return;
        if (level.dimension() != Level.OVERWORLD || it.getOwner() != null || e.loadedFromDisk()) return;
        if (!SPOTS.isEmpty()) {
            long t = level.getGameTime();
            SPOTS.removeIf(q -> t > q[3]);
            for (long[] q : SPOTS) {
                if (Math.abs(it.getX() - q[0]) <= q[2] && Math.abs(it.getZ() - q[1]) <= q[2]) {
                    e.setCanceled(true);
                    return;
                }
            }
        }
        if (QUIET.isEmpty() && !CityBuilder.busy()) return;
        Realm realm = Realm.get(level.getServer());
        long now = level.getGameTime();
        for (Site s : realm.sites) {
            Long until = QUIET.get(s.id);
            boolean on = CityBuilder.working(s.id) || (until != null && now <= until);
            if (!on) {
                if (until != null) QUIET.remove(s.id);
                continue;
            }
            if (s.dist(it.getX(), it.getZ()) <= CityBuilder.reach(s) + PAD) {
                e.setCanceled(true);
                return;
            }
        }
    }
}
