package dev.cld.kingdoms.world;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

// Запускает составление плана в новом мире и держит быстрые списки для миксинов.
public final class Realms {
    private Realms() {}

    // свои потоки для долгих расчётов. В общем пуле нельзя: tcw считает реки континента параллельным потоком,
    // и рабочий общего пула, пока ждёт его, берёт чужую задачу, которой нужен тот же континент, и встаёт навсегда
    public static final java.util.concurrent.ExecutorService WORK = java.util.concurrent.Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "cld-kingdoms-plan");
        t.setDaemon(true);
        // расчёт плана долгий, игре он не должен мешать и греть машину
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private static volatile boolean planning;
    // колонии поселений NPC: по номеру колонии
    private static volatile Set<Integer> npcColonies = Set.of();

    public static boolean planning() { return planning; }

    public static boolean isNpcColony(int id) {
        if (npcColonies.contains(id)) return true;
        // до первого refresh список пуст, а War 'n Taxes уже чистит права при старте сервера
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null || !server.isSameThread()) return false;
        for (Site s : Realm.get(server).sites) if (s.colonyId == id) return true;
        return false;
    }

    public static void refresh(MinecraftServer server) {
        Realm realm = Realm.get(server);
        Set<Integer> ids = new HashSet<>();
        for (Site s : realm.sites) {
            if (s.colonyId < 0) continue;
            ids.add(s.colonyId);
            // права чужаков зависят от настроек, поэтому выставляются заново при каждом обновлении
            var colony = dev.cld.kingdoms.city.Colonies.byId(server.overworld(), s.colonyId);
            if (colony != null && dev.cld.kingdoms.city.Colonies.isNpcOwner(colony, s)) dev.cld.kingdoms.city.Colonies.permissions(colony);
        }
        npcColonies = Set.copyOf(ids);
        if (Cfg.BLOCK_STRUCTURES.get()) Blocked.set(server.overworld().getChunkSource().getGeneratorState(), realm);
        else Blocked.clear();
        dev.cld.kingdoms.net.Net.syncAll(server);
    }

    public static void onStart(MinecraftServer server) {
        Realm realm = Realm.get(server);
        if (!realm.planned) {
            if (!Cfg.ENABLED.get()) {
                refresh(server);
                return;
            }
            // города только в новых мирах: в старом мире плана не будет, пока админ не попросит
            // мир, где план начали и не досчитали (игру закрыли раньше), старым не считается
            if (server.overworld().getGameTime() > 12000L && !realm.planBegun) {
                realm.planned = true;
                realm.oldWorld = true;
                realm.setDirty();
                KingdomsMod.LOG.info("Мир старый, королевства в нём не появятся. Команда /kingdoms plan создаст их по желанию.");
            } else {
                plan(server, false);
            }
        }
        refresh(server);
        planRoads(server);
        planMonuments(server);
    }

    public static boolean plan(MinecraftServer server, boolean force) {
        if (planning) return false;
        ServerLevel level = server.overworld();
        Realm realm = Realm.get(level);
        if (!realm.sites.isEmpty() && !force) return false;
        for (Site s : realm.sites) if (s.colonyId >= 0) return false;
        planning = true;
        Planner.cancel = false;
        realm.planBegun = true;
        realm.setDirty();
        Planner planner;
        try {
            planner = new Planner(level, level.getSeed());
        } catch (Throwable e) {
            planning = false;
            KingdomsMod.LOG.error("План королевств не начат", e);
            return false;
        }
        long t0 = System.currentTimeMillis();
        long seed = level.getSeed();
        java.nio.file.Path draft = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("data").resolve("cld_kingdoms_plan.bin");
        KingdomsMod.LOG.info("План королевств: расчёт начат");
        CompletableFuture.runAsync(() -> {
            KingdomsMod.LOG.info("План королевств: поток расчёта работает");
            planner.load(draft, seed);
            try {
                planner.run();
            } catch (java.util.concurrent.CancellationException e) {
                // игру закрыли раньше конца расчёта: посчитанное на диск, в следующий заход продолжим с него
                planner.save(draft, seed);
                throw e;
            }
            try {
                java.nio.file.Files.deleteIfExists(draft);
            } catch (java.io.IOException e) {
                // черновик больше не нужен, а мешать он не будет
            }
        }, WORK).whenComplete((v, err) -> server.execute(() -> {
            planning = false;
            if (Planner.cancel) {
                KingdomsMod.LOG.info("План королевств прерван: мир закрывается");
                return;
            }
            if (err != null) {
                KingdomsMod.LOG.error("План королевств не составлен", err);
                return;
            }
            realm.kingdoms.clear();
            realm.sites.clear();
            realm.kingdoms.addAll(planner.kingdoms);
            realm.sites.addAll(planner.sites);
            realm.roads.clear();
            realm.roadKingdom.clear();
            realm.roadDone.clear();
            realm.roads.addAll(planner.roads);
            realm.roadsPlanned = true;
            realm.roadKingdom.addAll(planner.roadKingdom);
            Roads.reindex(level, realm);
            KingdomsMod.LOG.info("Дороги между поселениями: {}, не проложено {}", planner.roads.size(), planner.roadFails);
            realm.monuments.clear();
            realm.monuments.addAll(planner.monuments);
            realm.monumentsPlanned = true;
            logMonuments(realm);
            realm.planned = true;
            realm.oldWorld = false;
            realm.spawnX = planner.spawnX();
            realm.spawnZ = planner.spawnZ();
            realm.setDirty();
            refresh(server);
            KingdomsMod.LOG.info("План королевств: держав {}, поселений {}, за {} мс (высот {}, биомов {})",
                    realm.kingdoms.size(), realm.sites.size(), System.currentTimeMillis() - t0, planner.heightCalls, planner.biomeCalls);
            // игрок ждал: скажем в чат, что команды уже работают
            server.getPlayerList().broadcastSystemMessage(net.minecraft.network.chat.Component.translatable(
                    "cld_kingdoms.cmd.plan_ready", realm.kingdoms.size(), realm.sites.size()), false);
            for (Kingdom k : realm.kingdoms) {
                Site c = realm.site(k.capital);
                KingdomsMod.LOG.info("  {} ({}, набор {}): столица {} в {} {}", k.name, k.nation.key, k.pack, c.name, c.x, c.z);
            }
        }));
        return true;
    }

    // мир с планом без дорог: считаем маршруты в фоне, поселения при этом не меняются
    private static void planRoads(MinecraftServer server) {
        ServerLevel level = server.overworld();
        Realm realm = Realm.get(level);
        if (planning || realm.roadsPlanned || realm.sites.isEmpty() || !dev.cld.kingdoms.Cfg.HIGHWAYS.get()) return;
        planning = true;
        Planner.cancel = false;
        Planner planner = new Planner(level, level.getSeed());
        List<Kingdom> ks = new ArrayList<>(realm.kingdoms);
        List<Site> ss = new ArrayList<>(realm.sites);
        CompletableFuture.runAsync(() -> planner.roadsFor(ks, ss), WORK).whenComplete((v, err) -> server.execute(() -> {
            planning = false;
            if (Planner.cancel) return;
            if (err != null) {
                KingdomsMod.LOG.error("Дороги не проложены", err);
                return;
            }
            realm.roads.addAll(planner.roads);
            realm.roadKingdom.addAll(planner.roadKingdom);
            realm.roadsPlanned = true;
            realm.setDirty();
            Roads.reindex(level, realm);
            KingdomsMod.LOG.info("Дороги между поселениями: {}, не проложено {}", planner.roads.size(), planner.roadFails);
            planMonuments(server);
        }));
    }

    private static void logMonuments(Realm realm) {
        KingdomsMod.LOG.info("Памятники: {}", realm.monuments.size());
        for (Monument m : realm.monuments) {
            Kingdom k = realm.kingdom(m.kingdom);
            KingdomsMod.LOG.info("  {}{} у державы {}: {} {}", m.kind, m.cave ? " (пещера)" : m.ruin ? " (руины)" : "", k == null ? "?" : k.name, m.x, m.z);
        }
    }

    // мир с планом без памятников: места считаем в фоне, поселения при этом не меняются
    public static void planMonuments(MinecraftServer server) {
        ServerLevel level = server.overworld();
        Realm realm = Realm.get(level);
        if (planning || realm.monumentsPlanned || realm.sites.isEmpty() || !dev.cld.kingdoms.Cfg.MONUMENTS.get()) return;
        planning = true;
        Planner.cancel = false;
        Planner planner = new Planner(level, level.getSeed() ^ 0x6D6F6E756DL);
        List<Kingdom> ks = new ArrayList<>(realm.kingdoms);
        List<Site> ss = new ArrayList<>(realm.sites);
        CompletableFuture.runAsync(() -> planner.monumentsFor(ks, ss), WORK).whenComplete((v, err) -> server.execute(() -> {
            planning = false;
            if (Planner.cancel) return;
            if (err != null) {
                KingdomsMod.LOG.error("Места памятников не посчитаны", err);
                return;
            }
            realm.monuments.addAll(planner.monuments);
            realm.monumentsPlanned = true;
            realm.setDirty();
            logMonuments(realm);
            dev.cld.kingdoms.net.Net.syncMap(server);
        }));
    }

    public static void onStop() {
        planning = false;
        npcColonies = Set.of();
        Blocked.clear();
    }
}
