package techguns.vehicle;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;
import techguns.core.vehicle.CarPhysics;
import techguns.core.vehicle.CarStats;

/**
 * A rideable car-like vehicle. The first passenger drives with the movement keys (forward/back throttle, strafe keys
 * steer); without a driver it has no control and only rolls out. Like boats, the driving player's client moves the
 * vehicle and the server checks the moves (vanilla vehicle move packets); without a driver the server moves it. No
 * jumping: it climbs at most {@link #STEP_HEIGHT} (slabs and stairs, not full blocks). Damage adds up to
 * {@link #maxHealth()}, then it breaks and drops its item.
 */
// MIGRATION(26.x): VehicleEntity/Entity riding API (lerpTo, positionRider, getPassengerAttachmentPoint, hurt) changes in 1.21.2+.
public abstract class WheeledVehicleEntity extends VehicleEntity implements GeoEntity {
    /** Highest step the wheels climb: slabs and stair steps, not full blocks. */
    public static final float STEP_HEIGHT = 0.6f;
    private static final double GRAVITY = 0.04;
    private static final float WATER_DRAG = 0.85f;
    private static final float MAX_RIDER_TURN = 120.0f;
    private static final EntityDataAccessor<Float> DATA_STEER = SynchedEntityData.defineId(WheeledVehicleEntity.class,
            EntityDataSerializers.FLOAT);

    /** A seat, relative to the vehicle position and facing, in blocks. */
    public record Seat(double left, double up, double forward) {
    }

    /** Forward speed in blocks per tick; measured from the movement where another side drives. */
    private float speed;
    /** Front wheel angle in degrees, positive left. */
    private float steer;
    /** Yaw change of the last tick, applied to the passengers. */
    private float deltaRotation;
    /**
     * Position at the end of the last tick. Not {@code xo}/{@code zo}: the server applies the driver's move packets
     * before it stores those, so they would show no movement.
     */
    private double lastX = Double.NaN;
    private double lastZ;

    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;
    private float lerpYRot;
    private float lerpXRot;

