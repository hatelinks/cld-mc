package dev.cld.kingdoms.city;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.claim.ChunkClaimData;
import com.minecolonies.api.colony.claim.IChunkClaimData;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.permissions.Rank;
import com.minecolonies.api.colony.savedata.IServerColonySaveData;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.api.util.CreativeBuildingStructureHandler;
import com.minecolonies.api.util.constant.NbtTagConstants;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.colony.buildings.modules.WorkerBuildingModule;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingTownHall;
import com.mojang.authlib.GameProfile;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.world.Site;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// Всё, что мы делаем с MineColonies: колония с владельцем-NPC, территория, постройки, права чужаков.
public final class Colonies {
    private Colonies() {}

    private static final Rotation[] ROT = {Rotation.NONE, Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90};

    // у каждого поселения свой владелец: MineColonies ищет колонию по владельцу и ждёт одну на игрока
    public static UUID ownerId(Site site) {
        return UUID.nameUUIDFromBytes(("cld_kingdoms:ruler:" + site.seed + ":" + site.id).getBytes(StandardCharsets.UTF_8));
    }

    public static boolean isNpcOwner(IColony colony, Site site) {
        return site != null && ownerId(site).equals(colony.getPermissions().getOwner());
    }

    public static IColony byId(ServerLevel level, int id) {
        return id < 0 ? null : IColonyManager.getInstance().getColonyByWorld(id, level);
    }

    public static IColony at(ServerLevel level, BlockPos pos) {
        return IColonyManager.getInstance().getColonyByPosFromWorld(level, pos);
    }

    public static RotationMirror rotation(int quarters) {
        return RotationMirror.of(ROT[Math.floorMod(quarters, 4)], Mirror.NONE);
    }

    // идёт создание колонии NPC: ClaimMixin в это время не даёт MineColonies грузить чанки вокруг ратуши
    public static boolean creating;

    // колония без игрока: владелец записан по имени и UUID правителя
    public static IColony create(ServerLevel level, BlockPos hall, Site site, String ruler, String pack) {
        IServerColonySaveData data = IServerColonySaveData.getOrComputeSaveData(level);
        if (data == null) return null;
        IColony colony;
        creating = true;
        try {
            colony = data.createColony(level, site.name, hall);
        } finally {
            creating = false;
        }
        colony.setStructurePack(pack);
        colony.setName(site.name);
        FakePlayer owner = FakePlayerFactory.get(level, new GameProfile(ownerId(site), clip(ruler)));
        colony.getPermissions().setOwner(owner);
        return colony;
    }

    // имя профиля игрока не длиннее 16 знаков
    private static String clip(String name) { return name.length() <= 16 ? name : name.substring(0, 16); }

    // записывает территорию за колонией, не загружая чанки. Работает кусками: from это номер столбца чанков, с которого продолжать.
    // Возвращает номер следующего столбца или -1, когда вся территория записана.
    public static int claim(ServerLevel level, IColony colony, Site site, int from, int maxChunks) {
        int r = Cfg.CLAIM_TERRITORY.get() ? site.land() : Math.min(site.land(), 80);
        int cx0 = (site.x - r) >> 4, cx1 = (site.x + r) >> 4, cz0 = (site.z - r) >> 4, cz1 = (site.z + r) >> 4;
        int id = colony.getID();
        int n = 0;
        CompoundTag tag = new CompoundTag();
        tag.putInt(NbtTagConstants.TAG_ID, id);
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        list.add(net.minecraft.nbt.IntTag.valueOf(id));
        tag.put(NbtTagConstants.TAG_COLONIES, list);
        for (int cx = cx0 + from; cx <= cx1; cx++) {
            if (n >= maxChunks) return cx - cx0;
            for (int cz = cz0; cz <= cz1; cz++) {
                double dx = (cx << 4) + 8 - site.x, dz = (cz << 4) + 8 - site.z;
                if (dx * dx + dz * dz > (double) (r + 12) * (r + 12)) continue;
                ChunkPos cp = new ChunkPos(cx, cz);
                IChunkClaimData old = IColonyManager.getInstance().getClaimData(level.dimension(), cp);
                if (old != null && old.getOwningColony() != 0 && old.getOwningColony() != id) continue;
                LevelChunk loaded = level.getChunkSource().getChunkNow(cx, cz);
                if (old == null) {
                    IChunkClaimData fresh = ((Colony) colony).claimNewChunk(cp);
                    if (fresh instanceof ChunkClaimData c) c.deserializeNBT(level.registryAccess(), tag.copy());
                } else if (loaded != null) {
                    old.addColony(id, loaded);
                } else if (old instanceof ChunkClaimData c) {
                    c.deserializeNBT(level.registryAccess(), tag.copy());
                }
                if (loaded != null) colony.addLoadedChunk(cp.toLong(), loaded);
                n++;
            }
        }
        return -1;
    }

