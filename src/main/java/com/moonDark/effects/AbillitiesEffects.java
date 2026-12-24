package com.moonDark.effects;

import com.moonDark.effects.particle.ModParticles;
import com.moonDark.entity.ShadowRole;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Взлом моба: знак класса воина — одна вспышка из 10–20 частиц (правки 7: прежние 100–300 роняли FPS)
 * и негромкий звук. Каждый вызов {@code sendParticles} — отдельный пакет всем рядом, поэтому частицы
 * летят пачками, а не по одной.
 */
public final class AbillitiesEffects {

    /** Громкость взлома: рядом слышно, но бой не перекрывает. */
    private static final float VOLUME = 0.3F, BOSS_VOLUME = 0.45F;

    private AbillitiesEffects() {
    }

    public static void spawnTransformEffects(LivingEntity target, ShadowRole role, boolean boss) {
        if (!(target.level() instanceof ServerLevel level)) return;
        Vec3 pos = target.position();
        double w = Math.max(0.8, target.getBbWidth()), h = Math.max(1.0, target.getBbHeight());
        ParticleOptions flame = ModParticles.PURPLE_SOUL_FLAME.get();
        if (boss) {
            // Босс: одна волна и облако пламени по размеру тела
            level.sendParticles(ParticleTypes.SONIC_BOOM, pos.x, pos.y + h / 2, pos.z, 1, 0, 0, 0, 0);
            level.sendParticles(flame, pos.x, pos.y + h / 2, pos.z, 30, w / 2, h / 3, w / 2, 0.06);
            sound(level, pos, SoundEvents.WITHER_SPAWN, BOSS_VOLUME, 0.5F);
            return;
        }
        if (!MoonEffects.spend(level)) return;
        level.sendParticles(flame, pos.x, pos.y + h / 2, pos.z, 8, w / 3, h / 3, w / 3, 0.01);
        switch (role) {
            case MAGE -> {
                level.sendParticles(ParticleTypes.ENCHANT, pos.x, pos.y + h, pos.z, 8, w / 2, 0.3, w / 2, 0.4);
                sound(level, pos, SoundEvents.EVOKER_CAST_SPELL, VOLUME, 0.7F);
            }
            case TANK -> {
                level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.x, pos.y + 0.2, pos.z, 6, w / 2, 0.05, w / 2, 0.02);
                sound(level, pos, SoundEvents.ANVIL_LAND, VOLUME * 0.6F, 0.4F);
            }
            case HEALER -> {
                level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y + h / 2, pos.z, 6, w / 3, h / 3, w / 3, 0.03);
                sound(level, pos, SoundEvents.AMETHYST_BLOCK_CHIME, VOLUME * 2, 0.6F);
            }
            case CRAFTSMAN -> {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.x, pos.y + h / 2, pos.z, 8, w / 2, h / 3, w / 2, 0.2);
                sound(level, pos, SoundEvents.SMITHING_TABLE_USE, VOLUME, 0.6F);
            }
            // Мечник: рассекающий удар; звук — общий для подъёма тени (MoonEffects.rise)
            default -> level.sendParticles(ParticleTypes.SWEEP_ATTACK, pos.x, pos.y + h / 2, pos.z, 1, 0, 0, 0, 0);
        }
    }

    private static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
    }
}
