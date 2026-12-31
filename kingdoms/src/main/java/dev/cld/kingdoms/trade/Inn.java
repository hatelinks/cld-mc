package dev.cld.kingdoms.trade;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.city.CityBuilder;
import dev.cld.kingdoms.city.CityPlan;
import dev.cld.kingdoms.city.Landmark;
import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.city.Stamp;
import dev.cld.kingdoms.law.Law;
import dev.cld.kingdoms.talk.Street;
import dev.cld.kingdoms.war.Crown;
import dev.cld.kingdoms.war.War;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Random;

// Таверна (ответ 110 анкеты механик): постоялый двор по проекту скилла (build.py tavern) в новых городах и столицах.
// Трактирщик это житель с должностью: ночлег за плату, слухи за кружку, наёмники и игра в кости на изумруды.
public final class Inn {
    private static final String KIND = "tavern";
    public static final int RUMORS = 6;

    private Inn() {}

    // участок таверны, если она уже построена
    public static CityPlan.Lot lot(Site site) {
        if (site == null || (site.type != SiteType.CAPITAL && site.type != SiteType.CITY)) return null;
        CityPlan plan = CityBuilder.planIfReady(site.id);
        if (plan == null) return null;
        for (int i = 0; i < plan.lots.size() && i < site.lot; i++) {
            CityPlan.Lot l = plan.lots.get(i);
            if (Landmark.is(l) && l.bp.hut().endsWith(KIND)) return l;
        }
        return null;
    }

    // клетка шаблона в мире с учётом поворота участка
    private static int[] at(Site site, CityPlan.Lot l, int lx, int lz) {
        int wx0 = site.x + l.x0, wz0 = site.z + l.z0;
        return switch (l.rot & 3) {
            case 1 -> new int[]{wx0 + l.w - 1 - lz, wz0 + lx};
            case 2 -> new int[]{wx0 + l.w - 1 - lx, wz0 + l.d - 1 - lz};
            case 3 -> new int[]{wx0 + lz, wz0 + l.d - 1 - lx};
            default -> new int[]{wx0 + lx, wz0 + lz};
        };
    }

    // место трактирщика за стойкой. Высоту берём по дорожке перед дверью: над ней пусто, а в углах участка фонари
    public static BlockPos bar(ServerLevel level, Site site, CityPlan.Lot l) {
        int[] path = at(site, l, 7, 0), spot = at(site, l, 8, 12);
        int gy = Stamp.ground(level, path[0], path[1]);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(spot[0], gy, spot[1]);
        for (int y = gy + 2; y >= gy - 3; y--) {
            m.setY(y);
            if (!level.getBlockState(m).isAir() && level.getBlockState(m.above()).isAir() && level.getBlockState(m.above(2)).isAir()) return new BlockPos(spot[0], y + 1, spot[1]);
        }
        return new BlockPos(spot[0], gy + 1, spot[1]);
    }