    /** Client visuals: wheel roll angle (radians) and front wheel angle (degrees), with the previous tick's values. */
    private float wheelSpin;
    private float wheelSpinO;
    private float visualSteer;
    private float visualSteerO;

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    protected WheeledVehicleEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.blocksBuilding = true;
    }

    public abstract CarStats stats();

    /** The seats; the first one is the driver's. */
    public abstract List<Seat> seats();

    /** Damage the vehicle takes before it breaks. */
    public abstract float maxHealth();

    /** Wheel radius in blocks, for the rolling animation. */
    public abstract float wheelRadius();

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_STEER, 0.0f);
    }

    @Override
    public float maxUpStep() {
        return STEP_HEIGHT;
    }

    // --- driving ---

    @Override
    public void tick() {
        if (getHurtTime() > 0) {
            setHurtTime(getHurtTime() - 1);
        }
        super.tick();
        tickLerp();
        float throttle = 0.0f;
        float steerInput = 0.0f;
        if (getControllingPassenger() instanceof Player driver) {
            // the riding player's movement input (set on the driving client, sent to the server by vanilla)
            throttle = Math.signum(driver.zza);
            steerInput = Math.signum(driver.xxa);
        }
        if (isControlledByLocalInstance()) {
            steer = CarPhysics.steer(stats(), steer, steerInput, speed);
            drive(throttle);
        } else {
            // clamped: a teleport is no speed
            speed = Mth.clamp(movedForward(), -stats().maxReverseSpeed(), stats().maxSpeed());
            steer = CarPhysics.steer(stats(), steer, steerInput, speed);
        }
        if (!level().isClientSide) {
            entityData.set(DATA_STEER, steer);
        }
        deltaRotation = Mth.wrapDegrees(getYRot() - yRotO);
        if (level().isClientSide) {
            wheelSpinO = wheelSpin;
            wheelSpin += movedForward() / wheelRadius();
            visualSteerO = visualSteer;
            visualSteer = isControlledByLocalInstance() ? steer : entityData.get(DATA_STEER);
        }
        lastX = getX();
        lastZ = getZ();
    }

    /** One tick of driving on the side that moves the vehicle. */
    private void drive(float throttle) {
        CarStats stats = stats();
        boolean onGround = onGround();
        speed = CarPhysics.speed(stats, speed, throttle, onGround);
        if (isInWater()) {
            speed *= WATER_DRAG;
        }
        if (onGround && speed != 0.0f) {
            setYRot(getYRot() + CarPhysics.yawDelta(stats, speed, steer));
        }
        Vec3 forward = forward();
        double vy = onGround ? -GRAVITY : (getDeltaMovement().y - GRAVITY) * 0.98;
        setDeltaMovement(forward.x * speed, vy, forward.z * speed);
        move(MoverType.SELF, getDeltaMovement());
        if (horizontalCollision) {
            // blocked: keep only the speed that still moved the vehicle (sliding along a wall), never gain any
            float moved = movedForward();
            speed = Math.signum(moved) == Math.signum(speed) ? Math.copySign(Math.min(Math.abs(moved), Math.abs(speed)), speed) : 0.0f;
        }
        if (onGround()) {
            setDeltaMovement(getDeltaMovement().multiply(1.0, 0.0, 1.0));
        }
    }

    /** Unit vector of the facing (Minecraft yaw 0 faces +Z). */
    public Vec3 forward() {
        float yaw = getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
    }

    /** Distance moved along the facing since the last tick. */
    private float movedForward() {
        if (Double.isNaN(lastX)) {
            return 0.0f;
        }
        Vec3 forward = forward();
        return (float) ((getX() - lastX) * forward.x + (getZ() - lastZ) * forward.z);
    }

    public float getSpeed() {
        return speed;
    }

    /** Sets the speed, e.g. for tests; the vehicle rolls out from it without a driver. */
    public void setSpeed(float speed) {
        this.speed = speed;
    }

    public float getSteer() {
        return steer;
    }

    // --- remote position interpolation (as boats) ---

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        lerpX = x;
        lerpY = y;
        lerpZ = z;
        lerpYRot = yRot;
        lerpXRot = xRot;
        lerpSteps = Math.max(1, steps);
    }

    private void tickLerp() {
        if (isControlledByLocalInstance()) {
            lerpSteps = 0;
            syncPacketPositionCodec(getX(), getY(), getZ());
        }
        if (lerpSteps > 0) {
            lerpPositionAndRotationStep(lerpSteps, lerpX, lerpY, lerpZ, lerpYRot, lerpXRot);
            lerpSteps--;
        }
    }

    @Override
    public double lerpTargetX() {
        return lerpSteps > 0 ? lerpX : getX();
    }

    @Override
    public double lerpTargetY() {
        return lerpSteps > 0 ? lerpY : getY();
    }

    @Override
    public double lerpTargetZ() {
        return lerpSteps > 0 ? lerpZ : getZ();
    }

    @Override
    public float lerpTargetXRot() {
        return lerpSteps > 0 ? lerpXRot : getXRot();
    }

    @Override
    public float lerpTargetYRot() {
        return lerpSteps > 0 ? lerpYRot : getYRot();
    }

    // --- passengers ---

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (player.isSecondaryUseActive() || !canAddPassenger(player)) {
            return InteractionResult.PASS;
        }
        if (!level().isClientSide) {
            return player.startRiding(this) ? InteractionResult.CONSUME : InteractionResult.PASS;
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengers().size() < seats().size();
    }

    /** Only a player drives; anything else in the first seat is just carried. */
    @Nullable
    @Override
    public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof Player player ? player : null;
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float partialTick) {
        List<Seat> seats = seats();
        int index = Mth.clamp(getPassengers().indexOf(passenger), 0, seats.size() - 1);
        Seat seat = seats.get(index);
        // local x = left, z = forward; yRot(-yaw) turns it to the world (yaw 0 faces +Z, its left is +X)
        return new Vec3(seat.left(), seat.up(), seat.forward()).yRot(-getYRot() * Mth.DEG_TO_RAD);
    }

    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction callback) {
        super.positionRider(passenger, callback);
        passenger.setYRot(passenger.getYRot() + deltaRotation);
        passenger.setYHeadRot(passenger.getYHeadRot() + deltaRotation);
        clampRotation(passenger);
    }

    @Override
    public void onPassengerTurned(Entity passenger) {
        clampRotation(passenger);
    }

    /** Passengers look at most {@link #MAX_RIDER_TURN} degrees away from the facing (Boat#clampRotation). */
    private void clampRotation(Entity passenger) {
        passenger.setYBodyRot(getYRot());
        float relative = Mth.wrapDegrees(passenger.getYRot() - getYRot());
        float clamped = Mth.clamp(relative, -MAX_RIDER_TURN, MAX_RIDER_TURN);
        passenger.yRotO += clamped - relative;
        passenger.setYRot(passenger.getYRot() + clamped - relative);
        passenger.setYHeadRot(passenger.getYRot());
    }

    /** Next to the vehicle on the side the passenger looks to (Boat#getDismountLocationForPassenger), else on top. */
    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        Vec3 escape = getCollisionHorizontalEscapeVector(getBbWidth() * Mth.SQRT_OF_TWO, passenger.getBbWidth(), passenger.getYRot());
        double x = getX() + escape.x;
        double z = getZ() + escape.z;
        BlockPos pos = BlockPos.containing(x, getBoundingBox().maxY, z);
        List<Vec3> candidates = new ArrayList<>();
        for (BlockPos floor : List.of(pos, pos.below())) {
            double height = level().getBlockFloorHeight(floor);
            if (DismountHelper.isBlockFloorValid(height)) {
                candidates.add(new Vec3(x, floor.getY() + height, z));
            }
        }
        for (Pose pose : passenger.getDismountPoses()) {
            for (Vec3 candidate : candidates) {
                if (DismountHelper.canDismountTo(level(), candidate, passenger, pose)) {
                    passenger.setPose(pose);
                    return candidate;
                }
            }
        }
        return super.getDismountLocationForPassenger(passenger);
    }

    // --- collision, damage ---

    @Override
    public boolean canCollideWith(Entity entity) {
        return Boat.canVehicleCollide(this, entity);
    }

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    /** The model is longer than the square hitbox: widen the culling box so its ends don't vanish at the screen edge. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(1.0, 0.5, 1.0);
    }

    /**
     * Damage adds up to {@link #maxHealth()} without wearing off (VehicleEntity breaks after 4 hearts and counts it
     * tenfold); a creative player's punch removes the vehicle.
     */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved()) {
            return true;
        }
        if (isInvulnerableTo(source)) {
            return false;
        }
        setHurtDir(-getHurtDir());
        setHurtTime(10);
        markHurt();
        setDamage(getDamage() + amount);
        gameEvent(GameEvent.ENTITY_DAMAGE, source.getEntity());
        if (source.getEntity() instanceof Player player && player.getAbilities().instabuild && source.getDirectEntity() == player) {
            discard();
        } else if (getDamage() >= maxHealth()) {
            destroy(source);
        }
        return true;
    }

    @Override
    public ItemStack getPickResult() {
        return new ItemStack(getDropItem());
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putFloat("damage", getDamage());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        setDamage(tag.getFloat("damage"));
    }

    // --- client visuals (GeckoLib model) ---

    /** Wheel roll angle in radians at {@code partialTick}. */
    public float getWheelSpin(float partialTick) {
        return Mth.lerp(partialTick, wheelSpinO, wheelSpin);
    }

    /** Front wheel angle in degrees (positive left) at {@code partialTick}. */
    public float getVisualSteer(float partialTick) {
        return Mth.lerp(partialTick, visualSteerO, visualSteer);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // wheels and steering are set from the vehicle state by the model, no keyframe animations
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }
}
