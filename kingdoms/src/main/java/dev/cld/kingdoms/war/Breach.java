package dev.cld.kingdoms.war;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.squad.Soldier;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.level.ExplosionEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// Разрушения при осаде (ответ 55 анкеты механик): камни из лагеря бьют в стены настоящими взрывами,
// сапёры врага закладывают заряды у стены. Каждый выбитый блок записан, после войны пролом заделывают.
public final class Breach {
    private static final String MINE = "cld_kmine";
    // взрыв нашего выстрела: поселение, по которому бьют
    private static int blast = -1;
    private static final Map<Integer, Integer> SHOT_IN = new HashMap<>(), MINE_IN = new HashMap<>();
    // сапёр в пути: поселение, цель, срок
    private static final Map<UUID, long[]> SAPPERS = new HashMap<>();

    private Breach() {}

    public static void clear() {
        SHOT_IN.clear();
        MINE_IN.clear();
        SAPPERS.clear();
        blast = -1;
    }

    private record Hole(int site, BlockPos pos, BlockState state) {}

    // выбитые блоки хранятся в своём файле мира, чтобы починка пережила перезапуск
    public static final class Store extends SavedData {
        final List<Hole> holes = new ArrayList<>();

        static Store get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Store::new, Store::load), "cld_kingdoms_breach");
        }

        static Store load(CompoundTag tag, HolderLookup.Provider reg) {
            Store s = new Store();
            var blocks = reg.lookupOrThrow(Registries.BLOCK);
            ListTag l = tag.getList("holes", 10);
            for (int i = 0; i < l.size(); i++) {
                CompoundTag h = l.getCompound(i);
                s.holes.add(new Hole(h.getInt("s"), BlockPos.of(h.getLong("p")), NbtUtils.readBlockState(blocks, h.getCompound("b"))));
            }
            return s;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
            ListTag l = new ListTag();
            for (Hole h : holes) {
                CompoundTag t = new CompoundTag();
                t.putInt("s", h.site);
                t.putLong("p", h.pos.asLong());
                t.put("b", NbtUtils.writeBlockState(h.state));
                l.add(t);
            }
            tag.put("holes", l);
            return tag;
        }

        int count(int site) {
            int n = 0;
            for (Hole h : holes) if (h.site == site) n++;
            return n;
        }
    }

    public static int count(ServerLevel level, int site) { return Store.get(level).count(site); }

    // раз в секунду
    public static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.SIEGE_DAMAGE.get()) return;
        ServerLevel level = server.overworld();
        sappers(level, realm);
        Store st = Store.get(level);
        for (Site t : realm.sites) {
            if (t.state == Site.PLAN) continue;
            boolean live = Siege.live(realm, t.id);
            if (!live) {
                if (!st.holes.isEmpty() && Siege.warFor(realm, t.id) == null) repair(level, realm, st, t);
                continue;
            }
            boolean near = false;
            for (ServerPlayer p : level.players()) if (!p.isSpectator() && t.dist(p.getX(), p.getZ()) < t.land() + 120) near = true;
            if (!near) continue;
            Cannons.tick(level, realm, t);
            int left = SHOT_IN.getOrDefault(t.id, Cfg.SIEGE_SHOT_S.get()) - 1;
            if (left <= 0) {
                left = Cfg.SIEGE_SHOT_S.get();
                shot(level, realm, t);
                Cannons.answer(level, realm, t);
            }
            SHOT_IN.put(t.id, left);
            if (Cfg.SIEGE_MINE_S.get() > 0) {
                int m = MINE_IN.getOrDefault(t.id, Cfg.SIEGE_MINE_S.get()) - 1;
                if (m <= 0) {
                    m = Cfg.SIEGE_MINE_S.get();
                    sapper(level, realm, t);
                }
                MINE_IN.put(t.id, m);
            }
        }
    }

    // Первая постройка на пути от лагеря к середине поселения.
    // Ответ: x, y верха, z и высота земли под ней, или null.
    // верх природной земли под столбцом: всё выше это кладка стены или дом (Stamp.ground считает землёй и кладку)
    // слой снега землёй не считаем: он лежит и на крышах, и на стенах
    // песчаник тоже: из него стены пустынных городов, и осада считала стену землёй
    static int earth(ServerLevel level, int x, int y, int z) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, y, z);
        for (int i = 0; i < 40; i++) {
            BlockState st = level.getBlockState(m.setY(y - i));
            if (st.is(BlockTags.DIRT) || st.is(BlockTags.BASE_STONE_OVERWORLD) || st.is(BlockTags.SAND) || st.is(BlockTags.SNOW) && !st.is(Blocks.SNOW) || st.is(BlockTags.ICE) || st.is(BlockTags.TERRACOTTA)
                    || st.is(Blocks.GRAVEL) || st.is(Blocks.DIRT_PATH) || st.is(Blocks.CLAY) || !st.getFluidState().isEmpty()) return y - i;
        }
        return y - 40;
    }

    private static int[] wall(ServerLevel level, Realm realm, Site t, int shift) {
        int[] c = Siege.pos(realm, t.id);
        double dx = t.x - c[0], dz = t.z - c[2], len = Math.sqrt(dx * dx + dz * dz);
        if (len < 30) return null;
        double ux = dx / len, uz = dz / len;
        double sx = c[0] - uz * shift, sz = c[2] + ux * shift;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        dev.cld.kingdoms.city.CityPlan plan = dev.cld.kingdoms.city.CityBuilder.plan(level, realm, t);
        boolean walled = plan != null && plan.wall > 0;
        int seen = 0, in = 0, tall = 0;
        double low = 999;
        // второй проход для стен с открытой стороной (подкова, полумесяц): там мерим просто расстоянием до середины
        for (int pass = 0; pass < 2; pass++) for (int d = 14; d < len - 16; d++) {
            int x = (int) Math.floor(sx + ux * d), z = (int) Math.floor(sz + uz * d);
            // лагерь может быть не загружен, когда игрок стоит у самой стены
            if (!dev.cld.kingdoms.world.Chunks.ready(level, x >> 4, z >> 4)) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
            BlockState top = level.getBlockState(m.set(x, y, z));
            // деревья у стен не цель: бьём по стене, а без стены или за проломом по первому дому внутри
            double off = plan == null ? -1 : plan.wallOff(x - t.x, z - t.z);
            // где стена уже пробита, камень летит дальше, в дома за ней
            boolean here = pass == 1 ? plan != null && Math.hypot(x - t.x, z - t.z) <= (walled ? plan.wall : t.land() - 8) : walled ? off <= 2 : off < 0;
            seen++;
            low = Math.min(low, off);
            if (here) {
                in++;
                tall = Math.max(tall, y - earth(level, x, y, z));
            }
            if (here && !top.is(BlockTags.LOGS) && !top.is(BlockTags.LEAVES)) {
                // постройка это столбец на 3 блока выше земли под ним: скат крыши вдоль луча ступеней не даёт
                int g = earth(level, x, y, z);
                if (y - g >= 3) return new int[]{x, y, z, g};
            }
            if (off < -90) break;
        }
        why = "столбцов " + seen + ", за стеной " + in + ", ближе всего к стене " + (int) low + ", выше земли до " + tall;
        return null;
    }

    // почему последний поиск цели ничего не дал, для команды проверки
    public static String why = "";

    public static boolean shot(ServerLevel level, Realm realm, Site t) {
        if (Store.get(level).count(t.id) >= Cfg.SIEGE_DAMAGE_MAX.get()) return false;
        RandomSource r = level.random;
        // напротив лагеря всё выбито: сектор обстрела шире
        int[] w = null;
        for (int span = 12; span <= 42 && w == null; span += 10) w = wall(level, realm, t, r.nextInt(span * 2 + 1) - span);
        if (w == null) return false;
        int[] c = Siege.pos(realm, t.id);
        // требушет слышно у лагеря, камень бьёт в верх стены
        if (!Cannons.fire(level, realm, t)) level.playSound(null, c[0], c[1] + 3, c[2], SoundEvents.CROSSBOW_SHOOT, SoundSource.HOSTILE, 3f, 0.4f);
        int y = Math.max(w[3] + 2, w[1] - r.nextInt(3));
        blast(level, t.id, w[0] + 0.5, y + 0.5, w[2] + 0.5, 2.4f);
        return true;
    }

    private static void blast(ServerLevel level, int site, double x, double y, double z, float power) {
        blast = site;
        try {
            level.explode(null, x, y, z, power, false, Level.ExplosionInteraction.TNT);
        } finally {
            blast = -1;
        }
    }

    // Наш взрыв блоки убирает сам: без выпавших предметов, сундуки и блоки построек колонии целы, каждый блок записан.
    public static void onDetonate(ExplosionEvent.Detonate e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;
        int site = blast;
        Entity src = e.getExplosion().getDirectSourceEntity();
        if (site < 0 && src != null && src.getPersistentData().contains(MINE)) site = src.getPersistentData().getInt(MINE) - 1;
        if (site < 0) return;
        Store st = Store.get(level);
        List<BlockPos> gone = new ArrayList<>();
        for (BlockPos p : e.getAffectedBlocks()) if (take(level, st, site, p)) gone.add(p.immutable());
        e.getAffectedBlocks().clear();
        // кладка стен крепче взрыва, поэтому пролом выбиваем сами: шаром вокруг места удара
        var hit = e.getExplosion().center();
        double rad = blast >= 0 ? 2.3 : 3.2;
        BlockPos mid = BlockPos.containing(hit);
        int ri = (int) Math.ceil(rad);
        for (BlockPos p : BlockPos.betweenClosed(mid.offset(-ri, -ri, -ri), mid.offset(ri, ri, ri))) {
            double d = Math.sqrt(p.distSqr(mid));
            if (d > rad || d > rad - 1 && level.random.nextInt(5) < 2) continue;
            if (take(level, st, site, p)) gone.add(p.immutable());
        }
        // жители колонии под обстрелом не гибнут, достаётся игрокам и бойцам
        e.getAffectedEntities().removeIf(en -> !(en instanceof Player) && !(en instanceof Soldier));
        // фонари, факелы и знамёна без опоры уходят вместе со стеной и вернутся с ней
        for (int pass = 0; pass < 3 && !gone.isEmpty(); pass++) {
            List<BlockPos> next = new ArrayList<>();
            for (BlockPos p : gone) {
                for (Direction dir : Direction.values()) {
                    BlockPos n = p.relative(dir);
                    BlockState s = level.getBlockState(n);
                    if (s.isAir() || s.canSurvive(level, n)) continue;
                    if (take(level, st, site, n)) next.add(n);
                }
            }
            gone = next;
        }
        st.setDirty();
        var c = e.getExplosion().center();
        for (ItemEntity it : level.getEntitiesOfClass(ItemEntity.class, new AABB(c.x - 9, c.y - 9, c.z - 9, c.x + 9, c.y + 9, c.z + 9), i -> i.getAge() < 3)) it.discard();
    }

    private static boolean take(ServerLevel level, Store st, int site, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (s.isAir() || !s.getFluidState().isEmpty() && s.is(Blocks.WATER)) return false;
        if (level.getBlockEntity(p) != null || s.getDestroySpeed(level, p) < 0) return false;
        // деревья не трогаем: без ствола крона осыпается саженцами и палками на землю
        if (s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES)) return false;
        st.holes.add(new Hole(site, p.immutable(), s));
        level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
        return true;
    }

    // после войны пролом заделывают: снизу вверх, сначала кладка, потом мелочь на ней
    private static void repair(ServerLevel level, Realm realm, Store st, Site t) {
        int n = Cfg.SIEGE_REPAIR.get();
        boolean had = false;
        for (int k = 0; k < n; k++) {
            int best = -1;
            long bk = Long.MAX_VALUE;
            for (int i = 0; i < st.holes.size(); i++) {
                Hole h = st.holes.get(i);
                if (h.site != t.id) continue;
                had = true;
                if (!dev.cld.kingdoms.world.Chunks.ready(level, h.pos.getX() >> 4, h.pos.getZ() >> 4)) continue;
                long key = (h.state.isCollisionShapeFullBlock(level, h.pos) ? 0 : 100000L) + h.pos.getY();
                if (key < bk) {
                    bk = key;
                    best = i;
                }
            }
            if (best < 0) break;
            Hole h = st.holes.remove(best);
            st.setDirty();
            BlockState now = level.getBlockState(h.pos);
            if (!now.isAir() && !now.canBeReplaced()) continue;
            level.setBlock(h.pos, h.state, 2 | 16);
            var snd = h.state.getSoundType(level, h.pos, null);
            level.playSound(null, h.pos, snd.getPlaceSound(), SoundSource.BLOCKS, 1f, snd.getPitch() * 0.8f);
        }
        if (had && st.count(t.id) == 0) {
            KingdomsMod.LOG.info("Пролом у {} заделан", t.name);
            for (ServerPlayer p : level.players()) if (t.dist(p.getX(), p.getZ()) < t.land() + 60) p.sendSystemMessage(Component.translatable("cld_kingdoms.siege.repaired", t.name).withStyle(ChatFormatting.GREEN));
        }
    }

    // один из осаждающих бежит к стене с зарядом
    public static boolean sapper(ServerLevel level, Realm realm, Site t) {
        if (Store.get(level).count(t.id) >= Cfg.SIEGE_DAMAGE_MAX.get()) return false;
        int[] w = wall(level, realm, t, level.random.nextInt(17) - 8);
        if (w == null) return false;
        int[] c = Siege.pos(realm, t.id);
        Soldier pick = null;
        for (Soldier s : level.getEntitiesOfClass(Soldier.class, new AABB(c[0] - 40, c[1] - 20, c[2] - 40, c[0] + 40, c[1] + 30, c[2] + 40), s -> Siege.of(s) == t.id && s.errand == null && s.kind != Soldier.ARCHER)) pick = s;
        if (pick == null) return false;
        // встаёт у подножия стены со стороны лагеря
        double dx = c[0] - w[0], dz = c[2] - w[2], len = Math.max(1, Math.sqrt(dx * dx + dz * dz));
        BlockPos at = new BlockPos(w[0] + (int) Math.round(dx / len), w[3] + 1, w[2] + (int) Math.round(dz / len));
        pick.errand = at;
        pick.garb = Soldier.G_SAPPER;
        pick.setTarget(null);
        pick.getNavigation().moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 1.25);
        SAPPERS.put(pick.getUUID(), new long[]{t.id, at.asLong(), level.getGameTime() + 20 * 60});
        return true;
    }

    private static void sappers(ServerLevel level, Realm realm) {
        if (SAPPERS.isEmpty()) return;
        for (var it = SAPPERS.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            long[] a = e.getValue();
            Entity en = level.getEntity(e.getKey());
            if (!(en instanceof Soldier s) || !s.isAlive()) {
                it.remove();
                continue;
            }
            BlockPos at = BlockPos.of(a[1]);
            double d = s.distanceToSqr(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            boolean late = level.getGameTime() > a[2];
            if (d > 9 && !late) {
                if (s.getNavigation().isDone()) s.getNavigation().moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 1.25);
                continue;
            }
            it.remove();
            s.errand = null;
            // не дошёл за минуту: вернулся ни с чем
            if (d > 100) continue;
            PrimedTnt tnt = new PrimedTnt(level, s.getX(), s.getY(), s.getZ(), s);
            tnt.setFuse(80);
            tnt.getPersistentData().putInt(MINE, (int) a[0] + 1);
            level.addFreshEntity(tnt);
            level.playSound(null, s.blockPosition(), SoundEvents.TNT_PRIMED, SoundSource.HOSTILE, 2f, 1f);
            Site t = realm.site((int) a[0]);
            if (t != null) for (ServerPlayer p : level.players()) if (p.distanceToSqr(s) < 80 * 80) p.sendSystemMessage(Component.translatable("cld_kingdoms.siege.mine", t.name).withStyle(ChatFormatting.RED));
        }
    }
}
