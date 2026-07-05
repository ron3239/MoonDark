package com.moonDark.entity;

import com.moonDark.entity.shadowType.ShadowMageEntity;
import com.moonDark.entity.shadowType.ShadowWarriorEntity;
import com.moonDark.stats.ShadowRecord;
import com.moonDark.utils.WarriorTypeDetector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public class ShadowEntityFactory {

    // Создание из записи (элитный)
    public static ShadowEntity createEliteFromRecord(ShadowRecord record, Level level, Player owner) {
        WarriorType type = record.getWarriorType();

        return switch (type) {
            case MAGE -> ShadowMageEntity.createFromRecord(record, level, owner);
            case WARRIOR -> ShadowWarriorEntity.createFromRecord(record, level, owner);
        };
    }

    // Создание из моба (временный)
    public static ShadowEntity createTemporaryFromMob(LivingEntity original, Player owner) {
        WarriorType type = WarriorTypeDetector.determineWarriorType(original);

        return switch (type) {
            case MAGE -> ShadowMageEntity.createFromMob(original, owner);
            case WARRIOR -> ShadowWarriorEntity.createFrom(original, owner);
        };
    }

    // Для GUI (только визуализация)
    public static ShadowEntity createPreviewEntity(ShadowRecord record, Level level) {
        WarriorType type = record.getWarriorType();

        return switch (type) {
            case  MAGE -> new ShadowMageEntity(ModEntities.SHADOW_MAGE.get(), level);
            case WARRIOR -> new ShadowWarriorEntity(ModEntities.SHADOW_WARRIOR.get(), level);
        };
    }
}