package com.moonDark.event;

import com.moonDark.MoonDark;
import com.moonDark.ability.EnergySphere.EnergySphereManager;
import com.moonDark.command.ShadowStatsCommand;
import com.moonDark.entity.ShadowEntity;
//import com.moonDark.network.SelectedCollectionDataPacket;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

@Mod.EventBusSubscriber(modid = MoonDark.MOD_ID)
public class CommonEvents {
    //Регистрация на сервере
    //Команды
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        ShadowStatsCommand.register(event.getDispatcher());
    }

    //Заход в мир игроком
    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        ArmyManager.refreshArmy(event.getEntity());
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !event.player.level().isClientSide) {
            ShadowArmy army = ArmyManager.getArmy(event.player);
            army.tick();
            ArmyManager.saveArmy(event.player);
        }

        if (event.phase != TickEvent.Phase.END) return;

        Player player = event.player;

        // ===== ВЫЗЫВАЕМ tick ДЛЯ СФЕРЫ =====
        // Только на сервере, чтобы не дублировать
        if (!player.level().isClientSide) {
            EnergySphereManager.getInstance().tick(player);
        }
    }



}