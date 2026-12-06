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



    /** Превращение без учёта класса (старые вызовы): эффект мечника. */
    public static void spawnTransformEffects(LivingEntity target) {
        spawnTransformEffects(target, com.moonDark.entity.ShadowRole.SWORDSMAN, false);
    }

    /**
     * Превращение в тень — свой эффект для каждого класса воина и для боссов (правки 2, п. 16).
     * Размер эффекта — по размеру моба. Все частицы — сервером, звук — всем рядом.
     */
    public static void spawnTransformEffects(LivingEntity target, com.moonDark.entity.ShadowRole role, boolean boss) {
        if (!(target.level() instanceof ServerLevel level)) return;
        Vec3 pos = target.position();
        double w = java.lang.Math.max(0.8, target.getBbWidth());
        double h = java.lang.Math.max(1.0, target.getBbHeight());
        net.minecraft.core.particles.ParticleOptions flame = ModParticles.PURPLE_SOUL_FLAME.get();

        if (boss) {
            // Босс: тьма схлопывается в точку и взрывается сферой
            for (int i = 0; i < 160; i++) {
                double th = level.random.nextDouble() * java.lang.Math.PI * 2;
                double ph = java.lang.Math.acos(2 * level.random.nextDouble() - 1);
                double r = w * 1.2 + 1.0;
                double dx = java.lang.Math.sin(ph) * java.lang.Math.cos(th), dy = java.lang.Math.cos(ph), dz = java.lang.Math.sin(ph) * java.lang.Math.sin(th);
                level.sendParticles(flame, pos.x + dx * r, pos.y + h / 2 + dy * r, pos.z + dz * r, 0, -dx, -dy, -dz, 0.25);
                level.sendParticles(ParticleTypes.SQUID_INK, pos.x, pos.y + h / 2, pos.z, 0, dx, dy, dz, 0.4);
            }
            level.sendParticles(ParticleTypes.SONIC_BOOM, pos.x, pos.y + h / 2, pos.z, 1, 0, 0, 0, 0);
            target.playSound(SoundEvents.WITHER_SPAWN, 1.0F, 0.5F);
            return;
        }
        switch (role) {
            case MAGE -> {
                // Спираль вверх: две ленты пламени и символы чар
                for (int i = 0; i < 60; i++) {
                    double t = i / 60.0;
                    for (int k = 0; k < 2; k++) {
                        double a = t * java.lang.Math.PI * 6 + k * java.lang.Math.PI;
                        level.sendParticles(flame, pos.x + java.lang.Math.cos(a) * w, pos.y + t * h * 1.4,
                                pos.z + java.lang.Math.sin(a) * w, 1, 0, 0, 0, 0);
                    }
                    level.sendParticles(ParticleTypes.ENCHANT, pos.x, pos.y + t * h, pos.z, 2, w / 2, 0.1, w / 2, 0.5);
                }
                target.playSound(SoundEvents.EVOKER_CAST_SPELL, 1.0F, 0.6F);
            }
            case TANK -> {
                // Удар о землю: тёмная волна расходится кольцом
                for (int i = 0; i < 72; i++) {
                    double a = i * java.lang.Math.PI * 2 / 72;
                    double dx = java.lang.Math.cos(a), dz = java.lang.Math.sin(a);
                    level.sendParticles(ParticleTypes.SQUID_INK, pos.x + dx * w, pos.y + 0.1, pos.z + dz * w, 0, dx, 0.05, dz, 0.35);
                    level.sendParticles(flame, pos.x + dx * w * 0.6, pos.y + 0.2, pos.z + dz * w * 0.6, 0, dx, 0.02, dz, 0.2);
                }
                level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.x, pos.y + h / 2, pos.z, 20, w / 2, h / 3, w / 2, 0.02);
                target.playSound(SoundEvents.ANVIL_LAND, 0.8F, 0.4F);
            }
            case HEALER -> {
                // Тихий столб света, медленно поднимается
                for (int i = 0; i < 50; i++) {
                    level.sendParticles(ParticleTypes.END_ROD, pos.x + (level.random.nextDouble() - 0.5) * w,
                            pos.y + level.random.nextDouble() * 0.5, pos.z + (level.random.nextDouble() - 0.5) * w, 0, 0, 1, 0, 0.12);
                    level.sendParticles(flame, pos.x + (level.random.nextDouble() - 0.5) * w,
                            pos.y + level.random.nextDouble() * h * 1.5, pos.z + (level.random.nextDouble() - 0.5) * w, 1, 0, 0, 0, 0);
                }
                target.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.5F, 0.6F);
            }
            case CRAFTSMAN -> {
                // Искры и дым, как из кузни
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.x, pos.y + h / 2, pos.z, 50, w / 2, h / 2, w / 2, 0.3);
                level.sendParticles(ParticleTypes.SMOKE, pos.x, pos.y + h, pos.z, 30, w / 3, 0.2, w / 3, 0.03);
                level.sendParticles(flame, pos.x, pos.y + h / 2, pos.z, 40, w / 2, h / 2, w / 2, 0.02);
                target.playSound(SoundEvents.SMITHING_TABLE_USE, 1.0F, 0.6F);
            }
            default -> {
                // Мечник: вспышка пламени душ и рассекающий удар
                for (int i = 0; i < 100; i++) {
                    level.sendParticles(flame, pos.x + (level.random.nextDouble() - 0.5) * w * 2,
                            pos.y + level.random.nextDouble() * h, pos.z + (level.random.nextDouble() - 0.5) * w * 2, 1, 0, 0, 0, 0);
                }
                level.sendParticles(ParticleTypes.SWEEP_ATTACK, pos.x, pos.y + h / 2, pos.z, 3, w / 2, h / 4, w / 2, 0);
                target.playSound(SoundEvents.WITHER_SPAWN, 0.4F, 0.7F);
            }
        }
    }
}
