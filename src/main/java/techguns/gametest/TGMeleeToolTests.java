package techguns.gametest;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import techguns.Techguns;
import techguns.entity.projectile.ChainsawProjectile;
import techguns.gun.GunAmmo;
import techguns.gun.GunData;
import techguns.gun.MeleeToolEvents;
import techguns.gun.MeleeToolItem;
import techguns.gun.ammo.AmmoType;
import techguns.registry.TGEntities;
import techguns.registry.TGGuns;

/**
 * Powered melee tools (Phase 3 batch 3f): fuel powers damage and mining, every hit and mined block uses fuel, mining
 * heads raise level and damage, the drill mines a plane.
 */
@GameTestHolder(Techguns.MODID)
@PrefixGameTestTemplate(false)
public class TGMeleeToolTests {
    private static final String ARENA = "empty_8x4x8";

    /** Mock player at the west end of the arena, looking east (towards +x). */
    private static Player player(GameTestHelper helper, GameType mode) {
        Player player = helper.makeMockPlayer(mode);
        Vec3 pos = helper.absoluteVec(new Vec3(0.5, 1, 4.5));
        player.moveTo(pos.x, pos.y, pos.z, -90.0f, 0.0f);
        player.setYHeadRot(-90.0f);
        return player;
    }

    private static ItemStack tool(MeleeToolItem tool, int loaded, int head) {
        ItemStack stack = new ItemStack(tool);
        GunData.setAmmo(stack, new GunAmmo(loaded, AmmoType.DEFAULT));
        tool.setHeadLevel(stack, head);
        return stack;
    }

    private static double attackDamage(ItemStack stack) {
        return stack.getItem().getDefaultAttributeModifiers(stack).modifiers().stream()
                .filter(entry -> entry.attribute().is(Attributes.ATTACK_DAMAGE))
                .mapToDouble(entry -> entry.modifier().amount()).sum();
    }

