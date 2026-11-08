package techguns.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import techguns.Techguns;
import techguns.core.vehicle.CarPhysics;
import techguns.core.vehicle.CarStats;
import techguns.registry.TGEntities;
import techguns.registry.TGItems;
import techguns.vehicle.JeepEntity;
import techguns.vehicle.WheeledVehicleEntity;

/** Vehicles: car physics, the jeep rolling out without a driver, climbing stairs but not blocks, seats, damage. */
@GameTestHolder(Techguns.MODID)
@PrefixGameTestTemplate(false)
public class TGVehicleTests {
    private static final String ARENA = "empty_32x12x32";
    private static final String SMALL = "empty_8x4x8";
    private static final CarStats STATS = JeepEntity.STATS;
    /** Jeep start (relative), facing +X (yaw -90); stone floor at y 1. */
    private static final Vec3 START = new Vec3(8.5, 2.0, 8.5);
    private static final float EAST = -90.0f;

    @GameTest(template = SMALL)
    public static void carPhysics(GameTestHelper helper) {
        float speed = 0.0f;
        int ticks = 0;
        while (speed < STATS.maxSpeed() && ticks < 1000) {
            speed = CarPhysics.speed(STATS, speed, 1.0f, true);
            ticks++;
        }
        helper.assertTrue(speed == STATS.maxSpeed() && ticks > 20, "Accelerates over time to top speed, took " + ticks + " ticks");
        helper.assertTrue(CarPhysics.speed(STATS, speed, 1.0f, true) == STATS.maxSpeed(), "Never faster than top speed");
        float braked = CarPhysics.speed(STATS, speed, -1.0f, true);
        float coasted = CarPhysics.speed(STATS, speed, 0.0f, true);
        helper.assertTrue(braked < coasted && coasted < speed, "Braking slows more than rolling out");
        helper.assertTrue(CarPhysics.speed(STATS, 0.01f, -1.0f, true) == 0.0f, "Braking stops at standstill instead of reversing at once");
        float reverse = 0.0f;
        for (int i = 0; i < 200; i++) {
            reverse = CarPhysics.speed(STATS, reverse, -1.0f, true);
        }
        helper.assertTrue(reverse == -STATS.maxReverseSpeed(), "Reverse is limited to " + STATS.maxReverseSpeed());
        helper.assertTrue(CarPhysics.speed(STATS, 0.3f, 1.0f, false) < 0.3f, "No acceleration in the air");
        helper.assertTrue(CarPhysics.speed(STATS, 0.0f, 0.0f, true) == 0.0f, "Standing stays standing");
        helper.assertTrue(CarPhysics.yawDelta(STATS, 0.0f, STATS.maxSteerAngle()) == 0.0f, "A standing car can't turn");
        float left = CarPhysics.yawDelta(STATS, 0.3f, 20.0f);
        helper.assertTrue(left < 0.0f, "Steering left lowers the yaw while driving forward");
        helper.assertTrue(CarPhysics.yawDelta(STATS, -0.1f, 20.0f) > 0.0f, "Reversing turns the other way");
        helper.assertTrue(CarPhysics.maxSteerAngle(STATS, STATS.maxSpeed()) < CarPhysics.maxSteerAngle(STATS, 0.0f), "Less steering when fast");
        float angle = CarPhysics.steer(STATS, 0.0f, 1.0f, 0.0f);
        helper.assertTrue(angle == STATS.steerRate(), "Wheels turn gradually toward the input");
        helper.succeed();
    }

