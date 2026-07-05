package com.moonDark.event;

import com.moonDark.MoonDark;
import com.moonDark.ability.EnergySphere.EnergySphereManager;
import com.moonDark.command.DungeonCommand;
import com.moonDark.command.ShadowStatsCommand;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = MoonDark.MOD_ID)
public class CommonEvents {

    // ===== КОМАНДЫ =====
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        ShadowStatsCommand.register(event.getDispatcher());
        DungeonCommand.register(event.getDispatcher());
    }

    // ===== ЗАХОД В МИР =====
    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        ArmyManager.refreshArmy(event.getEntity());
    }

    // ===== ТИК ИГРОКА =====
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();

        if (player.level().isClientSide) return;

        // Тик армии
        ShadowArmy army = ArmyManager.getArmy(player);
        army.tick();
        ArmyManager.saveArmy(player);

        // Тик сферы
        EnergySphereManager.getInstance().tick(player);
    }
}