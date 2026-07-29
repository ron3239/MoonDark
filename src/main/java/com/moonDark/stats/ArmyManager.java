package com.moonDark.stats;

import com.moonDark.entity.ShadowEntity;
import com.moonDark.utils.StatsCalculator;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public class ArmyManager {

    // Храним армию каждого игрока в памяти
    private static final Map<Player, ShadowArmy> armies = new WeakHashMap<>();

    public static ShadowArmy getArmy(Player player) {
        return armies.computeIfAbsent(player, p -> {
            // Создаём новую армию
            ShadowArmy army = new ShadowArmy();
            // Загружаем из NBT (если есть)
            army.load(p.getPersistentData().getCompound("ShadowArmy"));
            return army;
        });
    }

    public static void saveArmy(Player player) {
        ShadowArmy army = armies.get(player);
        if (army != null) {
            player.getPersistentData().put("ShadowArmy", army.save());
        }
    }

    public static void removeArmy(Player player) {
        saveArmy(player);  // сохраняем перед удалением
        armies.remove(player);
    }
    public static void refreshArmy(Player player) {
        ShadowArmy army = getArmy(player);

        // Очищаем старые списки
        army.clearAllArmy();

        // Ищем всех живых воинов в мире
        AABB area = player.getBoundingBox().inflate(100);
        List<ShadowEntity> warriors = player.level().getEntitiesOfClass(ShadowEntity.class, area);

        for (ShadowEntity warrior : warriors) {
            // СИНХРОНИЗАЦИЯ: если ownerUUID отсутствует, устанавливаем
            if (warrior.getOwnerUUID() == null) {
                warrior.setOwner(player);
            }

            // ДОБАВЛЕНИЕ: если воин принадлежит игроку, добавляем в армию
            if (warrior.getOwnerUUID() != null && warrior.getOwnerUUID().equals(player.getUUID())) {
                // ПЕРЕСЧИТЫВАЕМ СТАТЫ (на случай изменения уровня Монарха)
                StatsCalculator.applyStats(warrior);

                if (warrior.getRecordId() != null) {
                    army.addEliteWarrior(warrior);
                } else {
                    army.addTemporaryWarrior(warrior);
                }
            }
        }

        saveArmy(player);
    }





}