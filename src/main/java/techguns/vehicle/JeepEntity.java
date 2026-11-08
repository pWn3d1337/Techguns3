package techguns.vehicle;

import java.util.List;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import techguns.core.vehicle.CarStats;
import techguns.registry.TGItems;

/**
 * Jeep: an open two-seat off-road car, about 2 blocks wide and 3 long (the hitbox is the 2 x 2 square under its
 * middle). Driver left, passenger right.
 */
public class JeepEntity extends WheeledVehicleEntity {
    /**
     * Top speed 0.6 blocks/tick (12 blocks/s) after about 3 s, 0.2 back; turn radius about 4 blocks slow, 9 at top
     * speed.
     */
    public static final CarStats STATS = new CarStats(0.6f, 0.2f, 0.01f, 0.03f, 0.008f, 0.99f, 1.875f, 32.0f, 0.35f, 4.0f);
    public static final float MAX_HEALTH = 60.0f;
    private static final List<Seat> SEATS = List.of(new Seat(0.4, 0.45, -0.35), new Seat(-0.4, 0.45, -0.35));

    public JeepEntity(EntityType<? extends JeepEntity> type, Level level) {
        super(type, level);
    }

    @Override
    public CarStats stats() {
        return STATS;
    }

    @Override
    public List<Seat> seats() {
        return SEATS;
    }

    @Override
    public float maxHealth() {
        return MAX_HEALTH;
    }

    @Override
    public float wheelRadius() {
        return 6.0f / 16.0f;
    }

    @Override
    protected Item getDropItem() {
        return TGItems.JEEP.get();
    }
}
