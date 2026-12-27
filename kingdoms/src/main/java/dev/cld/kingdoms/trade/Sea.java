package dev.cld.kingdoms.trade;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.city.CityBuilder;
import dev.cld.kingdoms.law.Law;
import dev.cld.kingdoms.quest.Quests;
import dev.cld.kingdoms.war.Sim;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;

// Морские пути (ответ 114): из порта в порт возят товар и пассажиров.
// Кораблей в мире нет, пока игрок не купил свой: проезд это плата и высадка у чужой пристани.
public final class Sea {
    private Sea() {}

    // порты, куда отсюда ходят корабли: построенные, не враги, ближние первыми
    public static List<Site> routes(Realm realm, Site from) {
        List<Site> out = new ArrayList<>();
        if (!Cfg.SEA_ROUTES.get() || from.port == 0) return out;
        for (Site s : realm.sites) {
            if (s.id == from.id || s.port == 0 || s.type == SiteType.RUIN || s.state != Site.BUILT) continue;
            if (Sim.atWar(realm, from.kingdom, s.kingdom)) continue;
            out.add(s);
        }
        out.sort((a, b) -> Double.compare(a.dist(from.x, from.z), b.dist(from.x, from.z)));
        while (out.size() > 4) out.remove(out.size() - 1);
        return out;
    }

    public static int fare(Realm realm, ServerPlayer p, Site from, Site to) {
        int legs = (int) Math.ceil(to.dist(from.x, from.z) / 500.0);
        return Quests.price(realm, p.getUUID(), from, Math.max(1, Cfg.SEA_FARE.get() * Math.max(1, legs)));
    }

    public static void topics(List<String> out, Realm realm, Site site, String topic) {
        if (!Cfg.SEA_ROUTES.get() || site.port == 0 || site.state != Site.BUILT) return;
        if (!topic.equals("sea")) {
            out.add("sea");
            return;
        }
        // имя порта едет в теме после двоеточия: окно подставит его в подпись
        for (Site s : routes(realm, site)) out.add("sea_" + s.id + ":" + s.name);
    }

    public static MutableComponent talk(String topic, ServerLevel level, Realm realm, ServerPlayer p, Site site, Kingdom k) {
        if (!Cfg.SEA_ROUTES.get() || site.port == 0) return null;
        if (topic.equals("sea")) {
            List<Site> to = routes(realm, site);
            if (to.isEmpty()) return tr("sea.none");
            MutableComponent text = tr("sea.list");
            for (Site s : to) text.append(" ").append(tr("sea.port", s.name, (int) s.dist(site.x, site.z), fare(realm, p, site, s)));
            return text;
        }
        int cut = topic.indexOf(':');
        int id;
        try {
            id = Integer.parseInt(topic.substring(4, cut < 0 ? topic.length() : cut));
        } catch (NumberFormatException e) {
            return null;
        }
        Site to = null;
        for (Site s : routes(realm, site)) if (s.id == id) to = s;
        if (to == null) return tr("sea.none");
        if (realm.debt(p.getUUID(), k.id) > 0) return tr("sea.debtor");
        int fare = fare(realm, p, site, to);
        if (!p.isCreative()) {
            if (Law.emeralds(p) < fare) return tr("sea.poor", fare);
            Law.take(p, fare);
            k.treasury += fare;
            realm.setDirty();
        }
        BlockPos land = landing(level, to);
        p.teleportTo(level, land.getX() + 0.5, land.getY(), land.getZ() + 0.5, p.getYRot(), 0f);
        level.playSound(null, land, SoundEvents.BOAT_PADDLE_WATER, SoundSource.NEUTRAL, 1f, 0.8f);
        if (!to.discovered) {
            to.discovered = true;
            realm.setDirty();
        }
        return tr("sea.arrived", to.name);
    }

    // сходим на берег у пристани: идём от края земли к центру по стороне порта до первого сухого места
    private static BlockPos landing(ServerLevel level, Site s) {
        int dx = s.port == 2 ? -1 : s.port == 4 ? 1 : 0, dz = s.port == 1 ? 1 : s.port == 3 ? -1 : 0;
        for (int r = CityBuilder.reach(s); r >= 0; r -= 2) {
            int x = s.x + dx * r, z = s.z + dz * r;
            level.getChunk(x >> 4, z >> 4);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos top = new BlockPos(x, y - 1, z);
            if (!level.getFluidState(top).isEmpty() || y <= level.getSeaLevel() - 1) continue;
            if (!level.getBlockState(top.above()).getCollisionShape(level, top.above()).isEmpty()) continue;
            return top.above();
        }
        return new BlockPos(s.x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, s.x, s.z), s.z);
    }

    private static MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms.talk." + key, args); }
}
