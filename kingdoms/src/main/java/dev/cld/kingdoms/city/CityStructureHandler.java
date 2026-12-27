package dev.cld.kingdoms.city;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blockentities.interfaces.IBlueprintDataProviderBE;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.placement.structure.CreativeStructureHandler;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.util.BlockUtils;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.api.util.constant.NbtTagConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.function.Function;

// Постановка схемы для города NPC. Повторяет CreativeBuildingStructureHandler из MineColonies (он final), с двумя отличиями:
// блок-заменитель грунта берётся без расчёта генератора (тот грузит чанки вокруг на потоке сервера, игра вставала на 10 с),
// и за один вызов ставится меньше блоков, чтобы стройка делилась по тикам.
public final class CityStructureHandler extends CreativeStructureHandler {
    private final IBuilding building;
    private final BlockState top, fill;

    public CityStructureHandler(Level world, BlockPos pos, Blueprint blueprint, RotationMirror rotMir, BlockState top, BlockState fill) {
        super(world, pos, blueprint, rotMir, true);
        this.top = top;
        this.fill = fill;
        IColony colony = IColonyManager.getInstance().getColonyByPosFromWorld(world, pos);
        this.building = colony == null ? null : colony.getServerBuildingManager().getBuilding(pos);
    }

    @Override
    public void triggerSuccess(BlockPos pos, List<ItemStack> list, boolean placement) {
        super.triggerSuccess(pos, list, placement);
        BlockPos worldPos = getProgressPosInWorld(pos);
        Blueprint blueprint = getBluePrint();
        CompoundTag teData = blueprint.getTileEntityData(worldPos, pos);
        if (teData != null && teData.contains(IBlueprintDataProviderBE.TAG_BLUEPRINTDATA)) {
            BlockEntity te = getWorld().getBlockEntity(worldPos);
            if (te instanceof IBlueprintDataProviderBE provider) {
                CompoundTag tagData = teData.getCompound(IBlueprintDataProviderBE.TAG_BLUEPRINTDATA);
                String schematicPath = tagData.getString(NbtTagConstants.TAG_NAME);
                String location = StructurePacks.getStructurePack(blueprint.getPackName())
                        .getSubPath(com.minecolonies.api.util.Utils.resolvePath(blueprint.getFilePath(), schematicPath));
                tagData.putString(NbtTagConstants.TAG_NAME, location);
                tagData.putString(NbtTagConstants.TAG_PACK, blueprint.getPackName());
                if (te instanceof AbstractTileEntityColonyBuilding hut && hut.getBuilding() != null) hut.getBuilding().setDeconstructed();
                provider.readSchematicDataFromNBT(teData);
                ((ServerLevel) getWorld()).getChunkSource().blockChanged(worldPos);
                te.setChanged();
            }
        }
        if (building != null) building.registerBlockPosition(blueprint.getBlockState(pos), worldPos, getWorld());
    }

    @Override
    public boolean isStackFree(ItemStack stack) {
        return true;
    }

    // что стоит на месте блока-заменителя: родной грунт оставляем, пустоту засыпаем
    @Override
    public BlockState getSolidBlockForPos(BlockPos worldPos, Function<BlockPos, BlockState> virtualBlocks) {
        BlockState cur = getWorld().getBlockState(worldPos);
        if (BlockUtils.isGoodFloorBlock(cur) && !cur.hasBlockEntity()) return cur;
        BlockState above = virtualBlocks == null ? null : virtualBlocks.apply(worldPos.above());
        if (above == null) above = getWorld().getBlockState(worldPos.above());
        return above.isAir() || !above.isSolid() ? top : fill;
    }

    @Override
    public int getStepsPerCall() { return 200; }
}
