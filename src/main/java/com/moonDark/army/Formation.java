package com.moonDark.army;

import com.moonDark.stats.ArmyManager;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Строй армии: у каждого воина своё место дугой позади Монарха, а не общая точка «у ног».
 * Ряды расходятся веером; при «Собраться» строй плотнее.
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
        int index = index(warrior, owner);
        int row = index / PER_ROW;
        int inRow = index % PER_ROW;
        // 0, -1, +1, -2, +2 ... — центр ряда прямо за спиной
        int side = (inRow + 1) / 2 * (inRow % 2 == 0 ? 1 : -1);
        float angle = owner.yBodyRot + 180F + side * SPREAD + (row % 2) * SPREAD / 2;
        double radius = (FIRST_ROW + row * ROW_STEP) * (gather ? GATHER_SCALE : 1.0);
        double rad = Math.toRadians(angle);
        return new Vec3(owner.getX() - Mth.sin((float) rad) * radius, owner.getY(), owner.getZ() + Mth.cos((float) rad) * radius);
    }

    /** Порядковый номер воина в армии владельца (устойчивый, пока состав не меняется). */
    private static int index(Mob warrior, Player owner) {
        if (!owner.level().isClientSide) {
            List<Mob> all = ArmyManager.getArmy(owner).getAllActiveWarriors();
            int i = all.indexOf(warrior);
            if (i >= 0) return i;
        }
        return Math.floorMod(warrior.getUUID().hashCode(), PER_ROW * 3);
    }
}
