package techguns.client.gui;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import techguns.TGConfig;
import techguns.TGIds;
import techguns.client.gun.ClientGunController;
import techguns.player.TGPlayerData;

/**
 * The small toggle buttons left of the Techguns tab (Techguns 2 {@code TGGuiToggleButton}): an 11x11 vanilla button with
 * the setting's 7x7 icon from the tab texture, red when off and green when on. A click does what the setting's key
 * binding does; the HUD button switches the client config {@code showHudElements} (a player setting in Techguns 2).
 */
// MIGRATION(26.x): AbstractButton rendering and GuiGraphics#blitSprite change with the 1.21.6 GUI pipeline.
public class ToggleButton extends AbstractButton {
    public static final int SIZE = 11;
    private static final int ICON_SIZE = 7;
    /** Off and on icons side by side in the texture. */
    private static final int ICON_U = 242;
    private static final WidgetSprites SPRITES = new WidgetSprites(TGIds.vanilla("widget/button"),
            TGIds.vanilla("widget/button_disabled"), TGIds.vanilla("widget/button_highlighted"));

    /** The Techguns 2 buttons from top to bottom, with the row of their icons in the texture. */
    public enum Type {
        HUD(null, 0),
        NIGHT_VISION(TGPlayerData.Toggle.NIGHT_VISION, 7),
        SAFE_MODE(TGPlayerData.Toggle.SAFE_MODE, 14),
        STEP_ASSIST(TGPlayerData.Toggle.STEP_ASSIST, 21),
        JETPACK(TGPlayerData.Toggle.JETPACK, 42);

        /** The player toggle, null for the HUD (client config). */
        private final TGPlayerData.Toggle toggle;
        private final int iconV;

        Type(TGPlayerData.Toggle toggle, int iconV) {
            this.toggle = toggle;
            this.iconV = iconV;
        }

        public String id() {
            return toggle == null ? "hud" : toggle.id();
        }
    }

    private final ResourceLocation texture;
    private final Type type;

    public ToggleButton(int x, int y, ResourceLocation texture, Type type) {
        super(x, y, SIZE, SIZE, Component.translatable("gui.techguns.toggle." + type.id()));
        this.texture = texture;
        this.type = type;
    }

    public boolean isOn() {
        if (type.toggle == null) {
            return TGConfig.SHOW_HUD_ELEMENTS.get();
        }
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && TGPlayerData.of(player).get(type.toggle);
    }

    @Override
    public void onPress() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        if (type.toggle != null) {
            ClientGunController.toggle(player, type.toggle);
            return;
        }
        boolean on = !TGConfig.SHOW_HUD_ELEMENTS.get();
        TGConfig.SHOW_HUD_ELEMENTS.set(on);
        TGConfig.SHOW_HUD_ELEMENTS.save();
        player.displayClientMessage(Component.translatable("message.techguns.toggle.hud",
                Component.translatable(on ? "message.techguns.on" : "message.techguns.off")), true);
    }

    @Override
    public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.blitSprite(SPRITES.get(active, isHovered()), getX(), getY(), SIZE, SIZE);
        graphics.blit(texture, getX() + 2, getY() + 2, ICON_U + (isOn() ? ICON_SIZE : 0), type.iconV, ICON_SIZE, ICON_SIZE);
    }

    /** Techguns 2: the name, the current state in red or green, and what the setting does. */
    public List<FormattedCharSequence> tooltip() {
        boolean on = isOn();
        List<FormattedCharSequence> lines = new ArrayList<>();
        lines.add(getMessage().getVisualOrderText());
        lines.add(Component.translatable("gui.techguns.toggle.current").append(": ")
                .append(Component.translatable(on ? "gui.techguns.toggle.on" : "gui.techguns.toggle.off")
                        .withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED)).getVisualOrderText());
        lines.add(Component.translatable("gui.techguns.toggle." + type.id() + ".desc1").getVisualOrderText());
        lines.add(Component.translatable("gui.techguns.toggle." + type.id() + ".desc2").getVisualOrderText());
        return lines;
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