    // чужак в городе: блоки ломать и ставить можно, хижины и управление нет
    public static void permissions(IColony colony) {
        IPermissions p = colony.getPermissions();
        Rank owner = p.getRankOwner();
        boolean free = Cfg.FREE_BLOCKS.get();
        for (Rank rank : new Rank[]{p.getRankNeutral(), p.getRankFriend()}) {
            for (Action a : new Action[]{Action.PLACE_BLOCKS, Action.BREAK_BLOCKS, Action.FILL_BUCKET, Action.EXPLODE}) {
                p.alterPermission(owner, rank, a, free);
            }
            for (Action a : new Action[]{Action.TOSS_ITEM, Action.PICKUP_ITEM, Action.OPEN_CONTAINER, Action.RIGHTCLICK_BLOCK, Action.RIGHTCLICK_ENTITY,
                    Action.THROW_POTION, Action.SHOOT_ARROW, Action.ATTACK_ENTITY, Action.ATTACK_CITIZEN, Action.HURT_CITIZEN, Action.HURT_VISITOR, Action.MAP_BORDER}) {
                p.alterPermission(owner, rank, a, true);
            }
        }
        // стойки и сундуки построек открываются только с этим правом: без него украсть нельзя и закон о краже пустой
        for (Rank rank : new Rank[]{p.getRankNeutral(), p.getRankFriend(), p.getRankHostile()}) p.setPermission(rank, Action.ACCESS_HUTS, Cfg.OPEN_CHESTS.get());
        // враг (разыскиваемый) тоже может двигаться и драться, иначе он не выйдет из города
        Rank hostile = p.getRankHostile();
        for (Action a : new Action[]{Action.ATTACK_CITIZEN, Action.HURT_CITIZEN, Action.ATTACK_ENTITY, Action.RIGHTCLICK_BLOCK, Action.TOSS_ITEM, Action.PICKUP_ITEM}) {
            p.alterPermission(owner, hostile, a, true);
        }
    }

    public static void settings(IColony colony) {
        try {
            var hire = colony.getSettings().getSetting(BuildingTownHall.AUTO_HIRING_MODE);
            // работников нанимаем сами: правитель и советники остаются без работы
            if (hire != null && hire.getValue()) hire.trigger();
            var tape = colony.getSettings().getSetting(BuildingTownHall.CONSTRUCTION_TAPE);
            if (tape != null && tape.getValue()) tape.trigger();
        } catch (Throwable e) {
            KingdomsMod.LOG.warn("Настройки колонии {} не выставились: {}", colony.getID(), e.toString());
        }
    }

    public record Placed(IBuilding building, BlockPos anchor) {}

    // ставит постройку уровня level: блок хижины, запись в колонии, потом вся схема через очередь Structurize.
    // corner это мировой угол участка с меньшими x и z, bottomY низ схемы.
    public static Placed place(ServerLevel level, IColony colony, String pack, Packs.Bp bp, int quarters, BlockPos corner) {
        Blueprint blueprint = StructurePacks.getBlueprint(pack, bp.path(), level.registryAccess());
        if (blueprint == null) return null;
        RotationMirror rm = rotation(quarters);
        blueprint.setRotationMirror(rm, level);
        BlockPos off = blueprint.getPrimaryBlockOffset();
        BlockPos anchor = corner.offset(off);
        BlockState hut = blueprint.getBlockState(off);
        IBuilding building = null;
        if (colony != null && hut != null) {
            level.setBlockAndUpdate(anchor, hut);
            BlockEntity be = level.getBlockEntity(anchor);
            if (be instanceof AbstractTileEntityColonyBuilding te) {
                te.setRotationMirror(rm);
                te.setPackName(pack);
                te.setBlueprintPath(bp.path());
                building = colony.getServerBuildingManager().addNewBuilding(te, level);
                if (building == null) building = colony.getServerBuildingManager().getBuilding(anchor);
                if (building != null) {
                    building.setStructurePack(pack);
                    building.setBlueprintPath(bp.path());
                    building.setBuildingLevel(bp.level());
                    building.setDeconstructed();
                    building.setRotationMirror(rm);
                }
            }
        }
        queue(level, blueprint, anchor, rm);
        if (building != null) {
            try {
                building.onUpgradeComplete(blueprint, bp.level());
            } catch (Throwable e) {
                KingdomsMod.LOG.warn("Постройка {} в {}: {}", bp.path(), anchor, e.toString());
            }
        }
        return new Placed(building, anchor);
    }

