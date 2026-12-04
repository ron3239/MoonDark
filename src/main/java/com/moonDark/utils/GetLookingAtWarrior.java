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
    public static net.minecraft.world.entity.Mob getLookingAtWarrior(Player player) {
        int range = 25;
        Vec3 eyePos = player.getEyePosition();
        Vec3 lookVec = player.getLookAngle();
        Vec3 endPos = eyePos.add(lookVec.scale(range));

        AABB aabb = player.getBoundingBox().inflate(range);

        net.minecraft.world.entity.Mob closest = null;
        double closestDistance = range;

        // Воин — шаблон MoonDark или взломанный моб с той же связью
        for (net.minecraft.world.entity.Mob warrior : player.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, aabb,
                e -> player.level().isClientSide
                        // На клиенте связь не видна: воин — шаблон или моб с теневой меткой; владельца проверит сервер
                        ? e instanceof ShadowEntity || com.moonDark.hackvisual.ShadowMark.isMarked(e)
                        : com.moonDark.army.Warriors.isWarrior(e))) {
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
