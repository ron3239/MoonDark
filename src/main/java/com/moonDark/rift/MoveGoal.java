package com.moonDark.rift;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Predicate;

/**
 * Бой из заранее описанных приёмов: моб подходит к цели и берёт первый приём, который сейчас уместен и
 * перезарядился. Приём — анимация «action», длина в тиках и действие на каждом тике; пока он идёт,
 * моб стоит. Порядок приёмов — их важность.
 */
public class MoveGoal extends Goal {

    @FunctionalInterface
    public interface OnTick {
        void run(LivingEntity target, int tick);
    }

    private static final class Move {
        String anim;
        int length, cooldown;
        long readyAt;
        Predicate<LivingEntity> when;
        OnTick act;
    }

    private final RiftMob mob;
    private final double speed, stop;
    private final int rest;
    private final List<Move> moves = new ArrayList<>();
    private Move current;
    private int tick, wait, repath;

    /** @param stop на каком расстоянии от края цели перестать подходить; @param rest передышка между приёмами, тики */
    public MoveGoal(RiftMob mob, double speed, double stop, int rest) {
        this.mob = mob;
        this.speed = speed;
        this.stop = stop;
        this.rest = rest;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    public MoveGoal move(String anim, int length, int cooldown, Predicate<LivingEntity> when, OnTick act) {
        Move m = new Move();
        m.anim = anim;
        m.length = length;
        m.cooldown = cooldown;
        m.when = when;
        m.act = act;
        moves.add(m);
        return this;
    }

    public boolean acting() {
        return current != null;
    }

    @Override
    public boolean canUse() {
        LivingEntity t = mob.getTarget();
        return t != null && t.isAlive() && mob.canAttack(t) && !mob.busy();
    }

    @Override
    public boolean canContinueToUse() {
        return !mob.busy() && (current != null || canUse());
    }

    @Override
    public void stop() {
        current = null;
        mob.getNavigation().stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (current != null) {
            mob.getNavigation().stop();
            current.act.run(target, tick);
            if (current != null && ++tick >= current.length) {
                current = null;
                wait = rest;
            }
            return;
        }
        if (target == null) return;
        mob.getLookControl().setLookAt(target, 30, 30);
        if (wait > 0) wait--;
        long now = mob.level().getGameTime();
        if (wait <= 0 && mob.getSensing().hasLineOfSight(target)) {
            for (Move m : moves) {
                if (now < m.readyAt || !m.when.test(target)) continue;
                current = m;
                tick = 0;
                m.readyAt = now + m.length + m.cooldown;
                mob.getNavigation().stop();
                mob.triggerAnim("action", m.anim);
                return;
            }
        }
        if (mob.inReach(target, stop)) mob.getNavigation().stop();
        else if (--repath <= 0) {
            repath = 8 + mob.getRandom().nextInt(6);
            mob.getNavigation().moveTo(target, speed);
        }
    }
}
