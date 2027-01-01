package dev.cld.kingdoms.city;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.squad.Soldier;
import dev.cld.kingdoms.squad.Squad;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Monument;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Realms;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

// Памятники: постановка шаблона, когда игрок подходит, стража и смотритель у целых, надпись при входе.
// Шаблон читаем сами и ставим блоками по счётчику времени за тик: в нём до миллиона блоков,
// ванильная постановка полосами каждый раз перебирает его целиком.
public final class Monuments {
    private Monuments() {}

    public static final String NS = "mmb";

    // разобранный шаблон: блоки по чанкам и снизу вверх
    private static final class Data {
        BlockState[] palette;
        // x, y, z в шаблоне по 10 бит и номер состояния
        int[] pos, state;
        // слой земли в шаблоне почти пустой: это первый слой над землёй, а не сама земля
        boolean above;
        final Map<Integer, CompoundTag> nbt = new HashMap<>();
    }

    private static final class Job {
        Monument m;
        CompletableFuture<Data> load;
        Data data;
        boolean ready;
        // сколько столбцов подсыпки и откоса обработано
        int column;
        int y0;
    }

    private static Job job;
    private static int waitLog = -1;
    // посты стражи: памятник и номер поста
    private static final Map<Long, Soldier> POSTS = new HashMap<>();
    private static final Map<Long, Long> DEAD = new HashMap<>();
    private static final Map<UUID, Integer> WHERE = new HashMap<>();

    public static void clear() {
        job = null;
        POSTS.clear();
        DEAD.clear();
        WHERE.clear();
    }

    public static boolean building() { return job != null; }

