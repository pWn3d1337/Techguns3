package techguns.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import techguns.Techguns;
import techguns.machine.TGMachineBlock;
import techguns.multiblock.MultiblockPart;
import techguns.multiblock.MultiblockPartBlock;
import techguns.multiblock.MultiblockPartBlockEntity;
import techguns.multiblock.PlatformSchematic;
import techguns.registry.TGBlocks;
import techguns.vehicle.VehicleBayBlockEntity;
import techguns.vehicle.VehicleBayMenu;

/** Vehicle Bay: the 3x3 pad platform forms behind its controller, pads stay flat, the menu opens. */
@GameTestHolder(Techguns.MODID)
@PrefixGameTestTemplate(false)
public class TGVehicleBayTests {
    private static final String ARENA = "empty_8x4x8";
    /** Controller; formed from its north side, the platform lies south of it (z 2..4, x 3..5). */
    private static final BlockPos CONTROLLER = new BlockPos(4, 1, 1);
    private static final Direction SIDE = Direction.NORTH;

    private static List<BlockPos> pads() {
        return VehicleBayBlockEntity.SCHEMATIC.positions(CONTROLLER, SIDE);
    }

    private static VehicleBayBlockEntity build(GameTestHelper helper, boolean skipOne) {
        helper.setBlock(CONTROLLER, TGBlocks.VEHICLE_BAY_CONTROLLER.get());
        List<BlockPos> pads = pads();
        for (int i = skipOne ? 1 : 0; i < pads.size(); i++) {
            helper.setBlock(pads.get(i), TGBlocks.VEHICLE_BAY_PAD.get());
        }
        return (VehicleBayBlockEntity) helper.getBlockEntity(CONTROLLER);
    }

    private static Player player(GameTestHelper helper) {
        return helper.makeMockPlayer(GameType.SURVIVAL);
    }

    @GameTest(template = ARENA)
    public static void platformPositions(GameTestHelper helper) {
        List<BlockPos> pads = pads();
        helper.assertTrue(pads.size() == 9, "A 3x3 bay has nine pads");
        for (BlockPos pos : pads) {
            helper.assertTrue(pos.getY() == CONTROLLER.getY() && pos.getZ() >= 2 && pos.getZ() <= 4 && pos.getX() >= 3 && pos.getX() <= 5,
                    "Pad " + pos + " lies behind the controller, centered on it");
        }
        // larger and even-sized platforms work the same way
        PlatformSchematic large = new PlatformSchematic(TGBlocks.VEHICLE_BAY_PAD, 5, 7, MultiblockPart.Connector.NONE);
        List<BlockPos> largePads = large.positions(BlockPos.ZERO, Direction.SOUTH);
        helper.assertTrue(largePads.size() == 35 && largePads.stream().distinct().count() == 35, "5x7 platform has 35 distinct pads");
        helper.assertTrue(largePads.stream().allMatch(p -> p.getZ() <= -1 && p.getZ() >= -7 && Math.abs(p.getX()) <= 2),
                "5x7 platform lies behind and centered");
        PlatformSchematic even = new PlatformSchematic(TGBlocks.VEHICLE_BAY_PAD, 4, 4, MultiblockPart.Connector.NONE);
        helper.assertTrue(even.positions(BlockPos.ZERO, Direction.NORTH).stream().distinct().count() == 16, "4x4 platform has 16 pads");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void vehicleBayFormsAndUnforms(GameTestHelper helper) {
        VehicleBayBlockEntity bay = build(helper, false);
        helper.assertFalse(bay.tryForm(player(helper), Direction.UP), "The bay can't be formed from the top");
        helper.assertFalse(bay.tryForm(player(helper), Direction.SOUTH), "Nothing lies behind the south side");
        helper.assertTrue(bay.tryForm(player(helper), SIDE), "A complete bay should form");
        helper.assertTrue(bay.isFormed() && bay.getDirection() == SIDE, "Formed from the north side");
        helper.assertTrue(helper.getBlockState(CONTROLLER).getValue(MultiblockPartBlock.FORMED), "The controller shows as formed");
        helper.assertTrue(helper.getBlockState(CONTROLLER).getValue(TGMachineBlock.FACING) == SIDE, "The console faces the used side");
        for (BlockPos pos : pads()) {
            helper.assertTrue(helper.getBlockState(pos).getValue(MultiblockPartBlock.FORMED), "Pad " + pos + " is formed");
            MultiblockPartBlockEntity part = (MultiblockPartBlockEntity) helper.getBlockEntity(pos);
            helper.assertTrue(helper.absolutePos(CONTROLLER).equals(part.getMasterPos()), "Pad " + pos + " links the controller");
        }
        helper.setBlock(pads().get(4), Blocks.AIR);
        helper.assertFalse(bay.isFormed(), "Breaking a pad unforms the bay");
        helper.assertFalse(helper.getBlockState(pads().get(0)).getValue(MultiblockPartBlock.FORMED), "Pads are unformed again");
        helper.assertTrue(helper.getBlockState(CONTROLLER).getValue(TGMachineBlock.FACING) == SIDE, "The console keeps facing the used side");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void vehicleBayNeedsAllPads(GameTestHelper helper) {
        VehicleBayBlockEntity bay = build(helper, true);
        helper.assertFalse(bay.tryForm(player(helper), SIDE), "A missing pad stops forming");
        helper.assertFalse(helper.getBlockState(pads().get(1)).getValue(MultiblockPartBlock.FORMED), "Nothing is linked");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void padsAreFlat(GameTestHelper helper) {
        VehicleBayBlockEntity bay = build(helper, false);
        BlockPos pad = pads().get(0);
        for (boolean formed : new boolean[] {false, true}) {
            if (formed) {
                bay.tryForm(player(helper), SIDE);
            }
            var state = helper.getBlockState(pad);
            BlockPos abs = helper.absolutePos(pad);
            double collision = state.getCollisionShape(helper.getLevel(), abs, CollisionContext.empty()).max(Direction.Axis.Y);
            double outline = state.getShape(helper.getLevel(), abs, CollisionContext.empty()).max(Direction.Axis.Y);
            helper.assertTrue(collision == 6 / 16.0 && outline == 6 / 16.0, "Pad is 6 pixels high (formed " + formed + "): " + collision);
        }
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void vehicleBayMenuOpens(GameTestHelper helper) {
        VehicleBayBlockEntity bay = build(helper, false);
        Player player = player(helper);
        bay.tryForm(player, SIDE);
        VehicleBayMenu menu = (VehicleBayMenu) bay.createMenu(0, player.getInventory(), player);
        helper.assertTrue(menu != null && menu.machine() == bay && menu.slots.size() == 36, "The menu shows the player inventory");
        helper.succeed();
    }
}
