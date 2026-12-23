package com.moonDark.entity;

import com.moonDark.stats.ShadowRecord;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Создаёт готовых теневых воинов мода. Класс берётся из назначений ({@link ShadowAssignments}); моб без
 * назначения получает тело воина без класса — сюда он попадает, только если его собственный облик
 * сохранить нельзя (см. {@link com.moonDark.army.ShadowConversion#convert}).
 */
public class ShadowEntityFactory {

    public static ShadowEntity createEliteFromRecord(ShadowRecord record, Level level, Player owner) {
        ShadowEntity warrior = record.getWarriorType().createElite(record, level, owner);
        if (warrior != null) {
            warrior.setRole(record.getRole());
            warrior.setOrigin(record.getSourceType() == null ? "" : record.getSourceType(), record.isBoss());
        }
        return warrior;
    }

    public static ShadowEntity createTemporaryFromMob(LivingEntity original, Player owner) {
        ShadowRole role = ShadowAssignments.role(original.getType());
        WarriorType type = ShadowAssignments.template(original.getType());
        if (type == null) type = role == ShadowRole.MAGE ? WarriorType.MAGE : WarriorType.WARRIOR;
        ShadowEntity warrior = type.createTemporary(original, owner);
        warrior.setRole(role);
        warrior.setOrigin(net.minecraft.world.entity.EntityType.getKey(original.getType()).toString(),
                com.moonDark.player.MonarchLeveling.isBoss(original));
        return warrior;
    }

    public static ShadowEntity createPreviewEntity(ShadowRecord record, Level level) {
        return record.getWarriorType().createPreview(level);
    }
}
