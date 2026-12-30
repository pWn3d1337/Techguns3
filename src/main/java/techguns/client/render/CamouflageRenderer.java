package techguns.client.render;

import java.util.Optional;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import techguns.player.TGPlayerData;

/**
 * Draws players with active camouflage: not at all for others (vanilla's invisibility would leave armor, held item and
 * gear visible), and as a faint see-through figure with all of its gear for the wearer, teammates who see invisible
 * members and spectators. A glowing player also shows as that figure, with the outline.
 */
// MIGRATION(26.x): entity rendering moves to render states and submit nodes; set the alpha there instead of wrapping the buffers.
public final class CamouflageRenderer {
    /** Must stay above 0.1, where the entity shader discards pixels. */
    private static final float ALPHA = 0.25f;
    /** Guards the inner draw, which fires the render events itself. */
    private static boolean drawing;

    private CamouflageRenderer() {
    }

    public static void init(IEventBus gameBus) {
        // first: listeners that prepare something in Pre and undo it in Post must not see the cancelled draw
        gameBus.addListener(EventPriority.HIGHEST, CamouflageRenderer::onRenderLivingPre);
    }

    private static void onRenderLivingPre(RenderLivingEvent.Pre<?, ?> event) {
        if (drawing || !(event.getEntity() instanceof Player player) || player.deathTime > 0 || !TGPlayerData.of(player).camouflaged()) {
            return;
        }
        event.setCanceled(true);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && player != mc.player && player.isInvisibleTo(mc.player) && !mc.shouldEntityAppearGlowing(player)) {
            return;
        }
        boolean invisible = player.isInvisible();
        drawing = true;
        // drawn as a visible player, so the body fades like the rest
        player.setInvisible(false);
        try {
            // the event's renderer belongs to its entity
            @SuppressWarnings("unchecked")
            LivingEntityRenderer<Player, ?> renderer = (LivingEntityRenderer<Player, ?>) event.getRenderer();
            renderer.render(player, player.getYRot(), event.getPartialTick(), event.getPoseStack(), faded(event.getMultiBufferSource()),
                    event.getPackedLight());
        } finally {
            player.setInvisible(invisible);
            drawing = false;
        }
    }

    /** Sends everything textured to the translucent entity type with a low alpha and drops the rest (glint, plain colors). */
    private static MultiBufferSource faded(MultiBufferSource buffers) {
        return type -> {
            Optional<ResourceLocation> texture = type.format() == DefaultVertexFormat.NEW_ENTITY
                    && type instanceof RenderType.CompositeRenderType composite ? composite.state().textureState.cutoutTexture() : Optional.empty();
            return texture.<VertexConsumer>map(location -> new Faded(buffers.getBuffer(RenderType.entityTranslucent(location))))
                    .orElse(Discard.INSTANCE);
        };
    }

    private record Faded(VertexConsumer target) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            target.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            target.setColor(red, green, blue, Math.round(alpha * ALPHA));
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            target.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            target.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            target.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            target.setNormal(x, y, z);
            return this;
        }
    }

    private enum Discard implements VertexConsumer {
        INSTANCE;

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }
}
