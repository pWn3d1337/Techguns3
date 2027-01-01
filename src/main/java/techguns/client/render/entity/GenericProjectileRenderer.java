package techguns.client.render.entity;

import java.util.Random;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import techguns.TGIds;
import techguns.client.render.TGMatrixOps;
import techguns.client.render.TGRenderTypes;
import techguns.entity.projectile.GenericProjectile;

/**
 * Renders a bullet as a glowing tracer: four crossed quads along the flight direction, drawn additively and
 * fully bright (Techguns 2 {@code GenericProjectileRenderer}). Blaster bolts have their own texture and a glow at the head.
 */
public class GenericProjectileRenderer extends RenderLateEntityRenderer<GenericProjectile> {
    private static final ResourceLocation BULLET_TEXTURE = TGIds.id("textures/entity/bullet1.png");
    private static final ResourceLocation ADVANCED_TEXTURE = TGIds.id("textures/entity/bullet_blue.png");
    private static final ResourceLocation BLASTER_TEXTURE = TGIds.id("textures/entity/bullet_blaster.png");
    private static final ResourceLocation GLOW_TEXTURE = TGIds.id("textures/fx/lensflare1.png");
    private static final ResourceLocation STONE_TEXTURE = TGIds.id("textures/entity/handgunbullet.png");
    /** Size (blocks) of the stone ball sprite. */
    private static final float STONE_SIZE = 0.1f;
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final float HALF_LENGTH = 10f;
    private static final float HALF_WIDTH = 1.25f;
    /** Blaster bolt (blocks): reach in front of and behind the entity, half width of the texture and of the head's glow. */
    private static final float BOLT_FRONT = 0.5f;
    private static final float BOLT_BACK = 1.4f;
    private static final float BOLT_HALF_WIDTH = 0.155f;
    private static final float BOLT_GLOW = 0.15f;
    /** Size of the hot center relative to the glow. */
    private static final float BOLT_GLOW_CORE = 0.42f;

    public GenericProjectileRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    /**
     * Whether the bullet is still hidden: every bullet until 0.35 into its second tick (Fabric port), advanced and gauss
     * rounds also until they have flown 2.5 blocks ({@code 2.5 / speed} ticks, Techguns 2
     * {@code RenderAdvancedBulletProjectile}; on its own that would show fast rounds sooner than the first rule).
     */
    static boolean hidden(GenericProjectile entity, float partialTick) {
        if (!(entity.tickCount >= 2 || (entity.tickCount == 1 && partialTick > 0.35f))) {
            return true;
        }
        GenericProjectile.Kind kind = entity.kind();
        return (kind == GenericProjectile.Kind.ADVANCED || kind == GenericProjectile.Kind.GAUSS)
                && entity.tickCount + partialTick <= 2.5f / Math.max(entity.speed(), 0.01f);
    }

    @Override
    public ResourceLocation getTextureLocation(GenericProjectile entity) {
        return switch (entity.kind()) {
            case BLASTER -> BLASTER_TEXTURE;
            case ADVANCED, GAUSS -> ADVANCED_TEXTURE;
            case STONE -> STONE_TEXTURE;
            default -> BULLET_TEXTURE;
        };
    }

    @Override
    protected void renderLate(GenericProjectile entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffers, int packedLight) {
        // FX projectiles are only their particle trail
        if (!entity.kind().visible) {
            return;
        }
        // hide the bullet for its first moments: it starts at the shooter's eyes, not at the muzzle
        if (hidden(entity, partialTick)) {
            return;
        }
        if (entity.kind() == GenericProjectile.Kind.STONE) {
            // textured ball instead of a tracer (Fabric RenderStoneBulletProjectile)
            ProjectileSprite.draw(poseStack, buffers.getBuffer(TGRenderTypes.projectileCutout(STONE_TEXTURE)), STONE_SIZE, packedLight);
            return;
        }
        if (entity.kind() == GenericProjectile.Kind.BLASTER) {
            renderBolt(entity, partialTick, poseStack, buffers);
            return;
        }
        float angleX = (float) new Random(entity.getId()).nextGaussian();

        poseStack.pushPose();
        TGMatrixOps.rotate(poseStack, Mth.lerp(partialTick, entity.yRotO, entity.getYRot()) - 90.0f, 0f, 1f, 0f);
        TGMatrixOps.rotate(poseStack, Mth.lerp(partialTick, entity.xRotO, entity.getXRot()), 0f, 0f, 1f);
        TGMatrixOps.rotate(poseStack, 360.0f * angleX, 1f, 0f, 0f);
        poseStack.scale(0.05625f, 0.05625f, 0.05625f);
        poseStack.translate(-4.0, 0.0, 0.0);

        VertexConsumer consumer = buffers.getBuffer(TGRenderTypes.projectileAdditive(getTextureLocation(entity)));
        int r = 255, g = 255, b = 255;
        if (entity.kind() == GenericProjectile.Kind.INCENDIARY) {
            g = 170;
            b = 80;
        }
        for (int i = 0; i < 4; i++) {
            TGMatrixOps.rotate(poseStack, 45.0f, 1f, 0f, 0f);
            Matrix4f mat = poseStack.last().pose();
            quad(consumer, mat, r, g, b);
        }
        poseStack.popPose();
    }

