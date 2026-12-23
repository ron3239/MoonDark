package com.moonDark.domain;

import com.moonDark.MoonDark;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Правила владений: хозяйство тикает раз в секунду; тело Монарха в режиме камеры не двигается и не
 * получает урона; блоки острова руками не ломаются и не ставятся (строят только тени); кровать и якорь
 * не работают. При входе в игру клиент получает данные зданий и свой участок.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID)
public final class DomainEvents {

    private DomainEvents() {
    }

    @SubscribeEvent
    public static void onReload(AddReloadListenerEvent event) {
        event.addListener(new BuildingDefs());
        event.addListener(new Transmutation.Loader());
    }

    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        event.getRelevantPlayers().forEach(DomainSync::sendDefs);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        DomainManager.Plot plot = DomainManager.get(player.server).existing(player.getUUID());
        if (plot == null) {
            DomainSync.sendNone(player);
            return;
        }
        DomainLogic.reconcile(player, plot);
        DomainSync.send(player, plot);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 20 == 0) DomainLogic.tick(event.getServer());
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()) return;
        if (!DomainManager.isDomainLevel(player.level())) return;
        if (player.getY() < player.level().getMinBuildHeight() - 8) {
            Domain.rescue(player);
            return;
        }
        if (Domain.inRts(player) && player.tickCount % 10 == 0) {
            DomainManager.Plot plot = DomainManager.get(player.server).existing(player.getUUID());
            if (plot != null && player.position().distanceToSqr(Domain.parkPos(plot)) > 4) Domain.rescue(player);
        }
    }

    /** В режиме камеры тело неуязвимо: игрок не видит, что с ним происходит. */
    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && Domain.inRts(player)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof net.minecraft.world.level.Level level && DomainManager.isDomainLevel(level)
                && !event.getPlayer().isCreative()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && DomainManager.isDomainLevel(player.level())
                && !player.isCreative()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!DomainManager.isDomainLevel(event.getLevel())) return;
        BlockState state = event.getLevel().getBlockState(event.getPos());
        if (state.getBlock() instanceof BedBlock || state.getBlock() instanceof RespawnAnchorBlock) {
            event.setCanceled(true);
            event.getEntity().displayClientMessage(Component.translatable("message.moon_dark.domain.no_bed"), true);
        }
    }

}
