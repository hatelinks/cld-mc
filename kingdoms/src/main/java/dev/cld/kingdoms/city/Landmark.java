package dev.cld.kingdoms.city;

import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Nation;
import dev.cld.kingdoms.world.Site;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Городские здания без хижины MineColonies: храм, часовня, арена, портовый склад, дом игрока.
// Проекты сделаны скиллом minecraft-master-builder (kingdoms/buildings/town), в моде лежат шаблонами .nbt, свой у каждого народа.
// В шаблоне вход смотрит на север, участок плана поворачивает его входом к улице.
public final class Landmark {
    public static final String PREFIX = "landmark_";
    // шаблон уходит в землю на два слоя
    public static final int SUNK = 2;
    private static final int STRIP = 6;
    // на какой полосе остановилась постановка: ключ из поселения и номера участка
    private static final Map<Long, Integer> AT = new HashMap<>();

    private Landmark() {}

    // ширина, глубина и высота шаблона
    public static int[] size(String kind) {
        return switch (kind) {
            case "temple" -> new int[]{17, 27, 34};
            case "chapel" -> new int[]{9, 13, 18};
            case "arena" -> new int[]{29, 27, 14};
            case "harbor" -> new int[]{13, 11, 14};
            case "camp" -> new int[]{21, 21, 14};
            case "siege" -> new int[]{27, 23, 14};
            case "treasury" -> new int[]{11, 13, 15};
            case "tavern" -> new int[]{15, 16, 19};
            case "graveyard" -> new int[]{13, 14, 10};
            case "milestone" -> new int[]{5, 5, 8};
            case "shrine" -> new int[]{7, 7, 10};
            case "post" -> new int[]{11, 9, 10};
            case "farm" -> new int[]{15, 13, 11};
            case "mill", "windmill" -> new int[]{11, 11, 17};
            case "sawmill" -> new int[]{13, 11, 10};
            case "watermill" -> new int[]{11, 11, 10};
            case "truce" -> new int[]{11, 11, 12};
            case "rebel1" -> new int[]{13, 13, 16};
            case "rebel2" -> new int[]{13, 13, 14};
            case "rebel3" -> new int[]{11, 11, 27};
            case "rebel4" -> new int[]{15, 13, 11};
            default -> new int[]{9, 11, 16};
        };
    }

    // запись для раскладки: по ней план считает размер участка и поворот
    public static Packs.Bp bp(String hut) {
        int[] s = size(hut.substring(PREFIX.length()));
        return new Packs.Bp(hut, hut, 1, s[0], s[2], s[1], SUNK, 2, false, false);
    }

    public static boolean is(CityPlan.Lot lot) { return lot.bp != null && lot.bp.hut().startsWith(PREFIX); }

    public static void clear() { AT.clear(); }

    private static ResourceLocation template(String kind, Nation n) {
        // с Create у портового склада работающий кран на канатном шкиве (ответ 117), размер шаблона тот же
        if (kind.equals("harbor") && dev.cld.kingdoms.quest.Wayside.create()) kind = "harborc";
        return ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, kind + "_" + (n == Nation.NORTH ? "north" : n == Nation.DESERT ? "desert" : "mid"));
    }

    // true, когда здание стоит целиком
    public static boolean place(ServerLevel level, Site site, Kingdom k, CityPlan.Lot lot, int index, Stamp stamp) {
        String kind = lot.bp.hut().substring(PREFIX.length());
        int wx0 = site.x + lot.x0, wz0 = site.z + lot.z0;
        long key = ((long) site.id << 16) | index;
        boolean first = !AT.containsKey(key) && !CityBuilder.FLOORS.containsKey(key);
        boolean outside = !(stamp != null && stamp.shaped(lot.cx(), lot.cz()));
        if (first && outside) {
            int relief = CityBuilder.relief(level, site, lot);
            if (relief > CityBuilder.STEEP) {
                KingdomsMod.LOG.info("{}: {} на обрыве (перепад {}), пропущено", site.name, kind, relief);
                return true;
            }
        }
        int gy = CityBuilder.level(level, site, lot, index, stamp);
        // за выровненной землёй города участок готовим сами: иначе храм стоял на бугре или был врыт в склон
        CityPlan plan = CityBuilder.planIfReady(site.id);
        if (first && plan != null && !(stamp != null && stamp.shaped(lot.cx(), lot.cz()))) CityBuilder.settle(level, site, plan, lot, gy, k.nation, stamp, size(kind)[2]);
        int strip = AT.getOrDefault(key, 0);
        int xa = wx0 + strip * STRIP, xb = Math.min(wx0 + lot.w - 1, xa + STRIP - 1);
        if (!put(level, k.nation, kind, wx0, gy, wz0, lot.w, lot.d, lot.rot, xa, xb)) {
            KingdomsMod.LOG.error("{}: шаблон {} не найден, здание пропущено", site.name, kind);
            return true;
        }
        if (xb < wx0 + lot.w - 1) {
            AT.put(key, strip + 1);
            return false;
        }
        AT.remove(key);
        KingdomsMod.LOG.info("{}: {} поставлено у {} {} {}", site.name, kind, wx0 + lot.w / 2, gy, wz0 + lot.d / 2);
        return true;
    }

    // Ставит полосу шаблона от xa до xb. Угол участка wx0, wz0, размер после поворота w на d, gy высота земли.
    // rot: четверти по часовой, 0 вход на север, 2 на юг
    public static boolean put(ServerLevel level, Nation n, String kind, int wx0, int gy, int wz0, int w, int d, int rot, int xa, int xb) {
        StructureTemplate t = level.getStructureManager().get(template(kind, n)).orElse(null);
        if (t == null) return false;
        int y0 = gy - SUNK;
        int h = size(kind)[2];
        BlockState fill = n.base.defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        // под зданием не должно остаться пустот: подсыпаем до твёрдой земли
        for (int x = xa; x <= xb; x++) {
            for (int z = wz0; z < wz0 + d; z++) {
                for (int y = y0 - 1; y > y0 - 12; y--) {
                    BlockState st = level.getBlockState(p.set(x, y, z));
                    if (st.blocksMotion() && st.getFluidState().isEmpty()) break;
                    level.setBlock(p, fill, 34);
                }
            }
        }
        // поворот идёт вокруг начала шаблона, поэтому начало ставим в нужный угол участка
        Rotation r = switch (rot & 3) {
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
        BlockPos origin = switch (rot & 3) {
            case 1 -> new BlockPos(wx0 + w - 1, y0, wz0);
            case 2 -> new BlockPos(wx0 + w - 1, y0, wz0 + d - 1);
            case 3 -> new BlockPos(wx0, y0, wz0 + d - 1);
            default -> new BlockPos(wx0, y0, wz0);
        };
        StructurePlaceSettings set = new StructurePlaceSettings().setRotation(r).setIgnoreEntities(true).setKnownShape(true)
                .setBoundingBox(new BoundingBox(xa, y0, wz0, xb, y0 + h, wz0 + d - 1));
        // пустота шаблона вокруг здания оставляет землю города как есть
        set.addProcessor(new BlockIgnoreProcessor(List.of(Blocks.STRUCTURE_VOID)));
        t.placeInWorld(level, origin, origin, set, level.random, 2 | 16 | 32);
        return true;
    }
}
