package dev.cld.kingdoms.war;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.city.CityBuilder;
import dev.cld.kingdoms.city.CityPlan;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.fml.ModList;

// Пушки Create Big Cannons: на стенах столиц и перед осадным лагерем. Без мода пушек нет, лагерь бьёт камнями как раньше.
// Пушка это четыре блока мода в ряд (казённик, камора, два ствола), стреляет наш код: вспышка, дым и грохот у дула.
public final class Cannons {
    private Cannons() {}

    private static final String MOD = "createbigcannons";
    private static final Direction[] SIDES = {Direction.SOUTH, Direction.WEST, Direction.NORTH, Direction.EAST};

    public static boolean on() { return Cfg.CANNONS.get() && ModList.get().isLoaded(MOD); }

    private static String camp(int site) { return "gun|" + site; }

    private static String wall(int site) { return "wgunz|" + site; }

    private static Block block(String id) { return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(MOD, id)); }

    // Раз в секунду для осаждённого поселения, когда игрок рядом.
    public static void tick(ServerLevel level, Realm realm, Site t) {
        if (!on()) return;
        if (realm.flags.getOrDefault(camp(t.id), 0) == 0) campGuns(level, realm, t);
        if (t.type == SiteType.CAPITAL) wallGuns(level, realm, t);
    }

    // Стены столицы получают пушки и без осады, когда игрок подошёл.
    public static void peace(net.minecraft.server.MinecraftServer server, Realm realm) {
        if (!on() || server.getTickCount() % 200 != 7) return;
        ServerLevel level = server.overworld();
        for (Site t : realm.sites) {
            if (t.type != SiteType.CAPITAL || t.state == Site.PLAN || realm.flags.getOrDefault(wall(t.id), 0) == 15) continue;
            for (net.minecraft.server.level.ServerPlayer p : level.players()) {
                if (t.dist(p.getX(), p.getZ()) < t.land() + 60) {
                    wallGuns(level, realm, t);
                    break;
                }
            }
        }
    }

    // две пушки перед рогатками лагеря, дулом к стенам
    private static void campGuns(ServerLevel level, Realm realm, Site t) {
        int[] c = Siege.pos(realm, t.id);
        for (int i = 0; i < 2; i++) {
            int x = c[0] + (i == 0 ? -8 : 8), z = c[2] - 15;
            if (!dev.cld.kingdoms.world.Chunks.ready(level, x >> 4, z >> 4) || !dev.cld.kingdoms.world.Chunks.ready(level, x >> 4, (z - 4) >> 4)) return;
        }
        for (int i = 0; i < 2; i++) {
            int x = c[0] + (i == 0 ? -8 : 8), z = c[2] - 15;
            int y = 0;
            for (int k = 0; k < 4; k++) y = Math.max(y, Breach.earth(level, x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z - k) - 1, z - k));
            lay(level, x, y + 1, z, Direction.NORTH, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
        }
        realm.flags.put(camp(t.id), 1);
        realm.setDirty();
        KingdomsMod.LOG.info("Пушки осадного лагеря у {} поставлены", t.name);
    }

    // по пушке на каждую сторону стены, в стороне от ворот
    private static void wallGuns(ServerLevel level, Realm realm, Site t) {
        int done = realm.flags.getOrDefault(wall(t.id), 0);
        if (done == 15) return;
        CityPlan plan = CityBuilder.plan(level, realm, t);
        if (plan == null || plan.wall <= 0) return;
        for (int s = 0; s < 4; s++) {
            if ((done & 1 << s) != 0) continue;
            Direction out = SIDES[s];
            boolean wait = false, put = false;
            // в стороне от ворот, а где там башня с крышей или пролом, ещё дальше вдоль стены
            for (int shift : new int[]{14, -14, 21, -21, 28, -28}) {
                int sx = -out.getStepZ() * shift, sz = out.getStepX() * shift;
                // от поля к середине: первая точка на оси стены
                int at = Integer.MIN_VALUE;
                for (int d = t.land() + 12; d > 12; d--) {
                    if (Math.abs(plan.wallOff(out.getStepX() * d + sx, out.getStepZ() * d + sz)) <= 0.8) {
                        at = d;
                        break;
                    }
                }
                if (at == Integer.MIN_VALUE) continue;
                int x = t.x + out.getStepX() * at + sx, z = t.z + out.getStepZ() * at + sz;
                if (!dev.cld.kingdoms.world.Chunks.ready(level, x >> 4, z >> 4) || !dev.cld.kingdoms.world.Chunks.ready(level, (x + out.getStepX() * 6) >> 4, (z + out.getStepZ() * 6) >> 4) || !dev.cld.kingdoms.world.Chunks.ready(level, (x - out.getStepX() * 2) >> 4, (z - out.getStepZ() * 2) >> 4)) {
                    wait = true;
                    break;
                }
                int y = walk(level, x, z);
                // ход стены это полный блок на 3 и больше выше поля перед стеной
                if (y == Integer.MIN_VALUE || y - walk(level, x + out.getStepX() * 6, z + out.getStepZ() * 6) < 3) continue;
                int in = walk(level, x - out.getStepX(), z - out.getStepZ());
                if (in == Integer.MIN_VALUE || Math.abs(in - y) > 1) continue;
                y = Math.max(y, in);
                int bx = x - out.getStepX(), bz = z - out.getStepZ();
                dev.cld.kingdoms.world.Kingdom own = realm.kingdom(t.kingdom);
                lay(level, bx, y + 1, bz, out, (own == null ? Blocks.STONE_BRICKS : own.nation.base).defaultBlockState());
                realm.flags.put(wall(t.id) + "|" + s + "|x", bx);
                realm.flags.put(wall(t.id) + "|" + s + "|y", y + 1);
                realm.flags.put(wall(t.id) + "|" + s + "|z", bz);
                KingdomsMod.LOG.info("Пушка на стене {}: {} {} {}, дулом на {}", t.name, bx, y + 1, bz, out.getName());
                put = true;
                break;
            }
            if (wait) continue;
            if (!put) KingdomsMod.LOG.info("Пушка на стене {}: на стороне {} стены нет", t.name, out.getName());
            done |= 1 << s;
        }
        if (done != realm.flags.getOrDefault(wall(t.id), 0)) {
            realm.flags.put(wall(t.id), done);
            realm.setDirty();
        }
    }

    // верх столбца без снега, оград и фонарей; не полный блок наверху (крыша башни, навес) не годится
    private static int walk(ServerLevel level, int x, int z) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
        for (int i = 0; i < 4; i++) {
            BlockState st = level.getBlockState(m.set(x, y, z));
            if (st.isCollisionShapeFullBlock(level, m)) return y;
            if (!st.is(Blocks.SNOW) && !st.is(net.minecraft.tags.BlockTags.FENCES) && !st.is(net.minecraft.tags.BlockTags.WALLS) && !st.is(Blocks.LANTERN)) return Integer.MIN_VALUE;
            y--;
        }
        return Integer.MIN_VALUE;
    }

    // казённик в точке, дальше камора и два ствола в сторону dir; под ними опора до твёрдого
    private static void lay(ServerLevel level, int x, int y, int z, Direction dir, BlockState prop) {
        String[] ids = {"cast_iron_cannon_end", "cast_iron_cannon_chamber", "cast_iron_cannon_barrel", "cast_iron_cannon_barrel"};
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int k = 0; k < 4; k++) {
            int bx = x + dir.getStepX() * k, bz = z + dir.getStepZ() * k;
            BlockState st = block(ids[k]).defaultBlockState();
            // казённик смотрит назад, остальное вдоль ствола
            if (st.hasProperty(BlockStateProperties.FACING)) st = st.setValue(BlockStateProperties.FACING, k == 0 ? dir.getOpposite() : dir);
            level.setBlock(m.set(bx, y, bz), st, 2 | 16);
            // дуло висит над полем, под ним опоры нет
            if (k == 3) continue;
            for (int d = 1; d <= 3; d++) {
                BlockState below = level.getBlockState(m.set(bx, y - d, bz));
                if (below.blocksMotion()) break;
                level.setBlock(m, prop, 2 | 16);
            }
        }
    }

    // Выстрел осадной пушки: вспышка у дула одной из двух. Ответ false, если пушек нет.
    public static boolean fire(ServerLevel level, Realm realm, Site t) {
        if (!on() || realm.flags.getOrDefault(camp(t.id), 0) == 0) return false;
        int[] c = Siege.pos(realm, t.id);
        int x = c[0] + (level.random.nextBoolean() ? -8 : 8), z = c[2] - 19;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z + 1);
        flash(level, x + 0.5, y - 0.5, z + 0.5);
        return true;
    }

    // Ответный выстрел со стены: ядро падает перед лагерем, блоки целы.
    public static void answer(ServerLevel level, Realm realm, Site t) {
        if (!on() || realm.flags.getOrDefault(wall(t.id), 0) == 0) return;
        // лагерь к югу от стен, значит бьёт южная пушка
        String k = wall(t.id) + "|0|";
        if (!realm.flags.containsKey(k + "x")) return;
        int x = realm.flags.get(k + "x"), y = realm.flags.get(k + "y"), z = realm.flags.get(k + "z");
        if (!dev.cld.kingdoms.world.Chunks.ready(level, x >> 4, z >> 4)) return;
        if (!level.getBlockState(new BlockPos(x, y, z + 2)).is(block("cast_iron_cannon_barrel"))) return;
        flash(level, x + 0.5, y + 0.5, z + 4.5);
        int[] c = Siege.pos(realm, t.id);
        double hx = c[0] + level.random.nextInt(21) - 10, hz = c[2] - 22 - level.random.nextInt(6);
        if (!dev.cld.kingdoms.world.Chunks.ready(level, (int) hx >> 4, (int) hz >> 4)) return;
        double hy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) hx, (int) hz);
        level.explode(null, hx, hy + 0.5, hz, 1.6f, false, Level.ExplosionInteraction.NONE);
    }

    private static void flash(ServerLevel level, double x, double y, double z) {
        level.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 4f, 0.7f);
        level.sendParticles(ParticleTypes.EXPLOSION, x, y, z, 2, 0.2, 0.2, 0.2, 0);
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, y, z, 14, 0.4, 0.3, 0.4, 0.02);
        level.sendParticles(ParticleTypes.FLAME, x, y, z, 10, 0.2, 0.2, 0.2, 0.05);
    }
}