    // угол схемы относительно блока хижины после поворота: нужен, чтобы улучшить постройку на том же месте
    public static BlockPos primaryOffset(ServerLevel level, String pack, Packs.Bp bp, int quarters) {
        Blueprint blueprint = StructurePacks.getBlueprint(pack, bp.path(), level.registryAccess());
        if (blueprint == null) return null;
        blueprint.setRotationMirror(rotation(quarters), level);
        return blueprint.getPrimaryBlockOffset();
    }

    public static List<ICitizenData> jobless(IColony colony) {
        List<ICitizenData> out = new ArrayList<>();
        for (ICitizenData c : colony.getCitizenManager().getCitizens()) {
            if (c != null && c.getJob() == null && !c.isChild()) out.add(c);
        }
        return out;
    }

    // раздаёт работу: по одному свободному жителю на каждое свободное место
    public static int hire(IColony colony, List<ICitizenData> free) {
        int hired = 0;
        for (IBuilding b : colony.getServerBuildingManager().getBuildings().values()) {
            for (WorkerBuildingModule m : b.getModulesByType(WorkerBuildingModule.class)) {
                while (!m.isFull() && !free.isEmpty()) {
                    ICitizenData c = free.remove(free.size() - 1);
                    if (m.assignCitizen(c)) hired++;
                    else break;
                }
            }
        }
        return hired;
    }

    // поднимает постройку на уровень: новая схема на то же место
    public static boolean upgrade(ServerLevel level, IBuilding b, String pack, Packs.Bp next) {
        Blueprint blueprint = StructurePacks.getBlueprint(pack, next.path(), level.registryAccess());
        if (blueprint == null) return false;
        RotationMirror rm = b.getRotationMirror();
        blueprint.setRotationMirror(rm, level);
        b.setBlueprintPath(next.path());
        queue(level, blueprint, b.getPosition(), rm);
        b.setBuildingLevel(next.level());
        b.onUpgradeComplete(blueprint, next.level());
        return true;
    }

    // одна запись отмены на все наши постройки: иначе Structurize копит в памяти историю каждой
    private static final com.ldtteam.structurize.util.ChangeStorage NO_UNDO =
            new com.ldtteam.structurize.util.ChangeStorage(net.minecraft.network.chat.Component.literal("cld_kingdoms"), new UUID(0x636C645F6B696E67L, 0L));

    // схема ставится очередью Structurize, по несколько сотен блоков за тик
    // В наборах MineColonies у части бочек, горшков и сундуков записаны данные чужого блока (Domum Ornamentum).
    // Игра на каждом таком блоке пишет ошибку и блок остаётся без данных, поэтому лишнее убираем заранее.
    private static void dropWrongTiles(Blueprint blueprint) {
        try {
            net.minecraft.nbt.CompoundTag[][][] tiles = blueprint.getTileEntities();
            short[][][] blocks = blueprint.getStructure();
            net.minecraft.world.level.block.state.BlockState[] palette = blueprint.getPalette();
            boolean dropped = false;
            for (int y = 0; y < tiles.length; y++) {
                for (int z = 0; z < tiles[y].length; z++) {
                    for (int x = 0; x < tiles[y][z].length; x++) {
                        net.minecraft.nbt.CompoundTag tag = tiles[y][z][x];
                        if (tag == null || !tag.contains("id")) continue;
                        net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.tryParse(tag.getString("id"));
                        var type = id == null ? null : net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getOptional(id).orElse(null);
                        if (type == null) continue;
                        int idx = blocks[y][z][x] & 0xffff;
                        if (idx < palette.length && !type.isValid(palette[idx])) {
                            tiles[y][z][x] = null;
                            dropped = true;
                        }
                    }
                }
            }
            if (dropped) {
                // схема держит готовый список блоков, его надо собрать заново
                java.lang.reflect.Method reset = Blueprint.class.getDeclaredMethod("cacheReset", boolean.class);
                reset.setAccessible(true);
                reset.invoke(blueprint, false);
            }
        } catch (Throwable e) {
            KingdomsMod.LOG.debug("Проверка данных блоков схемы: {}", e.toString());
        }
    }

