package dev.cld.kingdoms.city;

import com.minecolonies.api.colony.IColony;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Names;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Превращает план поселения в блоки и колонию, когда игрок подошёл близко. Работает понемногу каждый тик:
// сначала ратуша и колония, потом стены и улицы по чанкам, потом постройки по одной, в конце жители.
public final class CityBuilder {
    private CityBuilder() {}

    // билет держит чанк загруженным 15 секунд, дальше игра выгрузит его сама
    public static final TicketType<ChunkPos> TICKET = TicketType.create("cld_kingdoms", Comparator.comparingLong(ChunkPos::toLong), 300);

    private static final class Work {
        List<ChunkPos> chunks;
        int lotTimer;
        int settle;
        // с какого столбца чанков продолжать запись территории, -1 когда записана
        int claim;
        // досветка: номер прохода, чанк в проходе, пауза до следующего прохода
        Lights lights;
        int lightPass, lightChunk, lightWait, drained;
        // столбец в текущем чанке штампа
        int col;
        // рост: раскладка до роста, по ней видно, какие столбцы новые
        java.util.concurrent.CompletableFuture<CityPlan> oldJob;
        CityPlan old;
        boolean settled;
        // последний проход: чанк, с которого продолжать уборку листвы без ствола, и где стволы уже искали
        int leafChunk, leafGone;
        Map<Long, Boolean> logs = new HashMap<>();
    }

    private static final Map<Integer, Work> WORK = new HashMap<>();

    public static boolean working(int siteId) { return WORK.containsKey(siteId); }

    public static boolean busy() { return !WORK.isEmpty(); }
    // раскладки и штампы считаются один раз за запуск сервера
    private static final Map<Integer, CityPlan> PLANS = new HashMap<>();
    private static final Map<Integer, Stamp> STAMPS = new HashMap<>();
    // поселения, которые админ велел строить без игрока рядом
    public static final Set<Integer> FORCED = new HashSet<>();
    // стройка не удалась: до перезапуска сервера поселение не трогаем, в файле мира оно остаётся планом
    private static final Set<Integer> BROKEN = new HashSet<>();
    // замер стройки по поселениям: всего наносекунд, самый долгий шаг, число шагов (видно в /kingdoms status)
    public static final java.util.Map<Integer, long[]> STATS = new java.util.HashMap<>();
    public static final java.util.Map<Integer, String> SLOW = new java.util.HashMap<>();
    private static String phase = "";
    private static final List<Site> active = new ArrayList<>();
    private static int scan;

    private static final Map<Integer, java.util.concurrent.CompletableFuture<CityPlan>> PLANNING = new HashMap<>();

    public static void clear() {
        PLANNING.clear();
        WORK.clear();
        PLANS.clear();
        STAMPS.clear();
        LANDED.clear();
        FLOORS.clear();
        FORCED.clear();
        BROKEN.clear();
        STATS.clear();
        Colonies.placing = 0;
        active.clear();
    }

    public static int reach(Site s) {
        return (int) Math.round(s.radius * s.type.core * Cfg.SCALE.get()) + 60;
    }

    public static CityPlan plan(ServerLevel level, Realm realm, Site site) {
        CityPlan plan = PLANS.get(site.id);
        if (plan != null) return plan;
        Kingdom k = realm.kingdomOf(site);
        if (k == null) return null;
        Packs.Index idx = Packs.get(k.pack, level.registryAccess());
        if (idx == null) return null;
        if (site.shape < 0 || site.sig == null) {
            assign(level, realm, site, k);
            realm.setDirty();
        }
        // раскладка столицы считается секунду-две: в фоне, стройка ждёт
        java.util.concurrent.CompletableFuture<CityPlan> job = PLANNING.get(site.id);
        if (job == null) {
            double[] radii = site.shape == Shape.TERRAIN ? terrainRadii(level, site) : null;
            // нетронутое поселение старого мира тоже получает замок и здания по проектам
            if (site.rev < 5 && site.lot == 0 && site.stamp == 0 && site.colonyId < 0) site.rev = 5;
            CityPlan.ground = ground(level);
            PLANNING.put(site.id, java.util.concurrent.CompletableFuture.supplyAsync(() -> new CityPlan(site, k, idx, radii), dev.cld.kingdoms.world.Realms.WORK));
            return null;
        }
        if (!job.isDone()) return null;
        PLANNING.remove(site.id);
        try {
            plan = job.join();
        } catch (RuntimeException e) {
            KingdomsMod.LOG.error("Раскладка {} не получилась", site.name, e);
            BROKEN.add(site.id);
            return null;
        }
        PLANS.put(site.id, plan);
        Stamp made = new Stamp(level, plan);
        // обломки чистятся только при первой стройке, рост их уже не ищет
        made.rebuild = !site.growing && site.grow == 0 && realm.flags.containsKey("rebuilt|" + site.id);
        if (made.rebuild) KingdomsMod.LOG.info("{}: стройка на руинах, край раскладки {}, стена {}", site.name, plan.extent, plan.wall);
        STAMPS.put(site.id, made);
        if (site.land != plan.land) {
            // земля поселения теперь известна точно: граница на карте сжимается до застройки
            site.land = plan.land;
            realm.setDirty();
            dev.cld.kingdoms.net.Net.syncMap(level.getServer());
        }
        if (!plan.missing.isEmpty()) {
            KingdomsMod.LOG.info("{}: в наборе {} нет или не поместились {} построек", site.name, k.pack, plan.missing.size());
        }
        return plan;
    }

    public static Stamp stamp(int siteId) { return STAMPS.get(siteId); }

