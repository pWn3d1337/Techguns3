package techguns.client.render.entity.vehicle;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import techguns.vehicle.WheeledVehicleEntity;

/**
 * GeckoLib model of a wheeled vehicle ({@code geo/entity/<name>.geo.json}, {@code textures/entity/<name>.png}). Bones
 * driven from the vehicle state each frame: {@code wheel_*} roll (X), {@code steer_fl} / {@code steer_fr} turn the front
 * wheels (Y), {@code steering_wheel} turns with them; missing bones are skipped.
 */
public class WheeledVehicleModel<T extends WheeledVehicleEntity> extends DefaultedEntityGeoModel<T> {
    private static final String[] WHEELS = {"wheel_fl", "wheel_fr", "wheel_rl", "wheel_rr"};
    private static final String[] STEERS = {"steer_fl", "steer_fr"};
    /** Steering wheel turns per wheel angle (a car's steering ratio, shortened). */
    private static final float STEERING_WHEEL_RATIO = 4.0f;

    public WheeledVehicleModel(ResourceLocation assetSubpath) {
        super(assetSubpath);
    }

    /** Translucent, so the glass shows through (windshields); opaque texels draw as with cutout. */
    @Override
    public RenderType getRenderType(T vehicle, ResourceLocation texture) {
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public void setCustomAnimations(T vehicle, long instanceId, AnimationState<T> state) {
        float partialTick = state.getPartialTick();
        // model front is -Z: rolling forward turns the wheel top toward -Z, a negative X rotation in GeckoLib
        float spin = -vehicle.getWheelSpin(partialTick);
        float steer = vehicle.getVisualSteer(partialTick) * Mth.DEG_TO_RAD;
        for (String name : WHEELS) {
            var bone = getAnimationProcessor().getBone(name);
            if (bone != null) {
                bone.setRotX(spin);
            }
        }
        for (String name : STEERS) {
            var bone = getAnimationProcessor().getBone(name);
            if (bone != null) {
                bone.setRotY(steer);
            }
        }
        var wheel = getAnimationProcessor().getBone("steering_wheel");
        if (wheel != null) {
            wheel.setRotZ(steer * STEERING_WHEEL_RATIO);
        }
    }
}