    private static void queue(ServerLevel level, Blueprint blueprint, BlockPos anchor, RotationMirror rm) {
        dropWrongTiles(blueprint);
        boolean sand = level.getBlockState(anchor.below()).is(net.minecraft.tags.BlockTags.SAND) || level.getBiome(anchor).is(net.minecraft.tags.BiomeTags.HAS_DESERT_PYRAMID);
        final BlockState fill = (sand ? net.minecraft.world.level.block.Blocks.SANDSTONE : net.minecraft.world.level.block.Blocks.DIRT).defaultBlockState();
        var handler = new CityStructureHandler(level, anchor, blueprint, rm,
                (sand ? net.minecraft.world.level.block.Blocks.SAND : net.minecraft.world.level.block.Blocks.GRASS_BLOCK).defaultBlockState(), fill);
        var op = new com.ldtteam.structurize.operations.PlaceStructureOperation(new com.ldtteam.structurize.placement.StructurePlacer(handler), null);
        com.ldtteam.structurize.management.Manager.addToQueue(new com.ldtteam.structurize.util.ITickedWorldOperation() {
            @Override
            public boolean apply(ServerLevel world) {
                // Structurize зовёт очередь до тысячи раз за тик: без своего предела весь город ставится разом и игра встаёт
                long tick = world.getGameTime();
                if (tick != placeTick) {
                    placeTick = tick;
                    placeSpent = 0;
                }
                if (placeSpent > Cfg.PLACE_MS.get() * 1000000L) return false;
                long t0 = System.nanoTime();
                boolean done;
                fillNow = fill;
                try {
                    done = op.apply(world);
                } finally {
                    fillNow = null;
                }
                placeSpent += System.nanoTime() - t0;
                if (done) placing--;
                return done;
            }

            @Override
            public com.ldtteam.structurize.util.ChangeStorage getChangeStorage() { return NO_UNDO; }
        });
        placing++;
    }

    private static long placeTick, placeSpent;
    // блок опоры на время постановки нашей схемы, его читает WorldgenBlockMixin
    public static BlockState fillNow;
    // сколько построек ещё ставится очередью
    public static int placing;

    // Помощь игрока поднимает счастье жителей (ответ 25): после сделанного задания у каждого жителя поселения
    // на несколько дней появляется своя строка счастья. Новое задание продлевает срок.
    public static void cheer(net.minecraft.server.level.ServerLevel level, dev.cld.kingdoms.world.Site site) {
        int days = dev.cld.kingdoms.Cfg.HELP_HAPPY.get();
        if (days <= 0 || site.colonyId < 0) return;
        try {
            var colony = com.minecolonies.api.colony.IColonyManager.getInstance().getColonyByWorld(site.colonyId, level);
            if (colony == null) return;
            for (var c : colony.getCitizenManager().getCitizens()) {
                var h = c.getCitizenHappinessHandler();
                if (h.getModifier(HELP) != null) h.resetModifier(HELP);
                else h.addModifier(new com.minecolonies.api.entity.citizen.happiness.ExpirationBasedHappinessModifier(HELP, 2.0,
                        new com.minecolonies.api.entity.citizen.happiness.StaticHappinessSupplier(2.0), days));
            }
        } catch (Throwable e) {
            dev.cld.kingdoms.KingdomsMod.LOG.warn("Счастье жителей {} не изменено: {}", site.name, e.toString());
        }
    }

    private static final String HELP = "kingdomshelp";
}