    /**
     * Blaster bolt (Techguns 3; Techguns 2 drew a piece of the laser beam texture on the tracer quads, which ended in hard
     * edges): four crossed quads along the flight direction like the tracers, so it has volume when seen from behind
     * through a scope, and a camera-facing glow at its head.
     */
    private static void renderBolt(GenericProjectile entity, float partialTick, PoseStack poseStack, MultiBufferSource buffers) {
        poseStack.pushPose();
        TGMatrixOps.rotate(poseStack, Mth.lerp(partialTick, entity.yRotO, entity.getYRot()) - 90.0f, 0f, 1f, 0f);
        TGMatrixOps.rotate(poseStack, Mth.lerp(partialTick, entity.xRotO, entity.getXRot()), 0f, 0f, 1f);
        Matrix4f mat = poseStack.last().pose();
        // alpha blended, so the bolt stays red in front of a bright sky
        VertexConsumer bolt = buffers.getBuffer(TGRenderTypes.fxAlpha(BLASTER_TEXTURE));
        for (int i = 0; i < 4; i++) {
            float angle = i * Mth.PI / 4f;
            float y = Mth.cos(angle) * BOLT_HALF_WIDTH;
            float z = Mth.sin(angle) * BOLT_HALF_WIDTH;
            boltVertex(bolt, mat, -BOLT_BACK, -y, -z, 0f, 0f);
            boltVertex(bolt, mat, BOLT_FRONT, -y, -z, 1f, 0f);
            boltVertex(bolt, mat, BOLT_FRONT, y, z, 1f, 1f);
            boltVertex(bolt, mat, -BOLT_BACK, y, z, 0f, 1f);
        }
        poseStack.popPose();

        Vector3f head = new Vector3f(BOLT_FRONT * 0.5f, 0f, 0f)
                .rotateZ(Mth.lerp(partialTick, entity.xRotO, entity.getXRot()) * Mth.DEG_TO_RAD)
                .rotateY((Mth.lerp(partialTick, entity.yRotO, entity.getYRot()) - 90.0f) * Mth.DEG_TO_RAD);
        poseStack.pushPose();
        poseStack.translate(head.x, head.y, head.z);
        poseStack.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
        poseStack.scale(BOLT_GLOW / HALF_LENGTH, BOLT_GLOW / HALF_WIDTH, 1f);
        VertexConsumer glow = buffers.getBuffer(TGRenderTypes.fxAdditive(GLOW_TEXTURE));
        quad(glow, poseStack.last().pose(), 255, 45, 25);
        // hot center, rounds off the star shape the crossed quads have from behind
        poseStack.scale(BOLT_GLOW_CORE, BOLT_GLOW_CORE, 1f);
        quad(glow, poseStack.last().pose(), 255, 215, 180);
        poseStack.popPose();
    }

    private static void boltVertex(VertexConsumer c, Matrix4f mat, float x, float y, float z, float u, float v) {
        c.addVertex(mat, x, y, z).setColor(255, 255, 255, 255).setUv(u, v).setLight(FULL_BRIGHT);
    }

    /** POSITION_COLOR_TEX_LIGHTMAP quad; the render type does not cull. */
    private static void quad(VertexConsumer c, Matrix4f mat, int r, int g, int b) {
        float[][] v = {
                {-HALF_LENGTH, -HALF_WIDTH, 0f, 0f, 0f},
                {HALF_LENGTH, -HALF_WIDTH, 0f, 1f, 0f},
                {HALF_LENGTH, HALF_WIDTH, 0f, 1f, 1f},
                {-HALF_LENGTH, HALF_WIDTH, 0f, 0f, 1f},
        };
        for (int i = 0; i < 4; i++) {
            float[] p = v[i];
            c.addVertex(mat, p[0], p[1], p[2]).setColor(r, g, b, 255).setUv(p[3], p[4])
                    .setLight(FULL_BRIGHT);
        }
    }
}
