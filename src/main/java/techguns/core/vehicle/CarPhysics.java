package techguns.core.vehicle;

/**
 * Simplified car driving: one speed along the vehicle's facing (no drifting), acceleration and braking from the throttle,
 * rolling friction, and turning by the kinematic bicycle model (yaw rate = speed / wheelbase * tan(steering angle)), so
 * a standing car can't turn and reversing turns the other way. Pure math; the entity applies the results.
 */
public final class CarPhysics {
    /** Speeds below this count as standing (friction stops the car instead of wobbling around zero). */
    public static final float STANDING = 1.0e-3f;

    private CarPhysics() {
    }

    /**
     * The speed after one tick.
     *
     * @param speed    current speed, negative when reversing
     * @param throttle -1 (back) .. 1 (forward), 0 without input
     * @param onGround whether the wheels touch the ground; in the air the car only coasts
     */
    public static float speed(CarStats stats, float speed, float throttle, boolean onGround) {
        if (!onGround) {
            return speed * stats.airDrag();
        }
        if (throttle == 0.0f || speed != 0.0f && Math.signum(throttle) != Math.signum(speed)) {
            // no input, or input against the motion: friction or brakes toward standing, never past it
            float decel = throttle == 0.0f ? stats.rollingFriction() : stats.braking() * Math.abs(throttle);
            float slowed = Math.abs(speed) - decel;
            return slowed <= STANDING ? 0.0f : Math.copySign(slowed, speed);
        }
        float next = speed + stats.acceleration() * throttle;
        return Math.max(-stats.maxReverseSpeed(), Math.min(stats.maxSpeed(), next));
    }

    /**
     * The front wheel angle after one tick: turns toward the steering input at {@code steerRate}; less angle is allowed
     * the faster the car goes.
     *
     * @param angle current angle, positive to the left
     * @param input -1 (right) .. 1 (left), 0 straightens the wheels
     */
    public static float steer(CarStats stats, float angle, float input, float speed) {
        float target = input * maxSteerAngle(stats, speed);
        float step = stats.steerRate();
        return angle < target ? Math.min(target, angle + step) : Math.max(target, angle - step);
    }

    /** Largest wheel angle at {@code speed}: {@code maxSteerAngle} standing, down to its high speed share at top speed. */
    public static float maxSteerAngle(CarStats stats, float speed) {
        float fraction = Math.min(1.0f, Math.abs(speed) / stats.maxSpeed());
        return stats.maxSteerAngle() * (1.0f - (1.0f - stats.highSpeedSteerScale()) * fraction);
    }

    /**
     * Change of the facing in one tick, in Minecraft yaw degrees (yaw grows clockwise seen from above, so a left turn
     * lowers it).
     */
    public static float yawDelta(CarStats stats, float speed, float angle) {
        double rate = speed / stats.wheelbase() * Math.tan(Math.toRadians(angle));
        return (float) -Math.toDegrees(rate);
    }
}
