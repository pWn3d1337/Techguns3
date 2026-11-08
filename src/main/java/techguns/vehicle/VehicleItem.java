package techguns.vehicle;

import java.util.function.Supplier;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;

/**
 * Places its vehicle on the used block face, facing the way the player looks. Fails where the vehicle doesn't fit.
 */
public class VehicleItem extends Item {
    private final Supplier<? extends EntityType<? extends WheeledVehicleEntity>> type;

    public VehicleItem(Supplier<? extends EntityType<? extends WheeledVehicleEntity>> type, Properties properties) {
        super(properties.stacksTo(1));
        this.type = type;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        WheeledVehicleEntity vehicle = type.get().create(level);
        if (vehicle == null) {
            return InteractionResult.FAIL;
        }
        // on top of the clicked block's shape (slabs, the vehicle bay pads), else next to the clicked face
        double floor = level.getBlockState(pos).getCollisionShape(level, pos).max(Direction.Axis.Y);
        BlockPos at = context.getClickedFace() == Direction.UP ? pos : pos.relative(context.getClickedFace());
        double y = at.equals(pos) ? pos.getY() + Math.max(0.0, floor) : at.getY();
        float yaw = player != null ? player.getYRot() : 0.0f;
        vehicle.moveTo(at.getX() + 0.5, y, at.getZ() + 0.5, yaw, 0.0f);
        if (!level.noCollision(vehicle, vehicle.getBoundingBox())) {
            return InteractionResult.FAIL;
        }
        if (level instanceof ServerLevel serverLevel) {
            EntityType.<WheeledVehicleEntity>createDefaultStackConfig(serverLevel, context.getItemInHand(), player).accept(vehicle);
            serverLevel.addFreshEntity(vehicle);
            level.gameEvent(player, GameEvent.ENTITY_PLACE, vehicle.position());
            ItemStack stack = context.getItemInHand();
            if (player == null || !player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
