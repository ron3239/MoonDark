package com.moonDark.army;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.player.Player;

import java.util.EnumSet;

/**
 * Цель воина — тот, кто ударил владельца, или тот, кого бьёт владелец
 * (как у прирученного волка, но для любого моба).
 */
public class OwnerDefenseTargetGoal extends TargetGoal {

    private LivingEntity candidate;
    private int lastHurtBy;
    private int lastHurt;

    public OwnerDefenseTargetGoal(Mob mob) {
        super(mob, false);
        this.setFlags(EnumSet.of(Flag.TARGET));
    }

    @Override
    public boolean canUse() {
        Player owner = Warriors.ownerPlayer(mob);
        if (owner == null) return false;
        LivingEntity attacker = owner.getLastHurtByMob();
        if (attacker != null && owner.getLastHurtByMobTimestamp() != lastHurtBy && valid(attacker)) {
            candidate = attacker;
            lastHurtBy = owner.getLastHurtByMobTimestamp();
            return true;
        }
        LivingEntity victim = owner.getLastHurtMob();
        if (victim != null && owner.getLastHurtMobTimestamp() != lastHurt && valid(victim)) {
            candidate = victim;
            lastHurt = owner.getLastHurtMobTimestamp();
            return true;
        }
        return false;
    }

    private boolean valid(LivingEntity target) {
        return target.isAlive() && !Warriors.isAlly(mob, target) && Warriors.mayEngage(mob, target)
                && canAttack(target, TargetingConditions.DEFAULT);
    }

    @Override
    public void start() {
        mob.setTarget(candidate);
        super.start();
    }
}
