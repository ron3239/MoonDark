package com.moonDark.utils;

import com.moonDark.entity.ShadowEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

public class GetLookingAtWarrior {

    /**
     * Возвращает теневого воина, на которого смотрит игрок.
     * @param player игрок
     * @return ShadowEntity или null, если игрок не смотрит на воина
     */
    public static ShadowEntity getLookingAtWarrior(Player player) {
        int range = 10;
        Vec3 eyePos = player.getEyePosition();
        Vec3 lookVec = player.getLookAngle();
        Vec3 endPos = eyePos.add(lookVec.scale(range));

        AABB aabb = player.getBoundingBox().inflate(range);

        ShadowEntity closest = null;
        double closestDistance = range;

        for (ShadowEntity warrior : player.level().getEntitiesOfClass(ShadowEntity.class, aabb)) {
            // Проверяем пересечение луча с хитбоксом
            Optional<Vec3> hit = warrior.getBoundingBox().clip(eyePos, endPos);
            if (hit.isPresent()) {
                double distance = eyePos.distanceTo(hit.get());
                if (distance < closestDistance) {
                    closestDistance = distance;
                    closest = warrior;
                }
            }
        }

        return closest;
    }
}
//TODO: добавить
//player.sendSystemMessage(Component.literal("§cВы не смотрите на теневого воина!"));