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

    // поселение сменило хозяина: старая стража уходит, новая придёт под знаменем новой державы
    public static void reset(int site) {
        for (var it = POSTS.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if ((int) (e.getKey() >> 16) != site) continue;
            if (e.getValue() != null) e.getValue().discard();
            it.remove();
        }
    }

    // зовётся раз в секунду
    public static void tick(MinecraftServer server, Realm realm) {
        ServerLevel level = server.overworld();
        if (server.getTickCount() % 20 == 7 && Cfg.GUARD_HELP.get()) help(level);
        if (server.getTickCount() % 100 != 67) return;
        lanterns(level);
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
            if (p.distanceToSqr(sp[0] + 0.5, p.getY(), sp[1] + 0.5) > 144 * 144 || !dev.cld.kingdoms.world.Chunks.ready(level, sp[0] >> 4, sp[1] >> 4)) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sp[0], sp[1]);
            // сила стражи по рангу поселения (ответ 18): столица в железе и с арбалетами на башнях
            boolean strong = Cfg.GUARD_RANKS.get();
            int lvl = !strong ? (sp[2] == 0 ? 3 : 2) : site.type == SiteType.CAPITAL ? 4 : site.type == SiteType.CITY ? 3 : 2;
            Soldier s = Squad.spawn(level, new BlockPos(sp[0], y, sp[1]), k, null, lvl);
            if (s == null) continue;
            if (strong && site.type == SiteType.CAPITAL) {
                s.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_LEGGINGS));
                s.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_BOOTS));
            }
            if (strong && sp[2] == 0 && site.type != SiteType.VILLAGE && (site.type == SiteType.CAPITAL || site.type == SiteType.CASTLE)) {
                s.ranged = true;
                s.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CROSSBOW));
            }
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

    // ночью дозор и стража у ворот ходят с фонарями (ответ 17)
    private static void lanterns(ServerLevel level) {
        long t = level.getDayTime() % 24000L;
        boolean night = t >= 13000 && t < 23000;
        for (Soldier s : POSTS.values()) {
            if (s.ranged) continue;
            boolean has = s.getOffhandItem().is(net.minecraft.world.item.Items.LANTERN);
            if (night && !has) s.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LANTERN));
            else if (!night && has) s.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, net.minecraft.world.item.ItemStack.EMPTY);
        }
    }

    // стража выходит на помощь игроку, на которого у стен напала нечисть (ответ 19)
    private static final Map<java.util.UUID, Long> HELPED = new HashMap<>();

    private static void help(ServerLevel level) {
        if (POSTS.isEmpty()) return;
        Realm realm = Realm.get(level.getServer());
        for (ServerPlayer p : level.players()) {
            if (p.isCreative() || p.isSpectator()) continue;
            var foe = p.getLastHurtByMob();
            if (!(foe instanceof net.minecraft.world.entity.monster.Enemy) || !foe.isAlive() || p.tickCount - p.getLastHurtByMobTimestamp() > 100) continue;
            int sent = 0;
            for (Soldier s : POSTS.values()) {
                if (sent >= Cfg.GUARD_HELP_MAX.get()) break;
                if (!s.isAlive() || s.getTarget() != null || s.distanceToSqr(p) > 64 * 64) continue;
                // у державы, где игрок в розыске, помощи нет
                if (realm.debt(p.getUUID(), s.kingdom()) >= Cfg.WANTED_DEBT.get()) continue;
                s.setTarget(foe);
                sent++;
            }
            Long last = HELPED.get(p.getUUID());
            if (sent > 0 && (last == null || level.getGameTime() - last > 1200)) {
                HELPED.put(p.getUUID(), level.getGameTime());
                p.sendSystemMessage(Component.translatable("cld_kingdoms.watch.help").withStyle(net.minecraft.ChatFormatting.GREEN));
            }
        }
    }

    // калитка: ночью стражник у ворот пропускает того, кто не в розыске
    public static void onInteract(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        if (!(e.getTarget() instanceof Soldier s) || s.duty != Soldier.WATCH || s.owner() != null) return;
        Realm realm = Realm.get(p.server);
        Site site = realm.site(s.road);
        if (site == null) return;
        dev.cld.kingdoms.city.CityLife.wicket(p.serverLevel(), realm, site, p, s.getX(), s.getZ());
    }

    // номер поселения часового рядом или -1
    public static int sentryNear(ServerLevel level, double x, double y, double z) {
        for (Soldier s : POSTS.values()) if (s.isAlive() && s.duty == Soldier.WATCH && s.distanceToSqr(x, y, z) < 24 * 24) return s.road;
        return -1;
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
        if (!dev.cld.kingdoms.world.Chunks.ready(level, x >> 4, z >> 4)) return;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        s.getNavigation().moveTo(x + 0.5, y, z + 0.5, 0.7);
    }

    static void onDeath(ServerLevel level, Soldier s) {
        long key = key(s.road, s.ref);
        POSTS.remove(key);
        DEAD.put(key, level.getGameTime() + 24000L);
    }
}
