package techguns.vehicle;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import techguns.machine.MachineOperation;
import techguns.machine.TGMachineBlock;
import techguns.multiblock.MultiblockMasterBlockEntity;
import techguns.multiblock.MultiblockPart;
import techguns.multiblock.MultiblockSchematic;
import techguns.multiblock.PlatformSchematic;
import techguns.registry.TGBlockEntities;
import techguns.registry.TGBlocks;

/**
 * Vehicle Bay controller: a console beside a flat 3x3 platform of bay pads. Formed, the controller and the pads open
 * the bay menu, where vehicles will be built and customized. No inventory, power or jobs yet.
 */
public class VehicleBayBlockEntity extends MultiblockMasterBlockEntity {
    /** Bay size in blocks; a larger bay is another controller with its own {@link PlatformSchematic}. */
    public static final int SIZE = 3;
    public static final PlatformSchematic SCHEMATIC = new PlatformSchematic(TGBlocks.VEHICLE_BAY_PAD, SIZE, SIZE,
            MultiblockPart.Connector.NONE);

    public VehicleBayBlockEntity(BlockPos pos, BlockState state) {
        super(TGBlockEntities.VEHICLE_BAY.get(), pos, state, 0, 0);
    }

    @Override
    public MultiblockSchematic schematic() {
        return SCHEMATIC;
    }

    /** The console turns its screen to the side it was formed from (the platform lies behind it), as when placed. */
    @Override
    protected BlockState formedControllerState(BlockState formed, Direction side) {
        return formed.hasProperty(TGMachineBlock.FACING) ? formed.setValue(TGMachineBlock.FACING, side) : formed;
    }

    @Override
    protected boolean canPlace(int slot, ItemStack stack) {
        return false;
    }

    @Override
    protected boolean isOutputSlot(int slot) {
        return false;
    }

    @Override
    protected void checkAndStartOperation() {
    }

    @Override
    protected void finishOperation(MachineOperation operation) {
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("techguns.container.vehicle_bay");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new VehicleBayMenu(id, inventory, this);
    }
}
