package com.moonDark.event;

import com.moonDark.MoonDark;
import com.moonDark.dungeon.DungeonManager;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

@EventBusSubscriber(modid = MoonDark.MOD_ID)
public class DungeonEvents {

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        // Проверяем, что игрок — ServerPlayer
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        // Проверяем, был ли игрок в данже до смерти
        if (DungeonManager.getInstance().isInDungeon(player)) {
            // Возрождаем в данже
            DungeonManager.getInstance().onPlayerDeath(player);
            DungeonManager.getInstance().respawnInDungeon(player);
        }
    }
}