package com.moonDark.army;

import com.moonDark.MoonDark;
import com.moonDark.entity.ShadowRole;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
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
                || mob.tickCount % 5 != 0 || !mob.isAlive() || mob.isNoAi() || !Warriors.isWarrior(mob)
                || Warriors.role(mob) != ShadowRole.SWORDSMAN) return;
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
        float damage = mob.getAttribute(Attributes.ATTACK_DAMAGE) == null ? 2 : (float) mob.getAttributeValue(Attributes.ATTACK_DAMAGE);
        for (var victim : victims) victim.hurt(mob.damageSources().mobAttack(mob), damage);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, mob.getX(), mob.getY() + 1, mob.getZ(), 8, 1, .2, 1, 0);
    }
}
