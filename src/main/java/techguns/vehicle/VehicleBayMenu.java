package techguns.vehicle;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import techguns.machine.TGMachineMenu;
import techguns.registry.TGMenus;

/** Vehicle Bay menu: only the player inventory for now; the vehicle build slots and settings come later. */
public class VehicleBayMenu extends TGMachineMenu<VehicleBayBlockEntity> {
    /** Client constructor (menu type factory). */
    public VehicleBayMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, TGMachineMenu.<VehicleBayBlockEntity>machineAt(inventory, buf));
    }

    public VehicleBayMenu(int id, Inventory inventory, VehicleBayBlockEntity machine) {
        super(TGMenus.VEHICLE_BAY.get(), id, machine);
        addPlayerInventory(inventory);
    }
}
