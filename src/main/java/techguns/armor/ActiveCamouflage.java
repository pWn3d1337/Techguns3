package techguns.armor;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import techguns.TGConfig;
import techguns.network.TGNetwork;
import techguns.player.TGPlayerData;
import techguns.registry.TGAttributes;

/**
 * Active camouflage (Techguns 3, nanosuit): a player with a bonus of 1 or more, 0.25 per powered piece, is invisible
 * while sneaking. Attacking or shooting breaks it for {@link TGConfig#ACTIVE_CAMOUFLAGE_BREAK_SECONDS}. The server decides;
 * it uses vanilla's invisible flag and tells the clients to hide armor and items too ({@code CamouflageRenderer}).
 */
public final class ActiveCamouflage {
    /** Extra factor on the distance mobs notice a camouflaged player from: vanilla's invisibility hardly counts with full armor. */
    private static final double MOB_VISIBILITY = 0.1;

    private ActiveCamouflage() {
    }

    public static void init(IEventBus gameBus) {
        gameBus.addListener((PlayerTickEvent.Post event) -> update(event.getEntity()));
        // last and only when it goes through: a cancelled attack or shot breaks nothing
        gameBus.addListener(EventPriority.LOWEST, (AttackEntityEvent event) -> breakFor(event.getEntity()));
        gameBus.addListener(EventPriority.LOWEST, ActiveCamouflage::onEntityJoin);
        gameBus.addListener(ActiveCamouflage::onVisibility);
        gameBus.addListener((PlayerEvent.StartTracking event) -> {
            if (event.getTarget() instanceof Player tracked && event.getEntity() instanceof ServerPlayer receiver) {
                TGNetwork.sendCamouflageStateTo(tracked, receiver);
            }
        });
        // the client's new player entity starts with the state off: send it again
        gameBus.addListener((PlayerEvent.PlayerChangedDimensionEvent event) ->
                TGNetwork.sendCamouflageState(event.getEntity(), TGPlayerData.of(event.getEntity()).camouflaged()));
    }

    /** Switches the camouflage on or off for the player's current state. Server only, every tick. */
    public static void update(Player player) {
        if (player.level().isClientSide) {
            return;
        }
        TGPlayerData data = TGPlayerData.of(player);
        boolean active = player.isShiftKeyDown() && player.isAlive() && !player.isSpectator()
                && player.getAttributeValue(TGAttributes.ACTIVE_CAMOUFLAGE) >= 1.0
                && player.level().getGameTime() >= data.camouflageBrokenUntil();
        if (active != data.camouflaged()) {
            data.setCamouflaged(active);
            TGNetwork.sendCamouflageState(player, active);
            if (player instanceof ServerPlayer serverPlayer) {
                // only for the wearer: others must not hear them vanish
                serverPlayer.playNotifySound(SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.3f, active ? 1.6f : 1.2f);
            }
            if (!active) {
                player.setInvisible(player.isSpectator() || player.hasEffect(MobEffects.INVISIBILITY));
            }
        }
        // vanilla resets the flag whenever a potion effect changes
        if (active && !player.isInvisible()) {
            player.setInvisible(true);
        }
    }

    /** The player attacked: camouflage off now and for the configured time. */
    public static void breakFor(Player player) {
        if (!player.level().isClientSide && player.getAttributeValue(TGAttributes.ACTIVE_CAMOUFLAGE) >= 1.0) {
            TGPlayerData.of(player).setCamouflageBrokenUntil(
                    player.level().getGameTime() + Math.round(TGConfig.ACTIVE_CAMOUFLAGE_BREAK_SECONDS.get() * 20.0));
            update(player);
        }
    }

    /** Every shot spawns a projectile: Techguns guns and grenades, bows, tridents, thrown potions. */
    private static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && !event.loadedFromDisk() && event.getEntity() instanceof Projectile projectile
                && !(projectile instanceof FishingHook) && projectile.getOwner() instanceof Player player) {
            breakFor(player);
        }
    }

    private static void onVisibility(LivingEvent.LivingVisibilityEvent event) {
        if (event.getEntity() instanceof Player player && TGPlayerData.of(player).camouflaged()) {
            event.modifyVisibility(MOB_VISIBILITY);
        }
    }
}
