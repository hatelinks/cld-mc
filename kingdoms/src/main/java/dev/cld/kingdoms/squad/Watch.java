package dev.cld.kingdoms.squad;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.city.CityBuilder;
import dev.cld.kingdoms.city.CityPlan;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Стража на стенах и дозоры (ответы 150, 153): часовые на башнях и у ворот, дозор ходит от ворот к воротам через площадь.
// Столица шире сотни блоков: пост ставится за 144 блока от игрока, иначе с площади стены пустые.
// Часовые есть только рядом с игроком и в мир не сохраняются: ушёл игрок, пост пуст.
public final class Watch {
    private Watch() {}

    // поселение, номер поста и боец на нём
    private static final Map<Long, Soldier> POSTS = new HashMap<>();
    // убитого часового сменяют не сразу
    private static final Map<Long, Long> DEAD = new HashMap<>();

    public static void clear() {
        POSTS.clear();
        DEAD.clear();
    }

    private static long key(int site, int post) { return ((long) site << 16) | post; }

    // зовётся раз в секунду
    public static void tick(MinecraftServer server, Realm realm) {
        if (server.getTickCount() % 100 != 67) return;
        ServerLevel level = server.overworld();
        // пост без игрока рядом снимается
        for (var it = POSTS.entrySet().iterator(); it.hasNext(); ) {
            Soldier s = it.next().getValue();
            if (s.isRemoved() || !s.isAlive()) it.remove();
            else if (!Cfg.WALL_GUARDS.get() || level.getNearestPlayer(s, 192) == null) {
                s.discard();
                it.remove();
            }
        }
        if (!Cfg.WALL_GUARDS.get()) return;
        long now = level.getGameTime();
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator()) continue;
            for (Site site : realm.sites) {
                if (site.state != Site.BUILT || site.type == SiteType.RUIN || site.type == SiteType.VILLAGE) continue;
                if (site.dist(p.getX(), p.getZ()) > site.land() + 128) continue;
                CityPlan plan = CityBuilder.plan(level, realm, site);
                if (plan == null) continue;
                man(level, realm, site, plan, p, now);
            }
        }
    }

    private static void man(ServerLevel level, Realm realm, Site site, CityPlan plan, ServerPlayer p, long now) {
        Kingdom k = realm.kingdomOf(site);
        List<int[]> spots = spots(site, plan);
        Soldier lead = null;
        for (int i = 0; i < spots.size(); i++) {
            int[] sp = spots.get(i);
            long key = key(site.id, i);
            Soldier have = POSTS.get(key);
            if (sp[2] == 2 && have != null) lead = have;
            if (have != null) continue;
            Long dead = DEAD.get(key);
            if (dead != null && now < dead) continue;
            if (p.distanceToSqr(sp[0] + 0.5, p.getY(), sp[1] + 0.5) > 144 * 144 || !level.hasChunk(sp[0] >> 4, sp[1] >> 4)) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sp[0], sp[1]);
            Soldier s = Squad.spawn(level, new BlockPos(sp[0], y, sp[1]), k, null, sp[2] == 0 ? 3 : 2);
            if (s == null) continue;
            s.duty = sp[2] >= 2 ? Soldier.PATROL : Soldier.WATCH;
            s.ref = (int) (key & 0xFFFF);
            s.road = site.id;
            s.setCustomName(Component.translatable(sp[2] >= 2 ? "cld_kingdoms.watch.patrol" : "cld_kingdoms.watch.sentry"));
            s.setCustomNameVisible(false);
            if (sp[2] < 2) s.setOrder(Soldier.STAY);
            else if (sp[2] == 2) lead = s;
            else s.follow = lead;
            POSTS.put(key, s);
        }
    }

    // посты: x, z и вид (0 башня, 1 ворота, 2 старший дозора, 3 дозорный)
    private static List<int[]> spots(Site site, CityPlan plan) {
        List<int[]> out = new ArrayList<>();
        int max = Cfg.WALL_GUARD_MAX.get();
        int step = Math.max(1, (int) Math.ceil(plan.towers.size() / (double) Math.max(1, max)));
        for (int i = 0; i < plan.towers.size(); i += step) {
            double[] t = plan.towers.get(i);
            out.add(new int[]{site.x + (int) Math.round(t[0]) + 2, site.z + (int) Math.round(t[1]), 0});
        }
        for (int[] g : plan.gates) {
            // двое снаружи у створок
            double len = Math.max(1, Math.hypot(g[0], g[1] - plan.wcz));
            double ux = g[0] / len, uz = (g[1] - plan.wcz) / len;
            for (int side = -1; side <= 1; side += 2) {
                out.add(new int[]{site.x + g[0] + (int) Math.round(ux * 5 - uz * 3 * side), site.z + g[1] + (int) Math.round(uz * 5 + ux * 3 * side), 1});
            }
        }
        if (!plan.gates.isEmpty()) {
            int[] g = plan.gates.get(0);
            out.add(new int[]{site.x + g[0] / 2, site.z + g[1] / 2, 2});
            out.add(new int[]{site.x + g[0] / 2 + 1, site.z + g[1] / 2 + 1, 3});
        }
        return out;
    }

    // дозор: от ворот к площади и к следующим воротам
    static void step(ServerLevel level, Soldier s) {
        if (s.getTarget() != null) return;
        if (s.follow != null) {
            if (!s.follow.isAlive()) s.follow = null;
            else if (s.distanceToSqr(s.follow) > 9) s.getNavigation().moveTo(s.follow, 1.0);
            return;
        }
        if (!s.getNavigation().isDone() && s.tickCount % 200 > 20) return;
        Realm realm = Realm.get(level.getServer());
        Site site = realm.site(s.road);
        CityPlan plan = site == null ? null : CityBuilder.planIfReady(site.id);
        if (plan == null || plan.gates.isEmpty()) return;
        // чётный шаг на площадь, нечётный к очередным воротам
        int n = s.vert++;
        int x = site.x, z = site.z;
        if ((n & 1) == 1) {
            int[] g = plan.gates.get((n / 2) % plan.gates.size());
            x += (int) Math.round(g[0] * 0.85);
            z += (int) Math.round(g[1] * 0.85);
        }
        if (!level.hasChunk(x >> 4, z >> 4)) return;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        s.getNavigation().moveTo(x + 0.5, y, z + 0.5, 0.7);
    }

    static void onDeath(ServerLevel level, Soldier s) {
        long key = key(s.road, s.ref);
        POSTS.remove(key);
        DEAD.put(key, level.getGameTime() + 24000L);
    }
}
