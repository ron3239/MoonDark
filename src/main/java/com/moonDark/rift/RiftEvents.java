package com.moonDark.rift;

import com.moonDark.MoonDark;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Правила измерения разломов: возрождение в начале разлома, запрет кровати, якоря, жемчуга и хоруса
 * (геймкарта, «Устройство» — защита от возврата), возврат отключившихся, такт менеджера и появления.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID)
public final class RiftEvents {

    private RiftEvents() {
    }

    /** Гибель внутри: возрождение в начале разлома; кровать за пределами разлома остаётся точкой возрождения. */
    @SubscribeEvent
    public static void onRespawnPosition(PlayerRespawnPositionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        RiftManager manager = RiftManager.get(player.server);
        Vec3 point = manager.respawnPoint(player);
        ServerLevel rift = RiftManager.riftLevel(player.server);
        if (point == null || rift == null) return;
        event.setDimensionTransition(new DimensionTransition(rift, point, Vec3.ZERO, 180, 0, DimensionTransition.DO_NOTHING));
        event.setCopyOriginalSpawnPosition(true);
    }

    /** Кровать и якорь в разломе: в «пустом» измерении они взрываются — не даём даже нажать. */
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!RiftManager.isRiftLevel(event.getLevel())) return;
        BlockState state = event.getLevel().getBlockState(event.getPos());
        if (state.getBlock() instanceof BedBlock || state.getBlock() instanceof RespawnAnchorBlock) {
            event.setCanceled(true);
            event.getEntity().displayClientMessage(Component.translatable("message.moon_dark.rift.blocked"), true);
        }
    }

    @SubscribeEvent
    public static void onEnderPearl(EntityTeleportEvent.EnderPearl event) {
        if (RiftManager.isRiftLevel(event.getEntity().level())) {
            event.setCanceled(true);
            event.getPlayer().displayClientMessage(Component.translatable("message.moon_dark.rift.blocked"), true);
        }
    }

    @SubscribeEvent
    public static void onChorus(EntityTeleportEvent.ChorusFruit event) {
        if (RiftManager.isRiftLevel(event.getEntity().level())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) RiftManager.get(player.server).onLogin(player);
    }

    /**
     * Падение с площадки в пустоту: сразу обратно в начало разлома (участник) или домой (чужой в измерении).
     * Иначе Монарх высокого уровня с большим здоровьем, регенерацией и аурой падал сотни блоков,
     * прежде чем погибнуть (правки 5: «улетел на −3000 и лечу вниз»).
     */
    @SubscribeEvent
    public static void onPlayerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()) return;
        if (!RiftManager.isRiftLevel(player.level()) || player.getY() > player.level().getMinBuildHeight() - 8) return;
        RiftManager manager = RiftManager.get(player.server);
        RiftInstance instance = manager.instanceOf(player.getUUID());
        player.fallDistance = 0;
        player.setDeltaMovement(Vec3.ZERO);
        if (instance != null) {
            Vec3 start = Vec3.atBottomCenterOf(instance.start());
            player.teleportTo(start.x, start.y, start.z);
            player.displayClientMessage(Component.translatable("message.moon_dark.rift.void_return"), true);
        } else {
            ServerLevel overworld = player.server.overworld();
            net.minecraft.core.BlockPos spawn = overworld.getSharedSpawnPos();
            player.teleportTo(overworld, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, player.getYRot(), 0);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        int tick = event.getServer().getTickCount();
        if (tick % 20 == 0) RiftManager.get(event.getServer()).tick(event.getServer());
        RiftSpawner.tick(event.getServer(), tick);
    }
}