    private static void floor(GameTestHelper helper, int x0, int x1, int z0, int z1) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
    }

    private static JeepEntity spawnJeep(GameTestHelper helper, Vec3 relative, float yaw) {
        JeepEntity jeep = TGEntities.JEEP.get().create(helper.getLevel());
        Vec3 pos = helper.absoluteVec(relative);
        jeep.moveTo(pos.x, pos.y, pos.z, yaw, 0.0f);
        helper.getLevel().addFreshEntity(jeep);
        return jeep;
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void jeepRollsOutWithoutDriver(GameTestHelper helper) {
        floor(helper, 4, 28, 4, 13);
        JeepEntity jeep = spawnJeep(helper, START, EAST);
        jeep.setSpeed(0.3f);
        Vec3 start = jeep.position();
        helper.runAtTickTime(120, () -> {
            helper.assertTrue(jeep.getSpeed() == 0.0f, "Without a driver the jeep stops: " + jeep.getSpeed());
            double moved = jeep.getX() - start.x;
            helper.assertTrue(moved > 3.0 && Math.abs(jeep.getZ() - start.z) < 1.0e-6, "Rolled straight ahead, " + moved + " blocks");
            helper.assertTrue(Math.abs(jeep.getY() - start.y) < 1.0e-6 && jeep.onGround(), "Stays on the ground (no jumping)");
            Vec3 stopped = jeep.position();
            helper.runAfterDelay(20, () -> {
                helper.assertTrue(jeep.position().equals(stopped), "Stands still without a driver");
                helper.succeed();
            });
        });
    }

    /** Stairs across the path (rising toward +X), then a raised floor: the jeep climbs onto it. */
    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void jeepClimbsStairs(GameTestHelper helper) {
        floor(helper, 4, 28, 4, 13);
        for (int z = 5; z <= 12; z++) {
            helper.setBlock(new BlockPos(13, 2, z), Blocks.STONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
            for (int x = 14; x <= 26; x++) {
                helper.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
            }
        }
        JeepEntity jeep = spawnJeep(helper, START, EAST);
        jeep.setSpeed(0.4f);
        double top = helper.absoluteVec(new Vec3(0, 3, 0)).y;
        helper.runAtTickTime(100, () -> {
            helper.assertTrue(Math.abs(jeep.getY() - top) < 1.0e-6, "Climbed the stairs onto the raised floor: y " + jeep.getY() + ", expected " + top);
            helper.assertTrue(jeep.getX() > helper.absoluteVec(new Vec3(15, 0, 0)).x, "Drove on past the stairs");
            helper.succeed();
        });
    }

    /** A full block across the path stops the jeep; it doesn't step up 1 block. */
    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void jeepStopsAtFullBlock(GameTestHelper helper) {
        floor(helper, 4, 28, 4, 13);
        for (int z = 5; z <= 12; z++) {
            helper.setBlock(new BlockPos(13, 2, z), Blocks.STONE);
        }
        JeepEntity jeep = spawnJeep(helper, START, EAST);
        jeep.setSpeed(0.4f);
        double ground = helper.absoluteVec(START).y;
        double wall = helper.absoluteVec(new Vec3(13, 0, 0)).x;
        helper.runAtTickTime(100, () -> {
            helper.assertTrue(Math.abs(jeep.getY() - ground) < 1.0e-6, "Did not climb the block: y " + jeep.getY());
            helper.assertTrue(Math.abs(jeep.getX() + jeep.getBbWidth() / 2 - wall) < 1.0e-3, "Stopped at the block: front at "
                    + (jeep.getX() + jeep.getBbWidth() / 2) + ", block at " + wall);
            helper.assertTrue(jeep.getSpeed() == 0.0f, "No speed left against the block");
            helper.succeed();
        });
    }

    @GameTest(template = SMALL)
    public static void jeepSeats(GameTestHelper helper) {
        floor(helper, 0, 7, 0, 7);
        JeepEntity jeep = spawnJeep(helper, new Vec3(4, 2, 4), EAST);
        Player driver = helper.makeMockPlayer(GameType.SURVIVAL);
        Player passenger = helper.makeMockPlayer(GameType.SURVIVAL);
        Player third = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.assertTrue(driver.startRiding(jeep) && passenger.startRiding(jeep), "Two players get in");
        helper.assertFalse(third.startRiding(jeep), "There are only two seats");
        helper.assertTrue(jeep.getControllingPassenger() == driver, "The first player drives");
        // facing east, the driver's (left) seat is to the north
        Vec3 driverSeat = jeep.getPassengerRidingPosition(driver);
        Vec3 passengerSeat = jeep.getPassengerRidingPosition(passenger);
        helper.assertTrue(driverSeat.z < jeep.getZ() && passengerSeat.z > jeep.getZ(), "Driver sits left, passenger right");
        helper.assertTrue(driverSeat.x < jeep.getX(), "Seats are behind the middle");
        helper.succeed();
    }

    @GameTest(template = SMALL)
    public static void jeepBreaksAndDrops(GameTestHelper helper) {
        floor(helper, 0, 7, 0, 7);
        WheeledVehicleEntity jeep = spawnJeep(helper, new Vec3(4, 2, 4), EAST);
        jeep.hurt(helper.getLevel().damageSources().generic(), JeepEntity.MAX_HEALTH - 1.0f);
        helper.assertTrue(jeep.isAlive(), "The jeep takes " + (JeepEntity.MAX_HEALTH - 1.0f) + " damage");
        jeep.hurt(helper.getLevel().damageSources().generic(), 2.0f);
        helper.assertFalse(jeep.isAlive(), "More breaks it");
        helper.assertItemEntityPresent(TGItems.JEEP.get(), new BlockPos(4, 2, 4), 3.0);
        helper.succeed();
    }
}
