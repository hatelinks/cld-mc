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
// Ставится полосами по два блока за тик, воротами на юг, к площади.
public final class Castle {
    // размер шаблона и на сколько слоёв он уходит в землю
    public static final int W = 62, D = 69, H = 38, SUNK = 3;
    private static final int STRIP = 2;
    // на какой полосе остановилась постановка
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
        StructureTemplate t = level.getStructureManager().get(template(k.nation, variant)).orElse(null);
        if (t == null) {
            KingdomsMod.LOG.error("{}: шаблон замка не найден, замок пропущен", site.name);
            return true;
        }
        int wx0 = site.x + lot.x0, wz0 = site.z + lot.z0;
        int gy = stamp != null && stamp.shaped(lot.cx(), lot.cz()) ? Math.max(stamp.grade().lotY(index), level.getSeaLevel())
                : Stamp.ground(level, wx0 + lot.w / 2, wz0 + lot.d / 2);
        int y0 = gy - SUNK;
        int strip = AT.getOrDefault(site.id, 0);
        int xa = wx0 + strip * STRIP, xb = Math.min(wx0 + W - 1, xa + STRIP - 1);
        BlockState fill = k.nation.base.defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        // под шаблоном не должно остаться пустот: подсыпаем до твёрдой земли
        for (int x = xa; x <= xb; x++) {
            for (int z = wz0; z < wz0 + D; z++) {
                for (int y = y0 - 1; y > y0 - 16; y--) {
                    BlockState st = level.getBlockState(p.set(x, y, z));
                    if (st.blocksMotion() && st.getFluidState().isEmpty()) break;
                    level.setBlock(p, fill, 34);
                }
            }
        }
        // поворот на пол-оборота идёт вокруг начала шаблона, поэтому начало ставим в дальний угол участка
        BlockPos origin = new BlockPos(wx0 + W - 1, y0, wz0 + D - 1);
        StructurePlaceSettings set = new StructurePlaceSettings().setRotation(Rotation.CLOCKWISE_180).setIgnoreEntities(true).setKnownShape(true)
                .setBoundingBox(new BoundingBox(xa, y0, wz0, xb, y0 + H, wz0 + D - 1));
        // пустота шаблона вокруг замка оставляет землю города как есть
        set.addProcessor(new net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor(java.util.List.of(net.minecraft.world.level.block.Blocks.STRUCTURE_VOID)));
        t.placeInWorld(level, origin, origin, set, level.random, 2 | 16 | 32);
        if (xb < wx0 + W - 1) {
            AT.put(site.id, strip + 1);
            return false;
        }
        AT.remove(site.id);
        KingdomsMod.LOG.info("{}: замок короля (вариант {}) поставлен у {} {} {}", site.name, variant + 1, wx0 + W / 2, gy, wz0 + D / 2);
        return true;
    }
}
