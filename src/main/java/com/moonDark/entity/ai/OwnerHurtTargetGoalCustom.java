package com.moonDark.entity.ai;

import com.moonDark.entity.ShadowEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;

import java.util.EnumSet;

public class OwnerHurtTargetGoalCustom extends TargetGoal {
    private final ShadowEntity shadow;
    private LivingEntity target;
    private int timestamp;

    public OwnerHurtTargetGoalCustom(ShadowEntity shadow) {
        super(shadow, false);
        this.shadow = shadow;
        this.setFlags(EnumSet.of(Flag.TARGET));
    }

    @Override
    public boolean canUse() {
        if (shadow.getOwner() == null) return false;
        LivingEntity owner = shadow.getOwner();
        this.target = owner.getLastHurtMob();
        int lastHurtTime = owner.getLastHurtMobTimestamp();
        return lastHurtTime != this.timestamp && this.target != null && this.canAttack(target, TargetingConditions.DEFAULT);
    }

    @Override
    public void start() {
        shadow.setTarget(target);
        if (shadow.getOwner() != null) {
            this.timestamp = shadow.getOwner().getLastHurtMobTimestamp();
        }
        super.start();
    }
}