    // середина поля арены, если она в этом поселении уже построена
    public static BlockPos arenaPit(ServerLevel level, Site site) {
        CityPlan plan = planIfReady(site.id);
        if (plan == null) return null;
        for (int i = 0; i < plan.lots.size() && i < site.lot; i++) {
            CityPlan.Lot lot = plan.lots.get(i);
            if (!Landmark.is(lot) || !lot.bp.hut().endsWith("arena")) continue;
            BlockPos c = new BlockPos(site.x + lot.cx(), 0, site.z + lot.cz());
            if (!dev.cld.kingdoms.world.Chunks.at(level, c)) return null;
            return level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, c);
        }
        return null;
    }

    public static CityPlan planIfReady(int siteId) { return PLANS.get(siteId); }

    // Рост построенного поселения на одну ступень: новые участки за прежним посадом, земля шире.
    // Строится тем же ходом, что и само поселение, когда игрок рядом. Пустая строка значит рост начат.
    public static String grow(Realm realm, Site site) {
        if (site.state != Site.BUILT || site.colonyId < 0) return "поселение ещё не построено";
        if (site.type == SiteType.CAPITAL || site.type == SiteType.RUIN) return "столица державы и руины так не растут";
        if (site.grow >= Cfg.GROW_MAX.get()) return "больше расти некуда";
        // место сверх своего радиуса берём только там, где нет соседей
        int free = 400;
        for (Site o : realm.sites) {
            if (o.id == site.id) continue;
            free = Math.min(free, (int) site.dist(o.x, o.z) - o.radius - o.room - site.radius - 24);
        }
        site.room = Math.max(site.room, Math.max(0, Math.min(free, (site.grow + 1) * Cfg.GROW_ROOM.get())));
        site.grow++;
        if (site.growFlat == 0) site.growFlat = site.grow;
        site.growing = true;
        site.growStamp = 0;
        site.state = Site.FOUNDED;
        forget(site.id);
        PLANNING.remove(site.id);
        realm.setDirty();
        KingdomsMod.LOG.info("{}: рост, ступень {}, запас земли {}", site.name, site.grow, site.room);
        return "";
    }

    // Руины отстраиваются в город (ответ 118): тип меняется, стройка идёт заново тем же ходом, обломки убирает штамп.
    // Пустая строка значит стройка начата.
    public static String rebuild(Realm realm, Site site) {
        if (site.type != SiteType.RUIN) return "это не руины";
        if (WORK.containsKey(site.id)) return "руины ещё не разобраны";
        site.type = SiteType.CITY;
        realm.flags.put("rebuilt|" + site.id, 1);
        site.stamp = 0;
        site.lot = 0;
        site.colonyId = -1;
        site.populated = false;
        site.foundedDay = -1;
        site.unrest = 0;
        if (site.state == Site.BUILT) site.state = Site.FOUNDED;
        forget(site.id);
        PLANNING.remove(site.id);
        BROKEN.remove(site.id);
        realm.setDirty();
        KingdomsMod.LOG.info("{}: руины отстраиваются в город", site.name);
        return "";
    }

    // раскладку надо посчитать заново (сменили форму)
    public static void forget(int siteId) {
        PLANS.remove(siteId);
        STAMPS.remove(siteId);
        WORK.remove(siteId);
    }

    // контур земли для карты или null, если раскладка в этом запуске ещё не считалась
    public static int[] outline(int siteId) {
        CityPlan plan = PLANS.get(siteId);
        return plan == null ? null : plan.outline();
    }

    private static int core(Site s) {
        return (int) Math.round(s.radius * s.type.core * Cfg.SCALE.get());
    }

    // центр заметно выше окрестностей: место для цитадели
    private static boolean started(Site s) {
        return s.stamp > 0 || s.lot > 0 || s.state == Site.BUILT || s.colonyId >= 0;
    }

    // наименьшая непохожесть на контуры, уже занятые в мире
    private static double apart(Realm realm, Site site, byte[] sig) {
        double best = 9;
        for (Site o : realm.sites) if (o != site && o.sig != null) best = Math.min(best, Shape.differ(sig, o.sig));
        return best;
    }

    // Выбор формы и своего контура. Начатые поселения остаются как были, новые получают контур,
    // непохожий на все уже выбранные в мире.
    public static void assign(ServerLevel level, Realm realm, Site site, Kingdom k) {
        if (site.shape < 0) {
            // начатые до 0.4.0 поселения остаются круглыми, новые получают форму по месту
            if (started(site)) site.shape = Shape.LEGACY;
            else site.shape = Shape.pick(k.nation, site.type, site.seed, site.port > 0, hill(level, site));
        }
        double[] radii = site.shape == Shape.TERRAIN ? terrainRadii(level, site) : null;
        if (started(site) || site.shape == Shape.LEGACY || !Cfg.UNIQUE_SHAPES.get()) {
            site.sig = Shape.of(site.shape, site.seed, site.form, site.type, site.port, radii).sig();
            return;
        }
        int bestForm = 1;
        double bestGap = -1;
        byte[] bestSig = null;
        for (int form = 1; form <= 300; form++) {
            byte[] sig = Shape.of(site.shape, site.seed, form, site.type, site.port, radii).sig();
            double gap = apart(realm, site, sig);
            if (gap > bestGap) {
                bestGap = gap;
                bestForm = form;
                bestSig = sig;
            }
            if (gap >= Shape.APART) break;
        }
        site.form = bestForm;
        site.sig = bestSig;
        KingdomsMod.LOG.info("Форма {}: {}, свой контур {}, до ближайшего чужого {}", site.name, Shape.KEYS[site.shape], bestForm, bestGap > 8 ? "нет других" : String.format("%.2f", bestGap));
    }

    private static boolean hill(ServerLevel level, Site s) {
        int r = core(s);
        int h0 = dev.cld.kingdoms.world.Heights.base(level, s.x, s.z);
        int sum = 0;
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            sum += dev.cld.kingdoms.world.Heights.base(level, s.x + (int) (Math.cos(a) * r), s.z + (int) (Math.sin(a) * r));
        }
        return h0 - sum / 8 >= 5;
    }

    // контур по рельефу: в каждом из 16 направлений стена идёт там, где земля ближе всего к высоте центра и нет воды
    // земля по модели рельефа для раскладки: участки роста не встают на склон и в воду
    private static CityPlan.Ground ground(ServerLevel level) {
        return new CityPlan.Ground() {
            public int h(int x, int z) { return dev.cld.kingdoms.world.Heights.base(level, x, z); }

            public boolean wet(int x, int z) { return dev.cld.kingdoms.world.Heights.wet(level, x, z) == 1; }
        };
    }

    private static double[] terrainRadii(ServerLevel level, Site s) {
        int r = core(s), sea = level.getSeaLevel();
        int h0 = dev.cld.kingdoms.world.Heights.base(level, s.x, s.z);
        double[] out = new double[16];
        double[] tries = {1.0, 0.9, 1.1, 0.8, 1.2};
        for (int i = 0; i < 16; i++) {
            double a = (i + 0.5) * Math.PI / 8;
            int best = Integer.MAX_VALUE;
            out[i] = 1;
            for (double t : tries) {
                int h = dev.cld.kingdoms.world.Heights.base(level, s.x + (int) (Math.cos(a) * r * t), s.z + (int) (Math.sin(a) * r * t));
                int cost = Math.abs(h - h0) + (h < sea ? 100 : 0);
                if (cost < best) {
                    best = cost;
                    out[i] = t;
                }
            }
        }
        return out;
    }

    private static List<ChunkPos> chunks(CityPlan plan) {
        Site s = plan.site;
        int e = plan.extent;
        List<ChunkPos> out = new ArrayList<>();
        for (int cx = (s.x - e) >> 4; cx <= (s.x + e) >> 4; cx++) {
            for (int cz = (s.z - e) >> 4; cz <= (s.z + e) >> 4; cz++) out.add(new ChunkPos(cx, cz));
        }
        out.sort(Comparator.comparingDouble(c -> s.dist(c.getMiddleBlockX(), c.getMiddleBlockZ())));
        return out;
    }

    public static void tick(ServerLevel level, Realm realm) {
        if (!realm.planned || realm.sites.isEmpty()) return;
        if (scan-- <= 0) {
            scan = 20;
            active.clear();
            boolean auto = Cfg.APPEAR.get() != Cfg.Appear.COMMAND;
            int far = Cfg.ACTIVATE_DIST.get();
            for (Site s : realm.sites) {
                if (s.state == Site.BUILT || BROKEN.contains(s.id)) continue;
                boolean on = FORCED.contains(s.id);
                if (!on && auto) {
                    int r = reach(s) + far;
                    // наблюдатель тоже считается: владелец осматривает мир в этом режиме и ждёт, что поселение появится
                    for (ServerPlayer p : level.players()) {
                        if (s.dist(p.getX(), p.getZ()) <= r) {
                            on = true;
                            break;
                        }
                    }
                }
                if (on) active.add(s);
            }
        }
        for (Site s : active) {
            try {
                if (s.state == Site.BUILT || BROKEN.contains(s.id)) continue;
                long t0 = System.nanoTime();
                step(level, realm, s);
                long dt = System.nanoTime() - t0;
                long[] st = STATS.computeIfAbsent(s.id, k -> new long[3]);
                st[0] += dt;
                if (dt > st[1]) {
                    st[1] = dt;
                    SLOW.put(s.id, phase);
                }
                st[2]++;
                if (dt > 300_000_000L) KingdomsMod.LOG.info("{}: долгий шаг стройки {} мс, {}", s.name, dt / 1000000, phase);
            } catch (Throwable e) {
                KingdomsMod.LOG.error("Стройка {} остановлена", s.name, e);
                BROKEN.add(s.id);
                FORCED.remove(s.id);
            }
        }
    }

    // проверка света: сколько тёмных мест в загруженных чанках поселения, сколько чанков проверено и сколько всего
    public static int[] dark(ServerLevel level, Realm realm, Site site) {
        CityPlan plan = plan(level, realm, site);
        if (plan == null) return new int[] {0, 0, 0};
        Lights lights = new Lights(level, plan, STAMPS.get(site.id));
        List<ChunkPos> all = chunks(plan);
        int seen = 0;
        for (ChunkPos c : all) {
            if (!loaded(level, c.x, c.z)) continue;
            lights.chunk(c, false);
            seen++;
        }
        if (!lights.seen.isEmpty()) KingdomsMod.LOG.info("Тёмные места {}: {}, первые места {}", site.name, lights.seen, lights.where);
        // вода и лава на земле внутри стен (фонтан на площади, поля и причал не в счёт)
        Stamp stamper = STAMPS.get(site.id);
        int water = 0, inner = 0, empty = 0;
        StringBuilder wet = new StringBuilder();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (ChunkPos c : all) {
            if (stamper == null || !loaded(level, c.x, c.z)) continue;
            for (int x = c.getMinBlockX(); x <= c.getMaxBlockX(); x++) {
                for (int z = c.getMinBlockZ(); z <= c.getMaxBlockZ(); z++) {
                    int lx = x - site.x, lz = z - site.z;
                    if (stamper.innerLand(lx, lz)) {
                        inner++;
                        // пустой считаем свободную землю, вокруг которой на три блока ничего не стоит
                        if (plan.kind(lx, lz) == CityPlan.NONE && bare(level, plan, site, x, z)) empty++;
                    }
                    if (!stamper.dry(lx, lz)) continue;
                    int kind = plan.kind(lx, lz);
                    if (kind == CityPlan.LOT || kind == CityPlan.PLAZA || kind == CityPlan.FIELD || kind == CityPlan.PIER) continue;
                    // колодец в центре двора замка
                    if (Math.abs(lx) <= 3 && Math.abs(lz) <= 3) continue;
                    int g = Stamp.ground(level, x, z);
                    if (!level.getBlockState(p.set(x, g, z)).getFluidState().isEmpty() && water++ < 6) wet.append(' ').append(x).append(',').append(g).append(',').append(z);
                }
            }
        }
        if (water > 0) KingdomsMod.LOG.info("Вода внутри стен {}: всего {}, первые места{}", site.name, water, wet);
        // дома не вровень с землёй: у стены дома ступенька выше одного блока
        int steps = 0;
        StringBuilder uneven = new StringBuilder();
        for (CityPlan.Lot lot : plan.lots) {
            int wx0 = site.x + lot.x0, wz0 = site.z + lot.z0;
            if (!loaded(level, wx0 >> 4, wz0 >> 4) || !loaded(level, (wx0 + lot.w) >> 4, (wz0 + lot.d) >> 4)) continue;
            int worst = 0, badX = 0, badZ = 0;
            for (int i = 0; i <= 4; i++) {
                int ax = wx0 + (lot.w - 1) * i / 4, az = wz0 + (lot.d - 1) * i / 4;
                // точка у стены и направление от дома
                int[][] rays = {{ax, wz0 - 1, 0, -1}, {ax, wz0 + lot.d, 0, 1}, {wx0 - 1, az, -1, 0}, {wx0 + lot.w, az, 1, 0}};
                for (int[] q : rays) {
                    int before = Math.min(Stamp.ground(level, q[0], q[1]), Math.min(Stamp.ground(level, q[0] + q[3], q[1] + q[2]), Stamp.ground(level, q[0] - q[3], q[1] - q[2])));
                    for (int d = 1; d <= 3; d++) {
                        int x = q[0] + q[2] * d, z = q[1] + q[3] * d;
                        if (!loaded(level, x >> 4, z >> 4)) break;
                        // сосед по улице и стена стоят на своём уровне
                        int far = plan.kind(x - site.x, z - site.z);
                        if (far == CityPlan.LOT || far == CityPlan.WALL || far == CityPlan.TOWER) break;
                        // столб фонаря, обелиск и ствол шириной в блок это не ступень земли: берём низ из трёх столбцов поперёк
                        int g = Math.min(Stamp.ground(level, x, z), Math.min(Stamp.ground(level, x + q[3], z + q[2]), Stamp.ground(level, x - q[3], z - q[2])));
                        if (Math.abs(g - before) > worst) {
                            worst = Math.abs(g - before);
                            badX = x;
                            badZ = z;
                        }
                        before = g;
                    }
                }
            }
            if (worst > 1 && steps++ < 8) uneven.append(' ').append(lot.bp == null ? "castle" : lot.bp.hut()).append(' ').append(badX).append(',').append(badZ).append(" ступень ").append(worst);
        }
        if (steps > 0) KingdomsMod.LOG.info("Дома не вровень {}: всего {}, первые{}", site.name, steps, uneven);
        return new int[] {lights.dark, seen, all.size(), water, steps, inner == 0 ? 0 : empty * 100 / inner};
    }

    private static boolean bare(ServerLevel level, CityPlan plan, Site site, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                if (plan.kind(x + dx - site.x, z + dz - site.z) != CityPlan.NONE) return false;
                if (!loaded(level, (x + dx) >> 4, (z + dz) >> 4)) return false;
                int g = Stamp.ground(level, x + dx, z + dz);
                BlockState up = level.getBlockState(p.set(x + dx, g + 1, z + dz));
                if (!up.isAir() && !up.is(Blocks.SNOW)) return false;
            }
        }
        return true;
    }

    // чанк и все восемь соседей готовы: уборка листвы смотрит стволы на шесть блоков вокруг столбца
    private static boolean around(ServerLevel level, ChunkPos c) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (!loaded(level, c.x + dx, c.z + dz)) return false;
        return true;
    }

    private static boolean loaded(ServerLevel level, int cx, int cz) {
        return level.getChunkSource().getChunkNow(cx, cz) != null;
    }

    private static boolean ensure(ServerLevel level, int x0, int z0, int x1, int z1) {
        boolean ok = true;
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                ChunkPos cp = new ChunkPos(cx, cz);
                level.getChunkSource().addRegionTicket(TICKET, cp, 1, cp);
                if (!loaded(level, cx, cz)) ok = false;
            }
        }
        return ok;
    }

    private static void step(ServerLevel level, Realm realm, Site site) {
        phase = "plan";
        CityPlan plan = plan(level, realm, site);
        if (plan == null) return;
        Work w = WORK.get(site.id);
        if (w == null) {
            WORK.put(site.id, w = new Work());
            w.chunks = chunks(plan);
        }
        Stamp stamp = STAMPS.get(site.id);
        Kingdom k = realm.kingdomOf(site);
        // профиль земли считается в фоне
        if (stamp != null && !stamp.ready()) {
            phase = "grade";
            return;
        }

        // рост: нужна прежняя раскладка, чтобы не трогать уже построенное
        if (site.growing && w.old == null) {
            phase = "grow plan";
            if (w.oldJob == null) {
                Packs.Index idx = Packs.get(k.pack, level.registryAccess());
                double[] radii = site.shape == Shape.TERRAIN ? terrainRadii(level, site) : null;
                int before = site.grow - 1;
                CityPlan.ground = ground(level);
                w.oldJob = java.util.concurrent.CompletableFuture.supplyAsync(() -> new CityPlan(site, k, idx, radii, before), dev.cld.kingdoms.world.Realms.WORK);
                return;
            }
            if (!w.oldJob.isDone()) return;
            w.old = w.oldJob.join();
        }
        if (site.growing && site.growStamp < w.chunks.size()) {
            phase = "grow stamp";
            for (int ahead = 0; ahead < 8 && site.growStamp + ahead < w.chunks.size(); ahead++) {
                ChunkPos c = w.chunks.get(site.growStamp + ahead);
                level.getChunkSource().addRegionTicket(TICKET, c, 1, c);
            }
            long stampStart = System.nanoTime();
            while (site.growStamp < w.chunks.size() && System.nanoTime() - stampStart < Cfg.PLACE_MS.get() * 1_000_000L) {
                ChunkPos c = w.chunks.get(site.growStamp);
                if (!around(level, c)) break;
                // время смотрим и внутри чанка: чанк с лесом занимал шаг до секунды
                boolean whole = true;
                for (; w.col < 256; w.col++) {
                    if ((w.col & 7) == 0 && w.col > 0 && System.nanoTime() - stampStart > Cfg.PLACE_MS.get() * 1_000_000L) {
                        whole = false;
                        break;
                    }
                    int wx = c.getMinBlockX() + (w.col >> 4), wz = c.getMinBlockZ() + (w.col & 15);
                    int lx = wx - site.x, lz = wz - site.z;
                    if (Math.abs(lx) > plan.extent || Math.abs(lz) > plan.extent) continue;
                    boolean fresh = Math.abs(lx) > w.old.extent || Math.abs(lz) > w.old.extent;
                    // прежние столбцы трогаем, только если на них легло новое: дорожка, поле, участок
                    if (fresh || w.old.kind(lx, lz) != plan.kind(lx, lz)) stamp.column(wx, wz);
                }
                if (!whole) break;
                w.col = 0;
                site.growStamp++;
            }
            realm.setDirty();
            return;
        }

        // ратуша и колония
        if (site.type.colony() && site.colonyId < 0) {
            if (plan.lots.isEmpty() || !"palace".equals(plan.lots.get(0).zone)) {
                KingdomsMod.LOG.error("{}: в наборе {} нет ратуши, поселение не строится", site.name, k.pack);
                BROKEN.add(site.id);
                FORCED.remove(site.id);
                return;
            }
            CityPlan.Lot hall = plan.lots.get(0);
            int x0 = site.x + hall.x0, z0 = site.z + hall.z0;
            if (!ensure(level, x0 - 5, z0 - 5, x0 + hall.w + 5, z0 + hall.d + 5)) return;
            phase = "hall";
            if (!placeLot(level, realm, site, plan, 0)) return;
            site.lot = 1;
            realm.setDirty();
            return;
        }

        // территория записывается за колонией по частям, чтобы столица не давала рывка
        if (site.type.colony() && w.claim >= 0) {
            IColony colony = Colonies.byId(level, site.colonyId);
            w.claim = colony == null ? -1 : Colonies.claim(level, colony, site, w.claim, 200);
        }

        // стены, улицы, поля
        if (!site.growing && site.stamp < w.chunks.size()) {
            phase = "stamp";
            int budget = Cfg.COLUMNS_PER_TICK.get();
            for (int ahead = 0; ahead < 8 && site.stamp + ahead < w.chunks.size(); ahead++) {
                ChunkPos c = w.chunks.get(site.stamp + ahead);
                level.getChunkSource().addRegionTicket(TICKET, c, 1, c);
            }
            long stampStart = System.nanoTime();
            // кроме счёта столбцов держим и время: чанк с лесом или стеной бывает в разы дороже обычного
            while (budget > 0 && site.stamp < w.chunks.size() && System.nanoTime() - stampStart < Cfg.PLACE_MS.get() * 1_000_000L) {
                ChunkPos c = w.chunks.get(site.stamp);
                // соседи нужны, чтобы блоки на краю чанка не грузили мир сами
                if (!around(level, c)) break;
                int done = 0;
                // чанк с лесом и стеной сам занимает до двух секунд: время смотрим и внутри чанка, продолжаем с того же столбца
                boolean whole = true;
                for (; w.col < 256; w.col++) {
                    if ((w.col & 7) == 0 && w.col > 0 && System.nanoTime() - stampStart > Cfg.PLACE_MS.get() * 1_000_000L) {
                        whole = false;
                        break;
                    }
                    int wx = c.getMinBlockX() + (w.col >> 4), wz = c.getMinBlockZ() + (w.col & 15);
                    int lx = wx - site.x, lz = wz - site.z;
                    if (Math.abs(lx) > plan.extent || Math.abs(lz) > plan.extent) continue;
                    if (plan.kind(lx, lz) != CityPlan.NONE) done++;
                    stamp.column(wx, wz);
                }
                budget -= Math.max(done, 16);
                if (!whole) break;
                w.col = 0;
                site.stamp++;
            }
            realm.setDirty();
            return;
        }

        // постройки
        if (site.type.colony() && site.lot < plan.lots.size()) {
            if (w.lotTimer-- > 0 || Colonies.placing > 6) return;
            CityPlan.Lot lot = plan.lots.get(site.lot);
            int x0 = site.x + lot.x0, z0 = site.z + lot.z0;
            if (!ensure(level, x0 - 5, z0 - 5, x0 + lot.w + 5, z0 + lot.d + 5)) return;
            phase = lot.bp == null ? "castle" : "lot " + lot.bp.hut();
            boolean done = lot.bp == null ? Castle.place(level, site, k, lot, site.lot, STAMPS.get(site.id))
                    : Landmark.is(lot) ? Landmark.place(level, site, k, lot, site.lot, STAMPS.get(site.id)) : placeLot(level, realm, site, plan, site.lot);
            if (!done) return;
            site.lot++;
            w.lotTimer = Math.max(1, 20 / Cfg.PLOTS_PER_SECOND.get());
            w.settle = 0;
            realm.setDirty();
            return;
        }

        // ждём, пока Structurize доставит блоки, потом жители
        if (site.type.colony() && !site.populated) {
            if (Colonies.placing > 0 || w.settle++ < 40) return;
            IColony colony = Colonies.byId(level, site.colonyId);
            if (colony != null) {
                int x0 = site.x - 24, z0 = site.z - 40;
                if (!ensure(level, x0, z0, site.x + 24, site.z + 16)) return;
                phase = "populate";
                Residents.populate(level, realm, site, colony, plan);
            }
            site.populated = true;
        }
        // в новые дома роста въезжают новые жители
        if (site.growing && !w.settled) {
            if (Colonies.placing > 0 || w.settle++ < 40) return;
            IColony colony = Colonies.byId(level, site.colonyId);
            if (colony != null) {
                if (!ensure(level, site.x - 24, site.z - 40, site.x + 24, site.z + 16)) return;
                phase = "settle";
                int skipped = 0;
                for (int i = plan.baseLots; i < plan.lots.size(); i++) skipped += realm.flags.getOrDefault("grow_skip|" + site.id + "|" + i, 0);
                Residents.settle(level, realm, site, colony, plan.population + Math.max(0, plan.extraPop - 2 * skipped));
            }
            // дворы новых домов под цвет земли и снега вокруг
            for (int i = plan.baseLots; i < plan.lots.size(); i++) {
                CityPlan.Lot l = plan.lots.get(i);
                int x0 = site.x + l.x0, z0 = site.z + l.z0;
                if (dev.cld.kingdoms.world.Chunks.at(level, new BlockPos(x0 - 5, 64, z0 - 5)) && dev.cld.kingdoms.world.Chunks.at(level, new BlockPos(x0 + l.w + 5, 64, z0 + l.d + 5))) Stamp.blend(level, x0, z0, x0 + l.w - 1, z0 + l.d - 1, 4, false);
            }
            w.settled = true;
        }
        // досветка идёт последней, когда все блоки построек уже стоят
        if (Cfg.LIGHT_FILL.get() && (site.type != SiteType.RUIN || Cfg.LIGHT_RUINS.get()) && w.lightPass < 3) {
            if (Colonies.placing > 0) return;
            if (w.lightWait-- > 0) return;
            phase = "light";
            if (w.lights == null) w.lights = new Lights(level, plan, stamp);
            if (w.lightChunk == 0) w.drained = 0;
            for (int ahead = 0; ahead < 8 && w.lightChunk + ahead < w.chunks.size(); ahead++) {
                ChunkPos c = w.chunks.get(w.lightChunk + ahead);
                level.getChunkSource().addRegionTicket(TICKET, c, 1, c);
            }
            long start = System.nanoTime();
            while (w.lightChunk < w.chunks.size() && System.nanoTime() - start < Cfg.PLACE_MS.get() * 1_000_000L) {
                ChunkPos c = w.chunks.get(w.lightChunk);
                if (!loaded(level, c.x, c.z) || !loaded(level, c.x + 1, c.z) || !loaded(level, c.x - 1, c.z) || !loaded(level, c.x, c.z + 1) || !loaded(level, c.x, c.z - 1)) return;
                // вода, которая натекла на улицы после стройки (пруд из схемы на склоне, родник), засыпается в каждом проходе
                w.drained += stamp.drain(c);
                // ямы, голая земля и дворы без снега правятся один раз, в первом проходе
                if (w.lightPass == 0) stamp.heal(c);
                w.lights.chunk(c, true);
                w.lightChunk++;
            }
            if (w.lightChunk < w.chunks.size()) return;
            KingdomsMod.LOG.info("Досветка {}: проход {}, фонарей {}, засыпано воды {}{}", site.name, w.lightPass + 1, w.lights.torches, w.drained, stamp.drainNote());
            // следующий проход проверяет уже настоящий свет, поэтому ждём, пока движок его посчитает
            boolean clean = w.lights.torches == 0;
            w.lights.nextPass();
            w.lightChunk = 0;
            w.lightWait = 60;
            w.lightPass = clean ? 3 : w.lightPass + 1;
            if (w.lightPass < 3) return;
        }
        // Листва без ствола после всей стройки. Вырубка снимает стволы без обновления соседей, и крона сама не опадает:
        // над улицами и у края вырубки оставались висеть комки листвы.
        if (site.type != SiteType.RUIN) {
            long t0 = System.nanoTime();
            for (int ahead = 0; ahead < 8 && w.leafChunk + ahead < w.chunks.size(); ahead++) {
                ChunkPos c = w.chunks.get(w.leafChunk + ahead);
                level.getChunkSource().addRegionTicket(TICKET, c, 1, c);
            }
            while (w.leafChunk < w.chunks.size() && System.nanoTime() - t0 < Cfg.PLACE_MS.get() * 1_000_000L) {
                ChunkPos c = w.chunks.get(w.leafChunk);
                // стволы ищем на семь блоков вокруг: без готовых соседей чанка листва у его края считалась деревом и оставалась висеть
                if (!around(level, c)) break;
                w.leafGone += Stamp.sweepLeaves(level, c, w.logs);
                w.leafChunk++;
            }
            if (w.leafChunk < w.chunks.size()) return;
            if (w.leafGone > 0) KingdomsMod.LOG.info("{}: убрано листвы без ствола {}", site.name, w.leafGone);
        }
        if (site.growing) {
            site.growing = false;
            site.stamp = w.chunks.size();
        }
        site.state = Site.BUILT;
        long day = level.getDayTime() / 24000L;
        if (site.foundedDay < 0) site.foundedDay = day;
        site.grownDay = day;
        realm.setDirty();
        WORK.remove(site.id);
        FORCED.remove(site.id);
        Litter.done(level, site);
        KingdomsMod.LOG.info("Поселение {} ({}) готово: участков {}, колония {}", site.name, site.type.key, plan.lots.size(), site.colonyId);
    }

    public static int startLevel(int target) {
        int drop = Cfg.START_LEVEL_DROP.get() + (Cfg.APPEAR.get() == Cfg.Appear.GROWING ? 2 : 0);
        return Math.max(1, target - drop);
    }

    // участок готовится за два тика: сначала земля, потом здание, иначе большой дворец даёт рывок
    private static final Map<Integer, Integer> LANDED = new HashMap<>();

    // уровень земли под каждой поставленной постройкой: по нему проверка посадки ищет тумбы и ямы
    public static final Map<Long, Integer> FLOORS = new java.util.concurrent.ConcurrentHashMap<>();

    public static void floor(Site site, int index, int gy) { FLOORS.put(((long) site.id << 16) | index, gy); }

    // перепад земли по обходу участка, больше которого за выровненной землёй не строим
    public static final int STEEP = 14;

    // перепад высот земли вокруг участка
    public static int relief(ServerLevel level, Site site, CityPlan.Lot lot) {
        int wx0 = site.x + lot.x0, wz0 = site.z + lot.z0, lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int i = 0; i <= 6; i++) {
            int ax = wx0 - 2 + (lot.w + 3) * i / 6, az = wz0 - 2 + (lot.d + 3) * i / 6;
            for (int[] q : new int[][]{{ax, wz0 - 2}, {ax, wz0 + lot.d + 1}, {wx0 - 2, az}, {wx0 + lot.w + 1, az}}) {
                int g = Stamp.ground(level, q[0], q[1]);
                lo = Math.min(lo, g);
                hi = Math.max(hi, g);
            }
        }
        return hi - lo;
    }

    // Уровень земли под зданием по шаблону (храм, арена, замок, склад). Считается один раз на участок:
    // шаблон ставится полосами, и повторный замер по середине участка попадал уже на крышу, остаток здания вставал выше.
    // Внутри выровненной земли уровень из общего профиля, за ней срединная высота земли по обходу участка, а не одна точка в середине.
    public static int level(ServerLevel level, Site site, CityPlan.Lot lot, int index, Stamp stamp) {
        Integer had = FLOORS.get(((long) site.id << 16) | index);
        if (had != null) return had;
        int wx0 = site.x + lot.x0, wz0 = site.z + lot.z0;
        int gy;
        if (stamp != null && Cfg.LEVEL_GROUND.get() && stamp.shaped(lot.cx(), lot.cz())) {
            gy = Math.max(stamp.grade().lotY(index), level.getSeaLevel());
        } else {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            List<Integer> around = new ArrayList<>();
            for (int i = 0; i <= 6; i++) {
                int ax = wx0 - 2 + (lot.w + 3) * i / 6, az = wz0 - 2 + (lot.d + 3) * i / 6;
                for (int[] q : new int[][]{{ax, wz0 - 2}, {ax, wz0 + lot.d + 1}, {wx0 - 2, az}, {wx0 + lot.w + 1, az}}) {
                    int g = Stamp.ground(level, q[0], q[1]);
                    if (level.getBlockState(p.set(q[0], g, q[1])).getFluidState().isEmpty()) around.add(g);
                }
            }
            if (around.size() >= 6) {
                java.util.Collections.sort(around);
                gy = around.get(around.size() / 2);
            } else {
                gy = Stamp.ground(level, wx0 + lot.w / 2, wz0 + lot.d / 2);
            }
            gy = Math.max(gy, level.getSeaLevel());
        }
        floor(site, index, gy);
        return gy;
    }

    // Земля под зданием по шаблону и вокруг него: участок ровняется до уровня здания, за краем за шесть блоков сходит к природной.
    // Зовётся один раз перед первой полосой шаблона.
    public static void settle(ServerLevel level, Site site, CityPlan plan, CityPlan.Lot lot, int gy, dev.cld.kingdoms.world.Nation nation, Stamp stamper, int height) {
        if (!Cfg.LEVEL_GROUND.get()) return;
        int wx0 = site.x + lot.x0, wz0 = site.z + lot.z0;
        BlockState fill = nation.base.defaultBlockState();
        BlockState soil = (nation == dev.cld.kingdoms.world.Nation.DESERT ? Blocks.SAND : Blocks.GRASS_BLOCK).defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = wx0 - 6; stamper != null && x <= wx0 + lot.w + 5; x++) {
            for (int z = wz0 - 6; z <= wz0 + lot.d + 5; z++) {
                int d = Math.max(Math.max(wx0 - x, x - (wx0 + lot.w - 1)), Math.max(wz0 - z, z - (wz0 + lot.d - 1)));
                if (d <= 0 || d > 6) continue;
                int kind = plan.kind(x - site.x, z - site.z);
                if (kind != CityPlan.NONE && kind != CityPlan.PATH) continue;
                int g = Stamp.ground(level, x, z);
                int target = (int) Math.round(gy + (g - gy) * (d - 1) / 6.0);
                // овраг у здания перекрываем только у самой стены
                if (g < gy - 6) {
                    if (d > 2) continue;
                    target = gy;
                }
                if (target == g) continue;
                stamper.shape(x, z, target);
                if (kind == CityPlan.PATH) level.setBlock(p.set(x, target, z), stamper.pathBlock(), 34);
            }
        }
        for (int x = wx0; x < wx0 + lot.w; x++) {
            for (int z = wz0; z < wz0 + lot.d; z++) {
                int g = Stamp.ground(level, x, z);
                if (!level.getBlockState(p.set(x, g, z)).getFluidState().isEmpty()) g--;
                if (g > gy) {
                    for (int y = gy + 1; y <= g; y++) level.setBlock(p.set(x, y, z), Blocks.AIR.defaultBlockState(), 34);
                    Stamp.clearAbove(level, x, gy + 1, z, height + 30);
                    level.setBlock(p.set(x, gy, z), soil, 34);
                } else if (g < gy) {
                    Stamp.clearAbove(level, x, g + 1, z, height + 30);
                    for (int y = Math.max(g + 1, gy - 40); y <= gy; y++) level.setBlock(p.set(x, y, z), y == gy ? soil : fill, 34);
                }
            }
        }
    }

    private static boolean placeLot(ServerLevel level, Realm realm, Site site, CityPlan plan, int index) {
        CityPlan.Lot lot = plan.lots.get(index);
        Kingdom k = realm.kingdomOf(site);
        Packs.Index idx = Packs.get(k.pack, level.registryAccess());
        Packs.Bp bp = lot.bp;
        if (idx != null) {
            Packs.Bp low = idx.sameAt(lot.bp, startLevel(lot.level));
            // уровень ниже берём, только если у схемы тот же размер
            if (low != null && low.sx() == bp.sx() && low.sz() == bp.sz()) bp = low;
        }
        int wx0 = site.x + lot.x0, wz0 = site.z + lot.z0;
        int cx = wx0 + lot.w / 2, cz = wz0 + lot.d / 2;
        int gc = Stamp.ground(level, cx, cz);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        if (index > 0 && !level.getBlockState(p.set(cx, gc, cz)).getFluidState().isEmpty()) {
            KingdomsMod.LOG.debug("{}: участок {} в воде, пропущен", site.name, index);
            return true;
        }
        // уровень пола по земле у входа: вход на одной высоте с улицей
        int fx = lot.front == 1 ? wx0 - 1 : lot.front == 3 ? wx0 + lot.w : cx;
        int fz = lot.front == 0 ? wz0 + lot.d : lot.front == 2 ? wz0 - 1 : cz;
        int gy = Stamp.ground(level, fx, fz);
        if (!level.getBlockState(p.set(fx, gy, fz)).getFluidState().isEmpty()) gy = gc;
        // Дом стоит вровень с землёй вокруг: берём срединную высоту по обходу участка, а не только у входа.
        // Иначе на пологом склоне три стороны дома оказывались на тумбе или в яме.
        List<Integer> around = new ArrayList<>();
        for (int i = 0; i <= 4; i++) {
            int ax = wx0 - 2 + (lot.w + 3) * i / 4, az = wz0 - 2 + (lot.d + 3) * i / 4;
            for (int[] q : new int[][]{{ax, wz0 - 2}, {ax, wz0 + lot.d + 1}, {wx0 - 2, az}, {wx0 + lot.w + 1, az}}) {
                int g = Stamp.ground(level, q[0], q[1]);
                if (level.getBlockState(p.set(q[0], g, q[1])).getFluidState().isEmpty()) around.add(g);
            }
        }
        if (around.size() >= 6) {
            java.util.Collections.sort(around);
            gy = around.get(around.size() / 2);
        }
        // участок роста на крутом склоне или у оврага не застраиваем: дом вставал на тумбу в два-три блока
        if (index >= plan.baseLots && around.size() >= 6 && around.get(around.size() - 1) - around.get(0) > 12 && !(LANDED.get(site.id) != null && LANDED.get(site.id) == index)) {
            KingdomsMod.LOG.info("{}: участок роста {} на склоне (перепад {}), пропущен", site.name, index, around.get(around.size() - 1) - around.get(0));
            // на столько домов меньше новых жителей
            if (realm.flags.getOrDefault("grow_skip|" + site.id + "|" + index, 0) == 0) realm.flags.put("grow_skip|" + site.id + "|" + index, 1);
            Stamp.unpath(level, site, plan, index, k.nation);
            return true;
        }
        // то же для любого участка за выровненной землёй города: на обрыве дом вставал на десятки блоков выше остальных
        Stamp shapedBy = STAMPS.get(site.id);
        boolean outside = shapedBy == null || !shapedBy.shaped(lot.cx(), lot.cz());
        if (index > 0 && index < plan.baseLots && outside && around.size() >= 6 && around.get(around.size() - 1) - around.get(0) > STEEP && !(LANDED.get(site.id) != null && LANDED.get(site.id) == index)) {
            KingdomsMod.LOG.info("{}: участок {} на обрыве (перепад {}), пропущен", site.name, index, around.get(around.size() - 1) - around.get(0));
            Stamp.unpath(level, site, plan, index, k.nation);
            return true;
        }
        // внутри выровненной земли уровень дома задан общим профилем: земля вокруг уже подведена к нему
        Stamp graded = STAMPS.get(site.id);
        if (graded != null && Cfg.LEVEL_GROUND.get() && graded.shaped(lot.cx(), lot.cz())) gy = Math.max(graded.grade().lotY(index), level.getSeaLevel());
        // предел подсыпки только там, где общего профиля нет: над ямой или расщелиной дом иначе садился на несколько этажей ниже улицы
        int limit = Cfg.LEVEL_MAX.get();
        boolean byGrade = graded != null && Cfg.LEVEL_GROUND.get() && graded.shaped(lot.cx(), lot.cz());
        if (!byGrade && Math.abs(gy - gc) > limit) gy = gc + Integer.signum(gy - gc) * limit;
        floor(site, index, gy);
        int bottom = gy - bp.ground() + 1;
        boolean levelGround = Cfg.LEVEL_GROUND.get();
        BlockState fill = k.nation.base.defaultBlockState();
        BlockState soil = (k.nation == dev.cld.kingdoms.world.Nation.DESERT ? Blocks.SAND : Blocks.GRASS_BLOCK).defaultBlockState();
        Integer landed = LANDED.get(site.id);
        boolean prepared = landed != null && landed == index;
        Stamp stamper = STAMPS.get(site.id);
        // вокруг участка земля сходит к природной за шесть блоков: дом не стоит на отдельной тумбе
        for (int x = wx0 - 6; !prepared && levelGround && stamper != null && x <= wx0 + lot.w + 5; x++) {
            for (int z = wz0 - 6; z <= wz0 + lot.d + 5; z++) {
                int d = Math.max(Math.max(wx0 - x, x - (wx0 + lot.w - 1)), Math.max(wz0 - z, z - (wz0 + lot.d - 1)));
                if (d <= 0) continue;
                int kind = plan.kind(x - site.x, z - site.z);
                if (kind != CityPlan.NONE && kind != CityPlan.PATH) continue;
                int g = Stamp.ground(level, x, z);
                if (d > 6) continue;
                int target = (int) Math.round(gy + (g - gy) * (d - 1) / 6.0);
                // овраг или вход в пещеру у дома: у самой стены перекрываем, дальше не трогаем. Иначе подсыпка висит полками над провалом
                if (g < gy - 6) {
                    if (d > 2) continue;
                    target = gy;
                }
                if (target == g) continue;
                stamper.shape(x, z, target);
                if (kind == CityPlan.PATH) {
                    level.setBlock(p.set(x, target, z), stamper.pathBlock(), 34);
                    // снег, который вернула подсыпка, с дорожки убираем: под ним её не видно
                    if (level.getBlockState(p.set(x, target + 1, z)).is(Blocks.SNOW)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 34);
                }
            }
        }
        for (int x = wx0; !prepared && x < wx0 + lot.w; x++) {
            for (int z = wz0; z < wz0 + lot.d; z++) {
                boolean rim = false;
                int g = Stamp.ground(level, x, z);
                // пустоты под домом закладываем
                for (int y = Math.min(g, gy) - 1; levelGround && y >= gy - 8; y--) {
                    BlockState below = level.getBlockState(p.set(x, y, z));
                    if (below.isAir() || !below.getFluidState().isEmpty() || below.canBeReplaced()) level.setBlock(p, fill, 34);
                }
                if (g > gy) {
                    if (levelGround || !rim) {
                        for (int y = gy + 1; y <= g; y++) level.setBlock(p.set(x, y, z), Blocks.AIR.defaultBlockState(), 34);
                    }
                    Stamp.clearAbove(level, x, gy + 1, z, bp.sy() + 30);
                } else {
                    Stamp.clearAbove(level, x, g + 1, z, bp.sy() + 30);
                    if (levelGround) {
                        int from = Math.max(g + 1, gy - 40);
                        for (int y = from; y <= gy; y++) level.setBlock(p.set(x, y, z), y == gy && rim ? soil : fill, 34);
                    }
                }
            }
        }
        if (!prepared) {
            LANDED.put(site.id, index);
            return false;
        }
        LANDED.remove(site.id);
        IColony colony = null;
        if (index == 0) {
            // блок ратуши стоит не в углу схемы, поэтому колонию создаём по его месту
            BlockPos off = Colonies.primaryOffset(level, k.pack, bp, lot.rot);
            if (off == null) {
                throw new IllegalStateException("схема ратуши " + bp.path() + " не читается");
            }
            BlockPos hall = new BlockPos(wx0, bottom, wz0).offset(off);
            site.reign = 0;
            colony = Colonies.create(level, hall, site, Names.ruler(k.nation, site.seed), k.pack);
            if (colony == null) {
                throw new IllegalStateException("MineColonies не создал колонию");
            }
            site.colonyId = colony.getID();
            dev.cld.kingdoms.world.Realms.refresh(level.getServer());
            site.y = hall.getY();
            site.state = Site.FOUNDED;
            Colonies.permissions(colony);
            Colonies.settings(colony);
            KingdomsMod.LOG.info("Колония {} для {} ({})", colony.getID(), site.name, site.type.key);
        } else {
            colony = Colonies.byId(level, site.colonyId);
        }
        if (colony == null) return true;
        Colonies.Placed placed = Colonies.place(level, colony, k.pack, bp, lot.rot, new BlockPos(wx0, bottom, wz0));
        if (placed == null) KingdomsMod.LOG.warn("{}: постройка {} не поставлена", site.name, bp.path());
        return true;
    }
}
