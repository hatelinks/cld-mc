package dev.cld.kingdoms;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import dev.cld.kingdoms.city.CityBuilder;
import dev.cld.kingdoms.city.CityLife;
import dev.cld.kingdoms.city.CityPlan;
import dev.cld.kingdoms.city.Colonies;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Names;
import dev.cld.kingdoms.world.Nation;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Realms;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

// Команды: /kingdoms (список, поиск, сведения, для админа телепорт, постановка и стройка) и /locate tcw city.
public final class Commands {
    private Commands() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        LiteralArgumentBuilder<CommandSourceStack> root = literal("kingdoms").executes(Commands::help)
                .then(literal("help").executes(Commands::help))
                .then(literal("list").executes(Commands::list))
                .then(literal("monuments").requires(s -> s.hasPermission(2)).executes(Commands::monuments)
                        // для проверок: запись памятника в плане там, где стоит игрок
                        .then(literal("add").then(argument("kind", StringArgumentType.word())
                                .suggests((c, b) -> {
                                    for (dev.cld.kingdoms.world.Monument.Kind k : dev.cld.kingdoms.world.Monument.KINDS) b.suggest(k.key());
                                    return b.buildFuture();
                                })
                                .executes(c -> monumentAdd(c, "whole"))
                                .then(literal("ruin").executes(c -> monumentAdd(c, "ruin")))
                                .then(literal("cave").executes(c -> monumentAdd(c, "cave"))))))
                .then(literal("here").executes(Commands::here))
                .then(literal("pay").executes(Commands::pay))
                .then(literal("debt").executes(Commands::debt))
                // поиск: вид и народ в любом порядке, оба можно не писать
                .then(literal("locate").executes(c -> locate(c, null, null))
                        .then(argument("what", StringArgumentType.word()).suggests(Commands::typesAndNations)
                                .executes(c -> locate(c, StringArgumentType.getString(c, "what"), null))
                                .then(argument("nation", StringArgumentType.word()).suggests(Commands::typesAndNations)
                                        .executes(c -> locate(c, StringArgumentType.getString(c, "what"), StringArgumentType.getString(c, "nation"))))))
                .then(literal("tp").requires(s -> s.hasPermission(2))
                        .then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(Commands::tp)))
                .then(literal("build").requires(s -> s.hasPermission(2))
                        .then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(Commands::build)))
                .then(literal("plan").requires(s -> s.hasPermission(2)).executes(Commands::plan))
                .then(literal("debug").requires(s -> s.hasPermission(2))
                        .then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(Commands::debug)))
                // дороги поселения: точки маршрута, чтобы пройти или пролететь вдоль
                .then(literal("roads").requires(s -> s.hasPermission(2))
                        .then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(Commands::roads)))
                // журнал текстом: задания, отношение, ранги (то же, что окно на клавише N)
                .then(literal("journal").executes(Commands::journal))
                // король берёт игрока в свиту или отпускает
                .then(literal("retinue").then(argument("player", net.minecraft.commands.arguments.EntityArgument.player()).executes(c -> {
                    c.getSource().sendSuccess(() -> { try { return dev.cld.kingdoms.war.Players.retinue(c.getSource().getPlayerOrException(), net.minecraft.commands.arguments.EntityArgument.getPlayer(c, "player")); } catch (Exception e) { return Component.literal("?"); } }, false);
                    return 1;
                })))
                // побратимы: общий счёт дел на пути к трону
                .then(literal("band").then(argument("player", net.minecraft.commands.arguments.EntityArgument.player()).executes(c -> {
                    c.getSource().sendSuccess(() -> { try { return dev.cld.kingdoms.war.Players.band(c.getSource().getPlayerOrException(), net.minecraft.commands.arguments.EntityArgument.getPlayer(c, "player")); } catch (Exception e) { return Component.literal("?"); } }, false);
                    return 1;
                })))
                // своя колония становится королевством
                .then(literal("proclaim").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    c.getSource().sendSuccess(() -> dev.cld.kingdoms.war.Players.proclaim(p), false);
                    return 1;
                }))
                // отношение поселения к игроку: для проверок и для админа
                .then(literal("rep").requires(s -> s.hasPermission(2))
                        .then(argument("delta", com.mojang.brigadier.arguments.IntegerArgumentType.integer(-2000, 2000))
                                .then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(Commands::rep))))
                // админу: сюжет игрока начинается заново во всех державах (ответ 137)
                .then(literal("storyreset").requires(s -> s.hasPermission(2)).executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Realm realm = Realm.get(c.getSource().getServer());
                    String pre = p.getUUID() + "|st";
                    int n = 0;
                    for (String key : new java.util.ArrayList<>(realm.flags.keySet())) {
                        if (!key.startsWith(pre)) continue;
                        realm.flags.remove(key);
                        n++;
                    }
                    realm.quests.removeIf(q -> q.story > 0 && p.getUUID().equals(q.player));
                    realm.setDirty();
                    dev.cld.kingdoms.quest.Quests.sync(p);
                    int cleared = n;
                    c.getSource().sendSuccess(() -> tr("cmd.storyreset", cleared), true);
                    return 1;
                }))
                // для проверок: поставить ранг в державе поселения и счёт заданий под следующий ранг
                .then(literal("setrank").requires(s -> s.hasPermission(2))
                        .then(argument("rank", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 7))
                                .then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(Commands::setrank))))
                // для проверок: день жизни держав и война державы поселения с ближайшей соседкой
                .then(literal("sim").requires(s -> s.hasPermission(2))
                        .then(literal("day").executes(c -> {
                            Realm realm = Realm.get(c.getSource().getServer());
                            dev.cld.kingdoms.war.Sim.debugDay(c.getSource().getServer(), realm);
                            for (var k : realm.kingdoms) c.getSource().sendSuccess(() -> Component.literal(k.name + ": treasury " + k.treasury + ", tax " + k.tax), false);
                            c.getSource().sendSuccess(() -> Component.literal("wars " + realm.wars.size() + ", day " + realm.simDay), false);
                            return 1;
                        }))
                        .then(literal("poor").executes(c -> {
                            // проверка упадка: включить или снять у державы поселения, где стоит игрок
                            Realm realm = Realm.get(c.getSource().getServer());
                            ServerPlayer sp = c.getSource().getPlayerOrException();
                            Site here = realm.at(sp.getX(), sp.getZ());
                            dev.cld.kingdoms.world.Kingdom k = here == null ? null : realm.kingdom(here.kingdom);
                            if (k == null) {
                                c.getSource().sendFailure(Component.literal("no settlement here"));
                                return 0;
                            }
                            boolean on = !dev.cld.kingdoms.city.Decay.on(realm, here);
                            dev.cld.kingdoms.war.Prosper.set(c.getSource().getServer(), realm, k, realm.simDay, on);
                            int n = dev.cld.kingdoms.city.Decay.count(c.getSource().getServer().overworld(), here);
                            c.getSource().sendSuccess(() -> Component.literal("decay " + (on ? "on" : "off") + " in " + k.name + ", weeds here " + n), false);
                            return 1;
                        }))
                        .then(literal("fealty").executes(c -> {
                            // проверка империи: держава поселения, где стоит игрок, присягает его короне
                            Realm realm = Realm.get(c.getSource().getServer());
                            ServerPlayer sp = c.getSource().getPlayerOrException();
                            Site here = realm.at(sp.getX(), sp.getZ());
                            String out = dev.cld.kingdoms.war.Empire.force(realm, sp, here == null ? null : realm.kingdom(here.kingdom));
                            c.getSource().sendSuccess(() -> Component.literal(out), false);
                            return 1;
                        }))
                        .then(literal("cons").executes(c -> {
                            // проверка заговора: начать у державы игрока, второй вызов сразу удар
                            Realm realm = Realm.get(c.getSource().getServer());
                            ServerPlayer sp = c.getSource().getPlayerOrException();
                            Site here = realm.at(sp.getX(), sp.getZ());
                            for (dev.cld.kingdoms.world.Kingdom k : realm.kingdoms) {
                                if (!sp.getUUID().equals(k.player) || (here != null && here.kingdom != k.id)) continue;
                                if (dev.cld.kingdoms.war.Plot.start(realm, k, realm.simDay)) c.getSource().sendSuccess(() -> Component.literal("plot started in " + k.name), false);
                                else {
                                    dev.cld.kingdoms.war.Plot.strike(c.getSource().getServer(), realm, k);
                                    c.getSource().sendSuccess(() -> Component.literal("plot strikes in " + k.name + ", treasury " + k.treasury), false);
                                }
                                return 1;
                            }
                            c.getSource().sendFailure(Component.literal("not a king"));
                            return 0;
                        }))
                        .then(literal("tension").executes(c -> {
                            Realm realm = Realm.get(c.getSource().getServer());
                            for (var a : realm.kingdoms) for (var b : realm.kingdoms) {
                                if (a == b || a.gone || b.gone) continue;
                                var parts = dev.cld.kingdoms.war.Tension.parts(realm, a, b, realm.simDay);
                                if (parts.isEmpty()) continue;
                                StringBuilder sb = new StringBuilder(a.name + " > " + b.name + ": " + dev.cld.kingdoms.war.Tension.chance(parts) + "%");
                                for (var part : parts) sb.append(" ").append(part.key()).append(part.pct() > 0 ? "+" : "").append(part.pct());
                                String line = sb.toString();
                                c.getSource().sendSuccess(() -> Component.literal(line), false);
                            }
                            c.getSource().sendSuccess(() -> Component.literal("day " + realm.simDay + (dev.cld.kingdoms.war.Tension.winter(realm.simDay) ? ", winter" : "") + ", wars " + realm.wars.size()), false);
                            return 1;
                        }))
                        .then(literal("leaves").then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(c -> {
                            // листва без ствола в 7 блоках: висящие куски крон после вырубки
                            Site s = site(c);
                            if (s == null) return 0;
                            net.minecraft.server.level.ServerLevel level = c.getSource().getLevel();
                            int r = (int) s.radius + 40, bad = 0, all = 0;
                            java.util.Set<Long> logs = new java.util.HashSet<>(), leaves = new java.util.HashSet<>();
                            java.util.Map<Long, Integer> tops = new java.util.HashMap<>();
                            net.minecraft.core.BlockPos.MutableBlockPos p = new net.minecraft.core.BlockPos.MutableBlockPos();
                            for (int x = s.x - r; x <= s.x + r; x++) for (int z = s.z - r; z <= s.z + r; z++) {
                                if (!dev.cld.kingdoms.world.Chunks.ready(level, x >> 4, z >> 4)) continue;
                                int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
                                boolean roof = false;
                                for (int y = top; y > top - 110; y--) {
                                    var st = level.getBlockState(p.set(x, y, z));
                                    long key = ((long) x << 32) ^ (z & 0xFFFFFFFFL);
                                    // кусок ствола в воздухе не дерево, листва под крышей не крона
                                    if (st.is(net.minecraft.tags.BlockTags.LOGS)) {
                                        if (dev.cld.kingdoms.city.Stamp.grounded(level, x, y, z)) logs.add(key);
                                    } else if (roof) continue;
                                    else if (st.blocksMotion() && !st.is(net.minecraft.tags.BlockTags.LEAVES)) roof = true;
                                    else if (st.is(net.minecraft.tags.BlockTags.LEAVES) && !(st.hasProperty(net.minecraft.world.level.block.LeavesBlock.PERSISTENT) && st.getValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT))) {
                                        leaves.add(key);
                                        tops.merge(key, y, Math::max);
                                    }
                                }
                            }
                            String first = "";
                            int[] band = new int[3];
                            int high = 0;
                            StringBuilder highAt = new StringBuilder();
                            for (long key : leaves) {
                                int x = (int) (key >> 32), z = (int) key;
                                all++;
                                boolean near = false;
                                for (int dx = -7; dx <= 7 && !near; dx++) for (int dz = -7; dz <= 7 && !near; dz++) near = logs.contains(((long) (x + dx) << 32) ^ ((z + dz) & 0xFFFFFFFFL));
                                if (!near) {
                                    bad++;
                                    double far = s.dist(x, z);
                                    band[far < s.radius * 0.5 ? 0 : far < s.radius ? 1 : 2]++;
                                    if (first.isEmpty()) first = " first " + x + " " + z;
                                    // живая изгородь у земли не в счёт: висящий комок это листва выше четырёх блоков над землёй
                                    int up = tops.get(key) - dev.cld.kingdoms.city.Stamp.ground(level, x, z);
                                    if (up > 4) {
                                        high++;
                                        if (high == 1) highAt.append(" trunk ").append(dev.cld.kingdoms.city.Stamp.trunkNear(level, x, z));
                                        if (high <= 6) highAt.append(' ').append(x).append(',').append(tops.get(key)).append(',').append(z).append('+').append(up);
                                    }
                                }
                            }
                            String line = "leaves columns " + all + ", without trunk " + bad + " (inner " + band[0] + ", mid " + band[1] + ", outside " + band[2] + ")" + first + ", hanging " + high + highAt;
                            c.getSource().sendSuccess(() -> Component.literal(line), false);
                            return 1;
                        })))
                        .then(literal("story").executes(c -> {
                            // хроника ближайшей державы: где игрок сейчас
                            ServerPlayer sp = c.getSource().getPlayerOrException();
                            Realm realm = Realm.get(sp.server);
                            Site near = null;
                            for (Site s : realm.sites) if (s.kingdom >= 0 && (near == null || s.dist(sp.getX(), sp.getZ()) < near.dist(sp.getX(), sp.getZ()))) near = s;
                            Kingdom k = near == null ? null : realm.kingdomOf(near);
                            String line = k == null ? "story: no kingdom" : dev.cld.kingdoms.story.Story.where(realm, sp, k);
                            c.getSource().sendSuccess(() -> Component.literal(line), false);
                            return 1;
                        }).then(argument("chapter", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 11)).executes(c -> {
                            ServerPlayer sp = c.getSource().getPlayerOrException();
                            Realm realm = Realm.get(sp.server);
                            Site near = null;
                            for (Site s : realm.sites) if (s.kingdom >= 0 && (near == null || s.dist(sp.getX(), sp.getZ()) < near.dist(sp.getX(), sp.getZ()))) near = s;
                            Kingdom k = near == null ? null : realm.kingdomOf(near);
                            String line = k == null ? "story: no kingdom" : dev.cld.kingdoms.story.Story.debug(realm, sp, k, com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "chapter") - 1);
                            c.getSource().sendSuccess(() -> Component.literal(line), false);
                            return 1;
                        })))
                        .then(literal("wonder").executes(c -> {
                            // памятники: смотритель, клад и нечисть у ближайшего построенного
                            net.minecraft.server.level.ServerLevel level = c.getSource().getLevel();
                            String line = dev.cld.kingdoms.city.Wonders.report(level, Realm.get(level.getServer()), c.getSource().getPlayerOrException());
                            c.getSource().sendSuccess(() -> Component.literal(line), false);
                            return 1;
                        }).then(argument("kind", StringArgumentType.word()).executes(c -> {
                            // особый предмет памятника в руки
                            net.minecraft.world.item.ItemStack st = dev.cld.kingdoms.city.Wonders.relic(StringArgumentType.getString(c, "kind"));
                            if (!st.isEmpty()) c.getSource().getPlayerOrException().getInventory().add(st);
                            c.getSource().sendSuccess(() -> Component.literal("wonder relic " + (st.isEmpty() ? "нет такого памятника" : "выдан")), false);
                            return 1;
                        })))
                        .then(literal("way").executes(c -> {
                            // места у дорог: сколько их в плане и что с ближайшим
                            net.minecraft.server.level.ServerLevel level = c.getSource().getLevel();
                            net.minecraft.world.phys.Vec3 at = c.getSource().getPosition();
                            String line = dev.cld.kingdoms.quest.Wayside.report(level, Realm.get(level.getServer()), at.x, at.z);
                            c.getSource().sendSuccess(() -> Component.literal(line), false);
                            return 1;
                        }).then(literal("bridge").executes(c -> {
                            // ближайшие переправы дорог: мост и паром
                            net.minecraft.server.level.ServerLevel level = c.getSource().getLevel();
                            net.minecraft.world.phys.Vec3 at = c.getSource().getPosition();
                            Realm realm = Realm.get(level.getServer());
                            int max = dev.cld.kingdoms.Cfg.BRIDGE_MAX.get();
                            int[] b = dev.cld.kingdoms.world.Roads.findSpan(level, realm, at.x, at.z, 5, max, 3000), f = dev.cld.kingdoms.world.Roads.findSpan(level, realm, at.x, at.z, max + 1, 100000, 6000);
                            String line = "crossings: bridge " + (b == null ? "none" : "at " + b[0] + " " + b[1] + " length " + b[2]) + "; ferry " + (f == null ? "none" : "at bank " + f[3] + " " + f[4] + " length " + f[2]) + "; piers known " + dev.cld.kingdoms.world.Roads.ferries(realm).size();
                            c.getSource().sendSuccess(() -> Component.literal(line), false);
                            return 1;
                        })).then(literal("repave").executes(c -> {
                            // уложить дорогу заново вокруг: мост вместо старого настила в уже пройденных чанках
                            net.minecraft.server.level.ServerLevel level = c.getSource().getLevel();
                            net.minecraft.world.phys.Vec3 at = c.getSource().getPosition();
                            int n = dev.cld.kingdoms.world.Roads.repave(level, Realm.get(level.getServer()), (int) at.x, (int) at.z, 6);
                            c.getSource().sendSuccess(() -> Component.literal("repave: road chunks queued " + n), false);
                            return 1;
                        })).then(literal("pray").executes(c -> {
                            net.minecraft.server.level.ServerLevel level = c.getSource().getLevel();
                            String line = dev.cld.kingdoms.quest.Wayside.prayNow(level, Realm.get(level.getServer()), c.getSource().getPlayerOrException());
                            c.getSource().sendSuccess(() -> Component.literal(line), false);
                            return 1;
                        })).then(argument("kind", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 7)).executes(c -> {
                            // ближайшее место вида: 0 столб, 1 святилище, 2 застава, 3 трактир, 4 хутор, 5 мельница, 6 лесопилка
                            net.minecraft.server.level.ServerLevel level = c.getSource().getLevel();
                            net.minecraft.world.phys.Vec3 at = c.getSource().getPosition();
                            String line = dev.cld.kingdoms.quest.Wayside.find(Realm.get(level.getServer()), at.x, at.z, com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "kind"));
                            c.getSource().sendSuccess(() -> Component.literal(line), false);
                            return 1;
                        })))
                        .then(literal("grave").then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(c -> {
                            // записать на погост поселения безымянного героя и обновить таблички
                            Site s = site(c);
                            if (s == null) return 0;
                            net.minecraft.server.level.ServerLevel level = c.getSource().getLevel();
                            Realm realm = Realm.get(level.getServer());
                            dev.cld.kingdoms.city.Graves.bury(level, realm, s, "Капитан Проверка Табличкин");
                            var lot = dev.cld.kingdoms.city.Graves.lot(s);
                            int shown = lot == null ? -1 : dev.cld.kingdoms.city.Graves.write(level, s, lot);
                            int all = dev.cld.kingdoms.city.Graves.count(level, s);
                            c.getSource().sendSuccess(() -> Component.literal("grave: buried " + all + ", signs with names " + shown + (lot == null ? " (no graveyard built)" : " at " + (s.x + lot.cx()) + " " + (s.z + lot.cz()))), false);
                            return 1;
                        })))
                        .then(literal("inn").then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(c -> {
                            // где таверна и что стоит вокруг места трактирщика
                            Site s = site(c);
                            if (s == null) return 0;
                            net.minecraft.server.level.ServerLevel level = c.getSource().getLevel();
                            var lot = dev.cld.kingdoms.trade.Inn.lot(s);
                            if (lot == null) {
                                c.getSource().sendSuccess(() -> Component.literal("inn: no tavern built"), false);
                                return 0;
                            }
                            net.minecraft.core.BlockPos b = dev.cld.kingdoms.trade.Inn.bar(level, s, lot);
                            StringBuilder sb = new StringBuilder("inn: bar " + b.getX() + " " + b.getY() + " " + b.getZ() + " rot " + lot.rot + " below " + level.getBlockState(b.below()).getBlock().getName().getString());
                            for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.Plane.HORIZONTAL) sb.append(" ").append(dir.getName()).append("=").append(level.getBlockState(b.relative(dir)).getBlock().getName().getString());
                            c.getSource().sendSuccess(() -> Component.literal(sb.toString()), false);
                            return 1;
                        })))
                        .then(literal("sweep").then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(c -> {
                            // убрать листву без ствола в уже построенном поселении
                            Site s = site(c);
                            if (s == null) return 0;
                            net.minecraft.server.level.ServerLevel level = c.getSource().getLevel();
                            int r = ((int) s.radius + 40) >> 4, gone = 0;
                            java.util.Map<Long, Boolean> logs = new java.util.HashMap<>();
                            for (int cx = (s.x >> 4) - r; cx <= (s.x >> 4) + r; cx++) for (int cz = (s.z >> 4) - r; cz <= (s.z >> 4) + r; cz++) {
                                if (dev.cld.kingdoms.world.Chunks.ready(level, cx, cz)) gone += dev.cld.kingdoms.city.Stamp.sweepLeaves(level, new net.minecraft.world.level.ChunkPos(cx, cz), logs);
                            }
                            int n = gone;
                            c.getSource().sendSuccess(() -> Component.literal("sweep: leaves removed " + n), false);
                            return 1;
                        })))
                        .then(literal("levels").then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(c -> {
                            // посадка построек: уровень под домом против земли у его стен и в пяти блоках
                            Site s = site(c);
                            if (s == null) return 0;
                            net.minecraft.server.level.ServerLevel level = c.getSource().getLevel();
                            CityPlan plan = CityBuilder.planIfReady(s.id);
                            if (plan == null) return 0;
                            net.minecraft.core.BlockPos.MutableBlockPos p = new net.minecraft.core.BlockPos.MutableBlockPos();
                            int seen = 0, bad = 0;
                            StringBuilder out = new StringBuilder();
                            for (int i = 0; i < plan.lots.size(); i++) {
                                Integer gy = CityBuilder.FLOORS.get(((long) s.id << 16) | i);
                                if (gy == null) continue;
                                seen++;
                                CityPlan.Lot l = plan.lots.get(i);
                                int x0 = s.x + l.x0, z0 = s.z + l.z0;
                                int[] med = new int[2], low = new int[2], high = new int[2];
                                for (int ring = 0; ring < 2; ring++) {
                                    int far = ring == 0 ? 2 : 6;
                                    java.util.List<Integer> hs = new java.util.ArrayList<>();
                                    for (int t = 0; t <= 6; t++) {
                                        int ax = x0 - far + (l.w - 1 + far * 2) * t / 6, az = z0 - far + (l.d - 1 + far * 2) * t / 6;
                                        for (int[] q : new int[][]{{ax, z0 - far}, {ax, z0 + l.d - 1 + far}, {x0 - far, az}, {x0 + l.w - 1 + far, az}}) {
                                            int g = dev.cld.kingdoms.city.Stamp.ground(level, q[0], q[1]);
                                            if (level.getBlockState(p.set(q[0], g, q[1])).getFluidState().isEmpty()) hs.add(g);
                                        }
                                    }
                                    if (hs.isEmpty()) hs.add(gy);
                                    java.util.Collections.sort(hs);
                                    med[ring] = hs.get(hs.size() / 2);
                                    low[ring] = hs.get(0);
                                    high[ring] = hs.get(hs.size() - 1);
                                }
                                // край самого участка: земля выше уровня здания это тумба из земли схемы, воздух на уровне земли это яма
                                int rim = 0, mound = 0, pit = 0;
                                for (int x = x0; x < x0 + l.w; x++) for (int z = z0; z < z0 + l.d; z++) {
                                    if (x != x0 && z != z0 && x != x0 + l.w - 1 && z != z0 + l.d - 1) continue;
                                    rim++;
                                    net.minecraft.world.level.block.state.BlockState up = level.getBlockState(p.set(x, gy + 1, z)), up2 = level.getBlockState(p.set(x, gy + 2, z));
                                    boolean earth = up.is(net.minecraft.tags.BlockTags.DIRT) || up.is(net.minecraft.world.level.block.Blocks.STONE) || up.is(net.minecraft.world.level.block.Blocks.SAND) || up.is(net.minecraft.world.level.block.Blocks.COBBLESTONE);
                                    if (earth && !up2.blocksMotion()) mound++;
                                    if (!level.getBlockState(p.set(x, gy, z)).blocksMotion() && !level.getBlockState(p.set(x, gy - 1, z)).blocksMotion()) pit++;
                                }
                                // уступ или вода по краю в самой схеме не считается
                                boolean lump = (mound * 4 > rim || pit * 4 > rim) && (l.bp == null || !l.bp.terrace());
                                if (!lump && Math.abs(gy - med[0]) < 2 && Math.abs(gy - med[1]) < 3) continue;
                                bad++;
                                if (bad <= 12) out.append("\n").append(i).append(' ').append(l.bp == null ? "castle" : l.bp.hut()).append(" at ").append(x0 + l.w / 2).append(' ').append(z0 + l.d / 2)
                                        .append(" floor ").append(gy).append(" near ").append(low[0]).append('/').append(med[0]).append('/').append(high[0])
                                        .append(" far ").append(low[1]).append('/').append(med[1]).append('/').append(high[1])
                                        .append(" rad ").append((int) plan.rad(l.cx(), l.cz())).append(i >= plan.baseLots ? " growth" : "").append(" rim ").append(rim).append(" mound ").append(mound).append(" pit ").append(pit);
                            }
                            String line = "levels: lots " + seen + ", off " + bad + out;
                            c.getSource().sendSuccess(() -> Component.literal(line), false);
                            return 1;
                        })))
                        .then(literal("clash").then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(c -> {
                            Realm realm = Realm.get(c.getSource().getServer());
                            Site s = site(c);
                            if (s == null) return 0;
                            var whom = realm.kingdomOf(s);
                            dev.cld.kingdoms.world.Kingdom who = null;
                            int top = -1;
                            for (var k : realm.kingdoms) {
                                if (k == whom || k.gone) continue;
                                int ch = dev.cld.kingdoms.war.Tension.chance(dev.cld.kingdoms.war.Tension.parts(realm, k, whom, realm.simDay));
                                if (ch > top) {
                                    top = ch;
                                    who = k;
                                }
                            }
                            if (who == null) return 0;
                            dev.cld.kingdoms.war.Tension.start(c.getSource().getServer(), realm, realm.simDay, who, whom, dev.cld.kingdoms.war.Tension.LAND);
                            String line = "clash " + who.name + " > " + whom.name;
                            c.getSource().sendSuccess(() -> Component.literal(line), false);
                            return 1;
                        })))
                        .then(literal("crown").then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(c -> {
                            Realm realm = Realm.get(c.getSource().getServer());
                            Site s = site(c);
                            if (s == null) return 0;
                            var k = realm.kingdomOf(s);
                            k.player = c.getSource().getPlayerOrException().getUUID();
                            realm.setDirty();
                            dev.cld.kingdoms.war.Sim.info(c.getSource().getPlayerOrException());
                            c.getSource().sendSuccess(() -> Component.literal("king of " + k.name), false);
                            return 1;
                        })))
                        .then(literal("caravan").executes(c -> {
                            boolean ok = dev.cld.kingdoms.trade.Caravans.spawn(c.getSource().getLevel(), Realm.get(c.getSource().getServer()), c.getSource().getPlayerOrException());
                            c.getSource().sendSuccess(() -> Component.literal("caravan " + ok), false);
                            return ok ? 1 : 0;
                        }))
                        .then(literal("ship").executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            Realm realm = Realm.get(c.getSource().getServer());
                            Site port = null;
                            for (Site s : realm.sites) if (s.port != 0 && s.state == Site.BUILT && (port == null || s.dist(p.getX(), p.getZ()) < port.dist(p.getX(), p.getZ()))) port = s;
                            boolean ok = port != null && dev.cld.kingdoms.trade.Ships.spawn(c.getSource().getLevel(), realm, port);
                            String name = port == null ? "-" : port.name;
                            c.getSource().sendSuccess(() -> Component.literal("ship " + ok + " " + name), false);
                            return ok ? 1 : 0;
                        }))
                        .then(literal("rival").executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            Realm realm = Realm.get(c.getSource().getServer());
                            Site here = realm.at(p.getX(), p.getZ());
                            String who = here == null ? null : dev.cld.kingdoms.story.Rival.debug(realm, p, here);
                            c.getSource().sendSuccess(() -> Component.literal("rival " + who), false);
                            return who == null ? 0 : 1;
                        }))
                        .then(literal("plot").executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            Realm realm = Realm.get(c.getSource().getServer());
                            Site near = null;
                            for (Site s : realm.sites) if (s.type != SiteType.RUIN && (near == null || s.dist(p.getX(), p.getZ()) < near.dist(p.getX(), p.getZ()))) near = s;
                            if (near == null) return 0;
                            realm.flags.put(p.getUUID() + "|plot" + near.kingdom, dev.cld.kingdoms.Cfg.COUP_SUPPORT.get());
                            realm.setDirty();
                            c.getSource().sendSuccess(() -> Component.literal("plot ready"), false);
                            return 1;
                        }))
                        .then(literal("raid").then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(c -> {
                            Site s = site(c);
                            if (s == null) return 0;
                            String res = dev.cld.kingdoms.quest.Defence.debug(c.getSource().getLevel(), s);
                            c.getSource().sendSuccess(() -> Component.literal("raid " + res), false);
                            return 1;
                        })))
                        .then(literal("siege").executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            Realm realm = Realm.get(c.getSource().getServer());
                            var own = com.minecolonies.api.colony.IColonyManager.getInstance().getIColonyByOwner(p.serverLevel(), p);
                            if (own == null || realm.kingdoms.isEmpty()) {
                                c.getSource().sendSuccess(() -> Component.literal("siege: no colony"), false);
                                return 0;
                            }
                            dev.cld.kingdoms.war.Players.siege(p.serverLevel(), realm, p, own, realm.kingdoms.get(0));
                            return 1;
                        }))
                        .then(literal("ambush").executes(c -> {
                            dev.cld.kingdoms.quest.Bandits.debug(c.getSource().getLevel(), c.getSource().getPlayerOrException());
                            return 1;
                        }))
                        .then(literal("lair").then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(c -> {
                            Site s = site(c);
                            if (s == null) return 0;
                            var q = dev.cld.kingdoms.quest.Quests.debugLair(c.getSource().getLevel(), Realm.get(c.getSource().getServer()), c.getSource().getPlayerOrException(), s);
                            c.getSource().sendSuccess(() -> Component.literal("lair " + q.tx + " " + q.tz + " need " + q.need), false);
                            return 1;
                        })))
                        .then(literal("war").then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(c -> {
                            Realm realm = Realm.get(c.getSource().getServer());
                            Site s = site(c);
                            if (s == null) return 0;
                            boolean ok = dev.cld.kingdoms.war.Sim.debugWar(c.getSource().getServer(), realm, realm.kingdomOf(s));
                            c.getSource().sendSuccess(() -> Component.literal("war " + ok), false);
                            return ok ? 1 : 0;
                        }))))
                // для проверок: поселение переходит другой державе, знамёна и стража меняются
                .then(literal("take").requires(s -> s.hasPermission(2)).then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(c -> {
                    Site s = site(c);
                    if (s == null) return 0;
                    boolean ok = dev.cld.kingdoms.war.Sim.debugTake(c.getSource().getServer(), Realm.get(c.getSource().getServer()), s);
                    c.getSource().sendSuccess(() -> Component.literal("take " + ok), false);
                    return ok ? 1 : 0;
                })))
                // для проверок: правитель державы этого поселения умирает, трон берёт наследник
                .then(literal("succession").requires(s -> s.hasPermission(2)).then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(c -> {
                    Site s = site(c);
                    if (s == null) return 0;
                    Realm realm = Realm.get(c.getSource().getServer());
                    Kingdom k = realm.kingdom(s.kingdom);
                    Site cap = k == null ? null : realm.site(k.capital);
                    if (cap == null) return 0;
                    dev.cld.kingdoms.war.Dynasty.succeed(c.getSource().getServer(), realm, k, cap, realm.simDay);
                    c.getSource().sendSuccess(() -> Component.literal("succession " + k.name + ": " + dev.cld.kingdoms.war.Dynasty.ruler(k, cap, cap.reign)), false);
                    return 1;
                })))
                // для проверок: действующие договоры держав
                .then(literal("pacts").requires(s -> s.hasPermission(2)).executes(c -> {
                    Realm realm = Realm.get(c.getSource().getServer());
                    StringBuilder sb = new StringBuilder("pacts:");
                    for (var e : realm.flags.entrySet()) {
                        if (!e.getKey().startsWith("pact|")) continue;
                        String[] p = e.getKey().split("\\|");
                        Kingdom a = realm.kingdom(Integer.parseInt(p[1])), b = realm.kingdom(Integer.parseInt(p[2]));
                        sb.append(" [").append(p[3]).append(' ').append(a == null ? "?" : a.name).append(" + ").append(b == null ? "?" : b.name).append(" до ").append(e.getValue()).append(']');
                    }
                    c.getSource().sendSuccess(() -> Component.literal(sb.toString()), false);
                    return 1;
                }))
                // для проверок: поселение сразу отделяется в державу отступников
                .then(literal("secede").requires(s -> s.hasPermission(2)).then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(c -> {
                    Site s = site(c);
                    if (s == null) return 0;
                    Realm realm = Realm.get(c.getSource().getServer());
                    String r = dev.cld.kingdoms.war.Secede.now(c.getSource().getServer(), realm, s, realm.simDay);
                    c.getSource().sendSuccess(() -> Component.literal("secede " + r), false);
                    return 1;
                })))
                // для проверок: ещё не построенный город или деревня становится руинами (в мире может не быть ни одних)
                .then(literal("ruin").requires(s -> s.hasPermission(2)).then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(c -> {
                    Site s = site(c);
                    if (s == null) return 0;
                    boolean ok = (s.type == SiteType.CITY || s.type == SiteType.VILLAGE) && s.state == Site.PLAN && s.colonyId < 0;
                    if (ok) {
                        s.type = SiteType.RUIN;
                        s.radius = Cfg.R_CITY.get();
                        s.shape = -1;
                        dev.cld.kingdoms.city.CityBuilder.forget(s.id);
                        Realm.get(c.getSource().getServer()).setDirty();
                    }
                    c.getSource().sendSuccess(() -> Component.literal("ruin " + s.name + (ok ? ": теперь руины" : ": нужен город или деревня, которые ещё не строились")), false);
                    return 1;
                })))
                // для проверок: руины отстраиваются в город
                .then(literal("rebuild").requires(s -> s.hasPermission(2)).then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(c -> {
                    Site s = site(c);
                    if (s == null) return 0;
                    Realm realm = Realm.get(c.getSource().getServer());
                    String r = dev.cld.kingdoms.city.CityBuilder.rebuild(realm, s);
                    if (r.isEmpty()) dev.cld.kingdoms.city.CityBuilder.FORCED.add(s.id);
                    c.getSource().sendSuccess(() -> Component.literal("rebuild " + (r.isEmpty() ? s.name + ": стройка начата" : r)), false);
                    return 1;
                })))
                // для проверок: построенное поселение прибавляет ступень роста
                .then(literal("grow").requires(s -> s.hasPermission(2)).then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(c -> {
                    Site s = site(c);
                    if (s == null) return 0;
                    Realm realm = Realm.get(c.getSource().getServer());
                    String r = dev.cld.kingdoms.city.CityBuilder.grow(realm, s);
                    if (r.isEmpty()) dev.cld.kingdoms.city.CityBuilder.FORCED.add(s.id);
                    c.getSource().sendSuccess(() -> Component.literal("grow " + (r.isEmpty() ? s.name + ": ступень " + s.grow + ", запас земли " + s.room : r)), false);
                    return 1;
                })))
                // для проверок: соседняя держава идёт войной за это поселение, у стен встанет осадный лагерь
                .then(literal("siege").requires(s -> s.hasPermission(2)).then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(c -> {
                    Site s = site(c);
                    if (s == null) return 0;
                    boolean ok = dev.cld.kingdoms.war.Sim.debugSiege(c.getSource().getServer(), Realm.get(c.getSource().getServer()), s);
                    String camp = dev.cld.kingdoms.war.Siege.state(Realm.get(c.getSource().getServer()), s.id) + ", " + dev.cld.kingdoms.war.Truce.state(Realm.get(c.getSource().getServer()), s.id);
                    c.getSource().sendSuccess(() -> Component.literal("siege " + ok + ", " + camp), false);
                    return ok ? 1 : 0;
                })))
                // для проверок: недовольство поселения до предела, на площадь выйдет бунт
                .then(literal("riot").requires(s -> s.hasPermission(2)).then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(c -> {
                    Site s = site(c);
                    if (s == null) return 0;
                    dev.cld.kingdoms.war.Riot.debug(Realm.get(c.getSource().getServer()), s);
                    c.getSource().sendSuccess(() -> Component.literal("riot " + s.name + " unrest " + s.unrest), false);
                    return 1;
                })))
                // для проверок: выстрел осадного лагеря по стене, вылазка сапёра, число выбитых блоков
                .then(literal("breach").requires(s -> s.hasPermission(2)).then(argument("what", StringArgumentType.word()).then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(c -> {
                    Site s = site(c);
                    if (s == null) return 0;
                    var lv = c.getSource().getServer().overworld();
                    Realm realm = Realm.get(c.getSource().getServer());
                    String what = StringArgumentType.getString(c, "what");
                    boolean ok = what.equals("shot") ? dev.cld.kingdoms.war.Breach.shot(lv, realm, s) : what.equals("mine") && dev.cld.kingdoms.war.Breach.sapper(lv, realm, s);
                    int n = dev.cld.kingdoms.war.Breach.count(lv, s.id);
                    c.getSource().sendSuccess(() -> Component.literal("breach " + what + " " + ok + ", holes " + n + ", live " + dev.cld.kingdoms.war.Siege.live(realm, s.id) + ", war " + dev.cld.kingdoms.war.Siege.atWar(realm, s.id) + (ok ? "" : ", " + dev.cld.kingdoms.war.Breach.why)), false);
                    return 1;
                }))))
                // для проверок: выдать нужное по взятым заданиям (предметы, счёт охоты)
                .then(literal("questfill").requires(s -> s.hasPermission(2)).executes(Commands::questfill))
                // биом в точке игрока: как его видит план мира и как он записан в мире
                .then(literal("biome").requires(s -> s.hasPermission(2)).executes(Commands::biome))
                .then(literal("light").requires(s -> s.hasPermission(2))
                        .then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(Commands::light)))
                // формы всех поселений мира и число повторов: /kingdoms shapes
                .then(literal("shapes").requires(s -> s.hasPermission(2)).executes(Commands::shapes))
                // честь игрока на столько-то, для проверок
                .then(literal("honor").requires(s -> s.hasPermission(2)).then(argument("delta", com.mojang.brigadier.arguments.IntegerArgumentType.integer(-1000, 1000)).executes(c -> {
                    var pl = c.getSource().getPlayerOrException();
                    var realm = dev.cld.kingdoms.world.Realm.get(c.getSource().getServer());
                    realm.addHonor(pl.getUUID(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "delta"));
                    realm.setDirty();
                    c.getSource().sendSuccess(() -> Component.literal("honor " + realm.honor(pl.getUUID())), false);
                    return 1;
                })))
                // лагеря разбойников: места и состояние, для проверок
                .then(literal("camps").requires(s -> s.hasPermission(2)).executes(c -> {
                    c.getSource().sendSuccess(() -> dev.cld.kingdoms.quest.Camps.list(dev.cld.kingdoms.world.Realm.get(c.getSource().getServer())), false);
                    return 1;
                }))
                // форма ещё не начатого поселения: /kingdoms shape <форма> <поселение>
                .then(literal("shape").requires(s -> s.hasPermission(2))
                        .then(argument("shape", StringArgumentType.word())
                                .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(java.util.Arrays.copyOf(dev.cld.kingdoms.city.Shape.KEYS, 12), b))
                                .then(argument("site", StringArgumentType.greedyString()).suggests(Commands::sites).executes(Commands::shape))))
                .then(literal("status").requires(s -> s.hasPermission(2)).executes(Commands::status))
                // поставить поселение там, где стоит админ: вид, народ, и в какую державу (или new для новой)
                .then(literal("place").requires(s -> s.hasPermission(2))
                        .then(argument("type", StringArgumentType.word())
                                .suggests((c, b) -> {
                                    for (SiteType t : SiteType.values()) b.suggest(t.key, tr("type." + t.key));
                                    return b.buildFuture();
                                })
                                .executes(c -> place(c, null, null))
                                .then(argument("nation", StringArgumentType.word())
                                        .suggests((c, b) -> {
                                            for (Nation n : Nation.values()) b.suggest(n.key, tr("nation." + n.key));
                                            return b.buildFuture();
                                        })
                                        .executes(c -> place(c, StringArgumentType.getString(c, "nation"), null))
                                        .then(argument("kingdom", StringArgumentType.greedyString())
                                                .suggests((c, b) -> {
                                                    String nk = StringArgumentType.getString(c, "nation");
                                                    String typed = b.getRemaining().toLowerCase(java.util.Locale.ROOT);
                                                    if ("new".startsWith(typed)) b.suggest("new", tr("cmd.new_kingdom"));
                                                    for (Kingdom k : Realm.get(c.getSource().getServer()).kingdoms) {
                                                        if (k.nation.key.equals(nk) && k.name.toLowerCase(java.util.Locale.ROOT).startsWith(typed)) b.suggest(k.name);
                                                    }
                                                    return b.buildFuture();
                                                })
                                                .executes(c -> place(c, StringArgumentType.getString(c, "nation"), StringArgumentType.getString(c, "kingdom")))))));
        d.register(root);
        // тот же поиск привычной командой мира TelipailoCraft
        d.register(literal("locate").then(literal("tcw").then(literal("city").requires(s -> s.hasPermission(2)).executes(c -> locate(c, null, null))
                .then(argument("what", StringArgumentType.word()).suggests(Commands::typesAndNations)
                        .executes(c -> locate(c, StringArgumentType.getString(c, "what"), null))
                        .then(argument("nation", StringArgumentType.word()).suggests(Commands::typesAndNations)
                                .executes(c -> locate(c, StringArgumentType.getString(c, "what"), StringArgumentType.getString(c, "nation"))))))));
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> typesAndNations(
            CommandContext<CommandSourceStack> c, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        String typed = b.getRemaining().toLowerCase(java.util.Locale.ROOT);
        for (SiteType t : SiteType.values()) if (t.key.startsWith(typed)) b.suggest(t.key, tr("type." + t.key));
        for (Nation n : Nation.values()) if (n.key.startsWith(typed)) b.suggest(n.key, tr("nation." + n.key));
        return b.buildFuture();
    }

    // подсказка поселений по названию: сначала столицы и города, деревни появляются, когда начат ввод
    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> sites(
            CommandContext<CommandSourceStack> c, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        Realm realm = Realm.get(c.getSource().getServer());
        String typed = b.getRemaining().toLowerCase(java.util.Locale.ROOT);
        for (Site s : realm.sites) {
            if (typed.isEmpty() && (s.type == SiteType.VILLAGE || s.type == SiteType.RUIN)) continue;
            if (!s.name.toLowerCase(java.util.Locale.ROOT).startsWith(typed)) continue;
            Kingdom k = realm.kingdomOf(s);
            b.suggest(s.name, Component.empty().append(tr("type." + s.type.key)).append(", " + (k == null ? "" : k.name)));
        }
        return b.buildFuture();
    }

    // поселение по названию или номеру
    private static Site site(CommandContext<CommandSourceStack> c) {
        Realm realm = Realm.get(c.getSource().getServer());
        String v = StringArgumentType.getString(c, "site").trim();
        try {
            return realm.site(Integer.parseInt(v.startsWith("#") ? v.substring(1) : v));
        } catch (NumberFormatException e) {
            for (Site s : realm.sites) if (s.name.equalsIgnoreCase(v)) return s;
            return null;
        }
    }

    // координаты, по которым можно щёлкнуть: в строке чата появится команда телепорта
    private static Component coords(Site s) {
        return net.minecraft.network.chat.ComponentUtils.wrapInSquareBrackets(Component.literal(s.x + ", ~, " + s.z))
                .withStyle(st -> st.withColor(net.minecraft.ChatFormatting.GREEN)
                        .withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND, "/kingdoms tp " + s.name))
                        .withHoverEvent(new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, tr("cmd.click_tp"))));
    }

    private static Component cmd(String command, String key) {
        return Component.literal(command).withStyle(st -> st.withColor(net.minecraft.ChatFormatting.AQUA)
                        .withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND, command.split(" \\[| <")[0] + " ")))
                .append(Component.literal(" ").append(tr(key)).withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    private static int help(CommandContext<CommandSourceStack> c) {
        var src = c.getSource();
        src.sendSuccess(() -> tr("help.title").withStyle(net.minecraft.ChatFormatting.GOLD), false);
        src.sendSuccess(() -> cmd("/kingdoms list", "help.list"), false);
        src.sendSuccess(() -> cmd("/kingdoms locate [capital|city|castle|village|ruin] [north|midland|desert]", "help.locate"), false);
        src.sendSuccess(() -> cmd("/kingdoms here", "help.here"), false);
        src.sendSuccess(() -> cmd("/kingdoms debt", "help.debt"), false);
        src.sendSuccess(() -> cmd("/kingdoms journal", "help.journal"), false);
        src.sendSuccess(() -> cmd("/kingdoms pay", "help.pay"), false);
        src.sendSuccess(() -> cmd("/kingdoms retinue <игрок>", "help.retinue"), false);
        src.sendSuccess(() -> cmd("/kingdoms band <игрок>", "help.band"), false);
        src.sendSuccess(() -> cmd("/kingdoms proclaim", "help.proclaim"), false);
        if (src.hasPermission(2)) {
            src.sendSuccess(() -> cmd("/kingdoms storyreset", "help.storyreset"), false);
            src.sendSuccess(() -> cmd("/kingdoms tp <название>", "help.tp"), false);
            src.sendSuccess(() -> cmd("/kingdoms build <название>", "help.build"), false);
            src.sendSuccess(() -> cmd("/kingdoms place <вид> [народ] [держава|new]", "help.place"), false);
            src.sendSuccess(() -> cmd("/kingdoms status", "help.status"), false);
            src.sendSuccess(() -> cmd("/kingdoms shape ", "help.shape"), false);
            src.sendSuccess(() -> cmd("/kingdoms shapes", "help.shapes"), false);
            src.sendSuccess(() -> cmd("/kingdoms plan", "help.plan"), false);
        }
        return 1;
    }

    private static net.minecraft.network.chat.MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms." + key, args); }

    private static SiteType type(String key) {
        if (key == null) return null;
        for (SiteType t : SiteType.values()) if (t.key.equals(key)) return t;
        return null;
    }

    private static int monumentAdd(CommandContext<CommandSourceStack> c, String variant) {
        Realm realm = Realm.get(c.getSource().getServer());
        String kind = StringArgumentType.getString(c, "kind");
        boolean cave = variant.equals("cave");
        if (dev.cld.kingdoms.world.Monument.kind(kind) == null || (cave && dev.cld.kingdoms.world.Monument.cave(kind) == null) || realm.kingdoms.isEmpty()) {
            c.getSource().sendFailure(tr("monument.none"));
            return 0;
        }
        var pos = c.getSource().getPosition();
        // держава ближайшей столицы
        Kingdom best = realm.kingdoms.get(0);
        for (Kingdom k : realm.kingdoms) {
            Site a = realm.site(k.capital), b = realm.site(best.capital);
            if (a != null && (b == null || a.dist(pos.x, pos.z) < b.dist(pos.x, pos.z))) best = k;
        }
        dev.cld.kingdoms.world.Monument m = new dev.cld.kingdoms.world.Monument();
        m.id = realm.monuments.size();
        m.kind = kind;
        m.kingdom = best.id;
        m.ruin = variant.equals("ruin");
        m.cave = cave;
        m.x = (int) Math.floor(pos.x);
        m.z = (int) Math.floor(pos.z);
        realm.monuments.add(m);
        realm.setDirty();
        return monuments(c);
    }

    // памятники плана с координатами, клик подставляет телепорт
    private static int monuments(CommandContext<CommandSourceStack> c) {
        Realm realm = Realm.get(c.getSource().getServer());
        if (realm.monuments.isEmpty()) {
            c.getSource().sendSuccess(() -> tr("monument.none"), false);
            return 0;
        }
        for (dev.cld.kingdoms.world.Monument m : realm.monuments) {
            Kingdom k = realm.kingdom(m.kingdom);
            Component at = net.minecraft.network.chat.ComponentUtils.wrapInSquareBrackets(Component.literal(m.x + ", ~, " + m.z))
                    .withStyle(st -> st.withColor(net.minecraft.ChatFormatting.GREEN)
                            .withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND, "/tp @s " + m.x + " " + (m.y > 0 ? m.y + 40 : 200) + " " + m.z)));
            c.getSource().sendSuccess(() -> tr("monument.line", tr("monument." + m.kind), tr(m.cave ? "monument.cave" : m.ruin ? "monument.ruin" : "monument.whole"),
                    k == null ? "?" : k.name, tr("monument.state." + m.state)).append(" ").append(at), false);
        }
        return realm.monuments.size();
    }

    private static int list(CommandContext<CommandSourceStack> c) {
        Realm realm = Realm.get(c.getSource().getServer());
        if (Realms.planning()) {
            c.getSource().sendSuccess(() -> tr("cmd.planning"), false);
            return 0;
        }
        if (realm.kingdoms.isEmpty()) {
            c.getSource().sendSuccess(() -> tr(realm.oldWorld ? "cmd.old_world" : "cmd.none"), false);
            return 0;
        }
        boolean admin = c.getSource().hasPermission(2);
        for (Kingdom k : realm.kingdoms) {
            if (k.gone) continue;
            int towns = 0, castles = 0, villages = 0, ruins = 0;
            for (Site s : realm.sites) {
                if (s.kingdom != k.id) continue;
                switch (s.type) {
                    case CITY, CAPITAL -> towns++;
                    case CASTLE -> castles++;
                    case VILLAGE -> villages++;
                    default -> ruins++;
                }
            }
            Site cap = realm.site(k.capital);
            final int t = towns, ca = castles, v = villages, r = ruins;
            c.getSource().sendSuccess(() -> tr("cmd.kingdom", Component.literal(k.name).withStyle(net.minecraft.ChatFormatting.GOLD), tr("nation." + k.nation.key), cap.name, t, ca, v, r), false);
            for (Site s : realm.sites) {
                if (s.kingdom != k.id || s.type == SiteType.VILLAGE) continue;
                // игрок видит только открытые места, админ все и с координатами
                if (!admin && !s.discovered) continue;
                c.getSource().sendSuccess(() -> Component.literal("  ").append(tr("type." + s.type.key)).append(" " + s.name + " ")
                        .append(admin ? coords(s) : Component.empty())
                        .append(admin ? tr(s.state == Site.BUILT ? "cmd.state_built" : s.state == Site.FOUNDED ? "cmd.state_founded" : "cmd.state_plan").withStyle(net.minecraft.ChatFormatting.GRAY) : Component.empty()), false);
            }
        }
        return realm.kingdoms.size();
    }

    private static int here(CommandContext<CommandSourceStack> c) {
        Realm realm = Realm.get(c.getSource().getServer());
        Vec3 p = c.getSource().getPosition();
        Site s = realm.at(p.x, p.z);
        if (s == null) {
            c.getSource().sendSuccess(() -> tr("cmd.nowhere"), false);
            return 0;
        }
        Kingdom k = realm.kingdomOf(s);
        c.getSource().sendSuccess(() -> tr("cmd.here", tr("type." + s.type.key), s.name, k.name, s.id), false);
        // игроку ещё и окно со сводкой поселения
        if (c.getSource().getEntity() instanceof ServerPlayer sp) dev.cld.kingdoms.war.Almanac.site(sp, s.id);
        return 1;
    }

    private static int pay(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        Realm realm = Realm.get(c.getSource().getServer());
        int left = dev.cld.kingdoms.law.Law.pay(p, realm, dev.cld.kingdoms.law.Law.debtor(p, realm));
        if (left < 0) c.getSource().sendSuccess(() -> tr("cmd.no_debt"), false);
        return Math.max(left, 0);
    }

    private static int debt(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        Realm realm = Realm.get(c.getSource().getServer());
        var m = realm.debts.get(p.getUUID());
        for (int[] w : dev.cld.kingdoms.law.Law.pending(p.serverLevel(), p.getUUID())) {
            Kingdom k = realm.kingdom(w[0]);
            if (k == null) continue;
            c.getSource().sendSuccess(() -> tr("cmd.debt_pending", k.name, w[1], w[2], w[3]), false);
            if (c.getSource().hasPermission(2)) {
                for (String line : dev.cld.kingdoms.law.Law.witnessList(p.serverLevel(), p.getUUID(), k.id)) c.getSource().sendSuccess(() -> Component.literal(line), false);
            }
        }
        if (m == null || m.isEmpty()) {
            c.getSource().sendSuccess(() -> tr("cmd.no_debt"), false);
            return 0;
        }
        int sum = 0;
        for (var e : m.entrySet()) {
            Kingdom k = realm.kingdom(e.getKey());
            if (k == null) continue;
            sum += e.getValue();
            c.getSource().sendSuccess(() -> tr("cmd.debt", k.name, e.getValue(), Cfg.WANTED_DEBT.get()), false);
        }
        return sum;
    }

    private static int locate(CommandContext<CommandSourceStack> c, String first, String second) {
        Realm realm = Realm.get(c.getSource().getServer());
        Vec3 p = c.getSource().getPosition();
        SiteType t = null;
        Nation nation = null;
        for (String key : new String[]{first, second}) {
            if (key == null) continue;
            SiteType kt = type(key);
            Nation kn = null;
            for (Nation n : Nation.values()) if (n.key.equals(key)) kn = n;
            if (kt == null && kn == null) {
                c.getSource().sendFailure(tr("cmd.no_type"));
                return 0;
            }
            if (kt != null) t = kt;
            if (kn != null) nation = kn;
        }
        Site s = null;
        double bd = Double.MAX_VALUE;
        for (Site o : realm.sites) {
            if (t != null && o.type != t) continue;
            if (nation != null && realm.kingdomOf(o).nation != nation) continue;
            double d = o.dist(p.x, p.z);
            if (d < bd) {
                bd = d;
                s = o;
            }
        }
        if (s == null) {
            c.getSource().sendSuccess(() -> tr(Realms.planning() ? "cmd.planning" : "cmd.none"), false);
            return 0;
        }
        int dist = (int) bd;
        Site f = s;
        Kingdom k = realm.kingdomOf(s);
        c.getSource().sendSuccess(() -> tr("cmd.locate", tr("type." + f.type.key), f.name, k.name, tr("nation." + k.nation.key), coords(f), dist), false);
        return dist;
    }

    private static int tp(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        Realm realm = Realm.get(c.getSource().getServer());
        Site s = site(c);
        ServerPlayer player = c.getSource().getPlayerOrException();
        if (s == null) {
            // пока план считается, поселений ещё нет: говорим об этом, а не что имя неверное
            c.getSource().sendFailure(tr(Realms.planning() || realm.sites.isEmpty() ? "cmd.planning" : "cmd.no_site"));
            return 0;
        }
        ServerLevel level = c.getSource().getServer().overworld();
        int reach = CityBuilder.reach(s);
        // встаём у южных ворот снаружи, чтобы город появился на глазах
        int x = s.x, z = s.z + reach;
        level.getChunk(x >> 4, z >> 4);
        int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z) + 1;
        player.teleportTo(level, x + 0.5, y, z + 0.5, 180f, 0f);
        return 1;
    }

    private static int build(CommandContext<CommandSourceStack> c) {
        Realm realm = Realm.get(c.getSource().getServer());
        Site s = site(c);
        if (s == null) {
            c.getSource().sendFailure(tr("cmd.no_site"));
            return 0;
        }
        CityBuilder.FORCED.add(s.id);
        c.getSource().sendSuccess(() -> tr("cmd.build", s.name), true);
        return 1;
    }

    private static int plan(CommandContext<CommandSourceStack> c) {
        boolean ok = Realms.plan(c.getSource().getServer(), true);
        c.getSource().sendSuccess(() -> tr(ok ? "cmd.plan_started" : "cmd.plan_refused"), true);
        return ok ? 1 : 0;
    }

    // почему жители в мире или не в мире: по строке на жителя
    private static int debug(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getServer().overworld();
        Realm realm = Realm.get(level);
        Site s = site(c);
        var colony = s == null ? null : Colonies.byId(level, s.colonyId);
        if (colony == null) {
            c.getSource().sendFailure(tr("cmd.no_site"));
            return 0;
        }
        // должности и уличные роли: кто есть кто в поселении
        StringBuilder who = new StringBuilder("roles:");
        for (var e : s.roles.entrySet()) {
            var rc = colony.getCitizenManager().getCivilian(e.getValue());
            who.append(' ').append(e.getKey()).append('=').append(rc == null ? "?" : rc.getName().replaceAll("\u00a7.", ""));
        }
        final String roles = who.toString();
        c.getSource().sendSuccess(() -> Component.literal(roles), false);
        long day = level.getDayTime() / 24000L;
        int n = 0;
        for (var cz : colony.getCitizenManager().getCitizens()) {
            var work = cz.getWorkBuilding();
            var pos = work != null ? work.getPosition() : colony.getCenter();
            final String line = cz.getId() + " " + cz.getName() + " job=" + (cz.getJob() == null ? "-" : cz.getJob().getJobRegistryEntry().getKey().getPath())
                    + " shift=" + dev.cld.kingdoms.city.Watches.onShift(s, cz, day) + " away=" + colony.getTravellingManager().isTravelling(cz.getId())
                    + " entity=" + cz.getEntity().isPresent() + " at=" + pos.toShortString()
                    + " loaded=" + com.minecolonies.api.util.WorldUtil.isEntityBlockLoaded(level, pos)
                    + " spot=" + (com.minecolonies.api.util.EntityUtils.getSpawnPoint(level, pos) != null);
            c.getSource().sendSuccess(() -> Component.literal(line), false);
            if (++n >= 80) break;
        }
        return n;
    }

    // выбирает форму каждому поселению мира, печатает таблицу и считает одинаковые контуры
    private static int shapes(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getServer().overworld();
        Realm realm = Realm.get(level);
        java.util.List<Site> all = new java.util.ArrayList<>();
        for (Site s : realm.sites) {
            dev.cld.kingdoms.world.Kingdom k = realm.kingdomOf(s);
            if (k == null) continue;
            if (s.shape < 0 || s.sig == null) dev.cld.kingdoms.city.CityBuilder.assign(level, realm, s, k);
            all.add(s);
        }
        realm.setDirty();
        int same = 0;
        double closest = 9;
        String pair = "";
        for (int i = 0; i < all.size(); i++) {
            Site a = all.get(i);
            double near = 9;
            for (int j = 0; j < all.size(); j++) {
                if (i == j) continue;
                Site b = all.get(j);
                double d = dev.cld.kingdoms.city.Shape.differ(a.sig, b.sig);
                near = Math.min(near, d);
                if (j > i && d < dev.cld.kingdoms.city.Shape.APART) same++;
                if (j > i && d < closest) {
                    closest = d;
                    pair = a.name + " и " + b.name;
                }
            }
            String line = a.name + " (" + a.type.key + "): " + dev.cld.kingdoms.city.Shape.KEYS[a.shape] + ", контур " + a.form + ", до ближайшего " + String.format("%.2f", near);
            KingdomsMod.LOG.info("Форма: {}", line);
            if (i < 60) c.getSource().sendSuccess(() -> Component.literal(line), false);
        }
        int total = all.size(), dup = same;
        String sum = String.format("%.2f", closest);
        KingdomsMod.LOG.info("Формы поселений: всего {}, одинаковых пар {}, самые похожие {} ({})", total, dup, pair, sum);
        String who = pair;
        c.getSource().sendSuccess(() -> tr("cmd.shapes", total, dup, who, sum), false);
        return total;
    }

    private static int shape(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getServer().overworld();
        Site s = site(c);
        int kind = java.util.Arrays.asList(dev.cld.kingdoms.city.Shape.KEYS).indexOf(StringArgumentType.getString(c, "shape"));
        if (s == null || kind < 0 || kind >= 12) {
            c.getSource().sendFailure(tr("cmd.no_site"));
            return 0;
        }
        if (s.stamp > 0 || s.state == Site.BUILT || s.colonyId >= 0) {
            c.getSource().sendFailure(tr("cmd.shape_late", s.name));
            return 0;
        }
        s.shape = kind;
        s.form = 0;
        s.sig = null;
        Realm.get(level).setDirty();
        dev.cld.kingdoms.city.CityBuilder.forget(s.id);
        c.getSource().sendSuccess(() -> tr("cmd.shape", s.name, tr("shape." + dev.cld.kingdoms.city.Shape.KEYS[kind])), true);
        return 1;
    }

    private static int journal(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p = c.getSource().getPlayerOrException();
        Realm realm = Realm.get(c.getSource().getServer());
        var qs = dev.cld.kingdoms.quest.Quests.of(realm, p.getUUID());
        c.getSource().sendSuccess(() -> Component.translatable("cld_kingdoms.cmd.journal", qs.size(), dev.cld.kingdoms.quest.Quests.maxActive(realm, p.getUUID()), realm.honor(p.getUUID())), false);
        for (var q : qs) {
            int have = dev.cld.kingdoms.quest.Quests.progress(p, q);
            c.getSource().sendSuccess(() -> Component.literal("#" + q.id + " ").append(dev.cld.kingdoms.quest.Quests.describe(realm, q)).append(" " + have + "/" + q.need + ", +" + q.emeralds), false);
        }
        for (var k : realm.kingdoms) {
            int rep = realm.kingdomRep(p.getUUID(), k.id);
            int[] r = realm.rank(p.getUUID(), k.id);
            if (rep == 0 && r[0] == 0 && r[1] == 0) continue;
            c.getSource().sendSuccess(() -> Component.literal(k.name + ": ").append(Component.translatable("cld_kingdoms.rank." + (c.getSource().getEntity() != null && c.getSource().getEntity().getUUID().equals(k.player) ? 8 : r[0]))).append(", " + rep + ", " + r[1]), false);
        }
        dev.cld.kingdoms.quest.Quests.sync(p);
        return 1;
    }

    private static int questfill(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p = c.getSource().getPlayerOrException();
        Realm realm = Realm.get(c.getSource().getServer());
        int n = 0;
        for (var q : dev.cld.kingdoms.quest.Quests.of(realm, p.getUUID())) {
            if (q.kind == dev.cld.kingdoms.quest.Quest.DELIVER) {
                var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(q.item));
                p.getInventory().add(new net.minecraft.world.item.ItemStack(item, q.need));
            } else if (q.kind == dev.cld.kingdoms.quest.Quest.HUNT || q.kind == dev.cld.kingdoms.quest.Quest.LAIR || q.kind == dev.cld.kingdoms.quest.Quest.DUEL || q.kind == dev.cld.kingdoms.quest.Quest.VISIT || q.kind == dev.cld.kingdoms.quest.Quest.BATTLE) {
                q.have = q.need;
            }
            n++;
        }
        realm.setDirty();
        dev.cld.kingdoms.quest.Quests.sync(p);
        int total = n;
        c.getSource().sendSuccess(() -> Component.literal("questfill " + total), false);
        return 1;
    }

    private static int setrank(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p = c.getSource().getPlayerOrException();
        Realm realm = Realm.get(c.getSource().getServer());
        Site s = site(c);
        if (s == null) return 0;
        int rank = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "rank");
        int[] r = realm.rank(p.getUUID(), s.kingdom);
        r[0] = rank;
        r[1] = dev.cld.kingdoms.quest.Quests.RANK_DONE[Math.min(7, rank + 1)];
        realm.setDirty();
        c.getSource().sendSuccess(() -> Component.literal("rank " + rank + " done " + r[1]), false);
        dev.cld.kingdoms.quest.Quests.sync(p);
        return 1;
    }

    private static int rep(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p = c.getSource().getPlayerOrException();
        Realm realm = Realm.get(c.getSource().getServer());
        Site s = site(c);
        if (s == null) return 0;
        realm.addRep(p.getUUID(), s.id, com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "delta"));
        int rep = realm.rep(p.getUUID(), s.id);
        c.getSource().sendSuccess(() -> Component.literal(s.name + ": " + rep), false);
        dev.cld.kingdoms.quest.Quests.sync(p);
        return 1;
    }

    private static int biome(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        net.minecraft.core.BlockPos at = net.minecraft.core.BlockPos.containing(c.getSource().getPosition());
        int h = dev.cld.kingdoms.world.Heights.base(level, at.getX(), at.getZ());
        var gen = level.getChunkSource().getGenerator();
        var sampler = level.getChunkSource().randomState().sampler();
        StringBuilder sb = new StringBuilder("земля " + h);
        for (int y : new int[] {h, level.getSeaLevel() + 16, at.getY()}) {
            var plan = gen.getBiomeSource().getNoiseBiome(at.getX() >> 2, y >> 2, at.getZ() >> 2, sampler);
            var world = level.getBiome(new net.minecraft.core.BlockPos(at.getX(), y, at.getZ()));
            sb.append(" | y=").append(y).append(" план ").append(plan.unwrapKey().map(k -> k.location().toString()).orElse("?"))
                    .append(" t=").append(plan.value().getBaseTemperature())
                    .append(" мир ").append(world.unwrapKey().map(k -> k.location().toString()).orElse("?"));
        }
        String line = sb.toString();
        c.getSource().sendSuccess(() -> Component.literal(line), false);
        dev.cld.kingdoms.KingdomsMod.LOG.info("Биом {} {}: {}", at.getX(), at.getZ(), line);
        return 1;
    }

    private static int roads(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getServer().overworld();
        Realm realm = Realm.get(level);
        Site s = site(c);
        if (s == null) {
            c.getSource().sendFailure(tr("cmd.no_site"));
            return 0;
        }
        int found = 0;
        for (int[] p : realm.roads) {
            int n = p.length / 2;
            if (n < 2) continue;
            boolean from = s.dist(p[0], p[1]) < s.estLand() + 40, to = s.dist(p[n * 2 - 2], p[n * 2 - 1]) < s.estLand() + 40;
            if (!from && !to) continue;
            found++;
            StringBuilder b = new StringBuilder("road " + found + " points=" + n + ":");
            // не больше дюжины точек на дорогу
            int step = Math.max(1, n / 12);
            for (int i = 0; i < n; i += step) b.append(' ').append(p[i * 2]).append(',').append(p[i * 2 + 1]);
            b.append(' ').append(p[n * 2 - 2]).append(',').append(p[n * 2 - 1]);
            String line = b.toString();
            c.getSource().sendSuccess(() -> Component.literal(line), false);
        }
        if (found == 0) c.getSource().sendSuccess(() -> Component.literal("road 0"), false);
        return found;
    }

    private static int light(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getServer().overworld();
        Site s = site(c);
        if (s == null) {
            c.getSource().sendFailure(tr("cmd.no_site"));
            return 0;
        }
        int[] r = dev.cld.kingdoms.city.CityBuilder.dark(level, Realm.get(level), s);
        c.getSource().sendSuccess(() -> tr("cmd.light", s.name, r[0], r[1], r[2], r[3], r[4], r[5]), false);
        return r[0];
    }

    private static int status(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getServer().overworld();
        Realm realm = Realm.get(level);
        int built = 0, founded = 0;
        for (Site s : realm.sites) {
            if (s.state == Site.BUILT) built++;
            if (s.colonyId >= 0) founded++;
        }
        final int b = built, f = founded;
        c.getSource().sendSuccess(() -> Component.literal("kingdoms=" + realm.kingdoms.size() + " sites=" + realm.sites.size() + " built=" + b + " colonies=" + f
                + " planned=" + realm.planned + " oldWorld=" + realm.oldWorld + " supplied=" + CityLife.lastSupplied), false);
        for (Site s : realm.sites) {
            if (s.state == Site.PLAN && !CityBuilder.FORCED.contains(s.id)) continue;
            var colony = Colonies.byId(level, s.colonyId);
            CityPlan plan = CityBuilder.plan(level, realm, s);
            String extra = "";
            if (colony != null) {
                int inWorld = 0;
                for (var cz : colony.getCitizenManager().getCitizens()) if (cz.getEntity().isPresent()) inWorld++;
                extra = " colony=" + colony.getID() + " state=" + colony.getState() + " citizens=" + colony.getCitizenManager().getCitizens().size() + " inWorld=" + inWorld
                        + " buildings=" + colony.getServerBuildingManager().getBuildings().size();
            }
            final String line = "#" + s.id + " " + s.type.key + " " + s.name + " " + s.x + " " + s.y + " " + s.z + " st=" + s.state + " stamp=" + s.stamp + " lot=" + s.lot
                    + (plan != null ? "/" + plan.lots.size() + " wall=" + plan.wall + " pop=" + plan.population + " missing=" + plan.missing.size() : "") + extra;
            c.getSource().sendSuccess(() -> Component.literal(line), false);
            long[] st = CityBuilder.STATS.get(s.id);
            if (st != null) {
                final String perf = "   build ms total=" + st[0] / 1000000 + " max step=" + st[1] / 1000000 + " steps=" + st[2] + " slowest=" + CityBuilder.SLOW.get(s.id) + " queue=" + Colonies.placing;
                c.getSource().sendSuccess(() -> Component.literal(perf), false);
            }
            if (plan != null) {
                StringBuilder sb = new StringBuilder("   lots:");
                for (CityPlan.Lot l : plan.lots) sb.append(' ').append(l.bp == null ? "castle" : l.bp.hut().replace("blockhut", "")).append(l.level);
                sb.append(" | missing:");
                for (CityPlan.Want w : plan.missing) sb.append(' ').append(w.hut().replace("blockhut", ""));
                final String lots = sb.toString();
                c.getSource().sendSuccess(() -> Component.literal(lots), false);
            }
        }
        return 1;
    }

    private static int place(CommandContext<CommandSourceStack> c, String nationKey, String kingdomName) {
        ServerLevel level = c.getSource().getServer().overworld();
        Realm realm = Realm.get(level);
        SiteType t = type(StringArgumentType.getString(c, "type"));
        if (t == null) {
            c.getSource().sendFailure(tr("cmd.no_type"));
            return 0;
        }
        Vec3 p = c.getSource().getPosition();
        int x = (int) Math.floor(p.x), z = (int) Math.floor(p.z);
        int radius = t == SiteType.CAPITAL ? Cfg.R_CAPITAL.get() : t == SiteType.CITY ? Cfg.R_CITY.get() : t == SiteType.CASTLE ? Cfg.R_CASTLE.get()
                : t == SiteType.RUIN ? Cfg.R_CITY.get() / 2 : Cfg.R_VILLAGE.get();
        for (Site o : realm.sites) {
            if (o.dist(x, z) < o.radius + radius + 32) {
                c.getSource().sendFailure(tr("cmd.too_close", o.name));
                return 0;
            }
        }
        Nation nation = null;
        if (nationKey != null) for (Nation n : Nation.values()) if (n.key.equals(nationKey)) nation = n;
        if (nation == null) {
            var biome = level.getBiome(net.minecraft.core.BlockPos.containing(p)).value();
            nation = Nation.byTemperature(biome.getBaseTemperature(), !biome.hasPrecipitation());
        }
        // поселение админа входит в ближайшую державу своей нации или основывает новую
        Kingdom k = null;
        double best = Double.MAX_VALUE;
        boolean fresh = "new".equalsIgnoreCase(kingdomName);
        for (Kingdom o : realm.kingdoms) {
            if (fresh) break;
            if (kingdomName != null) {
                // держава названа прямо: народ берём её
                if (o.name.equalsIgnoreCase(kingdomName.trim())) {
                    k = o;
                    nation = o.nation;
                    break;
                }
                continue;
            }
            if (o.nation != nation) continue;
            Site cap = realm.site(o.capital);
            double dd = cap == null ? 1e9 : cap.dist(x, z);
            if (dd < best) {
                best = dd;
                k = o;
            }
        }
        long seed = level.getSeed() ^ ((long) x * 341873128712L + (long) z * 132897987541L) ^ realm.sites.size();
        if (kingdomName != null && !fresh && k == null) {
            c.getSource().sendFailure(tr("cmd.no_kingdom"));
            return 0;
        }
        if (k == null || (t == SiteType.CAPITAL && kingdomName == null) || fresh) {
            k = new Kingdom();
            k.id = realm.kingdoms.size();
            k.nation = nation;
            k.seed = seed;
            k.pack = nation.packs[Math.floorMod((int) (seed >>> 8), nation.packs.length)];
            k.name = Names.kingdom(nation, seed);
            realm.kingdoms.add(k);
        }
        Site s = new Site();
        s.id = realm.sites.size();
        s.kingdom = k.id;
        s.type = t;
        s.x = x;
        s.z = z;
        s.y = (int) p.y;
        s.radius = radius;
        s.seed = seed;
        s.name = Names.place(nation, seed);
        realm.sites.add(s);
        if (k.capital < 0) k.capital = s.id;
        realm.planned = true;
        realm.setDirty();
        Realms.refresh(c.getSource().getServer());
        CityBuilder.FORCED.add(s.id);
        Kingdom fk = k;
        c.getSource().sendSuccess(() -> tr("cmd.placed", tr("type." + s.type.key), s.name, fk.name), true);
        return 1;
    }
}
