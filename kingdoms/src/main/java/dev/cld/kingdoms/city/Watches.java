package dev.cld.kingdoms.city;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.world.Site;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;

// Вахты: профессии делятся на смены и выходят в мир по очереди, по дням. Кто не в смене, того в мире нет:
// MineColonies считает его уехавшим (так же, как жителя в пути между колониями), работа и вещи остаются за ним.
public final class Watches {
    private Watches() {}

    // очень долгая дорога: возвращаем жителя сами, когда придёт его смена
    private static final int AWAY = 20 * 60 * 60 * 24 * 30;

    public static boolean enabled(IColony colony) {
        return Cfg.WATCHES.get() && Cfg.WATCH_GROUPS.get() > 1 && colony.getCitizenManager().getCitizens().size() > Cfg.WATCH_MIN_POP.get();
    }

    // порядок смен: сначала те, кто добывает, потом ремесло, потом службы
    static int category(String job) {
        if (job.contains("farmer") || job.contains("fisher") || job.contains("lumberjack") || job.contains("miner") || job.contains("quarrier")
                || job.contains("herder") || job.contains("cowboy") || job.contains("shepherd") || job.contains("planter") || job.contains("beekeeper")
                || job.contains("florist") || job.contains("composter") || job.contains("rabbit") || job.contains("netherworker")) return 0;
        if (job.contains("builder") || job.contains("deliveryman") || job.contains("cook") || job.contains("teacher") || job.contains("pupil")
                || job.contains("researcher") || job.contains("healer") || job.contains("student") || job.contains("undertaker") || job.contains("druid")) return 2;
        return 1;
    }

    public static boolean onShift(Site site, ICitizenData c, long day) {
        if (c.isChild() || c.getJob() == null) return true;
        if (Residents.roleOf(site, c.getId()) != null) return true;
        if (c.getJob().isGuard()) return Cfg.GUARDS_ALWAYS.get() || shift(3, day) == 1;
        String job = c.getJob().getJobRegistryEntry().getKey().getPath();
        return category(job) == shift(3, day);
    }

    // какая из трёх групп профессий сейчас в мире. При двух сменах службы выходят вместе с ремеслом.
    private static int shift(int categories, long day) {
        int groups = Math.max(1, Cfg.WATCH_GROUPS.get());
        int turn = (int) Math.floorMod(day / Math.max(1, Cfg.WATCH_DAYS.get()), (long) groups);
        // при числе смен больше трёх часть дней город отдыхает наполовину: смены идут по кругу 0,1,2
        return groups >= categories ? turn % categories : turn;
    }

    public static void sendAway(IColony colony, ICitizenData c, BlockPos fallback) {
        BlockPos back = c.getWorkBuilding() != null ? c.getWorkBuilding().getPosition() : fallback;
        if (!colony.getTravellingManager().isTravelling(c.getId())) colony.getTravellingManager().startTravellingTo(c.getId(), back, AWAY);
        c.getEntity().ifPresent(e -> e.remove(Entity.RemovalReason.DISCARDED));
    }

    public static void bringBack(IColony colony, ICitizenData c, BlockPos fallback) {
        if (!colony.getTravellingManager().isTravelling(c.getId())) return;
        IBuilding home = c.getHomeBuilding();
        BlockPos at = home != null ? home.getPosition() : c.getWorkBuilding() != null ? c.getWorkBuilding().getPosition() : fallback;
        colony.getTravellingManager().finishTravellingFor(c.getId());
        c.setNextRespawnPosition(at);
        c.updateEntityIfNecessary();
    }

    // раз в десять секунд у активной колонии: сменить вахту, если пришёл новый день
    public static int[] update(Site site, IColony colony, long day, BlockPos hall) {
        boolean on = enabled(colony);
        int in = 0, out = 0;
        for (ICitizenData c : colony.getCitizenManager().getCitizens()) {
            if (c == null) continue;
            if (on && !onShift(site, c, day)) {
                if (!colony.getTravellingManager().isTravelling(c.getId()) || c.getEntity().isPresent()) sendAway(colony, c, hall);
                out++;
            } else {
                bringBack(colony, c, hall);
                // MineColonies сам возвращает пропавших жителей раз в пять минут, мы не ждём
                if (c.getEntity().isEmpty()) c.updateEntityIfNecessary();
                in++;
            }
        }
        return new int[]{in, out};
    }
}
