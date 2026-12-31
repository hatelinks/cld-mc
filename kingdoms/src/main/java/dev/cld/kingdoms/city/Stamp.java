package dev.cld.kingdoms.city;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.world.Nation;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.HashMap;
import java.util.Map;

// Ставит стены, башни, ворота, улицы, фонари и поля по одному столбцу. Что стоять в столбце, говорит CityPlan.
public final class Stamp {
    public static final int WALL_H = 8, TOWER_H = 13, GATE_H = 11, INNER_H = 6;

    private final ServerLevel level;
    private final CityPlan plan;
    private final Nation nation;
    private final boolean ruin;
    // город на месте руин: перед стройкой столбец чистится от остовов старых домов
    public boolean rebuild;
    private final int sea;
    // высота земли по генератору в точках вдоль стены: одна на отрезок, чтобы стена шла ступенями, а не по каждой кочке
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

    public Stamp(ServerLevel level, CityPlan plan) {
        this.level = level;
        this.plan = plan;
        this.nation = plan.kingdom.nation;
        this.ruin = plan.site.type == SiteType.RUIN;
        this.sea = level.getSeaLevel();
    }

    private static long mix(long a, long b) {
        long h = a * 0x9E3779B97F4A7C15L + b * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0xD6E8FEB86659FD93L;
        return h ^ (h >>> 29);
    }

    private int hash(int x, int z, int mod) { return (int) Math.floorMod(mix(mix(plan.site.seed, x), z), (long) mod); }

    private static boolean natural(BlockState st) {
        return st.is(Blocks.GRASS_BLOCK) || st.is(Blocks.DIRT) || st.is(Blocks.COARSE_DIRT) || st.is(Blocks.PODZOL) || st.is(Blocks.SAND) || st.is(Blocks.RED_SAND)
                || st.is(Blocks.SNOW_BLOCK) || st.is(Blocks.STONE) || st.is(Blocks.GRAVEL);
    }

