package com.moonDark.army;

import net.minecraft.world.entity.Mob;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

import java.util.EnumSet;

/**
 * Выполнение приказа армии любым воином (шаблоном или взломанным мобом):
 * следовать за владельцем или держать позицию.
 * Высший приоритет движения, поэтому приказ важнее обычного блуждания и преследования.
 */
public class ArmyOrderGoal extends Goal {

    /** Ближе этого воин за владельцем не идёт. */
    private static final double FOLLOW_MIN = 4.0;
    /** Дальше этого — телепорт к владельцу (как у прирученных волков). */
    private static final double TELEPORT_DISTANCE = 32.0;
    /** В режиме удержания воин бьёт только тех, кто ближе этого к точке. */
    private static final double HOLD_REACH = 4.0;

    private final Mob warrior;

    public ArmyOrderGoal(Mob warrior) {
        this.warrior = warrior;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        Player owner = Warriors.ownerPlayer(warrior);
        if (owner == null) return false;
        return switch (Warriors.order(warrior)) {
            case HOLD -> true;
            case FOLLOW, GATHER -> warrior.getTarget() == null && warrior.distanceToSqr(owner) > FOLLOW_MIN * FOLLOW_MIN;
            case ATTACK -> false;
        };
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void tick() {
        Player owner = Warriors.ownerPlayer(warrior);
        if (owner == null) return;
        if (Warriors.order(warrior) == ArmyOrder.HOLD) {
            BlockPos hold = Warriors.holdPos(warrior);
            if (hold == null) {
                Warriors.setHoldPos(warrior, warrior.blockPosition());
                return;
            }
            LivingEntity target = warrior.getTarget();
            if (target != null && target.distanceToSqr(hold.getX() + 0.5, hold.getY(), hold.getZ() + 0.5) > HOLD_REACH * HOLD_REACH) {
                warrior.setTarget(null); // не уходить с позиции за далёкой целью
            }
            if (warrior.distanceToSqr(hold.getX() + 0.5, hold.getY(), hold.getZ() + 0.5) > 2.0) {
                warrior.getNavigation().moveTo(hold.getX() + 0.5, hold.getY(), hold.getZ() + 0.5, 1.2);
            } else {
                warrior.getNavigation().stop();
            }
            return;
        }
        double distSq = warrior.distanceToSqr(owner);
        if (distSq > TELEPORT_DISTANCE * TELEPORT_DISTANCE && warrior.level() == owner.level()) {
            warrior.teleportTo(owner.getX(), owner.getY(), owner.getZ());
            warrior.getNavigation().stop();
            return;
        }
        double speed = Warriors.order(warrior) == ArmyOrder.GATHER ? 1.6 : 1.2;
        warrior.getNavigation().moveTo(owner, speed);
    }
}
