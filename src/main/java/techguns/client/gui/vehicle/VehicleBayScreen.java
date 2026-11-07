package techguns.client.gui.vehicle;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import techguns.TGIds;
import techguns.client.gui.machine.TGMachineScreen;
import techguns.vehicle.VehicleBayMenu;

/**
 * Vehicle Bay screen: the security button, an empty vehicle preview panel and the player inventory. The build and
 * customization controls come later.
 */
public class VehicleBayScreen extends TGMachineScreen<VehicleBayMenu> {
    private static final ResourceLocation TEXTURE = TGIds.id("textures/gui/vehicle_bay_gui.png");
    /** The dark preview panel in the texture (inner area). */
    private static final int PREVIEW_X = 8;
    private static final int PREVIEW_Y = 17;
    private static final int PREVIEW_WIDTH = 160;
    private static final int PREVIEW_HEIGHT = 51;
    private static final int PREVIEW_TEXT_COLOR = 0x8FD18F;

    public VehicleBayScreen(VehicleBayMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, TEXTURE);
        this.powered = false;
        this.hasUpgradeSlot = false;
        this.securityButtonY = 10;
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        Component empty = Component.translatable("techguns.container.vehicle_bay.empty");
        graphics.drawString(font, empty, PREVIEW_X + (PREVIEW_WIDTH - font.width(empty)) / 2,
                PREVIEW_Y + (PREVIEW_HEIGHT - font.lineHeight) / 2 + 1, PREVIEW_TEXT_COLOR, false);
    }
}
