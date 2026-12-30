package techguns.gun;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.SweepAttackEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * Events of the melee tools: silk touch while sneaking, sweep effects and area mining (mining drill). For the area
 * Fabric patched block breaking with mixins; NeoForge's break speed and break events do the same: the plane is mined at
 * the speed of its hardest block, and breaking the target also breaks the rest of the plane. An instantly breaking target
 * breaks alone if the plane has harder blocks.
 */
public final class MeleeToolEvents {
    /** Guards the extra block breaks, which fire break events themselves. */
    private static boolean breakingPlane;

    private MeleeToolEvents() {
    }

    public static void init(IEventBus gameBus) {
        gameBus.addListener(MeleeToolEvents::onBreakSpeed);
        // last, so a claim mod that protects the target block also protects the plane around it
        gameBus.addListener(EventPriority.LOWEST, MeleeToolEvents::onBlockBreak);
        // before other mods change the drops
        gameBus.addListener(EventPriority.HIGH, MeleeToolEvents::onBlockDrops);
        gameBus.addListener(EventPriority.LOWEST, MeleeToolEvents::onSweep);
        gameBus.addListener(MeleeToolEvents::onDamaged);
    }

    static boolean isBreakingPlane() {
        return breakingPlane;
    }

    /**
     * The other blocks of the plane mined together with {@code center}: same face axis, not block entities, not
     * unbreakable, and minable by the tool. Empty for a tool without fuel.
     */
    public static List<BlockPos> plane(BlockGetter level, Player player, ItemStack stack, BlockPos center) {
        List<BlockPos> blocks = new ArrayList<>();
        if (!(stack.getItem() instanceof MeleeToolItem tool)) {
            return blocks;
        }
        int radius = tool.miningRadius(player);
        BlockHitResult target = target(player);
        // like Techguns 2 only the face counts, not the block: when the block breaks, the server's view of a turning
        // player can already (or still) be on a neighbour
        if (radius <= 0 || target == null || !tool.isPowered(stack)) {
            return blocks;
        }
        Direction.Axis axis = target.getDirection().getAxis();
        for (int a = -radius; a <= radius; a++) {
            for (int b = -radius; b <= radius; b++) {
                if (a == 0 && b == 0) {
                    continue;
                }
                BlockPos pos = switch (axis) {
                    case X -> center.offset(0, a, b);
                    case Y -> center.offset(a, 0, b);
                    case Z -> center.offset(a, b, 0);
                };
                BlockState state = level.getBlockState(pos);
                // no air, liquids (no shape) or fire
                if (!state.getShape(level, pos).isEmpty() && !(state.getBlock() instanceof BaseFireBlock) && level.getBlockEntity(pos) == null
                        && state.getDestroySpeed(level, pos) >= 0.0f && tool.isCorrectToolForDrops(stack, state)) {
                    blocks.add(pos);
                }
            }
        }
        return blocks;
    }

    /** The block the player looks at, with the face (vanilla reach). */
    @Nullable
    private static BlockHitResult target(Player player) {
        double reach = player.blockInteractionRange();
        Vec3 eye = player.getEyePosition();
        HitResult hit = player.level().clip(new ClipContext(eye, eye.add(player.getViewVector(1.0f).scale(reach)), ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, player));
        return hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK ? blockHit : null;
    }

    /** The plane breaks at the speed of its hardest block. */
    private static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof MeleeToolItem) || event.getPosition().isEmpty()) {
            return;
        }
        BlockPos center = event.getPosition().get();
        Level level = player.level();
        float hardness = event.getState().getDestroySpeed(level, center);
        float hardest = hardness;
        for (BlockPos pos : plane(level, player, stack, center)) {
            hardest = Math.max(hardest, level.getBlockState(pos).getDestroySpeed(level, pos));
        }
        if (hardest > hardness && hardness > 0.0f) {
            event.setNewSpeed(event.getNewSpeed() * hardness / hardest);
        }
    }

    private static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (breakingPlane || !(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof MeleeToolItem)) {
            return;
        }
        Level level = player.level();
        List<BlockPos> blocks = plane(level, player, stack, event.getPos());
        // a block without hardness (TNT, slime) breaks at once whatever the break speed, so it must not take harder blocks along
        if (!player.isCreative() && event.getState().getDestroySpeed(level, event.getPos()) <= 0.0f
                && blocks.stream().anyMatch(pos -> level.getBlockState(pos).getDestroySpeed(level, pos) > 0.0f)) {
            return;
        }
        breakingPlane = true;
        try {
            for (BlockPos pos : blocks) {
                if (stack.isEmpty() || !(stack.getItem() instanceof MeleeToolItem tool) || !tool.isPowered(stack)) {
                    break;
                }
                // full vanilla break path: events and drops with the tool; the plane uses no extra fuel
                player.gameMode.destroyBlock(pos);
            }
        } finally {
            breakingPlane = false;
        }
    }

    /**
     * Sneaking with the mining drill: drops as with silk touch and no experience (Techguns 2 {@code HarvestDropsEvent}).
     * Block entities keep their normal drops.
     */
    private static void onBlockDrops(BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof Player player) || !(event.getTool().getItem() instanceof MeleeToolItem tool)
                || !tool.minesWithSilkTouch(event.getTool(), player) || event.getBlockEntity() != null) {
            return;
        }
        ServerLevel level = event.getLevel();
        BlockPos pos = event.getPos();
        ItemStack silkTool = event.getTool().copy();
        silkTool.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
        event.getDrops().clear();
        for (ItemStack drop : Block.getDrops(event.getState(), level, pos, null, player, silkTool)) {
            ItemEntity entity = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.25, pos.getZ() + 0.5, drop);
            entity.setDefaultPickUpDelay();
            event.getDrops().add(entity);
        }
        event.setDroppedExperience(0);
    }

    private static void onSweep(SweepAttackEvent event) {
        Player player = event.getEntity();
        if (event.isSweeping() && player.level() instanceof ServerLevel level && player.getMainHandItem().getItem() instanceof MeleeToolItem tool) {
            tool.sweepEffects(level, player);
        }
    }

    /** The other targets of a sweep burn as well; {@link MeleeToolItem#hurtEnemy} only sees the attacked one. */
    private static void onDamaged(LivingDamageEvent.Post event) {
        if (event.getSource().is(DamageTypes.PLAYER_ATTACK) && event.getSource().getDirectEntity() instanceof Player player
                && player.getMainHandItem().getItem() instanceof MeleeToolItem tool) {
            tool.ignite(player.getMainHandItem(), event.getEntity());
        }
    }
}
