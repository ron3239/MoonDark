package com.moonDark.entity.ai;

import com.moonDark.entity.ShadowEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/**
 * Бой шаблонного воина с замахом: анимация начинается сразу, удар приходится на {@code windup}-й тик —
 * когда оружие видно у цели. Приказы армии важнее: они занимают те же флаги движения и взгляда.
 */
public class ShadowStrikeGoal extends Goal {

    private final ShadowEntity mob;
    private final double speed, reach;
    private final int windup, interval;
    private final String[] anims;
    private int swing = -1, wait, repath, next;

    /** @param reach запас досягаемости от края цели, блоки; @param interval тики между ударами */
    public ShadowStrikeGoal(ShadowEntity mob, double speed, double reach, int windup, int interval, String... anims) {
        this.mob = mob;
        this.speed = speed;
        this.reach = reach;
        this.windup = windup;
        this.interval = interval;
        this.anims = anims;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = mob.getTarget();
        return target != null && target.isAlive();
    }

    @Override
    public void start() {
        mob.setAggressive(true);
        repath = 0;
    }

    @Override
    public void stop() {
        swing = -1;
        mob.setAggressive(false);
        mob.getNavigation().stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    private boolean near(LivingEntity target, double extra) {
        return mob.getBoundingBox().inflate(reach + extra, 0.8, reach + extra).intersects(target.getBoundingBox());
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (target == null) return;
        if (wait > 0) wait--;
        mob.getLookControl().setLookAt(target, 30, 30);
        if (swing >= 0) {
            if (--swing < 0 && target.isAlive() && near(target, 0.8) && mob.hasLineOfSight(target)) mob.strike(target);
            return;
        }
        if (near(target, 0) && mob.getSensing().hasLineOfSight(target)) {
            mob.getNavigation().stop();
            if (wait <= 0) {
                wait = interval;
                swing = windup;
                mob.play(anims[next++ % anims.length]);
            }
        } else if (--repath <= 0) {
            repath = 6 + mob.getRandom().nextInt(6);
            mob.getNavigation().moveTo(target, speed);
        }
    }
}
