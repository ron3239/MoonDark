package com.moonDark.army;

import com.moonDark.stats.ArmyManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;


/**
 * Строй армии: у каждого воина своё место дугой позади Монарха, а не общая точка «у ног».
 * Ряды расходятся веером; при «Собраться» строй плотнее. Танки держат фронт — их дуга впереди.
 */
public final class Formation {

    /** Воинов в одном ряду. */
    private static final int PER_ROW = 7;
    /** Угол между соседями в ряду, градусы. */
    private static final float SPREAD = 30F;
    private static final double FIRST_ROW = 4.0;
    private static final double ROW_STEP = 2.5;
    private static final double GATHER_SCALE = 0.55;

    private Formation() {
    }

    /** Место воина в строю (мировые координаты, высота владельца). */
    public static Vec3 slot(Mob warrior, Player owner, boolean gather) {
        boolean front = WarriorRoles.frontLine(warrior);
        int index = index(warrior, owner, front);
        int row = index / PER_ROW;
        int inRow = index % PER_ROW;
        // 0, -1, +1, -2, +2 ... — центр ряда прямо за спиной (у танков — прямо перед игроком)
        int side = (inRow + 1) / 2 * (inRow % 2 == 0 ? 1 : -1);
        float angle = owner.yBodyRot + (front ? 0F : 180F) + side * SPREAD + (row % 2) * SPREAD / 2;
        double radius = (FIRST_ROW + row * ROW_STEP) * (gather ? GATHER_SCALE : 1.0);
        double rad = Math.toRadians(angle);
        return new Vec3(owner.getX() - Mth.sin((float) rad) * radius, owner.getY(), owner.getZ() + Mth.cos((float) rad) * radius);
    }

    /**
     * Телепорт отставшего воина сразу на его место в строю.
     * Раньше все воины ставились в точку владельца — внутрь игрока и друг в друга — и разлетались
     * от столкновений. Место ищется на твёрдом блоке, где помещается хитбокс воина; если у дуги
     * места нет (стены, обрыв), — ближе к владельцу, в крайнем случае — к нему самому.
     */
    public static void teleportToSlot(Mob warrior, Player owner, boolean gather) {
        Vec3 pos = safeSpot(warrior, owner, gather);
        warrior.teleportTo(pos.x, pos.y, pos.z);
        warrior.setDeltaMovement(Vec3.ZERO);
        warrior.fallDistance = 0;
        warrior.getNavigation().stop();
    }

    private static Vec3 safeSpot(Mob warrior, Player owner, boolean gather) {
        Vec3 slot = slot(warrior, owner, gather);
        Level level = owner.level();
        for (double k : new double[]{1.0, 0.6, 0.3}) {
            double x = owner.getX() + (slot.x - owner.getX()) * k;
            double z = owner.getZ() + (slot.z - owner.getZ()) * k;
            BlockPos base = BlockPos.containing(x, owner.getY(), z);
            for (int dy : new int[]{0, 1, -1, 2, -2, 3, -3}) {
                BlockPos pos = base.above(dy);
                BlockPos below = pos.below();
                if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) continue;
                AABB box = warrior.getDimensions(warrior.getPose()).makeBoundingBox(x, pos.getY(), z);
                if (level.noCollision(warrior, box) && !level.containsAnyLiquid(box)) {
                    return new Vec3(x, pos.getY(), z);
                }
            }
        }
        return owner.position();
    }

    /** Порядковый номер воина среди своей дуги (передней или задней); устойчив, пока состав не меняется. */
    private static int index(Mob warrior, Player owner, boolean front) {
        if (!owner.level().isClientSide) {
            int i = 0;
            for (Mob other : ArmyManager.getArmy(owner).getAllActiveWarriors()) {
                if (other == warrior) return i;
                if (WarriorRoles.frontLine(other) == front) i++;
            }
        }
        return Math.floorMod(warrior.getUUID().hashCode(), PER_ROW * 3);
    }
}
