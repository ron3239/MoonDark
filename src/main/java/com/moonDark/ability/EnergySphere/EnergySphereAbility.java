package com.moonDark.ability.EnergySphere;

import net.minecraft.world.entity.player.Player;
import net.minecraft.network.chat.Component;

public class EnergySphereAbility {

    public static void activate(Player player) {
        if (EnergySphereManager.getInstance().isSphereActive(player)) {
            EnergySphereManager.getInstance().fireSphere(player);
            player.sendSystemMessage(
                    Component.literal("§a✦ Сфера выпущена!")
            );
        } else {
            // Проверяем, успешно ли запустилась сфера
            boolean started = EnergySphereManager.getInstance().startSphere(player);
            if (started) {
                player.sendSystemMessage(
                        Component.literal("§b✦ Начинаем сбор энергии...")
                );
            }
            // Если не запустилась - сообщение уже отправлено в startSphere()
        }
    }

    public static void reset(Player player) {
        EnergySphereManager.getInstance().resetSphere(player);
        player.sendSystemMessage(
                Component.literal("§c✦ Сфера сброшена!")
        );
    }
}