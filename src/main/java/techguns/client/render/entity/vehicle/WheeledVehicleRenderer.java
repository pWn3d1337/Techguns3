package techguns.client.render.entity.vehicle;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;
import techguns.vehicle.WheeledVehicleEntity;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Renders a wheeled vehicle's GeckoLib model, rocking like a boat when hit. */
// MIGRATION(26.x): GeckoLib 5 / entity render states replace GeoEntityRenderer#applyRotations on the entity.
public class WheeledVehicleRenderer<T extends WheeledVehicleEntity> extends GeoEntityRenderer<T> {
    public WheeledVehicleRenderer(EntityRendererProvider.Context context, WheeledVehicleModel<T> model, float shadowRadius) {
        super(context, model);
        this.shadowRadius = shadowRadius;
    }

    /** GeckoLib passes yaw 0 for entities that aren't living: use the vehicle's own facing. */
    @Override
    protected void applyRotations(T vehicle, PoseStack poseStack, float ageInTicks, float rotationYaw, float partialTick, float nativeScale) {
        float yaw = Mth.rotLerp(partialTick, vehicle.yRotO, vehicle.getYRot());
        super.applyRotations(vehicle, poseStack, ageInTicks, yaw, partialTick, nativeScale);
        float hurt = vehicle.getHurtTime() - partialTick;
        if (hurt > 0.0f) {
            // Boat renderer rock, smaller: the vehicle is heavy
            poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.sin(hurt) * hurt / 10.0f * 3.0f * vehicle.getHurtDir()));
        }
    }
}
