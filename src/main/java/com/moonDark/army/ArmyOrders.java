package com.moonDark.army;

import com.moonDark.entity.ShadowEntity;
import com.moonDark.entity.ShadowRole;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** Применение массовых приказов армии на сервере. */
public final class ArmyOrders {

    /** Дальность выбора цели под прицелом, блоки. */
    private static final double TARGET_RANGE = 64.0;

    private ArmyOrders() {
    }

    /**
     * Отдать приказ воинам игрока.
     *
     * @param filter класс воинов или {@code null} — все
     * @return сколько воинов получили приказ
     */
    public static int apply(ServerPlayer player, ArmyOrder order, @Nullable ShadowRole filter) {
        if (!PlayerClasses.isMonarch(player)) return 0;
        ShadowArmy army = ArmyManager.getArmy(player);
        List<Mob> warriors = new ArrayList<>();
        for (Mob w : army.getAllActiveWarriors()) {
            if (w.isAlive() && (filter == null || Warriors.role(w) == filter)) warriors.add(w);
        }
        LivingEntity target = null;
        if (order == ArmyOrder.ATTACK) {
            target = targetUnderCrosshair(player);
            if (target == null) {
                player.displayClientMessage(Component.translatable("message.moon_dark.army.no_target"), true);
                return 0;
            }
        }
        for (Mob w : warriors) {
            Warriors.setOrder(w, order);
            if (target != null) w.setTarget(target);
            if (order == ArmyOrder.GATHER && w.level() == player.level() && w.distanceTo(player) > 32) {
                w.teleportTo(player.getX(), player.getY(), player.getZ());
            }
        }
        player.displayClientMessage(Component.translatable("message.moon_dark.army.order",
                Component.translatable("army_order.moon_dark." + order.id()), warriors.size()), true);
        return warriors.size();
    }

    @Nullable
    private static LivingEntity targetUnderCrosshair(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(TARGET_RANGE));
        AABB box = player.getBoundingBox().expandTowards(player.getLookAngle().scale(TARGET_RANGE)).inflate(1.0);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eye, end, box,
                e -> e instanceof LivingEntity && e.isAlive() && !Warriors.isAlly(e, player) && e != player,
                TARGET_RANGE * TARGET_RANGE);
        Entity entity = hit == null ? null : hit.getEntity();
        return entity instanceof LivingEntity living ? living : null;
    }
}