    // раз в секунду: днём трактирщик держится у стойки, свои дела жителя MineColonies тянут его прочь
    public static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.INN.get()) return;
        ServerLevel level = server.overworld();
        if (!level.isDay()) return;
        for (Site site : realm.sites) {
            CityPlan.Lot l = lot(site);
            Integer id = site.roles.get(Residents.INNKEEPER);
            if (l == null || id == null || site.colonyId < 0) continue;
            int cx = site.x + l.cx(), cz = site.z + l.cz();
            if (!dev.cld.kingdoms.world.Chunks.ready(level, cx >> 4, cz >> 4)) continue;
            IColony colony = dev.cld.kingdoms.city.Colonies.byId(level, site.colonyId);
            if (colony == null) continue;
            ICitizenData c = colony.getCitizenManager().getCivilian(id);
            if (c == null) continue;
            c.getEntity().ifPresent(e -> {
                BlockPos at = bar(level, site, l);
                double far = e.distanceToSqr(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                if (far < 4) {
                    e.getNavigation().stop();
                    return;
                }
                if (far < 100 && e.getNavigation().moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.6)) return;
                e.getNavigation().stop();
                e.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            });
        }
    }

    public static void topics(List<String> out, String street, String topic) {
        if (!Cfg.INN.get() || !Residents.INNKEEPER.equals(street)) return;
        out.add("inn_bed");
        out.add("inn_rumor");
        if (topic.startsWith("inn_dice")) {
            out.add("inn_dice_5");
            out.add("inn_dice_20");
        } else out.add("inn_dice");
    }

    public static MutableComponent talk(String topic, ServerLevel level, Realm realm, ServerPlayer p, Site site, Kingdom k) {
        boolean king = Crown.king(k, p.getUUID());
        switch (topic) {
            case "inn_bed" -> {
                int price = king ? 0 : Cfg.INN_BED.get();
                if (Law.emeralds(p) < price) return tr("inn.bed.poor", price);
                Law.take(p, price);
                p.heal(p.getMaxHealth());
                p.getFoodData().eat(8, 0.8f);
                p.resetStat(net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.TIME_SINCE_REST));
                if (!level.isNight()) return tr("inn.bed.day");
                p.setRespawnPosition(level.dimension(), p.blockPosition(), p.getYRot(), true, false);
                dev.cld.kingdoms.story.Story.deed(p, "inn");
                if (level.getServer().getPlayerCount() == 1) level.setDayTime((level.getDayTime() / 24000L + 1) * 24000L + 200);
                return tr("inn.bed.done");
            }
            case "inn_rumor" -> {
                if (Law.emeralds(p) < 1) return tr("inn.rumor.poor");
                Law.take(p, 1);
                return rumor(realm, p, site, k);
            }
            case "inn_dice" -> {
                return tr("inn.dice.offer", Cfg.INN_DICE.get());
            }
            case "inn_dice_5", "inn_dice_20" -> {
                int stake = topic.endsWith("_5") ? 5 : 20;
                String key = p.getUUID() + "|dice|" + site.id, day = key + "|d";
                if (realm.flags.getOrDefault(day, -1) != (int) realm.simDay) {
                    realm.flags.put(day, (int) realm.simDay);
                    realm.flags.put(key, 0);
                }
                int played = realm.flags.getOrDefault(key, 0);
                if (played >= Cfg.INN_DICE.get()) return tr("inn.dice.enough");
                if (Law.emeralds(p) < stake) return tr("inn.dice.poor", stake);
                realm.flags.put(key, played + 1);
                realm.setDirty();
                Random r = new Random(level.getGameTime() * 31 + p.getUUID().getLeastSignificantBits() + played);
                int a1 = 1 + r.nextInt(6), a2 = 1 + r.nextInt(6), b1 = 1 + r.nextInt(6), b2 = 1 + r.nextInt(6);
                int mine = a1 + a2, his = b1 + b2;
                if (mine == his) return tr("inn.dice.draw", a1, a2, b1, b2);
                if (mine > his) {
                    Estate.give(p, stake);
                    return tr("inn.dice.win", a1, a2, b1, b2, stake);
                }
                Law.take(p, stake);
                return tr("inn.dice.lose", a1, a2, b1, b2, stake);
            }
            default -> {
                return tr("inn.rumor.0");
            }
        }
    }

    // слух за кружку: сначала о войне и бедах державы, потом о забытых местах, иначе байка
    private static MutableComponent rumor(Realm realm, ServerPlayer p, Site site, Kingdom k) {
        Random r = new Random(realm.simDay * 13 + site.id * 5L + p.tickCount / 100);
        int pick = r.nextInt(4);
        if (pick == 0) {
            for (War w : realm.wars) {
                Kingdom a = realm.kingdom(w.a), b = realm.kingdom(w.b);
                if (a == null || b == null) continue;
                return tr("inn.rumor.war", a.name, b.name, w.score >= 0 ? a.name : b.name);
            }
        }
        if (pick == 1) {
            Kingdom poor = null;
            for (Kingdom o : realm.kingdoms) if (!o.gone && (poor == null || o.treasury < poor.treasury)) poor = o;
            if (poor != null) return tr("inn.rumor.poor_realm", poor.name);
        }
        if (pick == 2) {
            MutableComponent m = Street.rumor(realm, p, site);
            if (m != null) return m;
        }
        if (site.unrest >= 50) return tr("inn.rumor.unrest", site.name);
        return tr("inn.rumor." + r.nextInt(RUMORS));
    }

    private static MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms.talk." + key, args); }
}
