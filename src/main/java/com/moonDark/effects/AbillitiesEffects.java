package com.moonDark.effects;

import com.moonDark.effects.particle.ModParticles;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Math;


public class AbillitiesEffects {



    public static void spawnTransformEffects(LivingEntity target) {
        Level level = target.level();

        // Частицы только на сервере!
        if (!level.isClientSide) {
            ServerLevel serverLevel = (ServerLevel) level;
            Vec3 pos = target.position();

            for (int i = 0; i < 100; i++) {
                double x = pos.x + (Math.random() - 0.5) * 2;
                double y = pos.y + Math.random() * 2;
                double z = pos.z + (Math.random() - 0.5) * 2;

                serverLevel.sendParticles(
                        ModParticles.PURPLE_SOUL_FLAME.get(),
                        x, y, z,
                        1,  // количество
                        0, 0, 0,  // разброс (уже в позиции)
                        0
                );
            }
        }

        // Звук работает везде
        target.playSound(SoundEvents.WITHER_SPAWN, 0.4f, 0.7f);
    }
}