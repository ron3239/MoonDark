package com.moonDark.entity.ai;

import com.moonDark.entity.ShadowEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;

import java.util.EnumSet;

public class OwnerHurtByTargetGoalCustom extends TargetGoal {
    private final ShadowEntity shadow;
    private LivingEntity attacker;
    private int timestamp;

    public OwnerHurtByTargetGoalCustom(ShadowEntity shadow) {
        super(shadow, true);
        this.shadow = shadow;
        this.setFlags(EnumSet.of(Flag.TARGET));
    }

    @Override
    public boolean canUse() {
        if (shadow.getOwner() == null) return false;
        LivingEntity owner = shadow.getOwner();
        this.attacker = owner.getLastHurtByMob();
        int lastHurtTime = owner.getLastHurtByMobTimestamp();
        return lastHurtTime != this.timestamp && this.attacker != null && this.canAttack(attacker, TargetingConditions.DEFAULT);
    }

    @Override
    public void start() {
        shadow.setTarget(attacker);
        if (shadow.getOwner() != null) {
            this.timestamp = shadow.getOwner().getLastHurtByMobTimestamp();
        }
        super.start();
    }

}