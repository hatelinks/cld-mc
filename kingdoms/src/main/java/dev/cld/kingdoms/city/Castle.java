package dev.cld.kingdoms.city;

import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Nation;
import dev.cld.kingdoms.world.Site;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.HashMap;
import java.util.Map;

// Замок короля в столице. Проект сделан скиллом minecraft-master-builder (kingdoms/buildings/castle_*), в моде лежит шаблоном .nbt.
// Ставится блоками по времени за тик (Paste), воротами на юг, к площади.
public final class Castle {
    // размер шаблона и на сколько слоёв он уходит в землю
    public static final int W = 62, D = 69, H = 38, SUNK = 3;
    // на каком блоке шаблона остановилась постановка
    private static final Map<Integer, Integer> AT = new HashMap<>();

    private Castle() {}

    public static boolean has(Nation n) { return true; }

    // У каждого народа свой замок по своему плану: каменный замок с куртинами и башнями у срединных земель,
    // двор конунга с валом, частоколом и медовым залом у севера, касба с садом и тронным айваном у пустыни.
    // Столицы одного народа получают разные варианты плана (башни, очертание стен, крыши, двор).
    private static ResourceLocation template(Nation n, int variant) {
        String name = "royal_castle_" + (n == Nation.NORTH ? "north" : n == Nation.DESERT ? "desert" : "mid");
        return ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, variant == 0 ? name : name + "_" + (variant + 1));
    }

    // номер варианта: какая по счёту это столица своего народа в мире
    public static int variant(dev.cld.kingdoms.world.Realm realm, Site site, Kingdom k) {
        int n = 0;
        for (Site o : realm.sites) {
            if (o.id >= site.id || o.type != dev.cld.kingdoms.world.SiteType.CAPITAL) continue;
            Kingdom ok = realm.kingdomOf(o);
            if (ok != null && ok.nation == k.nation) n++;
        }
        return n % 3;
    }

    public static void clear() { AT.clear(); }

    // true, когда замок стоит целиком
    public static boolean place(ServerLevel level, Site site, Kingdom k, CityPlan.Lot lot, int index, Stamp stamp) {
        int variant = variant(dev.cld.kingdoms.world.Realm.get(level), site, k);
        var load = Paste.load(level.getServer(), template(k.nation, variant));
        if (!load.isDone()) return false;
        Paste.Data data = load.isCompletedExceptionally() ? null : load.join();
        if (data == null) {
            KingdomsMod.LOG.error("{}: шаблон замка не найден, замок пропущен", site.name);
            return true;
        }
        int wx0 = site.x + lot.x0, wz0 = site.z + lot.z0;
        int gy = stamp != null && stamp.shaped(lot.cx(), lot.cz()) ? Math.max(stamp.grade().lotY(index), level.getSeaLevel())
                : Stamp.ground(level, wx0 + lot.w / 2, wz0 + lot.d / 2);
        int y0 = gy - SUNK;
        Integer at = AT.get(site.id);
        if (at == null) {
            BlockState fill = k.nation.base.defaultBlockState();
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            // под шаблоном не должно остаться пустот: подсыпаем до твёрдой земли
            for (int x = wx0; x < wx0 + W; x++) {
                for (int z = wz0; z < wz0 + D; z++) {
                    for (int y = y0 - 1; y > y0 - 16; y--) {
                        BlockState st = level.getBlockState(p.set(x, y, z));
                        if (st.blocksMotion() && st.getFluidState().isEmpty()) break;
                        level.setBlock(p, fill, 34);
                    }
                }
            }
            AT.put(site.id, 0);
            return false;
        }
        // поворот на пол-оборота идёт вокруг начала шаблона, поэтому начало в дальнем углу участка
        int next = Paste.run(level, data, at, wx0 + W - 1, y0, wz0 + D - 1, true, System.nanoTime() + dev.cld.kingdoms.Cfg.PLACE_MS.get() * 1_000_000L);
        if (next < data.size()) {
            AT.put(site.id, next);
            return false;
        }
        Stamp.blend(level, wx0, wz0, wx0 + W - 1, wz0 + D - 1, 12, false);
        horses(level, wx0, y0, wz0);
        AT.remove(site.id);
        KingdomsMod.LOG.info("{}: замок короля (вариант {}) поставлен у {} {} {}", site.name, variant + 1, wx0 + W / 2, gy, wz0 + D / 2);
        return true;
    }

    // две лошади на привязи в конюшне: ищем столбы забора под крышей, у которых рядом свободное место с полом
    private static void horses(ServerLevel level, int wx0, int y0, int wz0) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        java.util.List<BlockPos> done = new java.util.ArrayList<>();
        for (int y = y0 + 1; y <= y0 + SUNK + 3 && done.size() < 2; y++) {
            for (int x = wx0 + 1; x < wx0 + W - 1 && done.size() < 2; x++) {
                next:
                for (int z = wz0 + 1; z < wz0 + D - 1 && done.size() < 2; z++) {
                    if (!level.getBlockState(p.set(x, y, z)).is(net.minecraft.tags.BlockTags.WOODEN_FENCES)) continue;
                    BlockPos post = p.immutable();
                    for (BlockPos o : done) if (o.distManhattan(post) < 4) continue next;
                    // под открытым небом это ограда двора, а не стойло
                    if (level.canSeeSky(post.above(3))) continue;
                    for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                        BlockPos at = post.relative(dir);
                        if (!level.getBlockState(at).isAir() || !level.getBlockState(at.above()).isAir() || !level.getBlockState(at.below()).blocksMotion()) continue;
                        net.minecraft.world.entity.animal.horse.Horse h = net.minecraft.world.entity.EntityType.HORSE.create(level);
                        if (h == null) continue next;
                        h.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180f, 0f);
                        h.finalizeSpawn(level, level.getCurrentDifficultyAt(at), net.minecraft.world.entity.MobSpawnType.STRUCTURE, null);
                        h.setTamed(true);
                        h.setPersistenceRequired();
                        level.addFreshEntity(h);
                        h.setLeashedTo(net.minecraft.world.entity.decoration.LeashFenceKnotEntity.getOrCreateKnot(level, post), true);
                        done.add(post);
                        continue next;
                    }
                }
            }
        }
        if (done.isEmpty()) KingdomsMod.LOG.info("Замок у {} {}: стойла для лошадей не нашлись", wx0, wz0);
    }
}
