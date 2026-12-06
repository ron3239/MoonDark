package com.moonDark.domain;

import com.moonDark.MoonDark;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Правила владений: падение с острова возвращает к Замку; кровать и якорь не работают (взорвались бы). */
@EventBusSubscriber(modid = MoonDark.MOD_ID)
public final class DomainEvents {

    private DomainEvents() {
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()) return;
        if (!DomainManager.isDomainLevel(player.level()) || player.getY() > player.level().getMinBuildHeight() - 8) return;
        Domain.rescue(player);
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
