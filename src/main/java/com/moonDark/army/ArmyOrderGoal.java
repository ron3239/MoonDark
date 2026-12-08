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

    /** Воин на своём месте в строю ({@link Formation}), если ближе этого. */
    private static final double SLOT_REACHED = 0.9;
    /** Дальше этого — телепорт к владельцу (как у прирученных волков). */
    private static final double TELEPORT_DISTANCE = 32.0;
    /** В режиме удержания воин бьёт только тех, кто ближе этого к точке. */
    private static final double HOLD_REACH = 4.0;

    private final Mob warrior;

    public ArmyOrderGoal(Mob warrior) {
        this.warrior = warrior;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    /**
     * «Следовать» и «Собраться» держат цель активной всё время, пока нет врага: воин стоит на своём
     * месте в строю, а не бродит (случайное блуждание иначе подводит его вплотную к игроку).
     */
    @Override
    public boolean canUse() {
        Player owner = Warriors.ownerPlayer(warrior);
        if (owner == null) return false;
        return switch (Warriors.order(warrior)) {
            case HOLD -> true;
            case FOLLOW -> warrior.getTarget() == null;
            case GATHER -> {
                // Дальняя цель при сборе бросается: сначала к владельцу
                if (!Warriors.mayEngage(warrior, warrior.getTarget())) warrior.setTarget(null);
                yield warrior.getTarget() == null;
            }
            case ATTACK -> false;
        };
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void stop() {
        warrior.getNavigation().stop();
    }

    private double distanceToSlotSqr(Player owner) {
        net.minecraft.world.phys.Vec3 slot = Formation.slot(warrior, owner, Warriors.order(warrior) == ArmyOrder.GATHER);
        double dx = warrior.getX() - slot.x;
        double dz = warrior.getZ() - slot.z;
        return dx * dx + dz * dz;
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
            Formation.teleportToSlot(warrior, owner, Warriors.order(warrior) == ArmyOrder.GATHER);
            return;
        }
        boolean gather = Warriors.order(warrior) == ArmyOrder.GATHER;
        if (distanceToSlotSqr(owner) <= SLOT_REACHED * SLOT_REACHED) {
            warrior.getNavigation().stop(); // на месте: стоит и смотрит по сторонам
            return;
        }
        net.minecraft.world.phys.Vec3 slot = Formation.slot(warrior, owner, gather);
        double speed = gather ? 1.6 : (distSq > 144 ? 1.4 : 1.15);
        // Навигация ведёт к центру блока; последние шаги — прямо в точку места, иначе строй «плывёт»
        if (distanceToSlotSqr(owner) < 2.5 * 2.5) {
            warrior.getNavigation().stop();
            warrior.getMoveControl().setWantedPosition(slot.x, warrior.getY(), slot.z, 1.0);
            return;
        }
        // Путь к месту в строю пересчитывается раз в полсекунды: владелец движется, строй вместе с ним
        if (warrior.tickCount % 10 == 0 || warrior.getNavigation().isDone()) {
            warrior.getNavigation().moveTo(slot.x, slot.y, slot.z, speed);
        }
    }
}
