package com.moonDark.entity;

import com.moonDark.stats.ShadowRecord;
import com.moonDark.utils.WarriorTypeDetector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public class ShadowEntityFactory {

    public static ShadowEntity createEliteFromRecord(ShadowRecord record, Level level, Player owner) {
        return record.getWarriorType().createElite(record, level, owner);
    }

    public static ShadowEntity createTemporaryFromMob(LivingEntity original, Player owner) {
        return WarriorTypeDetector.determineWarriorType(original).createTemporary(original, owner);
    }

    public static ShadowEntity createPreviewEntity(ShadowRecord record, Level level) {
        return record.getWarriorType().createPreview(level);
    }
}
