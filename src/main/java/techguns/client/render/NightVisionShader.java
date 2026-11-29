package techguns.client.render;

import java.io.IOException;

import org.slf4j.Logger;

import com.google.gson.JsonSyntaxException;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import techguns.NightVisionEffect;
import techguns.TGConfig;
import techguns.TGIds;
import techguns.player.TGPlayerData;

/**
 * Green night vision device look while the night vision of Techguns gear is on (goggles, tactical mask, any gear with
 * the night vision bonus): a post-processing pass over the world and the first-person hand, before the HUD. The vanilla
 * night vision effect stays and still brightens the lightmap; a night vision potion alone keeps the vanilla look.
 * Client config {@code nightVisionEffect}: vanilla look, animated or static image.
 */
public final class NightVisionShader {
    private static final Logger LOGGER = LogUtils.getLogger();
    /** Ticks to fade in (with a short power-up flicker) and out. */
    private static final float FADE_IN_TICKS = 8.0f;
    private static final float FADE_OUT_TICKS = 4.0f;

    // MIGRATION(26.x): PostChain JSON format and API changed in 1.21.2+ (post_effect files, PostChain.process signature)
    private static PostChain chain;
    private static boolean failed;
    private static int width = -1;
    private static int height = -1;
    private static float intensity;
    private static float intensityO;

    private NightVisionShader() {
    }

    public static void init(IEventBus modBus, IEventBus gameBus) {
        modBus.addListener((RegisterClientReloadListenersEvent event) ->
                event.registerReloadListener((ResourceManagerReloadListener) manager -> {
                    close();
                    failed = false;
                }));
        gameBus.addListener(NightVisionShader::onClientTick);
        gameBus.addListener(NightVisionShader::onRenderGuiPre);
        gameBus.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            close();
            intensity = intensityO = 0.0f;
        });
    }

    /** Whether the Techguns night vision is on for the player (bonus from worn gear and toggle on, sent by the server). */
    public static boolean active(Player player) {
        return TGPlayerData.of(player).nightVisionActive() && player.hasEffect(MobEffects.NIGHT_VISION);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        intensityO = intensity;
        boolean on = mc.player != null && TGConfig.NIGHT_VISION_EFFECT.get() != NightVisionEffect.VANILLA && active(mc.player);
        intensity = on ? Math.min(1.0f, intensity + 1.0f / FADE_IN_TICKS) : Math.max(0.0f, intensity - 1.0f / FADE_OUT_TICKS);
    }

    private static void onRenderGuiPre(RenderGuiEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        NightVisionEffect effect = TGConfig.NIGHT_VISION_EFFECT.get();
        if (effect == NightVisionEffect.VANILLA) {
            return;
        }
        boolean animated = effect == NightVisionEffect.ANIMATED;
        // all camera modes of the own player (F5 too), not while spectating another entity
        if (mc.player == null || mc.level == null || mc.getCameraEntity() != mc.player) {
            return;
        }
        float fade = Mth.lerp(event.getPartialTick().getGameTimeDeltaPartialTick(false), intensityO, intensity);
        if (fade <= 0.0f) {
            return;
        }
        PostChain postChain = chain(mc);
        if (postChain == null) {
            return;
        }
        if (animated && fade < 1.0f && intensity > intensityO) {
            // power-up flicker while switching on
            fade *= 0.6f + 0.4f * mc.player.getRandom().nextFloat();
        }
        event.getGuiGraphics().flush();
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.resetTextureMatrix();
        postChain.setUniform("Intensity", fade);
        postChain.setUniform("Animation", animated ? 1.0f : 0.0f);
        postChain.process(event.getPartialTick().getGameTimeDeltaTicks());
        mc.getMainRenderTarget().bindWrite(true);
        // the GUI draws on top with the state the GUI layers expect
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }

    private static PostChain chain(Minecraft mc) {
        if (failed) {
            return null;
        }
        RenderTarget main = mc.getMainRenderTarget();
        if (chain == null) {
            try {
                chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), main,
                        TGIds.id("shaders/post/night_vision.json"));
            } catch (IOException | JsonSyntaxException e) {
                LOGGER.warn("Failed to load the night vision shader", e);
                failed = true;
                return null;
            }
            width = -1;
        }
        if (main.width != width || main.height != height) {
            width = main.width;
            height = main.height;
            chain.resize(width, height);
        }
        return chain;
    }

    private static void close() {
        if (chain != null) {
            chain.close();
            chain = null;
        }
    }
}
