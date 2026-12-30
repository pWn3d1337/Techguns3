package techguns;

import java.util.Locale;

import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.TranslatableEnum;

/** How the night vision of Techguns gear looks (client config {@code nightVisionEffect}). */
public enum NightVisionEffect implements TranslatableEnum {
    /** Only the brightening, like a night vision potion. */
    VANILLA,
    /** Green device image with moving grain and flicker. */
    ANIMATED,
    /** The same image with frozen grain and no flicker. */
    STATIC;

    /** Translation key of the name in the config screen. */
    public String translationKey() {
        return "techguns.configuration.nightVisionEffect." + name().toLowerCase(Locale.ROOT);
    }

    @Override
    public Component getTranslatedName() {
        return Component.translatable(translationKey());
    }
}
