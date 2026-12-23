package com.moonDark.army;

import com.moonDark.MoonDark;
import com.moonDark.entity.ShadowRole;
import com.moonDark.config.MoonDarkConfig;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid = MoonDark.MOD_ID)
public final class SkillCombat {
    private SkillCombat() {}

    static boolean ready(Mob warrior, WarriorSkill skill, int cooldown) {
        var data = warrior.getPersistentData();
        String key = "moon_dark_skill_" + skill.id;
        long now = warrior.level().getGameTime();
        if (now < data.getLong(key)) return false;
        data.putLong(key, now + cooldown);
        return true;
    }

    public static boolean enemy(Mob warrior, LivingEntity other) {
        return other != warrior && other.isAlive() && !(other instanceof Player)
                && !Warriors.isWarrior(other) && !Warriors.isAlly(warrior, other)
                && !warrior.isAlliedTo(other) && (other == warrior.getTarget() || other instanceof Enemy);
    }

    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)
                || mob.tickCount % 5 != 0 || !mob.isAlive() || mob.isNoAi() || !Warriors.isWarrior(mob)) return;
        ShadowRole role = Warriors.role(mob);
        if (role == ShadowRole.HEALER) {
            healer(mob, level);
            return;
        }
        if (role == ShadowRole.TANK) {
            tank(mob, level);
            return;
        }
        if (role != ShadowRole.SWORDSMAN) return;
        LivingEntity target = mob.getTarget();
        if (target == null || !enemy(mob, target) || !Warriors.mayEngage(mob, target)
                || !mob.hasLineOfSight(target)) return;
        double d = mob.distanceToSqr(target);
        if (d >= 16 && d <= 81 && mob.onGround() && Warriors.order(mob) != ArmyOrder.HOLD
                && WarriorSkill.DASH.active(mob) && ready(mob, WarriorSkill.DASH, 100)) {
            var dir = target.position().subtract(mob.position()).multiply(1, 0, 1).normalize();
            mob.setDeltaMovement(dir.scale(1.15).add(0, 0.15, 0));
            mob.hasImpulse = true;
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, mob.getX(), mob.getY() + 1, mob.getZ(), 16, .3, .4, .3, .08);
        }
        if (d > 9 || !WarriorSkill.WHIRLWIND.active(mob)) return;
        var victims = level.getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(3),
                e -> enemy(mob, e) && mob.distanceToSqr(e) <= 9 && mob.hasLineOfSight(e));
        if (victims.size() < 2 || !ready(mob, WarriorSkill.WHIRLWIND, 120)) return;
        float damage = damage(mob);
        for (var victim : victims) victim.hurt(mob.damageSources().mobAttack(mob), damage);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, mob.getX(), mob.getY() + 1, mob.getZ(), 8, 1, .2, 1, 0);
    }

    private static float damage(Mob mob) {
        return mob.getAttribute(Attributes.ATTACK_DAMAGE) == null ? 2 : (float) mob.getAttributeValue(Attributes.ATTACK_DAMAGE);
    }

    // ===== Танк =====

    private static final String BASTION_UNTIL = "moon_dark_bastion_until";
    private static final ResourceLocation BASTION_ID = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "skill_bastion");

    /** Стойка «Бастион» сейчас держится: урон вдвое меньше, танк стоит на месте. */
    static boolean bastion(Mob mob) {
        return mob.level().getGameTime() < mob.getPersistentData().getLong(BASTION_UNTIL);
    }

    private static void tank(Mob mob, ServerLevel level) {
        AttributeInstance speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && !bastion(mob)) speed.removeModifier(BASTION_ID);
        var near = level.getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(8),
                e -> enemy(mob, e) && mob.distanceToSqr(e) <= 64);
        if (near.isEmpty()) return;
        // Агр: враги, которые бьют не танка, переключаются на него
        if (WarriorSkill.TAUNT.active(mob)) {
            var others = near.stream().filter(e -> e instanceof Mob m && m.getTarget() != null && m.getTarget() != mob && mob.hasLineOfSight(m)).toList();
            if (!others.isEmpty() && ready(mob, WarriorSkill.TAUNT, 160)) {
                for (LivingEntity e : others) {
                    ((Mob) e).setTarget(mob);
                    level.sendParticles(ParticleTypes.ANGRY_VILLAGER, e.getX(), e.getY() + e.getBbHeight() + 0.3, e.getZ(), 1, 0, 0, 0, 0);
                }
                mob.playSound(SoundEvents.SHIELD_BLOCK, 1, 0.6F);
            }
        }
        long close = near.stream().filter(e -> mob.distanceToSqr(e) <= 12.25).count();
        // Бастион: ранен и окружён — встаёт в стойку на 5 с
        if (close > 0 && mob.getHealth() < mob.getMaxHealth() * 0.5F && !bastion(mob)
                && WarriorSkill.BASTION.active(mob) && ready(mob, WarriorSkill.BASTION, 300)) {
            mob.getPersistentData().putLong(BASTION_UNTIL, level.getGameTime() + 100);
            if (speed != null) speed.addOrUpdateTransientModifier(new AttributeModifier(BASTION_ID, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            mob.getNavigation().stop();
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, mob.getX(), mob.getY() + 0.2, mob.getZ(), 40, 0.8, 0.1, 0.8, 0.02);
            mob.playSound(SoundEvents.ANVIL_LAND, 0.4F, 0.6F);
        }
        // Удар по земле
        if (close >= 2 && mob.onGround() && WarriorSkill.SLAM.active(mob) && ready(mob, WarriorSkill.SLAM, 160)) {
            for (LivingEntity e : near) {
                if (mob.distanceToSqr(e) > 12.25) continue;
                e.hurt(mob.damageSources().mobAttack(mob), damage(mob) * 0.8F);
                e.push(0, 0.35, 0);
                e.hurtMarked = true;
            }
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, mob.getBlockStateOn()), mob.getX(), mob.getY() + 0.1, mob.getZ(), 60, 1.8, 0.1, 1.8, 0.1);
            mob.playSound(SoundEvents.GENERIC_EXPLODE.value(), 0.5F, 1.4F);
        }
    }

    // ===== Целитель =====

    private static void healer(Mob mob, ServerLevel level) {
        double range = MoonDarkConfig.HEALER_RANGE.get();
        // Перекачка: танк при смерти получает вдвое больше, чем отдал целитель
        if (mob.getHealth() > 4 && WarriorSkill.TRANSFUSE.active(mob)) {
            var tank = level.getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(range), e -> e != mob && e.isAlive()
                    && Warriors.isWarrior(e) && Warriors.isAlly(mob, e) && Warriors.role(e) == ShadowRole.TANK
                    && e.getHealth() < e.getMaxHealth() * 0.3F).stream().findFirst().orElse(null);
            if (tank != null && ready(mob, WarriorSkill.TRANSFUSE, 1200)) {
                float given = mob.getHealth() - 1;
                mob.setHealth(1);
                tank.heal(given * 2);
                WarriorRoles.thread(level, mob, tank);
                tank.playSound(SoundEvents.TOTEM_USE, 0.4F, 1.4F);
            }
        }
        // Купол: трое и больше раненых рядом — лечение области
        if (WarriorSkill.DOME.active(mob)) {
            var wounded = level.getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(6),
                    e -> e.isAlive() && (e == mob || Warriors.isAlly(mob, e)) && e.getHealth() < e.getMaxHealth() * 0.8F);
            if (wounded.size() >= 3 && ready(mob, WarriorSkill.DOME, 240)) {
                for (LivingEntity e : wounded) e.heal((float) (e.getMaxHealth() * MoonDarkConfig.HEALER_HEAL_FRACTION.get()));
                for (int i = 0; i < 48; i++) {
                    double a = Math.PI * 2 * i / 48;
                    level.sendParticles(ParticleTypes.WITCH, mob.getX() + Math.cos(a) * 6, mob.getY() + 0.2, mob.getZ() + Math.sin(a) * 6, 1, 0, 0.1, 0, 0);
                }
                mob.playSound(SoundEvents.BEACON_ACTIVATE, 0.6F, 1.6F);
            }
        }
        // Очищение: снимает вредные эффекты с Монарха или воина
        if (WarriorSkill.CLEANSE.active(mob)) {
            var sick = level.getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(range),
                    e -> e.isAlive() && (e == mob || Warriors.isAlly(mob, e)) && e.getActiveEffects().stream().anyMatch(SkillCombat::harmful));
            if (!sick.isEmpty() && ready(mob, WarriorSkill.CLEANSE, 120)) {
                LivingEntity e = sick.getFirst();
                e.getActiveEffects().stream().filter(SkillCombat::harmful).map(MobEffectInstance::getEffect).toList().forEach(e::removeEffect);
                WarriorRoles.thread(level, mob, e);
            }
        }
    }

    private static boolean harmful(MobEffectInstance effect) {
        return effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL;
    }
}