    @GameTest(template = ARENA)
    public static void fuelSetsDamage(GameTestHelper helper) {
        MeleeToolItem chainsaw = (MeleeToolItem) TGGuns.CHAINSAW.get();
        double unpowered = attackDamage(tool(chainsaw, 0, 0));
        double powered = attackDamage(tool(chainsaw, 10, 0));
        double carbon = attackDamage(tool(chainsaw, 10, 2));

        helper.assertTrue(unpowered == 2.0, "Unpowered chainsaw damage should be 2, was " + unpowered);
        helper.assertTrue(powered == 12.0, "Powered chainsaw damage should be 12, was " + powered);
        helper.assertTrue(carbon == 12.0, "Mining heads should not change melee damage (Techguns 2), was " + carbon);
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void poweredHitUsesFuel(GameTestHelper helper) {
        MeleeToolItem chainsaw = (MeleeToolItem) TGGuns.CHAINSAW.get();
        Zombie zombie = TGTestTargets.husk(helper, new BlockPos(3, 1, 4));
        ItemStack survival = tool(chainsaw, 10, 0);
        ItemStack creative = tool(chainsaw, 10, 0);

        chainsaw.hurtEnemy(survival, zombie, player(helper, GameType.SURVIVAL));
        chainsaw.hurtEnemy(creative, zombie, player(helper, GameType.CREATIVE));

        helper.assertTrue(GunData.loaded(survival) == 9, "A survival hit should use one round, loaded=" + GunData.loaded(survival));
        helper.assertTrue(GunData.loaded(creative) == 10, "A creative hit should use no fuel, loaded=" + GunData.loaded(creative));
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void miningLevelFollowsHead(GameTestHelper helper) {
        MeleeToolItem hammer = (MeleeToolItem) TGGuns.POWER_HAMMER.get();
        MeleeToolItem drill = (MeleeToolItem) TGGuns.MINING_DRILL.get();
        BlockState obsidian = Blocks.OBSIDIAN.defaultBlockState();
        BlockState stone = Blocks.STONE.defaultBlockState();

        helper.assertTrue(hammer.isCorrectToolForDrops(tool(hammer, 10, 0), Blocks.DIAMOND_ORE.defaultBlockState()),
                "Steel power hammer should mine diamond ore");
        helper.assertFalse(hammer.isCorrectToolForDrops(tool(hammer, 10, 0), obsidian), "Steel power hammer should not mine obsidian");
        helper.assertTrue(hammer.isCorrectToolForDrops(tool(hammer, 10, 2), obsidian), "Carbon power hammer should mine obsidian");
        helper.assertTrue(drill.isCorrectToolForDrops(tool(drill, 10, 0), obsidian), "Obsidian drill should mine obsidian");
        helper.assertTrue(drill.isCorrectToolForDrops(tool(drill, 0, 0), stone), "An unpowered drill still gets the drops, slowly (Techguns 2)");
        helper.assertTrue(drill.getDestroySpeed(tool(drill, 10, 0), stone) == 14.0f, "Powered drill should mine stone at speed 14");
        helper.assertTrue(drill.getDestroySpeed(tool(drill, 0, 0), stone) == 1.0f, "Unpowered drill should mine like a hand");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void minedBlockUsesFuel(GameTestHelper helper) {
        MeleeToolItem drill = (MeleeToolItem) TGGuns.MINING_DRILL.get();
        ItemStack stack = tool(drill, 10, 0);
        helper.setBlock(new BlockPos(2, 1, 4), Blocks.STONE);

        drill.mineBlock(stack, helper.getLevel(), Blocks.STONE.defaultBlockState(), helper.absolutePos(new BlockPos(2, 1, 4)),
                player(helper, GameType.SURVIVAL));

        helper.assertTrue(GunData.loaded(stack) == 9, "Mining a block should use one round, loaded=" + GunData.loaded(stack));
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void drillMinesPlaneUnlessSneaking(GameTestHelper helper) {
        MeleeToolItem drill = (MeleeToolItem) TGGuns.MINING_DRILL.get();
        Player player = player(helper, GameType.SURVIVAL);
        ItemStack stack = tool(drill, 10, 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        // 3x3 stone wall facing the player; the eye looks at its centre
        for (int y = 1; y <= 3; y++) {
            for (int z = 3; z <= 5; z++) {
                helper.setBlock(new BlockPos(2, y, z), Blocks.STONE);
            }
        }
        BlockPos center = helper.absolutePos(new BlockPos(2, 2, 4));

        List<BlockPos> plane = MeleeToolEvents.plane(helper.getLevel(), player, stack, center);
        player.setShiftKeyDown(true);
        List<BlockPos> sneaking = MeleeToolEvents.plane(helper.getLevel(), player, stack, center);

        helper.assertTrue(plane.size() == 8, "The drill should mine the 8 blocks around the target, got " + plane.size());
        helper.assertTrue(plane.stream().allMatch(pos -> pos.getX() == center.getX()), "The plane should face the player");
        helper.assertTrue(sneaking.isEmpty(), "Sneaking should mine a single block, got " + sneaking.size());
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void powerHammerChargeUsesAir(GameTestHelper helper) {
        MeleeToolItem hammer = (MeleeToolItem) TGGuns.POWER_HAMMER.get();
        Player player = player(helper, GameType.SURVIVAL);
        ItemStack stack = tool(hammer, 20, 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);

        hammer.releaseUsing(stack, helper.getLevel(), player, hammer.getUseDuration(stack, player) - 40);

        helper.assertTrue(GunData.loaded(stack) == 15, "A full power hammer charge should use 5 rounds, loaded=" + GunData.loaded(stack));
        helper.succeed();
    }

    // --- Techguns 2 behaviour through the real break path ---

    /** Survival player with a connection, at the west end looking east at (2, 2, 4). */
    private static ServerPlayer miner(GameTestHelper helper, ItemStack stack) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "miner"));
        player.setGameMode(GameType.SURVIVAL);
        Vec3 pos = helper.absoluteVec(new Vec3(0.5, 1, 4.5));
        player.moveTo(pos.x, pos.y, pos.z, -90.0f, 0.0f);
        player.setYHeadRot(-90.0f);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        return player;
    }

    private static final BlockPos CENTER = new BlockPos(2, 2, 4);

    private static void wall(GameTestHelper helper, Block block) {
        for (int y = 1; y <= 3; y++) {
            for (int z = 3; z <= 5; z++) {
                helper.setBlock(new BlockPos(2, y, z), block);
            }
        }
    }

    private static int wallLeft(GameTestHelper helper) {
        int left = 0;
        for (int y = 1; y <= 3; y++) {
            for (int z = 3; z <= 5; z++) {
                left += helper.getBlockState(new BlockPos(2, y, z)).isAir() ? 0 : 1;
            }
        }
        return left;
    }

    private static int dropped(GameTestHelper helper, Item item) {
        return helper.getEntities(EntityType.ITEM).stream().map(ItemEntity::getItem).filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    @GameTest(template = ARENA)
    public static void drillBreaksPlaneForOneRound(GameTestHelper helper) {
        ItemStack stack = tool((MeleeToolItem) TGGuns.MINING_DRILL.get(), 10, 0);
        ServerPlayer player = miner(helper, stack);
        wall(helper, Blocks.STONE);

        player.gameMode.destroyBlock(helper.absolutePos(CENTER));

        helper.assertTrue(wallLeft(helper) == 0, "The whole 3x3 should break, left " + wallLeft(helper));
        helper.assertTrue(dropped(helper, Items.COBBLESTONE) == 9, "All 9 blocks should drop, got " + dropped(helper, Items.COBBLESTONE));
        helper.assertTrue(GunData.loaded(stack) == 9, "The plane should use one round, loaded=" + GunData.loaded(stack));
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void drillPlaneSkipsUnsuitableBlocks(GameTestHelper helper) {
        ServerPlayer player = miner(helper, tool((MeleeToolItem) TGGuns.MINING_DRILL.get(), 10, 0));
        wall(helper, Blocks.STONE);
        helper.setBlock(new BlockPos(2, 1, 3), Blocks.OAK_PLANKS);
        helper.setBlock(new BlockPos(2, 1, 4), Blocks.BEDROCK);
        helper.setBlock(new BlockPos(2, 1, 5), Blocks.CHEST);
        helper.setBlock(new BlockPos(2, 2, 3), Blocks.GLASS);

        player.gameMode.destroyBlock(helper.absolutePos(CENTER));

        helper.assertTrue(wallLeft(helper) == 3, "Only planks, bedrock and the chest should stay, left " + wallLeft(helper));
        helper.assertTrue(helper.getBlockState(new BlockPos(2, 2, 3)).isAir(), "Glass has no tool class and breaks with the plane");
        helper.succeed();
    }

    /** Blocks without hardness break at once, so they must not take the harder blocks of the plane along. */
    @GameTest(template = ARENA)
    public static void instantBreakBlockDoesNotBreakHarderPlane(GameTestHelper helper) {
        ItemStack stack = tool((MeleeToolItem) TGGuns.MINING_DRILL.get(), 10, 0);
        ServerPlayer player = miner(helper, stack);
        wall(helper, Blocks.STONE);
        helper.setBlock(CENTER, Blocks.SLIME_BLOCK);

        player.gameMode.destroyBlock(helper.absolutePos(CENTER));

        helper.assertTrue(helper.getBlockState(CENTER).isAir(), "The slime block itself breaks");
        helper.assertTrue(wallLeft(helper) == 8, "The stone around it should stay, left " + wallLeft(helper));

        wall(helper, Blocks.SLIME_BLOCK);
        player.gameMode.destroyBlock(helper.absolutePos(CENTER));
        helper.assertTrue(wallLeft(helper) == 0, "A plane of only instant blocks breaks together, left " + wallLeft(helper));
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void emptyDrillMinesOneBlock(GameTestHelper helper) {
        ItemStack stack = tool((MeleeToolItem) TGGuns.MINING_DRILL.get(), 0, 0);
        ServerPlayer player = miner(helper, stack);
        wall(helper, Blocks.STONE);

        player.gameMode.destroyBlock(helper.absolutePos(CENTER));

        helper.assertTrue(wallLeft(helper) == 8, "An empty drill mines a single block, left " + wallLeft(helper));
        helper.assertTrue(dropped(helper, Items.COBBLESTONE) == 1, "It still gets the drop");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void sneakingDrillHasSilkTouch(GameTestHelper helper) {
        ItemStack stack = tool((MeleeToolItem) TGGuns.MINING_DRILL.get(), 10, 0);
        ServerPlayer player = miner(helper, stack);
        player.setShiftKeyDown(true);
        wall(helper, Blocks.DIAMOND_ORE);

        player.gameMode.destroyBlock(helper.absolutePos(CENTER));

        helper.assertTrue(wallLeft(helper) == 8, "Sneaking mines a single block, left " + wallLeft(helper));
        helper.assertTrue(dropped(helper, Items.DIAMOND_ORE) == 1 && dropped(helper, Items.DIAMOND) == 0, "Sneaking drops the ore block");
        helper.assertTrue(helper.getEntities(EntityType.EXPERIENCE_ORB).isEmpty(), "Silk touch drops no experience");
        helper.assertFalse(stack.isEnchanted(), "The drill itself is not enchanted");
        helper.succeed();
    }

    /** A claim mod that cancels the break of the target block, even at the lowest normal priority, saves the whole plane. */
    @GameTest(template = ARENA)
    public static void protectedBlockSavesPlane(GameTestHelper helper) {
        ItemStack stack = tool((MeleeToolItem) TGGuns.MINING_DRILL.get(), 10, 0);
        ServerPlayer player = miner(helper, stack);
        wall(helper, Blocks.STONE);
        BlockPos center = helper.absolutePos(CENTER);
        Consumer<BlockEvent.BreakEvent> claim = event -> {
            if (event.getPlayer() == player && event.getPos().equals(center)) {
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, BlockEvent.BreakEvent.class, claim);
        try {
            player.gameMode.destroyBlock(center);
        } finally {
            NeoForge.EVENT_BUS.unregister(claim);
        }

        helper.assertTrue(wallLeft(helper) == 9, "Nothing should break, left " + wallLeft(helper));
        helper.assertTrue(GunData.loaded(stack) == 10, "No fuel used, loaded=" + GunData.loaded(stack));
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void miningSpeedFollowsHeadAndToolClass(GameTestHelper helper) {
        MeleeToolItem chainsaw = (MeleeToolItem) TGGuns.CHAINSAW.get();
        MeleeToolItem drill = (MeleeToolItem) TGGuns.MINING_DRILL.get();
        MeleeToolItem hammer = (MeleeToolItem) TGGuns.POWER_HAMMER.get();
        MeleeToolItem shishkebap = (MeleeToolItem) TGGuns.SHISHKEBAP.get();
        BlockState log = Blocks.OAK_LOG.defaultBlockState();
        BlockState stone = Blocks.STONE.defaultBlockState();
        float[][] expected = {
                {14, 17, 20}, {14, 16}, {12, 14, 16}
        };
        MeleeToolItem[] tools = {chainsaw, drill, hammer};
        for (int i = 0; i < tools.length; i++) {
            BlockState own = tools[i] == chainsaw ? log : stone;
            BlockState other = tools[i] == chainsaw ? stone : log;
            for (int head = 0; head < expected[i].length; head++) {
                float speed = tools[i].getDestroySpeed(tool(tools[i], 10, head), own);
                helper.assertTrue(speed == expected[i][head], tools[i] + " head " + head + " should mine at " + expected[i][head] + ", was " + speed);
            }
            helper.assertTrue(tools[i].getDestroySpeed(tool(tools[i], 10, 0), other) == 1.0f, tools[i] + " should not speed up other tools' blocks");
            helper.assertFalse(tools[i].isCorrectToolForDrops(tool(tools[i], 10, 0), other), tools[i] + " should not harvest other tools' blocks");
        }
        for (Block free : List.of(Blocks.OAK_LEAVES, Blocks.GLASS, Blocks.COBWEB)) {
            BlockState state = free.defaultBlockState();
            helper.assertTrue(chainsaw.getDestroySpeed(tool(chainsaw, 10, 0), state) == 14.0f, "Blocks without a tool class are mined at full speed: " + free);
            helper.assertTrue(shishkebap.getDestroySpeed(tool(shishkebap, 10, 0), state) == 4.0f, "Shishkebap speed on " + free);
        }
        helper.assertTrue(chainsaw.isCorrectToolForDrops(tool(chainsaw, 10, 0), Blocks.COBWEB.defaultBlockState()), "Powered tools harvest cobwebs");
        helper.assertFalse(chainsaw.isCorrectToolForDrops(tool(chainsaw, 0, 0), Blocks.COBWEB.defaultBlockState()), "Empty tools don't");
        helper.succeed();
    }

    /** Fuel use must not restart the block being mined; another head or tool does. */
    @GameTest(template = ARENA)
    public static void fuelUseKeepsMiningProgress(GameTestHelper helper) {
        MeleeToolItem drill = (MeleeToolItem) TGGuns.MINING_DRILL.get();
        helper.assertFalse(tool(drill, 10, 0).shouldCauseBlockBreakReset(tool(drill, 9, 0)), "Fuel use should keep the progress");
        helper.assertTrue(tool(drill, 10, 0).shouldCauseBlockBreakReset(tool(drill, 10, 1)), "Another head restarts mining");
        helper.succeed();
    }

    /** A powered tool runs instead of swinging the arm; the shishkebap and empty tools swing. */
    @GameTest(template = ARENA)
    public static void poweredToolsDontSwing(GameTestHelper helper) {
        MeleeToolItem hammer = (MeleeToolItem) TGGuns.POWER_HAMMER.get();
        MeleeToolItem shishkebap = (MeleeToolItem) TGGuns.SHISHKEBAP.get();
        Player player = player(helper, GameType.SURVIVAL);
        helper.assertTrue(hammer.onEntitySwing(tool(hammer, 10, 0), player, InteractionHand.MAIN_HAND), "Powered hammer: no arm swing");
        helper.assertFalse(hammer.onEntitySwing(tool(hammer, 0, 0), player, InteractionHand.MAIN_HAND), "Empty hammer: arm swing");
        helper.assertFalse(shishkebap.onEntitySwing(tool(shishkebap, 10, 0), player, InteractionHand.MAIN_HAND), "Shishkebap: arm swing");
        helper.succeed();
    }

    /** Powered tools sweep; one attack uses one round, and the shishkebap also burns the swept target. */
    @GameTest(template = ARENA)
    public static void poweredToolsSweep(GameTestHelper helper) {
        MeleeToolItem shishkebap = (MeleeToolItem) TGGuns.SHISHKEBAP.get();
        ItemStack stack = tool(shishkebap, 10, 0);
        helper.assertFalse(tool(shishkebap, 0, 0).canPerformAction(ItemAbilities.SWORD_SWEEP), "Empty tools don't sweep");
        Player player = player(helper, GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        Zombie target = TGTestTargets.husk(helper, new BlockPos(2, 1, 4));
        Zombie second = TGTestTargets.husk(helper, new BlockPos(2, 1, 5));
        player.setOnGround(true);
        for (int i = 0; i < 20; i++) {
            // the attack cooldown
            player.tick();
        }
        player.setOnGround(true);
        player.attack(target);
        helper.assertTrue(target.isOnFire(), "The target burns");
        helper.assertTrue(second.getHealth() < second.getMaxHealth() && second.isOnFire(), "The swept target is hurt and burns");
        helper.assertTrue(GunData.loaded(stack) == 9, "One round per attack, loaded=" + GunData.loaded(stack));
        helper.succeed();
    }

    /** Techguns 2: a charged hammer hit does (3.5 + 0.5 per head level) damage per round used. */
    @GameTest(template = ARENA)
    public static void powerHammerChargeScalesDamage(GameTestHelper helper) {
        float steel = chargedDamage(helper, 0);
        float carbon = chargedDamage(helper, 2);
        helper.assertTrue(Math.abs(steel - 17.5f) < 0.01f, "Full charge with the steel head should do 17.5, was " + steel);
        helper.assertTrue(Math.abs(carbon - 22.5f) < 0.01f, "Full charge with the carbon head should do 22.5, was " + carbon);
        helper.succeed();
    }

    private static float chargedDamage(GameTestHelper helper, int head) {
        MeleeToolItem hammer = (MeleeToolItem) TGGuns.POWER_HAMMER.get();
        Player player = player(helper, GameType.SURVIVAL);
        ItemStack stack = tool(hammer, 20, head);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        hammer.releaseUsing(stack, helper.getLevel(), player, hammer.getUseDuration(stack, player) - 40);
        ChainsawProjectile projectile = helper.getEntities(TGEntities.CHAINSAW_PROJECTILE.get()).getFirst();
        float damage = projectile.saveWithoutId(new CompoundTag()).getFloat("damage");
        projectile.discard();
        return damage;
    }
}