    private static Data parse(MinecraftServer server, Monument m) throws Exception {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(NS, "structure/" + m.template() + ".nbt");
        var res = server.getResourceManager().getResource(id).orElse(null);
        if (res == null) return null;
        CompoundTag root;
        try (InputStream in = res.open()) {
            root = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        }
        Data d = new Data();
        ListTag pal = root.getList("palette", Tag.TAG_COMPOUND);
        var blocks = server.registryAccess().lookupOrThrow(Registries.BLOCK);
        d.palette = new BlockState[pal.size()];
        for (int i = 0; i < pal.size(); i++) d.palette[i] = NbtUtils.readBlockState(blocks, pal.getCompound(i));
        ListTag list = root.getList("blocks", Tag.TAG_COMPOUND);
        int n = list.size();
        long[] keys = new long[n];
        int[] pos = new int[n], state = new int[n];
        int x0 = m.x0(), z0 = m.z0();
        int ground = m.kind().ground(), air = 0, all = 0;
        List<CompoundTag> extra = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            CompoundTag b = list.getCompound(i);
            ListTag p = b.getList("pos", Tag.TAG_INT);
            int x = p.getInt(0), y = p.getInt(1), z = p.getInt(2);
            pos[i] = x << 20 | y << 10 | z;
            state[i] = b.getInt("state");
            if (y == ground) {
                all++;
                if (d.palette[state[i]].isAir()) air++;
            }
            if (b.contains("nbt")) {
                state[i] |= 1 << 30;
                extra.add(b.getCompound("nbt"));
            }
            int cx = ((x0 + x) >> 4) - (x0 >> 4), cz = ((z0 + z) >> 4) - (z0 >> 4);
            keys[i] = ((long) (cx * 64 + cz) << 44) | ((long) y << 32) | i;
        }
        d.above = !m.cave && air * 2 > all;
        Arrays.sort(keys);
        d.pos = new int[n];
        d.state = new int[n];
        // данные блоков (сундуки с добычей) ищем по месту в шаблоне
        Map<Integer, CompoundTag> byPos = new HashMap<>();
        int e = 0;
        for (int i = 0; i < n; i++) if ((state[i] & 1 << 30) != 0) byPos.put(pos[i], extra.get(e++));
        for (int i = 0; i < n; i++) {
            int src = (int) keys[i];
            d.pos[i] = pos[src];
            d.state[i] = state[src] & ~(1 << 30);
            if ((state[src] & 1 << 30) != 0) d.nbt.put(i, byPos.get(pos[src]));
        }
        return d;
    }

    // зовётся каждый тик
    public static void tick(MinecraftServer server) {
        if (!Cfg.MONUMENTS.get()) return;
        ServerLevel level = server.overworld();
        Realm realm = Realm.get(level);
        if (realm.monuments.isEmpty()) return;
        int t = server.getTickCount();
        if (job == null && t % 20 == 11) start(server, level, realm);
        if (job != null) {
            try {
                step(server, level, realm, t);
            } catch (Throwable e) {
                KingdomsMod.LOG.error("Памятник {} не поставлен", job == null ? "?" : job.m.kind, e);
                if (job != null) job.m.state = Monument.BUILT;
                job = null;
                realm.setDirty();
            }
        }
        if (t % 20 == 13) enter(level, realm);
        if (t % 100 == 71) guard(level, realm);
        if (t % 20 == 17) Wonders.second(level, realm, POSTS.values());
        if (t % 100 == 33) Wonders.relics(level);
    }

    private static void start(MinecraftServer server, ServerLevel level, Realm realm) {
        int near = Cfg.MONUMENT_NEAR.get();
        for (ServerPlayer p : level.players()) {
            for (Monument m : realm.monuments) {
                if (m.state == Monument.BUILT || m.kind() == null) continue;
                Monument.Kind k = m.kind();
                if (m.dist(p.getX(), p.getZ()) > near + Math.max(k.w(), k.d()) / 2.0) continue;
                // рядом строится поселение: ждём, чтобы не делить время тика
                if (CityBuilder.busy()) {
                    if (waitLog != m.id) KingdomsMod.LOG.info("Памятник {} у {} {} ждёт: рядом строится поселение", m.kind, m.x, m.z);
                    waitLog = m.id;
                    return;
                }
                Job j = new Job();
                j.m = m;
                j.load = CompletableFuture.supplyAsync(() -> {
                    try {
                        return parse(server, m);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                }, Realms.WORK);
                job = j;
                KingdomsMod.LOG.info("Памятник {}{} у {} {}: начинаем ставить", m.kind, m.cave ? " (пещера)" : m.ruin ? " (руины)" : "", m.x, m.z);
                return;
            }
        }
    }

    private static boolean loaded(ServerLevel level, int x, int z) {
        return level.getChunkSource().getChunkNow(x >> 4, z >> 4) != null;
    }

    private static void step(MinecraftServer server, ServerLevel level, Realm realm, int t) {
        Job j = job;
        Monument m = j.m;
        Monument.Kind k = m.kind();
        int x0 = m.x0(), z0 = m.z0();
        int pad = 10;
        // чанки участка держим загруженными, пока идёт постановка
        if (t % 100 == 3 || j.data == null && !j.ready && t % 20 == 3) {
            for (int cx = (x0 - pad) >> 4; cx <= (x0 + k.w() + pad) >> 4; cx++) {
                for (int cz = (z0 - pad) >> 4; cz <= (z0 + k.d() + pad) >> 4; cz++) {
                    ChunkPos cp = new ChunkPos(cx, cz);
                    level.getChunkSource().addRegionTicket(CityBuilder.TICKET, cp, 1, cp);
                }
            }
        }
        if (j.data == null) {
            if (!j.load.isDone()) return;
            j.data = j.load.join();
            if (j.data == null) {
                KingdomsMod.LOG.warn("Шаблон {}:{} не найден, памятник пропущен", NS, m.template());
                m.state = Monument.BUILT;
                realm.setDirty();
                job = null;
                return;
            }
        }
        long end = System.nanoTime() + Cfg.MONUMENT_MS.get() * 1_000_000L;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        if (!j.ready) {
            for (int cx = (x0 - pad) >> 4; cx <= (x0 + k.w() + pad) >> 4; cx++) {
                for (int cz = (z0 - pad) >> 4; cz <= (z0 + k.d() + pad) >> 4; cz++) {
                    if (level.getChunkSource().getChunkNow(cx, cz) == null) return;
                }
            }
            if (m.y == 0) {
                // высота участка: середина замеров по сетке
                List<Integer> hs = new ArrayList<>();
                for (int x = x0; x < x0 + k.w(); x += 6) for (int z = z0; z < z0 + k.d(); z += 6) hs.add(Stamp.ground(level, x, z));
                hs.sort(null);
                // свод пещеры не должен выйти наружу в низине: берём самый низкий замер
                m.y = m.cave ? hs.get(0) : Math.max(hs.get(hs.size() / 2), level.getSeaLevel() + 1);
                realm.setDirty();
            }
            j.y0 = m.y - k.ground() + (j.data.above ? 1 : 0);
            Kingdom kd = realm.kingdom(m.kingdom);
            BlockState fill = (kd == null ? Blocks.STONE : kd.nation.base).defaultBlockState();
            int w = k.w() + pad * 2, d = k.d() + pad * 2;
            // пещере подсыпка и откос не нужны: шаблон без воздуха снаружи свода, камень мира остаётся
            if (m.cave) j.column = w * d;
            for (; j.column < w * d; j.column++) {
                if ((j.column & 31) == 0 && System.nanoTime() > end) return;
                int x = x0 - pad + j.column / d, z = z0 - pad + j.column % d;
                int out = Math.max(Math.max(x0 - x, x - (x0 + k.w() - 1)), Math.max(z0 - z, z - (z0 + k.d() - 1)));
                if (out <= 0) {
                    // под шаблоном не должно остаться пустот
                    for (int y = j.y0 - 1; y > j.y0 - 30; y--) {
                        BlockState st = level.getBlockState(p.set(x, y, z));
                        if (st.blocksMotion() && st.getFluidState().isEmpty()) break;
                        level.setBlock(p, fill, 34);
                    }
                    continue;
                }
                // вокруг участка земля сходит к природной: памятник не на тумбе и не в яме с отвесными краями
                int g = Stamp.ground(level, x, z);
                int target = (int) Math.round(m.y + (g - m.y) * (out - 1) / (double) (pad - 1));
                if (target == g || !level.getFluidState(p.set(x, g, z)).isEmpty()) continue;
                BlockState top = level.getBlockState(p.set(x, g, z));
                BlockState above = level.getBlockState(p.set(x, g + 1, z));
                if (g > target) {
                    for (int y = g + 2; y > target; y--) level.setBlock(p.set(x, y, z), Blocks.AIR.defaultBlockState(), 34);
                } else {
                    for (int y = g; y < target; y++) level.setBlock(p.set(x, y, z), fill, 34);
                }
                level.setBlock(p.set(x, target, z), top, 34);
                if (above.is(Blocks.SNOW)) level.setBlock(p.set(x, target + 1, z), above, 34);
            }
            j.ready = true;
            m.state = Monument.BUILDING;
            realm.setDirty();
        }
        Data d = j.data;
        int n = d.pos.length, i = m.placed;
        for (; i < n; i++) {
            if ((i & 63) == 0 && System.nanoTime() > end) break;
            int ps = d.pos[i];
            int x = x0 + (ps >> 20), y = j.y0 + (ps >> 10 & 1023), z = z0 + (ps & 1023);
            if ((i & 63) == 0 && !loaded(level, x, z)) break;
            BlockState st = d.palette[d.state[i]];
            if (st.is(Blocks.STRUCTURE_VOID)) continue;
            p.set(x, y, z);
            CompoundTag tag = d.nbt.get(i);
            if (tag == null && level.getBlockState(p) == st) continue;
            level.setBlock(p, st, 2 | 16 | 32);
            if (tag != null) {
                BlockEntity be = level.getBlockEntity(p);
                if (be != null) {
                    CompoundTag c = tag.copy();
                    c.putInt("x", x);
                    c.putInt("y", y);
                    c.putInt("z", z);
                    be.loadWithComponents(c, level.registryAccess());
                    be.setChanged();
                }
            }
        }
        m.placed = i;
        if (t % 40 == 0) realm.setDirty();
        if (i < n) return;
        if (m.cave) {
            shaft(level, m, j.y0);
            // ловушки пещер стоят на командных блоках: без этого их служебные строки видны оператору в чате
            var rule = level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_COMMANDBLOCKOUTPUT);
            if (rule.get() && Cfg.MONUMENT_QUIET.get()) {
                rule.set(false, server);
                KingdomsMod.LOG.info("Правило commandBlockOutput выключено: в пещерном памятнике есть ловушки на командных блоках");
            }
        }
        if (!m.cave) {
            snow(level, m, j.y0);
            Stamp.blend(level, x0, z0, x0 + k.w() - 1, z0 + k.d() - 1, pad, true);
        }
        m.state = Monument.BUILT;
        realm.setDirty();
        job = null;
        KingdomsMod.LOG.info("Памятник {}{} поставлен у {} {} {}, блоков {}", m.kind, m.cave ? " (пещера)" : m.ruin ? " (руины)" : "", m.x, m.y, m.z, n);
    }

    // вход пещеры стоит по самой низкой точке участка: если над ним земля, пробиваем колодец до неба
    private static void shaft(ServerLevel level, Monument m, int y0) {
        Monument.Cave c = Monument.cave(m.kind);
        if (c == null) return;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int ex = m.x0() + c.ex(), ez = m.z0() + c.ez(), from = y0 + c.surface() + 1;
        for (int x = ex - 3; x <= ex + 3; x++) {
            for (int z = ez - 3; z <= ez + 3; z++) {
                if (!loaded(level, x, z)) continue;
                int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
                for (int y = from; y <= Math.min(top, from + 40); y++) {
                    if (!level.getBlockState(p.set(x, y, z)).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
                }
            }
        }
        // в глубокий колодец ведёт лестница по стене, иначе вход это падение насмерть
        if (!loaded(level, ex - 4, ez)) return;
        int top = Math.min(level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, ex - 4, ez), from + 40);
        if (top - from < 3) return;
        BlockState ladder = Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, net.minecraft.core.Direction.EAST);
        for (int y = from; y < top; y++) {
            if (!level.getBlockState(p.set(ex - 4, y, ez)).isFaceSturdy(level, p, net.minecraft.core.Direction.EAST)) level.setBlock(p, Blocks.STONE_BRICKS.defaultBlockState(), 2 | 16);
            level.setBlock(p.set(ex - 3, y, ez), ladder, 2 | 16);
        }
    }

    // в снежном биоме открытый верх участка под снегом, иначе памятник стоит зелёной заплатой
    private static void snow(ServerLevel level, Monument m, int y0) {
        Monument.Kind k = m.kind();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        BlockState snow = Blocks.SNOW.defaultBlockState();
        for (int x = m.x0(); x < m.x0() + k.w(); x++) {
            for (int z = m.z0(); z < m.z0() + k.d(); z++) {
                if (!loaded(level, x, z)) continue;
                int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
                p.set(x, y, z);
                if (y < y0 || !level.getBlockState(p).isAir() || !level.getBiome(p).value().coldEnoughToSnow(p)) continue;
                BlockState below = level.getBlockState(p.set(x, y - 1, z));
                if (!below.isFaceSturdy(level, p, net.minecraft.core.Direction.UP) || below.is(Blocks.DIRT_PATH) || below.is(Blocks.ICE)) continue;
                level.setBlock(p.set(x, y, z), snow, 2 | 16);
                if (below.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.SNOWY))
                    level.setBlock(p.set(x, y - 1, z), below.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.SNOWY, true), 2 | 16);
            }
        }
    }

    // надпись при входе на участок и отметка «найден»
    private static void enter(ServerLevel level, Realm realm) {
        for (ServerPlayer p : level.players()) {
            Monument m = realm.monumentAt(p.getX(), p.getZ(), 12);
            if (m != null && m.state != Monument.BUILT) m = null;
            // над пещерой можно пройти и не заметить: найдена, когда игрок спустился
            if (m != null && m.cave && p.getY() > m.y - 4) m = null;
            int now = m == null ? -1 : m.id;
            Integer was = WHERE.put(p.getUUID(), now);
            if (m == null || (was != null && was == now)) continue;
            Kingdom k = realm.kingdom(m.kingdom);
            Component name = Component.translatable("cld_kingdoms.monument." + m.kind);
            Component sub = Component.translatable(m.cave ? "cld_kingdoms.monument.sub_cave" : m.ruin ? "cld_kingdoms.monument.sub_ruin" : "cld_kingdoms.monument.sub", k == null ? "" : k.name);
            if (Cfg.TITLES.get()) {
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(10, 60, 20));
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(sub));
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(name.copy().withStyle(ChatFormatting.GOLD)));
            }
            if (m.found.add(p.getUUID())) {
                realm.setDirty();
                p.sendSystemMessage(Component.translatable(m.cave ? "cld_kingdoms.monument.found_cave" : m.ruin ? "cld_kingdoms.monument.found_ruin" : "cld_kingdoms.monument.found", name, k == null ? "" : k.name).withStyle(ChatFormatting.YELLOW));
                net.minecraft.advancements.AdvancementHolder adv = level.getServer().getAdvancements().get(ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, "monument/" + m.kind));
                if (adv != null) p.getAdvancements().award(adv, "found");
                if (m.cave) dev.cld.kingdoms.story.Story.deed(p, "cave");
                dev.cld.kingdoms.net.Net.syncMap(level.getServer());
            }
        }
        WHERE.keySet().removeIf(id -> level.getServer().getPlayerList().getPlayer(id) == null);
    }

    // стража и смотритель у целого памятника: стоят, пока игрок рядом, в мир не пишутся
    private static void guard(ServerLevel level, Realm realm) {
        for (var it = POSTS.entrySet().iterator(); it.hasNext(); ) {
            Soldier s = it.next().getValue();
            if (s.isRemoved() || !s.isAlive()) it.remove();
            else if (level.getNearestPlayer(s, 192) == null) {
                s.discard();
                it.remove();
            }
        }
        int guards = Cfg.MONUMENT_GUARDS.get();
        if (guards <= 0) return;
        long now = level.getGameTime();
        for (Monument m : realm.monuments) {
            if (m.ruin || m.cave || m.state != Monument.BUILT) continue;
            Monument.Kind k = m.kind();
            Kingdom kd = realm.kingdom(m.kingdom);
            if (k == null || kd == null) continue;
            boolean near = false;
            for (ServerPlayer p : level.players()) if (!p.isSpectator() && m.dist(p.getX(), p.getZ()) < 150 + Math.max(k.w(), k.d()) / 2.0) near = true;
            if (!near) continue;
            int x0 = m.x0() - 3, z0 = m.z0() - 3, x1 = m.x0() + k.w() + 2, z1 = m.z0() + k.d() + 2;
            // пост 0 смотритель, дальше стража по углам и серединам сторон. Паломников владелец убрал (анкета механик, ответ 147)
            int[][] spots = {{m.x, z0 - 2}, {m.x - 3, z0}, {m.x + 3, z0}, {x0, z0}, {x1, z0}, {x0, z1}, {x1, z1}, {x0, m.z}, {x1, m.z}};
            int posts = Math.min(guards, spots.length - 1) + 1;
            for (int i = 0; i < posts; i++) {
                long key = (long) m.id << 8 | i;
                if (POSTS.containsKey(key)) continue;
                Long dead = DEAD.get(key);
                if (dead != null && now < dead) continue;
                int sx = spots[i][0], sz = spots[i][1];
                if (!dev.cld.kingdoms.world.Chunks.ready(level, sx >> 4, sz >> 4)) continue;
                int y = Stamp.ground(level, sx, sz) + 1;
                // пост не должен попасть в стену или под карниз: ищем рядом клетку с воздухом в рост
                boolean clear = false;
                for (int o = 0; o < 25 && !clear; o++) {
                    int tx = spots[i][0] + (o % 5) - 2, tz = spots[i][1] + (o / 5) - 2;
                    if (o == 0) {
                        tx = spots[i][0];
                        tz = spots[i][1];
                    }
                    int ty = Stamp.ground(level, tx, tz) + 1;
                    BlockPos at = new BlockPos(tx, ty, tz);
                    if (level.getBlockState(at).getCollisionShape(level, at).isEmpty() && level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty() && level.getFluidState(at).isEmpty()) {
                        sx = tx;
                        sz = tz;
                        y = ty;
                        clear = true;
                    }
                }
                if (!clear) {
                    DEAD.put(key, now + 24000L);
                    continue;
                }
                Soldier s = Squad.spawn(level, new BlockPos(sx, y, sz), kd, null, i == 0 ? 1 : 3);
                if (s == null) continue;
                s.duty = Soldier.MONUMENT;
                s.ref = i;
                s.road = m.id;
                s.setOrder(Soldier.STAY);
                if (i == 0) {
                    // без оружия и доспехов: это не бойцы
                    for (EquipmentSlot slot : EquipmentSlot.values()) s.setItemSlot(slot, ItemStack.EMPTY);
                    s.setCustomName(Component.translatable("cld_kingdoms.wonder.keeper_name", Wonders.keeperName(kd, m)));
                } else {
                    s.setCustomName(Component.translatable("cld_kingdoms.monument.guard"));
                }
                POSTS.put(key, s);
            }
        }
    }

    public static void onDeath(ServerLevel level, Soldier s) {
        long key = (long) s.road << 8 | s.ref;
        POSTS.remove(key);
        DEAD.put(key, level.getGameTime() + 24000L);
    }

    // ближайший памятник под имя: monument, monument_ruin, monument_cave, monument_<вид>
    public static Monument nearest(Realm realm, String name, double x, double z) {
        String kind = name.length() > 9 ? name.substring(9) : "";
        Monument best = null;
        for (Monument m : realm.monuments) {
            if (kind.equals("cave") ? !m.cave : kind.equals("ruin") ? !m.ruin : m.ruin || m.cave || (!kind.isEmpty() && !m.kind.equals(kind))) continue;
            if (best == null || m.dist(x, z) < best.dist(x, z)) best = m;
        }
        return best;
    }

    // ближайший памятник этих народов, который игрок ещё не нашёл; руины идут наравне с целыми
    public static Monument unfound(Realm realm, java.util.Set<dev.cld.kingdoms.world.Nation> nations, UUID player, double x, double z) {
        Monument best = null, any = null;
        for (Monument m : realm.monuments) {
            Monument.Kind k = m.kind();
            if (k == null || !nations.contains(k.nation())) continue;
            if (any == null || m.dist(x, z) < any.dist(x, z)) any = m;
            if (player != null && m.found.contains(player)) continue;
            if (best == null || m.dist(x, z) < best.dist(x, z)) best = m;
        }
        return best != null ? best : any;
    }

    // карта с крестом на памятнике, как карты сокровищ у ванильного картографа
    public static ItemStack map(ServerLevel level, Monument m) {
        ItemStack map = net.minecraft.world.item.MapItem.create(level, m.x, m.z, (byte) 2, true, true);
        net.minecraft.world.item.MapItem.renderBiomePreviewMap(level, map);
        net.minecraft.world.level.saveddata.maps.MapItemSavedData.addTargetDecoration(map, new BlockPos(m.x, 64, m.z), "+",
                net.minecraft.world.level.saveddata.maps.MapDecorationTypes.RED_X);
        map.set(net.minecraft.core.component.DataComponents.ITEM_NAME,
                Component.translatable("cld_kingdoms.monument.map", Component.translatable("cld_kingdoms.monument." + m.kind)));
        return map;
    }

    // картограф деревни: карты памятников по типу жителя, болотный и из джунглей продают все
    public static void onTrades(net.neoforged.neoforge.event.village.VillagerTradesEvent e) {
        if (e.getType() != net.minecraft.world.entity.npc.VillagerProfession.CARTOGRAPHER) return;
        net.minecraft.world.entity.npc.VillagerTrades.ItemListing sale = (trader, rnd) -> {
            if (!Cfg.SPEC.isLoaded() || !Cfg.MONUMENTS.get() || !Cfg.MONUMENT_MAPS.get()) return null;
            if (!(trader.level() instanceof ServerLevel level) || level.dimension() != net.minecraft.world.level.Level.OVERWORLD) return null;
            java.util.Set<dev.cld.kingdoms.world.Nation> nations = java.util.EnumSet.noneOf(dev.cld.kingdoms.world.Nation.class);
            net.minecraft.world.entity.npc.VillagerType type = trader instanceof net.minecraft.world.entity.npc.Villager v ? v.getVillagerData().getType() : net.minecraft.world.entity.npc.VillagerType.PLAINS;
            if (type == net.minecraft.world.entity.npc.VillagerType.SWAMP || type == net.minecraft.world.entity.npc.VillagerType.JUNGLE) nations.addAll(java.util.EnumSet.allOf(dev.cld.kingdoms.world.Nation.class));
            else if (type == net.minecraft.world.entity.npc.VillagerType.SNOW || type == net.minecraft.world.entity.npc.VillagerType.TAIGA) nations.add(dev.cld.kingdoms.world.Nation.NORTH);
            else if (type == net.minecraft.world.entity.npc.VillagerType.DESERT || type == net.minecraft.world.entity.npc.VillagerType.SAVANNA) nations.add(dev.cld.kingdoms.world.Nation.DESERT);
            else nations.add(dev.cld.kingdoms.world.Nation.MIDLAND);
            net.minecraft.world.entity.player.Player near = level.getNearestPlayer(trader, 24);
            Monument m = unfound(Realm.get(level), nations, near == null ? null : near.getUUID(), trader.getX(), trader.getZ());
            if (m == null) return null;
            return new net.minecraft.world.item.trading.MerchantOffer(new net.minecraft.world.item.trading.ItemCost(net.minecraft.world.item.Items.EMERALD, Cfg.MONUMENT_MAP_PRICE.get()),
                    java.util.Optional.of(new net.minecraft.world.item.trading.ItemCost(net.minecraft.world.item.Items.COMPASS)), map(level, m), 12, 10, 0.2f);
        };
        e.getTrades().get(3).add(sale);
        e.getTrades().get(4).add(sale);
    }
}
