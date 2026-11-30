package com.moonDark.utils;

import com.moonDark.MoonDark;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.entity.WarriorType;
import com.moonDark.entity.shadowType.ShadowMageEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.*;

public class WarriorTypeDetector {

    public static WarriorType determineWarriorType(LivingEntity entity) {
        MoonDark.LOGGER.debug("DEBUG: Определяем тип для " + entity.getType());

        if (hasRangedAttack(entity)) {
            MoonDark.LOGGER.debug("DEBUG: Это MAGE!");
            return WarriorType.MAGE;
        }
        MoonDark.LOGGER.debug("DEBUG: Это WARRIOR!");
        return WarriorType.WARRIOR;
    }

    public static boolean hasRangedAttack(LivingEntity entity) {
        // ===== 1. Проверка на ШАДОУ МАГА (твоя сущность) =====
        if (entity instanceof ShadowMageEntity) {
            return true;
        }

        // ===== 2. Проверка по типу моба =====
        if (isRangedMobByType(entity)) {
            return true;
        }

        // ===== 3. Проверка по NBT =====
        return hasRangedWeaponInNBT(entity);
    }

    private static boolean isRangedMobByType(LivingEntity entity) {
        return entity instanceof Skeleton ||
                entity instanceof Pillager ||
                entity instanceof Illusioner ||
                entity instanceof Witch ||
                entity instanceof Blaze ||
                entity instanceof Ghast;
    }

    private static boolean hasRangedWeaponInNBT(LivingEntity entity) {
        CompoundTag nbt = new CompoundTag();
        entity.saveWithoutId(nbt);

        if (!nbt.contains("HandItems")) return false;

        ListTag handItems = nbt.getList("HandItems", 10);
        if (handItems.isEmpty()) return false;

        CompoundTag mainHand = handItems.getCompound(0);
        String itemId = mainHand.getString("id");

        return itemId.contains("bow") ||
                itemId.contains("crossbow") ||
                itemId.contains("arrow") ||
                itemId.contains("staff");  // ← добавить для посоха
    }
}