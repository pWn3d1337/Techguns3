package techguns.core.vehicle;

/**
 * Driving values of a wheeled vehicle. Speeds in blocks per tick, accelerations in blocks per tick per tick, lengths in
 * blocks, angles in degrees.
 *
 * @param maxSpeed            top speed forward
 * @param maxReverseSpeed     top speed backward (positive)
 * @param acceleration        speed gained per tick at full throttle
 * @param braking             speed lost per tick when throttling against the motion
 * @param rollingFriction     speed lost per tick without throttle on the ground
 * @param airDrag             factor the speed keeps per tick in the air (no control there)
 * @param wheelbase           distance between front and rear axle; with the steering angle it sets the turn radius
 * @param maxSteerAngle       front wheel angle at full steering, standing or slow
 * @param highSpeedSteerScale share of {@code maxSteerAngle} left at top speed (less steering when fast)
 * @param steerRate           how fast the front wheels turn toward the input, degrees per tick
 */
public record CarStats(float maxSpeed, float maxReverseSpeed, float acceleration, float braking, float rollingFriction, float airDrag,
                       float wheelbase, float maxSteerAngle, float highSpeedSteerScale, float steerRate) {
}