    // участок постройки под цвет земли вокруг: голая земля и чужая трава или песок становятся тем, что лежит рядом, под снегом снег.
    // inner: красить и внутри участка (памятник), иначе только полосу вокруг, а внутри лишь землю и снег (сад замка не трогаем)
    public static void blend(ServerLevel level, int x0, int z0, int x1, int z1, int pad, boolean inner) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        java.util.Map<net.minecraft.world.level.block.Block, Integer> count = new java.util.HashMap<>();
        int all = 0, snowy = 0, r = pad + 3;
        for (int x = x0 - r; x <= x1 + r; x += 2) {
            for (int z = z0 - r; z <= z1 + r; z += 2) {
                boolean ring = x < x0 - pad || x > x1 + pad || z < z0 - pad || z > z1 + pad;
                if (!ring || level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) continue;
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                BlockState top = level.getBlockState(p.set(x, y - 1, z));
                if (top.is(Blocks.SNOW)) {
                    snowy++;
                    top = level.getBlockState(p.set(x, y - 2, z));
                }
                if (!natural(top) || top.is(Blocks.DIRT)) continue;
                all++;
                count.merge(top.getBlock(), 1, Integer::sum);
            }
        }
        net.minecraft.world.level.block.Block best = Blocks.GRASS_BLOCK;
        int max = 0;
        for (var e : count.entrySet()) {
            if (e.getValue() > max) {
                max = e.getValue();
                best = e.getKey();
            }
        }
        // смешанная земля вокруг: своей не навязываем
        boolean paint = all >= 8 && max * 2 > all;
        boolean snow = all >= 8 && snowy * 2 > all;
        BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
        BlockState want = best.defaultBlockState(), layer = Blocks.SNOW.defaultBlockState();
        for (int x = x0 - pad; x <= x1 + pad; x++) {
            for (int z = z0 - pad; z <= z1 + pad; z++) {
                if (level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) continue;
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                BlockState top = level.getBlockState(p.set(x, y - 1, z));
                if (top.is(Blocks.SNOW) || !natural(top)) continue;
                boolean in = x >= x0 && x <= x1 && z >= z0 && z <= z1;
                boolean swap = top.is(Blocks.DIRT) || ((inner || !in) && (top.is(Blocks.GRASS_BLOCK) || top.is(Blocks.SAND) || top.is(Blocks.COARSE_DIRT)));
                if (paint && swap && !top.is(best)) {
                    level.setBlock(p, want, 2 | 16);
                    top = want;
                } else if (!paint && top.is(Blocks.DIRT)) {
                    // вокруг нет ясной земли (город): голая земля хотя бы зарастает
                    level.setBlock(p, grass, 2 | 16);
                    top = grass;
                }
                // снег по большинству вокруг или по биому самого столбца: край снега идёт как в природе, а не по границе участка
                if (!level.getBlockState(p.set(x, y, z)).isAir() || !(snow || level.getBiome(p).value().coldEnoughToSnow(p))) continue;
                level.setBlock(p, layer, 2 | 16);
                if (top.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.SNOWY))
                    level.setBlock(p.set(x, y - 1, z), top.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.SNOWY, true), 2 | 16);
            }
        }
    }

    // земля под деревьями и травой: y верхнего блока грунта
    public static int ground(ServerLevel level, int x, int z) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
        // над местом может висеть летающий остров tcw: землю ищем от рельефа, а не от самого верхнего блока
        int relief = dev.cld.kingdoms.world.Heights.fast(level, x, z);
        if (relief != Integer.MIN_VALUE && y > relief + 24) y = relief + 24;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y, z);
        int min = level.getMinBuildHeight();
        for (int i = 0; i < 48 && y > min; i++) {
            BlockState st = level.getBlockState(p.setY(y));
            if (!st.getFluidState().isEmpty()) return y;
            if (soil(st)) return y;
            y--;
        }
        return y;
    }

    private static boolean soil(BlockState st) {
        if (st.isAir() || st.is(BlockTags.LOGS) || st.is(BlockTags.LEAVES) || st.canBeReplaced()) return false;
        if (st.is(Blocks.MUSHROOM_STEM) || st.is(Blocks.RED_MUSHROOM_BLOCK) || st.is(Blocks.BROWN_MUSHROOM_BLOCK)) return false;
        if (st.is(Blocks.BAMBOO) || st.is(Blocks.CACTUS) || st.is(Blocks.SUGAR_CANE) || st.is(Blocks.PUMPKIN) || st.is(Blocks.MELON)) return false;
        return st.blocksMotion();
    }

    // убирает деревья и траву над столбцом
    public static void clearAbove(ServerLevel level, int x, int from, int z, int height) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, from, z);
        int top = Math.min(level.getMaxBuildHeight() - 1, from + height);
        for (int y = from; y <= top; y++) {
            BlockState st = level.getBlockState(p.setY(y));
            if (st.isAir()) continue;
            if (y > from + 6 && !st.is(BlockTags.LOGS) && !st.is(BlockTags.LEAVES) && !st.is(Blocks.SNOW)) continue;
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 34);
        }
    }

    private void set(int x, int y, int z, BlockState st) {
        level.setBlock(pos.set(x, y, z), st, 34);
    }

    private void set(int x, int y, int z, Block b) { set(x, y, z, b.defaultBlockState()); }

    // высота земли по генератору на отрезке стены
    public int wallBase(int wx, int wz) {
        return Math.max(grade().y(wx - plan.site.x, wz - plan.site.z), sea);
    }

    private Grade grade;

    // столбец лежит там, где землю ровняют по общему профилю
    public boolean shaped(int lx, int lz) {
        return plan.rad(lx, lz) <= clearRadius() + 3;
    }

    private java.util.concurrent.CompletableFuture<Grade> gradeJob;

    // Профиль столицы это тысячи высот генератора, на тике сервера это секунды: считаем в фоне.
    // Пока не готов, стройка ждёт.
    public boolean ready() {
        if (grade != null) return true;
        if (gradeJob == null) {
            // первый вызов на потоке сервера: дальше Heights только читает
            dev.cld.kingdoms.world.Heights.fast(level, plan.site.x, plan.site.z);
            gradeJob = java.util.concurrent.CompletableFuture.supplyAsync(() -> new Grade(level, plan), dev.cld.kingdoms.world.Realms.WORK);
            return false;
        }
        if (!gradeJob.isDone()) return false;
        grade = gradeJob.join();
        return true;
    }

    public Grade grade() {
        if (grade == null) grade = gradeJob != null ? gradeJob.join() : new Grade(level, plan);
        return grade;
    }

    private static final int NO_GRADE = Integer.MIN_VALUE;
    private static final int EDGE_MAX = 40;

    // до какой высоты ровнять столбец: внутри поселения по общему профилю, за краем плавный переход к природной земле
    private int target(int wx, int wz, int lx, int lz) {
        double r = plan.rad(lx, lz);
        int in = clearRadius() + 3;
        if (r > in + EDGE_MAX) return NO_GRADE;
        int s = grade().y(lx, lz);
        if (r <= in) return s;
        int g = ground(level, wx, wz);
        // провал или вход в пещеру у края застройки перекрываем по профилю, а не подводим землю к его дну
        if (g < s - 6 && r <= in + 10) g = s;
        // чем выше склон над профилем, тем шире переход: гора у края сходит откосом, а не срезана стеной
        double w = Math.max(10, Math.min(EDGE_MAX, Math.abs(g - s) * 1.6));
        double t = (r - in) / w;
        if (t >= 1) return NO_GRADE;
        t = t * t * (3 - 2 * t);
        return (int) Math.round(s * (1 - t) + g * t);
    }

    private BlockState topSoil() {
        return (nation == Nation.DESERT ? Blocks.SAND : Blocks.GRASS_BLOCK).defaultBlockState();
    }

    // срезает или подсыпает столбец до нужной высоты и закладывает пустоты под ним (пещеры, провалы)
    public void shape(int wx, int wz, int target) {
        int g = ground(level, wx, wz);
        BlockState top = level.getBlockState(pos.set(wx, g, wz));
        // море и озеро за стеной не засыпаем, а внутри стен воды и лавы быть не должно: засыпаем до общего профиля
        // замёрзшая вода тоже вода: фонари растопят лёд, и внутри стен появится озеро
        boolean wet = !top.getFluidState().isEmpty() || frozen(top);
        // снег на земле запоминаем: после выравнивания он ложится обратно
        boolean snowy = top.is(Blocks.SNOW_BLOCK) || top.is(Blocks.POWDER_SNOW) || level.getBlockState(pos.set(wx, g + 1, wz)).is(Blocks.SNOW);
        boolean inside = dry(wx - plan.site.x, wz - plan.site.z);
        if (wet && g <= sea && !inside) return;
        // засыпанное место не ниже воды, иначе она натечёт обратно от соседей
        if (wet && target < g) target = g;
        // ручей за стеной перекрываем валом на блок выше воды, иначе он течёт в город по засыпанному руслу
        if (wet && !inside && g > sea) target = Math.max(target, g + 1);
        BlockState under = (nation == Nation.DESERT ? Blocks.SANDSTONE : Blocks.DIRT).defaultBlockState();
        if (g > target) {
            for (int y = target + 1; y <= g; y++) level.setBlock(pos.set(wx, y, wz), Blocks.AIR.defaultBlockState(), 34);
        } else if (g < target) {
            // над глубокой ямой кладём только перекрытие
            int from = target - g > 14 ? target - 3 : g;
            for (int y = from; y < target; y++) level.setBlock(pos.set(wx, y, wz), under, 34);
        }
        clearAbove(level, wx, target + 1, wz, 6);
        BlockState at = level.getBlockState(pos.set(wx, target, wz));
        if (g != target || !soil(at) || at.is(Blocks.SNOW_BLOCK) || at.is(Blocks.POWDER_SNOW) || !at.getFluidState().isEmpty() || frozen(at)) {
            level.setBlock(pos.set(wx, target, wz), topSoil(), 34);
        }
        // в холодном биоме выровненная земля не остаётся зелёным пятном среди снега
        // под срубленным деревом снега не было: смотрим и на соседей, иначе снег ляжет рваными пятнами
        if (!snowy) snowy = level.getBiome(pos.set(wx, target, wz)).value().coldEnoughToSnow(pos) || snowNear(wx, wz);
        if (snowy && level.getBlockState(pos.set(wx, target + 1, wz)).isAir() && Blocks.SNOW.defaultBlockState().canSurvive(level, pos)) {
            level.setBlock(pos, Blocks.SNOW.defaultBlockState(), 34);
            // трава под снегом белая и с боков: на уступах не видно голой земли
            BlockState below = level.getBlockState(pos.set(wx, target, wz));
            if (below.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.SNOWY)) {
                level.setBlock(pos, below.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.SNOWY, true), 34);
            }
        }
        for (int y = target - 1; y >= target - 8; y--) {
            BlockState st = level.getBlockState(pos.set(wx, y, wz));
            if (!soil(st) || !st.getFluidState().isEmpty()) level.setBlock(pos, under, 34);
        }
    }

    // лежит ли снег в трёх блоках от столбца хотя бы с одной стороны
    private boolean snowNear(int wx, int wz) {
        for (int i = 0; i < 4; i++) {
            int x = wx + (i == 0 ? 3 : i == 1 ? -3 : 0), z = wz + (i == 2 ? 3 : i == 3 ? -3 : 0);
            if (!dev.cld.kingdoms.world.Chunks.at(level, pos.set(x, 0, z))) continue;
            int g = ground(level, x, z);
            if (level.getBlockState(pos.set(x, g + 1, z)).is(Blocks.SNOW) || level.getBlockState(pos.set(x, g, z)).is(Blocks.SNOW_BLOCK)) return true;
        }
        return false;
    }

    private final StringBuilder drainLog = new StringBuilder();
    private int drainSeen;

    // первые источники воды, найденные на сухой земле: по ним видно, откуда вода
    public String drainNote() {
        String s = drainLog.length() == 0 ? "" : ", источники" + drainLog;
        drainLog.setLength(0);
        drainSeen = 0;
        return s;
    }

    // Засыпает воду и лаву на сухой земле чанка, кроме участков домов, площади, полей и причала. Возвращает число столбцов.
    public int drain(net.minecraft.world.level.ChunkPos c) {
        int n = 0;
        BlockState under = (nation == Nation.DESERT ? Blocks.SANDSTONE : Blocks.DIRT).defaultBlockState();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int wx = c.getMinBlockX() + dx, wz = c.getMinBlockZ() + dz;
                int lx = wx - plan.site.x, lz = wz - plan.site.z;
                if (ruin || !dry(lx, lz)) continue;
                int kind = plan.kind(lx, lz);
                if (kind == CityPlan.LOT || kind == CityPlan.PLAZA || kind == CityPlan.FIELD || kind == CityPlan.PIER) continue;
                int g = ground(level, wx, wz);
                BlockState top = level.getBlockState(pos.set(wx, g, wz));
                if (top.getFluidState().isEmpty()) continue;
                if (top.getFluidState().isSource() && drainSeen++ < 6) drainLog.append(' ').append(wx).append(',').append(g).append(',').append(wz);
                for (int y = g - 1; y > g - 12; y--) {
                    if (level.getBlockState(pos.set(wx, y, wz)).getFluidState().isEmpty()) break;
                    level.setBlock(pos, under, 34);
                }
                boolean way = kind == CityPlan.ROAD || kind == CityPlan.PATH || kind == CityPlan.GATE;
                level.setBlock(pos.set(wx, g, wz), way ? pave(wx, wz).defaultBlockState() : topSoil(), 34);
                n++;
            }
        }
        return n;
    }

    private static boolean bare(BlockState st) {
        return st.is(Blocks.GRASS_BLOCK) || st.is(Blocks.DIRT) || st.is(Blocks.COARSE_DIRT) || st.is(Blocks.PODZOL) || st.is(Blocks.SAND);
    }

    // Последняя правка земли после стройки: одиночные ямы в траве засыпаются, голая земля зарастает травой,
    // в холодном биоме открытая земля дворов и участков под снегом, как всё вокруг.
    public int heal(net.minecraft.world.level.ChunkPos c) {
        if (ruin) return 0;
        int n = 0;
        int far = clearRadius() + 12;
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int wx = c.getMinBlockX() + dx, wz = c.getMinBlockZ() + dz;
                int lx = wx - plan.site.x, lz = wz - plan.site.z;
                if (Math.abs(lx) > plan.extent || Math.abs(lz) > plan.extent || plan.rad(lx, lz) > far) continue;
                int kind = plan.kind(lx, lz);
                if (kind != CityPlan.NONE && kind != CityPlan.LOT) continue;
                int g = ground(level, wx, wz);
                BlockState top = level.getBlockState(pos.set(wx, g, wz));
                if (!bare(top) || !level.canSeeSky(pos.set(wx, g + 1, wz))) continue;
                BlockState above = level.getBlockState(pos);
                if (!above.isAir() && !above.canBeReplaced()) continue;
                {
                    // яма в один столбец: все четыре соседа выше
                    int low = Integer.MAX_VALUE;
                    for (int i = 0; i < 4 && low > g; i++) {
                        int x = wx + (i == 0 ? 1 : i == 1 ? -1 : 0), z = wz + (i == 2 ? 1 : i == 3 ? -1 : 0);
                        low = dev.cld.kingdoms.world.Chunks.at(level, pos.set(x, g, z)) ? Math.min(low, ground(level, x, z)) : g;
                    }
                    if (low > g && low <= g + 3) {
                        if (top.is(Blocks.GRASS_BLOCK) || top.is(Blocks.PODZOL)) level.setBlock(pos.set(wx, g, wz), Blocks.DIRT.defaultBlockState(), 34);
                        for (int y = g + 1; y < low; y++) level.setBlock(pos.set(wx, y, wz), (nation == Nation.DESERT ? Blocks.SAND : Blocks.DIRT).defaultBlockState(), 34);
                        level.setBlock(pos.set(wx, low, wz), top.is(Blocks.DIRT) ? topSoil() : top, 34);
                        g = low;
                        top = level.getBlockState(pos.set(wx, g, wz));
                        above = level.getBlockState(pos.set(wx, g + 1, wz));
                        n++;
                    }
                }
                if (top.is(Blocks.DIRT) && nation != Nation.DESERT) {
                    top = Blocks.GRASS_BLOCK.defaultBlockState();
                    level.setBlock(pos.set(wx, g, wz), top, 34);
                    n++;
                }
                if (above.isAir() && !top.is(Blocks.SAND) && level.getBiome(pos.set(wx, g + 1, wz)).value().coldEnoughToSnow(pos)) {
                    level.setBlock(pos, Blocks.SNOW.defaultBlockState(), 34);
                    if (top.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.SNOWY)) {
                        level.setBlock(pos.set(wx, g, wz), top.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.SNOWY, true), 34);
                    }
                    n++;
                }
            }
        }
        return n;
    }

    private static boolean frozen(BlockState st) {
        return st.is(Blocks.ICE) || st.is(Blocks.FROSTED_ICE);
    }

    // внутри стен (в деревне внутри застройки) земля сухая
    public boolean dry(int lx, int lz) {
        int reach = plan.wall > 0 ? plan.wall : clearRadius() - 6;
        return plan.rad(lx, lz) <= reach + 2;
    }

    public BlockState pathBlock() {
        return (nation == Nation.DESERT ? Blocks.CUT_SANDSTONE : nation == Nation.NORTH ? Blocks.GRAVEL : Blocks.DIRT_PATH).defaultBlockState();
    }

    // участок бросили: снимаем его обход и дорожку к улице, чтобы они не вели к пустому месту
    public static void unpath(ServerLevel level, Site site, CityPlan plan, int index, Nation nation) {
        int[] own = plan.ownPaths(index);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        BlockState soil = (nation == Nation.DESERT ? Blocks.SAND : Blocks.GRASS_BLOCK).defaultBlockState();
        for (int i = 0; i < own.length; i += 2) {
            int wx = site.x + own[i], wz = site.z + own[i + 1];
            if (!dev.cld.kingdoms.world.Chunks.ready(level, wx >> 4, wz >> 4)) continue;
            int y = ground(level, wx, wz);
            BlockState st = level.getBlockState(p.set(wx, y, wz));
            if (st.is(nation.plank)) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                continue;
            }
            if (!st.is(Blocks.DIRT_PATH) && !st.is(Blocks.CUT_SANDSTONE) && !st.is(Blocks.GRAVEL)) continue;
            // в снегах возвращаем и снег
            boolean cold = level.getBlockState(p.set(wx, y + 1, wz)).isAir() && level.getBiome(p).value().coldEnoughToSnow(p);
            BlockState put = cold && soil.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.SNOWY) ? soil.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.SNOWY, true) : soil;
            level.setBlock(p.set(wx, y, wz), put, 2);
            if (cold) level.setBlock(p.set(wx, y + 1, wz), Blocks.SNOW.defaultBlockState(), 2);
        }
        plan.dropPaths(index);
        site.skip.add(index);
        CityPlan.Lot lot = plan.lots.get(index);
        dev.cld.kingdoms.KingdomsMod.LOG.info("{}: у брошенного участка {} ({} {}) снято клеток дорожки {}", site.name, index, site.x + lot.cx(), site.z + lot.cz(), own.length / 2);
    }

    private void path(int wx, int wz) {
        int y = ground(level, wx, wz);
        BlockState top = level.getBlockState(pos.set(wx, y, wz));
        boolean wet = !top.getFluidState().isEmpty();
        // через ручей кладём мостки, а в глубокой воде дорожек нет
        if (wet && !level.getBlockState(pos.set(wx, y - 2, wz)).getFluidState().isEmpty()) return;
        clearAbove(level, wx, y + 1, wz, 30);
        set(wx, y, wz, wet ? nation.plank.defaultBlockState() : pathBlock());
    }

    private Block pave(int x, int z) {
        int h = hash(x, z, 10);
        return switch (nation) {
            case NORTH -> h < 5 ? Blocks.COBBLED_DEEPSLATE : h < 8 ? Blocks.COBBLESTONE : Blocks.STONE;
            case DESERT -> h < 6 ? Blocks.SMOOTH_SANDSTONE : h < 9 ? Blocks.CUT_SANDSTONE : Blocks.SANDSTONE;
            default -> h < 5 ? Blocks.COBBLESTONE : h < 8 ? Blocks.STONE_BRICKS : h < 9 ? Blocks.GRAVEL : Blocks.ANDESITE;
        };
    }

    private Block brick(int x, int y, int z) {
        int h = hash(x * 31 + y, z, 12);
        return switch (nation) {
            case NORTH -> h < 9 ? Blocks.DEEPSLATE_BRICKS : h < 11 ? Blocks.CRACKED_DEEPSLATE_BRICKS : Blocks.COBBLED_DEEPSLATE;
            case DESERT -> h < 8 ? Blocks.CUT_SANDSTONE : h < 11 ? Blocks.SANDSTONE : Blocks.CHISELED_SANDSTONE;
            default -> h < 9 ? Blocks.STONE_BRICKS : h < 11 ? Blocks.CRACKED_STONE_BRICKS : Blocks.COBBLESTONE;
        };
    }

    // герб державы (ответ 149): узор и второй цвет свои у каждой державы, знамёна её поселений одинаковые
    private void crest(int x, int y, int z) {
        set(x, y, z, banner());
        if (!Cfg.REALM_CREST.get()) return;
        try {
            if (!(level.getBlockEntity(pos.set(x, y, z)) instanceof net.minecraft.world.level.block.entity.BannerBlockEntity be)) return;
            long seed = dev.cld.kingdoms.world.Realm.get(level.getServer()).kingdom(plan.site.kingdom).seed;
            var reg = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BANNER_PATTERN);
            java.util.List<net.minecraft.core.Holder.Reference<net.minecraft.world.level.block.entity.BannerPattern>> all = reg.listElements().sorted(java.util.Comparator.comparing(h -> h.key().location().toString())).toList();
            if (all.isEmpty()) return;
            net.minecraft.world.item.DyeColor[] dyes = net.minecraft.world.item.DyeColor.values();
            java.util.Random r = new java.util.Random(seed * 7919L + 13);
            var layers = new net.minecraft.world.level.block.entity.BannerPatternLayers.Builder()
                    .add(all.get(r.nextInt(all.size())), dyes[r.nextInt(dyes.length)])
                    .add(all.get(r.nextInt(all.size())), dyes[r.nextInt(dyes.length)]).build();
            net.minecraft.world.item.ItemStack st = new net.minecraft.world.item.ItemStack(banner());
            st.set(net.minecraft.core.component.DataComponents.BANNER_PATTERNS, layers);
            be.applyComponentsFromItemStack(st);
            be.setChanged();
        } catch (RuntimeException e) {
            dev.cld.kingdoms.KingdomsMod.LOG.debug("crest failed", e);
        }
    }

    private Block banner() {
        return switch (nation) {
            case NORTH -> Blocks.LIGHT_BLUE_BANNER;
            case DESERT -> Blocks.ORANGE_BANNER;
            default -> Blocks.RED_BANNER;
        };
    }

    private int clearRadius() {
        if (plan.wall > 0) return plan.wall + 3;
        return (int) Math.round(plan.site.radius * plan.site.type.core * Cfg.SCALE.get()) + 6;
    }

    // выше этого над землёй деревья не ищем: большие ели WWOO доходят до сотни блоков
    private static final int TALL = 110;
    private final java.util.Map<Long, Boolean> trunks = new java.util.HashMap<>();

    // столбец, где лес сводится целиком
    private boolean felled(int wx, int wz) {
        int lx = plan.toLocalX(wx), lz = plan.toLocalZ(wz);
        int kind = plan.kind(lx, lz);
        return plan.rad(lx, lz) <= clearRadius() + 9 || kind == CityPlan.ROAD || kind == CityPlan.PLAZA || kind == CityPlan.LOT;
    }

    // стоит ли в столбце ствол, который останется после стройки
    private boolean trunk(int wx, int wz) {
        long key = ((long) wx << 32) ^ (wz & 0xFFFFFFFFL);
        Boolean have = trunks.get(key);
        if (have != null) return have;
        boolean t;
        // незагруженный чанк не трогаем и считаем, что дерево там есть
        if (!dev.cld.kingdoms.world.Chunks.ready(level, wx >> 4, wz >> 4)) return true;
        if (felled(wx, wz)) t = false;
        else {
            t = false;
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            int g = ground(level, wx, wz);
            int top = Math.min(level.getMaxBuildHeight() - 1, g + TALL);
            for (int y = g + 1; y <= top && !t; y++) t = level.getBlockState(p.set(wx, y, wz)).is(BlockTags.LOGS);
        }
        trunks.put(key, t);
        return t;
    }

    // у края вырубки ствол сведён, а половина кроны осталась висеть: листву без ствола рядом убираем
    private void trim(int wx, int wz) {
        int g = ground(level, wx, wz);
        int top = Math.min(level.getMaxBuildHeight() - 1, g + TALL);
        boolean checked = false;
        for (int y = g + 2; y <= top; y++) {
            BlockState st = level.getBlockState(pos.set(wx, y, wz));
            if (!st.is(BlockTags.LEAVES) && !(st.is(Blocks.SNOW) && y > g + 3)) continue;
            if (!checked) {
                for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++) if (trunk(wx + dx, wz + dz)) return;
                checked = true;
            }
            level.setBlock(pos.set(wx, y, wz), Blocks.AIR.defaultBlockState(), 34);
        }
    }

    // есть ли в столбце бревно; незагруженный чанк считаем лесом
    private static boolean logAt(ServerLevel level, int x, int z, java.util.Map<Long, Boolean> logs) {
        long key = ((long) x << 32) ^ (z & 0xFFFFFFFFL);
        Boolean had = logs.get(key);
        if (had != null) return had;
        boolean t = false;
        if (!dev.cld.kingdoms.world.Chunks.ready(level, x >> 4, z >> 4)) t = true;
        else {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            int low = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 3;
            // ствол бывает под кроной ниже верхнего блока без листвы, поэтому идём до самой земли под кроной
            for (int y = top; y >= low - TALL && y > level.getMinBuildHeight() && !t; y--) {
                BlockState st = level.getBlockState(p.set(x, y, z));
                if (st.is(BlockTags.LOGS)) {
                    // бревно в стене дома не ствол: у дерева над верхним бревном или сбоку от него листва
                    t = level.getBlockState(p.set(x, y + 1, z)).is(BlockTags.LEAVES) || level.getBlockState(p.set(x + 1, y, z)).is(BlockTags.LEAVES)
                            || level.getBlockState(p.set(x - 1, y, z)).is(BlockTags.LEAVES) || level.getBlockState(p.set(x, y, z + 1)).is(BlockTags.LEAVES)
                            || level.getBlockState(p.set(x, y, z - 1)).is(BlockTags.LEAVES);
                    // и оно стоит на земле: кусок ствола в воздухе после вырубки не дерево
                    t = t && grounded(level, x, y, z);
                    if (!t) continue;
                }
                else if (y < low && !st.isAir() && !st.is(BlockTags.LEAVES) && st.blocksMotion()) break;
            }
        }
        logs.put(key, t);
        return t;
    }

    // бревно или столб брёвен под ним стоит на твёрдом
    public static boolean grounded(ServerLevel level, int x, int y, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        while (y > level.getMinBuildHeight() && level.getBlockState(p.set(x, y - 1, z)).is(BlockTags.LOGS)) y--;
        BlockState under = level.getBlockState(p.set(x, y - 1, z));
        return under.blocksMotion() && !under.is(BlockTags.LEAVES);
    }

    // для команды проверки: какой столбец уборка считает стволом рядом с этой листвой
    public static String trunkNear(ServerLevel level, int x, int z) {
        java.util.Map<Long, Boolean> logs = new java.util.HashMap<>();
        for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) if (logAt(level, x + dx, z + dz, logs)) return (x + dx) + "," + (z + dz) + (dev.cld.kingdoms.world.Chunks.ready(level, (x + dx) >> 4, (z + dz) >> 4) ? "" : " unloaded");
        return "none";
    }

    private static boolean wild(BlockState st) {
        return st.is(BlockTags.LEAVES) && !(st.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.PERSISTENT) && st.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.PERSISTENT));
    }

    // Убирает в чанке природную листву, у которой в семи столбцах вокруг нет ни одного бревна. Свою листву (изгороди, сады) ставим неопадающей, её не трогает.
    public static int sweepLeaves(ServerLevel level, net.minecraft.world.level.ChunkPos c, java.util.Map<Long, Boolean> logs) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int gone = 0;
        for (int x = c.getMinBlockX(); x <= c.getMaxBlockX(); x++) {
            for (int z = c.getMinBlockZ(); z <= c.getMaxBlockZ(); z++) {
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
                if (!level.getBlockState(p.set(x, top, z)).is(BlockTags.LEAVES) && !level.getBlockState(p.set(x, top - 1, z)).is(BlockTags.LEAVES)) continue;
                boolean near = false;
                for (int dx = -7; dx <= 7 && !near; dx++) for (int dz = -7; dz <= 7 && !near; dz++) near = logAt(level, x + dx, z + dz, logs);
                if (near) continue;
                int low = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                // кусок ствола, висящий в кроне, уходит вместе с ней: ищем под ним настоящую землю
                for (int hop = 0; hop < 6; hop++) {
                    int ly = low - 1;
                    if (!level.getBlockState(p.set(x, ly, z)).is(BlockTags.LOGS) || grounded(level, x, ly, z)) break;
                    boolean leafy = wild(level.getBlockState(p.set(x, ly + 1, z))) || wild(level.getBlockState(p.set(x + 1, ly, z))) || wild(level.getBlockState(p.set(x - 1, ly, z)))
                            || wild(level.getBlockState(p.set(x, ly, z + 1))) || wild(level.getBlockState(p.set(x, ly, z - 1)));
                    if (!leafy) break;
                    while (ly > level.getMinBuildHeight() && level.getBlockState(p.set(x, ly, z)).is(BlockTags.LOGS)) level.setBlock(p.set(x, ly--, z), Blocks.AIR.defaultBlockState(), 34);
                    while (ly > level.getMinBuildHeight() && !level.getBlockState(p.set(x, ly, z)).blocksMotion()) ly--;
                    low = level.getBlockState(p.set(x, ly, z)).is(BlockTags.LEAVES) ? ly : ly + 1;
                    while (low > level.getMinBuildHeight() && level.getBlockState(p.set(x, low - 1, z)).is(BlockTags.LEAVES)) low--;
                }
                for (int y = top + 1; y >= low; y--) {
                    BlockState st = level.getBlockState(p.set(x, y, z));
                    boolean leaf = wild(st);
                    // снег и лианы с убранной листвы тоже
                    boolean rider = (st.is(Blocks.SNOW) || st.is(Blocks.VINE)) && level.getBlockState(p.set(x, y - 1, z)).is(BlockTags.LEAVES) && y - 1 >= low;
                    if (!leaf && !rider) continue;
                    level.setBlock(p.set(x, y, z), Blocks.AIR.defaultBlockState(), 34);
                    if (leaf) gone++;
                }
            }
        }
        return gone;
    }

    // убирает деревья, бамбук и грибы над землёй, остальное не трогает
    private void fell(int wx, int wz) {
        int g = ground(level, wx, wz);
        int top = Math.min(level.getMaxBuildHeight() - 1, g + TALL);
        for (int y = g + 1; y <= top; y++) {
            BlockState st = level.getBlockState(pos.set(wx, y, wz));
            if (st.isAir()) continue;
            if (st.is(BlockTags.LOGS) || st.is(BlockTags.LEAVES) || st.is(Blocks.BAMBOO) || st.is(Blocks.VINE)
                    || st.is(Blocks.MUSHROOM_STEM) || st.is(Blocks.RED_MUSHROOM_BLOCK) || st.is(Blocks.BROWN_MUSHROOM_BLOCK)
                    || st.is(BlockTags.WART_BLOCKS) || st.is(Blocks.COCOA) || st.is(Blocks.BEE_NEST)
                    // снег с кроны, иначе он висит в воздухе
                    || (y > g + 1 && st.is(Blocks.SNOW))) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 34);
            }
        }
    }

    private void ruinRoad(int wx, int wz, int lx, int lz, boolean plaza) {
        if (plan.rad(lx, lz) > plan.wall + 8) return;
        int y = ground(level, wx, wz);
        if (!level.getBlockState(pos.set(wx, y, wz)).getFluidState().isEmpty()) return;
        if (plaza && lx == 0 && lz == 0) well(wx, y, wz);
        int h = hash(wx, wz, 10);
        // половина камней ушла в землю, остальные замшели
        if (h < (plaza ? 3 : 5)) return;
        set(wx, y, wz, h < 7 ? Blocks.MOSSY_COBBLESTONE : h < 9 ? Blocks.COBBLESTONE : Blocks.GRAVEL);
    }

    // остов дома на участке плана: стены разной высоты, столбы по углам, остатки пола, иногда сундук
    private void ruinHouse(int wx, int wz, int lx, int lz) {
        CityPlan.Lot lot = null;
        for (CityPlan.Lot l : plan.lots) if (l.hit(lx, lz, 0)) lot = l;
        if (lot == null) return;
        // большой участок делим на дома не шире 12 блоков
        int nx = Math.max(1, lot.w / 12), nz = Math.max(1, lot.d / 12);
        int w = lot.w / nx - 1, d = lot.d / nz - 1;
        int ix = Math.min(nx - 1, (lx - lot.x0) / (w + 1)), iz = Math.min(nz - 1, (lz - lot.z0) / (d + 1));
        int x0 = lot.x0 + ix * (w + 1), z0 = lot.z0 + iz * (d + 1);
        int cx = x0, cz = z0;
        int u = lx - x0, v = lz - z0;
        if (u < 0 || v < 0 || u >= w || v >= d || w < 5 || d < 5) return;
        int y = ground(level, wx, wz);
        if (!level.getBlockState(pos.set(wx, y, wz)).getFluidState().isEmpty()) return;
        boolean edgeX = u == 0 || u == w - 1, edgeZ = v == 0 || v == d - 1;
        int h = hash(wx * 3 + 1, wz * 5 + 2, 12);
        if (edgeX && edgeZ) {
            // угловой столб стоит дольше стен
            int top = 3 + hash(wx, wz + 7, 4);
            for (int i = 1; i <= top; i++) set(wx, y + i, wz, nation.log);
            return;
        }
        if (edgeX || edgeZ) {
            // дверной проём посреди южной стены
            if (v == d - 1 && u == w / 2) return;
            int top = h < 2 ? 0 : h < 5 ? 1 : h < 8 ? 2 : h < 10 ? 3 : 4;
            for (int i = 1; i <= top; i++) {
                int m = hash(wx + i, wz - i, 10);
                set(wx, y + i, wz, i == 1 ? (m < 5 ? Blocks.MOSSY_COBBLESTONE : nation.base) : m < 3 ? Blocks.MOSSY_STONE_BRICKS : m < 5 ? Blocks.CRACKED_STONE_BRICKS : nation.brick);
            }
            return;
        }
        // внутри: остатки пола, обломки, паутина
        if (h < 6) set(wx, y, wz, h < 4 ? nation.plank : Blocks.COARSE_DIRT);
        if (u == w / 2 && v == d / 2 && hash(cx + 303, cz + 303, 3) == 0) {
            level.setBlock(pos.set(wx, y + 1, wz), Blocks.CHEST.defaultBlockState(), 34);
            if (level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity chest) {
                boolean rich = plan.site.type == SiteType.RUIN && hash(cx, cz, 4) == 0;
                chest.setLootTable(rich ? net.minecraft.world.level.storage.loot.BuiltInLootTables.SIMPLE_DUNGEON
                        : net.minecraft.world.level.storage.loot.BuiltInLootTables.VILLAGE_PLAINS_HOUSE, mix(plan.site.seed, wx * 31L + wz));
            }
            return;
        }
        if (h == 11) set(wx, y + 1, wz, Blocks.COBWEB);
        else if (h == 10) set(wx, y + 1, wz, Blocks.MOSSY_COBBLESTONE_SLAB);
    }

    private boolean debris(BlockState st) {
        return st.is(nation.log) || st.is(nation.base) || st.is(nation.brick) || st.is(Blocks.MOSSY_COBBLESTONE) || st.is(Blocks.MOSSY_STONE_BRICKS)
                || st.is(Blocks.CRACKED_STONE_BRICKS) || st.is(Blocks.COBWEB) || st.is(Blocks.MOSSY_COBBLESTONE_SLAB) || st.is(Blocks.CHEST);
    }

    // Остов дома руин стоит выше земли вокруг: снимаем сверху всё из обломков, пока столбец выше самого низкого соседа.
    // Битая мостовая лежит вровень с землёй и остаётся, её закроет новая улица.
    private void strip(int wx, int wz) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, wx, wz) - 1;
        // паутина не держит игрока и в карту высот не попадает: она лежит блоком выше пола
        if (level.getBlockState(pos.set(wx, y + 1, wz)).is(Blocks.COBWEB)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 34);
        if (!debris(level.getBlockState(pos.set(wx, y, wz)))) return;
        int low = Math.min(Math.min(ground(level, wx + 1, wz), ground(level, wx - 1, wz)), Math.min(ground(level, wx, wz + 1), ground(level, wx, wz - 1)));
        for (int i = 0; i < 8 && y > low; i++, y--) {
            BlockState st = level.getBlockState(pos.set(wx, y, wz));
            if (!debris(st)) break;
            if (st.is(Blocks.CHEST)) level.removeBlockEntity(pos);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 34);
        }
    }

    // один столбец мира
    public void column(int wx, int wz) {
        int lx = plan.toLocalX(wx), lz = plan.toLocalZ(wz);
        int kind = plan.kind(lx, lz);
        if (rebuild && !ruin && kind != CityPlan.WALL && kind != CityPlan.TOWER && kind != CityPlan.GATE) strip(wx, wz);
        if (ruin && kind != CityPlan.WALL && kind != CityPlan.TOWER && kind != CityPlan.GATE) {
            // от города остались не только стены: битая мостовая, площадь с колодцем и остовы домов
            // лес на улицах и в домах сводим, иначе развалин под кронами не видно
            if (kind == CityPlan.ROAD || kind == CityPlan.PLAZA || kind == CityPlan.LOT) fell(wx, wz);
            if (kind == CityPlan.ROAD || kind == CityPlan.PLAZA) ruinRoad(wx, wz, lx, lz, kind == CityPlan.PLAZA);
            else if (kind == CityPlan.LOT) ruinHouse(wx, wz, lx, lz);
            return;
        }
        // внутри стен и между домами деревни лес сводим целиком: кроны не должны закрывать дома и улицы
        // на участках тоже: у арены и храма середина участка открыта, старая ель оставалась посреди арены
        // улицы и участки посада за стеной тоже: ели росли посреди новых улиц
        if (!ruin && (kind == CityPlan.LOT || kind == CityPlan.ROAD || kind == CityPlan.PLAZA)) fell(wx, wz);
        if (!ruin && !felled(wx, wz)) trim(wx, wz);
        if (!ruin && kind != CityPlan.LOT) {
            // лес сводим и за стеной на десяток блоков, чтобы кроны не лежали на стене
            if (plan.rad(lx, lz) <= clearRadius() + 9) fell(wx, wz);
            int t = target(wx, wz, lx, lz);
            if (t != NO_GRADE) shape(wx, wz, t);
        }
        // пруд на месте будущего дома внутри стен засыпаем заранее, иначе дом пропускался, а вода растекалась по улицам
        if (!ruin && kind == CityPlan.LOT && dry(lx, lz)) {
            int g = ground(level, wx, wz);
            BlockState on = level.getBlockState(pos.set(wx, g, wz));
            if (!on.getFluidState().isEmpty() || frozen(on)) shape(wx, wz, Math.max(g, grade().y(lx, lz)));
        }
        switch (kind) {
            case CityPlan.ROAD, CityPlan.PLAZA -> { if (Cfg.ROADS.get()) road(wx, wz, lx, lz, kind == CityPlan.PLAZA); }
            case CityPlan.WALL -> wall(wx, wz, lx, lz, WALL_H, plan.wall, plan.wcz, plan.wallOff(lx, lz));
            case CityPlan.INNER_WALL -> wall(wx, wz, lx, lz, INNER_H, plan.inner, plan.icz, plan.innerOff(lx, lz));
            case CityPlan.TOWER -> tower(wx, wz, lx, lz);
            case CityPlan.GATE -> gate(wx, wz, lx, lz, plan.gates, 6, GATE_H);
            case CityPlan.INNER_GATE -> gate(wx, wz, lx, lz, plan.innerGates, 5, INNER_H + 3);
            case CityPlan.FIELD -> field(wx, wz, lx, lz);
            case CityPlan.PATH -> path(wx, wz);
            case CityPlan.NONE -> {
                if (!pier(wx, wz, lx, lz) && !garden(wx, wz, lx, lz) && Cfg.LAMPS.get()) lamp(wx, wz, lx, lz);
            }
            default -> { }
        }
    }

    // пристань портового города: причал вдоль берега у дороги от ворот и два мостка в воду
    private boolean pierSearched;
    private int pierX, pierZ, pierDx, pierDz;
    private boolean pierFound;

    private void findPier() {
        pierSearched = true;
        if (plan.port == 0 || ruin || !Cfg.PORTS.get()) return;
        pierDx = plan.port == 2 ? -1 : plan.port == 4 ? 1 : 0;
        pierDz = plan.port == 1 ? 1 : plan.port == 3 ? -1 : 0;
        int from = Math.max(plan.wall, 24) + 10;
        int water = 0;
        for (int r = from; r < plan.extent - 18; r += 2) {
            int lx = pierDx * r, lz = (pierDz != 0 ? plan.wcz : 0) + pierDz * r;
            int h = dev.cld.kingdoms.world.Heights.base(level, plan.site.x + lx, plan.site.z + lz);
            water = h < sea - 1 ? water + 1 : 0;
            // три пробы подряд под водой: это берег, а не лужа
            if (water >= 3) {
                pierX = lx - pierDx * 2;
                pierZ = lz - pierDz * 2;
                pierFound = true;
                return;
            }
        }
    }

    private boolean pier(int wx, int wz, int lx, int lz) {
        if (!pierSearched) findPier();
        if (!pierFound) return false;
        int s = (lx - pierX) * pierDx + (lz - pierZ) * pierDz;
        int t = Math.abs((lx - pierX) * pierDz + (lz - pierZ) * pierDx);
        boolean quay = t <= 12 && s >= 0 && s <= 2;
        boolean jetty = t >= 10 && t <= 12 && s >= 3 && s <= 14;
        if (!quay && !jetty) return false;
        int y = ground(level, wx, wz);
        if (level.getBlockState(pos.set(wx, y, wz)).getFluidState().isEmpty()) return false;
        set(wx, y, wz, nation.plank);
        clearAbove(level, wx, y + 1, wz, 4);
        // столбы с фонарями по углам и вдоль причала
        boolean post = (jetty && s == 14 && t != 11) || (quay && s == 2 && t % 6 == 3);
        if (post) {
            set(wx, y + 1, wz, nation.fence);
            set(wx, y + 2, wz, Blocks.LANTERN);
        }
        return true;
    }

    private void road(int wx, int wz, int lx, int lz, boolean plaza) {
        int y = ground(level, wx, wz);
        BlockState top = level.getBlockState(pos.set(wx, y, wz));
        if (!top.getFluidState().isEmpty()) {
            // мост: настил по воде
            set(wx, y, wz, nation.plank);
            clearAbove(level, wx, y + 1, wz, 4);
            return;
        }
        clearAbove(level, wx, y + 1, wz, 30);
        set(wx, y, wz, plaza && ((lx + lz) & 1) == 0 ? nation.cap : pave(wx, wz));
        if (plaza && Math.abs(lx) <= 1 && Math.abs(lz) <= 1) wellColumn(wx, y, wz, lx, lz);
        if (plaza && plan.plaza >= 9) stall(wx, y, wz, lx, lz);
        if (plaza && plan.plaza >= 12 && plan.site.type == dev.cld.kingdoms.world.SiteType.CAPITAL && Cfg.THRONE.get() && plan.castle == null) {
            if (Cfg.PALACE.get()) hall(wx, y, wz, lx, lz);
            else throne(wx, y, wz, lx, lz);
        }
    }

    // Тронный зал (ответ 145): каменный зал у северного края дворцовой площади, вход с площади и из боковых дверей,
    // внутри ковёр к трону на помосте, колонны и фонари под потолком. Ставится по столбцу, как вся мостовая.
    private void hall(int wx, int y, int wz, int lx, int lz) {
        int dx = lx, dz = lz + 8;
        if (Math.abs(dx) > 5 || Math.abs(dz) > 4) return;
        boolean wallX = Math.abs(dx) == 5, wallZ = Math.abs(dz) == 4;
        set(wx, y, wz, nation.cap);
        // крыша с зубцами цветов державы
        set(wx, y + 7, wz, nation.plank);
        if (wallX || wallZ) set(wx, y + 8, wz, ((dx + dz) & 1) == 0 ? nation.flagA : nation.flagB);
        if (wallX || wallZ) {
            boolean door = (dz == 4 && Math.abs(dx) <= 1) || (wallX && dz == 1);
            boolean corner = wallX && wallZ;
            for (int i = 1; i <= 6; i++) {
                if (door && i <= (wallX ? 3 : 4)) continue;
                boolean glass = !corner && !door && (i == 3 || i == 4) && ((wallX ? dz : dx) & 1) == 0;
                set(wx, y + i, wz, glass ? Blocks.GLASS.defaultBlockState() : nation.brick.defaultBlockState());
            }
            return;
        }
        // колонны в два ряда
        if (Math.abs(dx) == 3 && (dz == -1 || dz == 2)) {
            for (int i = 1; i <= 5; i++) set(wx, y + i, wz, nation.fence);
            set(wx, y + 6, wz, nation.brick);
            return;
        }
        // помост с троном у северной стены
        if (dz <= -2 && Math.abs(dx) <= 2) {
            set(wx, y + 1, wz, nation.cap);
            if (dx == 0 && dz == -3) set(wx, y + 2, wz, Blocks.QUARTZ_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, net.minecraft.core.Direction.NORTH));
            else if (Math.abs(dx) == 2 && dz == -3) {
                set(wx, y + 2, wz, nation.fence);
                set(wx, y + 3, wz, Blocks.LANTERN);
            } else if (dx == 0) set(wx, y + 2, wz, Blocks.RED_CARPET);
        } else if (dx == 0) {
            set(wx, y + 1, wz, Blocks.RED_CARPET);
        }
        // свет под потолком, чтобы в зале никто не завёлся
        if ((dx == 0 || Math.abs(dx) == 2) && (dz == -1 || dz == 2)) set(wx, y + 6, wz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    // Тронный помост на дворцовой площади столицы (ответ 145): возвышение под навесом цветов державы, трон спиной к дворцу.
    private void throne(int wx, int y, int wz, int lx, int lz) {
        int dx = lx + 4, dz = lz + 4;
        if (Math.abs(dx) > 2 || Math.abs(dz) > 2) return;
        set(wx, y + 1, wz, nation.cap);
        boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
        if (corner) for (int i = 2; i <= 4; i++) set(wx, y + i, wz, nation.fence);
        else if (dz == -2 && Math.abs(dx) <= 1) {
            // спинка
            set(wx, y + 2, wz, nation.brick);
            if (dx == 0) set(wx, y + 3, wz, nation.brick);
        } else if (dx == 0 && dz == -1) {
            set(wx, y + 2, wz, Blocks.QUARTZ_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, net.minecraft.core.Direction.NORTH));
        } else if (dx == 0 && dz >= 0) {
            set(wx, y + 2, wz, Blocks.RED_CARPET);
        }
        set(wx, y + 5, wz, ((dx + dz) & 1) == 0 ? nation.flagA : nation.flagB);
    }

    // Рыночные прилавки на площади столицы и города: навес из шерсти цветов державы на четырёх столбах, под ним товар.
    // Ставим по столбцу, как и всю мостовую: у каждого столбца своя часть прилавка.
    private void stall(int wx, int y, int wz, int lx, int lz) {
        int off = plan.plaza - 4;
        int count = plan.site.type == dev.cld.kingdoms.world.SiteType.CAPITAL ? 4 : 2;
        for (int i = 0; i < count; i++) {
            int sx = (i & 1) == 0 ? -off : off, sz = i < 2 ? -off : off - 1;
            int dx = lx - sx, dz = lz - sz;
            if (dx < -1 || dx > 1 || dz < 0 || dz > 1) continue;
            boolean post = dx != 0;
            if (post) {
                set(wx, y + 1, wz, nation.fence);
                set(wx, y + 2, wz, nation.fence);
            } else if (dz == (i < 2 ? 1 : 0)) {
                // товар лежит со стороны площади
                Block goods = switch (Math.floorMod(plan.site.id + i, 4)) {
                    case 0 -> Blocks.HAY_BLOCK;
                    case 1 -> Blocks.MELON;
                    case 2 -> Blocks.PUMPKIN;
                    default -> Blocks.WHITE_WOOL;
                };
                set(wx, y + 1, wz, goods);
            }
            set(wx, y + 3, wz, ((dx + dz + i) & 1) == 0 ? nation.flagA : nation.flagB);
        }
    }

    // колодец на мостовой ставится по столбцу: соседний столбец расчищает всё над собой и снёс бы стенку, вода растеклась бы по площади
    private void wellColumn(int wx, int y, int wz, int dx, int dz) {
        boolean rim = dx != 0 || dz != 0;
        set(wx, y, wz, nation.brick);
        set(wx, y + 1, wz, rim ? nation.brick.defaultBlockState() : Blocks.WATER.defaultBlockState());
        if (dx != 0 && dz != 0) {
            set(wx, y + 2, wz, nation.fence);
            set(wx, y + 3, wz, nation.fence);
        }
        set(wx, y + 4, wz, nation.plank);
        if (!rim) set(wx, y + 3, wz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    // колодец посреди площади
    private void well(int wx, int y, int wz) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                boolean rim = dx != 0 || dz != 0;
                set(wx + dx, y + 1, wz + dz, rim ? nation.brick.defaultBlockState() : Blocks.WATER.defaultBlockState());
                set(wx + dx, y, wz + dz, nation.brick);
            }
        }
        for (int dx = -1; dx <= 1; dx += 2) {
            for (int dz = -1; dz <= 1; dz += 2) {
                set(wx + dx, y + 2, wz + dz, nation.fence);
                set(wx + dx, y + 3, wz + dz, nation.fence);
            }
        }
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(wx + dx, y + 4, wz + dz, nation.plank);
        set(wx, y + 3, wz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    private void fillDown(int wx, int from, int wz, int limit) {
        int min = level.getMinBuildHeight();
        for (int y = from, i = 0; y > min && i < limit; y--, i++) {
            BlockState st = level.getBlockState(pos.set(wx, y, wz));
            if (soil(st) && st.getFluidState().isEmpty()) break;
            level.setBlock(pos, nation.base.defaultBlockState(), 34);
        }
    }

    private void wall(int wx, int wz, int lx, int lz, int height, int radius, int cz, double off) {
        // верх стены идёт по сглаженному профилю, поэтому ступени редкие и ровные
        int base = wallBase(wx, wz);
        int top = base + height;
        if (ruin) {
            // у руин стена обвалилась: местами ниже, местами её нет
            int gap = hash(wx >> 2, wz >> 2, 10);
            if (gap < 3) return;
            top = base + 1 + hash(wx >> 1, wz >> 1, height - 1);
        }
        int g = Math.min(ground(level, wx, wz), base);
        clearAbove(level, wx, g + 1, wz, 34);
        fillDown(wx, g, wz, 40);
        for (int y = g + 1; y <= top; y++) set(wx, y, wz, y <= base + 1 ? nation.base : brick(wx, y, wz));
        if (ruin) return;
        // зубцы по внешнему краю
        if (off > 0.6) {
            double a = Math.atan2(lz - cz, lx);
            int step = (int) Math.floor(a * radius / 2.0);
            if ((step & 1) == 0) set(wx, top + 1, wz, nation.brick);
        } else if (off >= -0.6) {
            set(wx, top, wz, nation.cap);
        }
    }

    private void tower(int wx, int wz, int lx, int lz) {
        double[] t = null;
        double bd = 99;
        for (double[] c : plan.towers) {
            double d = Math.hypot(lx - c[0], lz - c[1]);
            if (d < bd) {
                bd = d;
                t = c;
            }
        }
        if (t == null) return;
        int tx = plan.site.x + (int) Math.round(t[0]), tz = plan.site.z + (int) Math.round(t[1]);
        int base = wallBase(tx, tz);
        int top = base + TOWER_H;
        if (ruin) {
            if (hash(tx, tz, 3) == 0) return;
            top = base + 3 + hash(wx, wz, 6);
        }
        int g = Math.min(ground(level, wx, wz), base);
        clearAbove(level, wx, g + 1, wz, 38);
        fillDown(wx, g, wz, 40);
        boolean shell = bd > 3.2;
        for (int y = g + 1; y <= top; y++) {
            // внутри башни комната на уровне стены
            boolean room = !shell && y > base + WALL_H && y < top;
            if (room && !ruin) set(wx, y, wz, Blocks.AIR);
            else set(wx, y, wz, y <= base + 1 ? nation.base : brick(wx, y, wz));
        }
        if (ruin) return;
        if (shell) {
            double a = Math.atan2(lz - t[1], lx - t[0]);
            if ((((int) Math.floor(a * 3.2)) & 1) == 0) set(wx, top + 1, wz, nation.brick);
            // бойницы в комнате
            if (bd > 4.0 && hash(wx, wz, 4) == 0) set(wx, base + WALL_H + 2, wz, Blocks.AIR);
        }
        if (Math.round(t[0]) == lx && Math.round(t[1]) == lz) {
            set(wx, top + 1, wz, nation.fence);
            set(wx, top + 2, wz, nation.fence);
            if (Cfg.BANNERS.get()) crest(wx, top + 3, wz);
            else set(wx, top + 3, wz, Blocks.LANTERN);
        }
    }

    private void gate(int wx, int wz, int lx, int lz, java.util.List<int[]> gates, int half, int height) {
        int[] gate = null;
        for (int[] g : gates) if (Math.abs(lx - g[0]) <= half && Math.abs(lz - g[1]) <= half) gate = g;
        if (gate == null) return;
        int gx = plan.site.x + gate[0], gz = plan.site.z + gate[1];
        int base = wallBase(gx, gz);
        int top = base + height;
        // вдоль проезда и поперёк
        int across = gate[2] == 0 ? lx - gate[0] : lz - gate[1];
        int along = gate[2] == 0 ? lz - gate[1] : lx - gate[0];
        boolean opening = Math.abs(across) <= 2;
        int g = ground(level, wx, wz);
        clearAbove(level, wx, Math.min(g, base) + 1, wz, 34);
        if (ruin) {
            if (opening || hash(wx, wz, 3) == 0) return;
            top = base + 2 + hash(wx >> 1, wz >> 1, 5);
        }
        if (opening) {
            // проезд: мостовая на уровне ворот, над ней свод
            fillDown(wx, base, wz, 40);
            for (int y = Math.min(g, base) + 1; y < base; y++) set(wx, y, wz, nation.base);
            set(wx, base, wz, pave(wx, wz));
            for (int y = base + 1; y <= base + 5; y++) set(wx, y, wz, Blocks.AIR);
            if (Math.abs(along) <= half - 2) {
                for (int y = base + 6; y <= top; y++) set(wx, y, wz, brick(wx, y, wz));
            }
            // фонари под сводом
            if ((along == 0 || Math.abs(along) == half - 2) && across == 0) set(wx, base + 5, wz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
            return;
        }
        if (Math.abs(along) > half - 2 && Math.abs(across) < half - 1) {
            // перед воротами и за ними площадка без стен
            return;
        }
        fillDown(wx, Math.min(g, base), wz, 40);
        for (int y = Math.min(g, base) + 1; y <= top; y++) set(wx, y, wz, y <= base + 1 ? nation.base : brick(wx, y, wz));
        if (ruin) return;
        boolean edge = Math.abs(across) == half || Math.abs(along) == half - 2;
        if (edge && ((across + along) & 1) == 0) set(wx, top + 1, wz, nation.brick);
        if (Cfg.BANNERS.get() && Math.abs(across) == 4 && along == 0) {
            set(wx, top + 1, wz, nation.fence);
            crest(wx, top + 2, wz);
        }
    }

    private void field(int wx, int wz, int lx, int lz) {
        CityPlan.Field f = null;
        for (CityPlan.Field c : plan.fields) if (c.hit(lx, lz)) f = c;
        if (f == null) return;
        int y = ground(level, wx, wz);
        if (!level.getBlockState(pos.set(wx, y, wz)).getFluidState().isEmpty()) return;
        clearAbove(level, wx, y + 1, wz, 30);
        boolean edge = lx == f.x0() || lz == f.z0() || lx == f.x0() + f.w() - 1 || lz == f.z0() + f.d() - 1;
        if (edge) {
            set(wx, y, wz, nation == Nation.DESERT ? Blocks.SMOOTH_SANDSTONE : Blocks.COARSE_DIRT);
            return;
        }
        int cx = f.x0() + f.w() / 2, cz = f.z0() + f.d() / 2;
        if (lx == cx && lz == cz) {
            set(wx, y, wz, Blocks.WATER);
            return;
        }
        set(wx, y, wz, Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
        Block crop = switch (hash(f.x0(), f.z0(), 4)) {
            case 0 -> Blocks.CARROTS;
            case 1 -> Blocks.POTATOES;
            default -> Blocks.WHEAT;
        };
        BlockState st = crop.defaultBlockState();
        if (crop instanceof CropBlock c) st = c.getStateForAge(hash(wx, wz, c.getMaxAge() + 1));
        set(wx, y + 1, wz, st);
    }

    // фонарь у края улицы
    private void lamp(int wx, int wz, int lx, int lz) {
        boolean spot = (Math.floorMod(lx, 16) == 8 && (isRoad(lx, lz - 1) || isRoad(lx, lz + 1)))
                || (Math.floorMod(lz, 16) == 8 && (isRoad(lx - 1, lz) || isRoad(lx + 1, lz)));
        if (!spot) return;
        int reach = plan.wall > 0 ? plan.wall : plan.extent;
        if (plan.rad(lx, lz) > reach + 40) return;
        int y = ground(level, wx, wz);
        if (!level.getBlockState(pos.set(wx, y, wz)).getFluidState().isEmpty()) return;
        clearAbove(level, wx, y + 1, wz, 12);
        set(wx, y + 1, wz, nation.fence);
        set(wx, y + 2, wz, nation.fence);
        set(wx, y + 3, wz, Blocks.LANTERN);
    }

    // Свободная земля внутри стен не пустует. Она делится на клетки 7 на 7: в целиком свободной клетке сад, клумба,
    // памятный столб, двор с припасами, беседка или поленница, в обрезках одиночные цветы и кусты.
    private static final int CELL = 7;
    private final Map<Long, Integer> gardens = new HashMap<>();
    // сдвиг сетки двориков свой у каждого поселения
    private int ox, oz;
    private boolean ogrid;

    public boolean innerLand(int lx, int lz) {
        int reach = plan.wall > 0 ? plan.wall - 4 : clearRadius() - 8;
        return plan.rad(lx, lz) <= reach;
    }

    // Чтобы сады не шли ровной сеткой, земля делится на большие пятна: роща, дворики в клетках и луг.
    private static final int GROVE = 0, YARDS = 1, MEADOW = 2;
    private static final int ZONE = 22;

    private double zoneNoise(int gx, int gz) {
        return (mix(gx * 31 + plan.site.id * 977, gz * 17 - plan.site.id * 131) % 1000) / 1000.0;
    }

    private int zone(int lx, int lz) {
        double fx = (double) lx / ZONE, fz = (double) lz / ZONE;
        int i = (int) Math.floor(fx), j = (int) Math.floor(fz);
        double tx = fx - i, tz = fz - j;
        tx = tx * tx * (3 - 2 * tx);
        tz = tz * tz * (3 - 2 * tz);
        double a = zoneNoise(i, j) * (1 - tx) + zoneNoise(i + 1, j) * tx;
        double b = zoneNoise(i, j + 1) * (1 - tx) + zoneNoise(i + 1, j + 1) * tx;
        double v = a * (1 - tz) + b * tz;
        return v < 0.45 ? GROVE : v < 0.7 ? YARDS : MEADOW;
    }

    private boolean free(int lx, int lz) {
        return plan.kind(lx, lz) == CityPlan.NONE && innerLand(lx, lz);
    }

    // дерево рощи в ячейке 6 на 6: место ствола со сдвигом и высота, null если дерева нет
    private static final int TREE = 6;

    private int[] tree(int gx, int gz) {
        int h = mix(gx * 13 + plan.site.id, gz * 29 + 7);
        if (h % 6 == 0) return null;
        int tx = gx * TREE + 1 + (h >> 3) % 4, tz = gz * TREE + 1 + (h >> 7) % 4;
        if (zone(tx, tz) != GROVE) return null;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (!free(tx + dx, tz + dz)) return null;
        return new int[] {tx, tz, 4 + (h >> 11) % 3};
    }

    // роща: деревья разной высоты не по линейке, под ними папоротник и цветы
    private boolean grove(int wx, int wz, int lx, int lz, int y) {
        int gx = Math.floorDiv(lx, TREE), gz = Math.floorDiv(lz, TREE);
        for (int i = gx - 1; i <= gx + 1; i++) {
            for (int j = gz - 1; j <= gz + 1; j++) {
                int[] t = tree(i, j);
                if (t == null) continue;
                int ax = Math.abs(lx - t[0]), az = Math.abs(lz - t[1]), h = t[2];
                if (ax == 0 && az == 0) {
                    for (int k = 1; k <= h; k++) set(wx, y + k, wz, nation.log);
                    set(wx, y + h + 1, wz, leaves());
                    return true;
                }
                if (ax > 2 || az > 2 || (ax == 2 && az == 2)) continue;
                set(wx, y + h - 1, wz, leaves());
                set(wx, y + h, wz, leaves());
                if (ax + az == 1) set(wx, y + h + 1, wz, leaves());
                if (mix(wx, wz) % 4 == 0) plant(wx, y, wz, under(wx, wz));
                return true;
            }
        }
        if (mix(wx, wz) % 5 == 0) {
            plant(wx, y, wz, under(wx, wz));
            return true;
        }
        return false;
    }

    private BlockState under(int wx, int wz) {
        if (nation == Nation.DESERT) return mix(wz, wx) % 2 == 0 ? Blocks.DEAD_BUSH.defaultBlockState() : flower(wx, wz);
        return mix(wz, wx) % 3 == 0 ? flower(wx, wz) : (mix(wz, wx) % 3 == 1 ? Blocks.FERN : Blocks.SHORT_GRASS).defaultBlockState();
    }

    // луг: трава и цветы пятнами, редкий куст, стог или улей
    private boolean meadow(int wx, int wz, int lx, int lz, int y) {
        int m = mix(wx * 3 + 1, wz * 5 + 2);
        boolean open = true;
        for (int dx = -1; dx <= 1 && open; dx++) for (int dz = -1; dz <= 1; dz++) if (plan.kind(lx + dx, lz + dz) != CityPlan.NONE) { open = false; break; }
        if (open && m % 61 == 0) {
            set(wx, y + 1, wz, Blocks.HAY_BLOCK);
            return true;
        }
        if (open && m % 23 == 0) {
            set(wx, y + 1, wz, leaves());
            if (m % 46 == 0) set(wx, y + 2, wz, leaves());
            return true;
        }
        // цветы гуще в середине своих пятен
        boolean patch = mix(Math.floorDiv(wx, 5), Math.floorDiv(wz, 5)) % 3 == 0;
        if (m % (patch ? 2 : 6) == 0) {
            plant(wx, y, wz, patch ? flower(Math.floorDiv(wx, 5) * 5 + m % 2, Math.floorDiv(wz, 5) * 5) : under(wx, wz));
            return true;
        }
        return false;
    }

    private int gardenKind(int cx, int cz) {
        long key = ((long) cx << 32) | (cz & 0xffffffffL);
        Integer k = gardens.get(key);
        if (k != null) return k;
        int kind = mix(cx * 7919 + plan.site.id * 31, cz * 104729) % 8;
        if (zone(cx * CELL + 3 - ox, cz * CELL + 3 - oz) != YARDS) kind = -1;
        for (int x = cx * CELL - ox; kind >= 0 && x < cx * CELL - ox + CELL; x++) {
            for (int z = cz * CELL - oz; z < cz * CELL - oz + CELL; z++) {
                if (plan.kind(x, z) != CityPlan.NONE || !innerLand(x, z)) {
                    kind = -1;
                    break;
                }
            }
        }
        gardens.put(key, kind);
        return kind;
    }

    private static int mix(int x, int z) {
        int h = x * 73428767 ^ z * 912931;
        return (h ^ (h >>> 13)) & 0x7fffffff;
    }

    private BlockState flower(int wx, int wz) {
        Block[] set = nation == Nation.NORTH
                ? new Block[]{Blocks.FERN, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.LILY_OF_THE_VALLEY, Blocks.WHITE_TULIP}
                : nation == Nation.DESERT
                ? new Block[]{Blocks.ALLIUM, Blocks.ORANGE_TULIP, Blocks.RED_TULIP, Blocks.DANDELION, Blocks.BLUE_ORCHID}
                : new Block[]{Blocks.POPPY, Blocks.DANDELION, Blocks.AZURE_BLUET, Blocks.OXEYE_DAISY, Blocks.PINK_TULIP, Blocks.CORNFLOWER};
        return set[mix(wx, wz) % set.length].defaultBlockState();
    }

    private BlockState leaves() {
        Block b = nation == Nation.NORTH ? Blocks.SPRUCE_LEAVES : nation == Nation.DESERT ? Blocks.ACACIA_LEAVES : Blocks.OAK_LEAVES;
        return b.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
    }

    private BlockState logX() {
        return nation.log.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, net.minecraft.core.Direction.Axis.X);
    }

    // цветку нужна земля, в пустыне под ним песок меняем на траву
    private void plant(int wx, int y, int wz, BlockState st) {
        if (nation == Nation.DESERT) set(wx, y, wz, Blocks.GRASS_BLOCK);
        set(wx, y + 1, wz, st);
    }

    // true: столбец занят садом, уличный фонарь тут не нужен
    private boolean garden(int wx, int wz, int lx, int lz) {
        if (ruin || !Cfg.GARDENS.get() || !innerLand(lx, lz)) return false;
        int y = ground(level, wx, wz);
        if (!level.getBlockState(pos.set(wx, y, wz)).getFluidState().isEmpty()) return false;
        if (!ogrid) {
            ogrid = true;
            ox = mix(plan.site.id, 11) % CELL;
            oz = mix(plan.site.id, 23) % CELL;
        }
        int cx = Math.floorDiv(lx + ox, CELL), cz = Math.floorDiv(lz + oz, CELL);
        int kind = gardenKind(cx, cz);
        if (kind < 0) {
            int zone = zone(lx, lz);
            if (zone == GROVE) return grove(wx, wz, lx, lz, y);
            if (zone == MEADOW) return meadow(wx, wz, lx, lz, y);
            // обрезок: редкий цветок или куст там, где рядом нет ни дороги, ни дома
            if (mix(wx, wz) % 7 != 0) return false;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (plan.kind(lx + dx, lz + dz) != CityPlan.NONE) return false;
            if (nation == Nation.DESERT) set(wx, y + 1, wz, mix(wz, wx) % 3 == 0 ? leaves() : Blocks.DEAD_BUSH.defaultBlockState());
            else set(wx, y + 1, wz, mix(wz, wx) % 4 == 0 ? leaves() : flower(wx, wz));
            return true;
        }
        int dx = lx + ox - cx * CELL - 3, dz = lz + oz - cz * CELL - 3;
        int ax = Math.abs(dx), az = Math.abs(dz), d = Math.max(ax, az);
        // по краю клетки остаётся проход
        if (d == 3) return false;
        clearAbove(level, wx, y + 1, wz, 8);
        switch (kind) {
            case 0 -> {
                // дерево
                if (d == 0) {
                    for (int i = 1; i <= 4; i++) set(wx, y + i, wz, nation.log);
                    set(wx, y + 5, wz, leaves());
                } else if (!(ax == 2 && az == 2)) {
                    set(wx, y + 3, wz, leaves());
                    set(wx, y + 4, wz, leaves());
                    if (ax + az == 1) set(wx, y + 5, wz, leaves());
                    if (d == 2 && mix(wx, wz) % 3 == 0) plant(wx, y, wz, flower(wx, wz));
                }
            }
            case 1 -> {
                // клумба в живой изгороди с проходом
                if (d == 2) {
                    if (!(dx == 0 && dz == 2)) set(wx, y + 1, wz, leaves());
                } else plant(wx, y, wz, flower(wx, wz));
            }
            case 2 -> {
                // памятный столб на мощёном пятачке, фонарь наверху
                if (d <= 1) set(wx, y, wz, nation.brick);
                if (d == 0) {
                    set(wx, y + 1, wz, nation.brick);
                    set(wx, y + 2, wz, nation.cap);
                    set(wx, y + 3, wz, nation.cap);
                    set(wx, y + 4, wz, Blocks.LANTERN);
                } else if (ax == 2 && az == 2) plant(wx, y, wz, flower(wx, wz));
            }
            case 3 -> {
                // двор с припасами за оградой
                if (d == 2) {
                    if (!(dx == 0 && dz == -2)) set(wx, y + 1, wz, nation.fence);
                } else {
                    int pick = mix(wx, wz) % 5;
                    if (pick == 0) set(wx, y + 1, wz, Blocks.HAY_BLOCK);
                    else if (pick == 1) set(wx, y + 1, wz, Blocks.PUMPKIN);
                    else if (pick == 2) set(wx, y + 1, wz, Blocks.MELON);
                }
            }
            case 4 -> {
                // беседка: стол, две скамьи, кусты по углам
                if (d == 0) {
                    set(wx, y + 1, wz, nation.fence);
                    set(wx, y + 2, wz, Blocks.OAK_PRESSURE_PLATE);
                } else if (ax == 1 && az == 0) {
                    Block stairs = nation == Nation.NORTH ? Blocks.SPRUCE_STAIRS : nation == Nation.DESERT ? Blocks.ACACIA_STAIRS : Blocks.OAK_STAIRS;
                    set(wx, y + 1, wz, stairs.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING,
                            dx < 0 ? net.minecraft.core.Direction.WEST : net.minecraft.core.Direction.EAST));
                } else if (ax == 2 && az == 2) set(wx, y + 1, wz, leaves());
                else if (d == 2 && mix(wx, wz) % 2 == 0) plant(wx, y, wz, flower(wx, wz));
            }
            case 6 -> {
                // часовня (ответ 159): мощёный пол, четыре столба, кровля, алтарь с огнём
                if (d <= 2) set(wx, y, wz, nation.brick);
                if (d <= 2) set(wx, y + 4, wz, nation.cap);
                if (ax == 2 && az == 2) for (int i = 1; i <= 3; i++) set(wx, y + i, wz, nation.fence);
                if (d == 0) {
                    set(wx, y + 1, wz, nation.cap);
                    set(wx, y + 2, wz, Blocks.LANTERN);
                } else if (dx == 0 && dz == 1) set(wx, y + 1, wz, Blocks.RED_CARPET);
            }
            case 7 -> {
                // учебный круг стражи (ответ 163): песок за оградой, чучело из сена
                if (d == 2) {
                    if (!(dx == 0 && dz == 2)) set(wx, y + 1, wz, nation.fence);
                } else {
                    set(wx, y, wz, nation == Nation.DESERT ? Blocks.SMOOTH_SANDSTONE : Blocks.COARSE_DIRT);
                    if (d == 0) {
                        set(wx, y + 1, wz, nation.fence);
                        set(wx, y + 2, wz, Blocks.HAY_BLOCK);
                        set(wx, y + 3, wz, Blocks.CARVED_PUMPKIN);
                    }
                }
            }
            default -> {
                // поленница и котёл
                if (ax <= 1 && dz == -1) set(wx, y + 1, wz, logX());
                if (ax <= 1 && dz == 0) {
                    set(wx, y + 1, wz, logX());
                    set(wx, y + 2, wz, logX());
                }
                if (dx == 1 && dz == 1) set(wx, y + 1, wz, Blocks.HAY_BLOCK);
                if (dx == -1 && dz == 1) set(wx, y + 1, wz, Blocks.CAULDRON);
            }
        }
        return true;
    }

    private boolean isRoad(int lx, int lz) {
        int k = plan.kind(lx, lz);
        return k == CityPlan.ROAD || k == CityPlan.PLAZA;
    }
}
