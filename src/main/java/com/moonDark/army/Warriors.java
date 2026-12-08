package com.moonDark.army;

import com.moonDark.attachment.ModAttachments;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.entity.ShadowRole;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Единый доступ к данным воина армии — и для шаблонных воинов MoonDark ({@link ShadowEntity}),
 * и для взломанных настоящих мобов ({@link ShadowBond}).
 */
public final class Warriors {

    private Warriors() {
    }

    @Nullable
    public static ShadowBond bond(Entity entity) {
        ShadowBond bond = entity.getExistingDataOrNull(ModAttachments.SHADOW_BOND);
        return bond != null && bond.isBound() ? bond : null;
    }

    /** Воин армии: шаблон с владельцем или взломанный моб. */
    public static boolean isWarrior(Entity entity) {
        if (entity instanceof ShadowEntity shadow) return shadow.getOwnerUUID() != null;
        return bond(entity) != null;
    }

    @Nullable
    public static UUID owner(Entity entity) {
        if (entity instanceof ShadowEntity shadow) return shadow.getOwnerUUID();
        ShadowBond bond = bond(entity);
        return bond == null ? null : bond.owner;
    }

    @Nullable
    public static Player ownerPlayer(Entity entity) {
        UUID owner = owner(entity);
        return owner == null ? null : entity.level().getPlayerByUUID(owner);
    }

    @Nullable
    public static String recordId(Entity entity) {
        if (entity instanceof ShadowEntity shadow) return shadow.getRecordId();
        ShadowBond bond = bond(entity);
        return bond == null ? null : bond.recordId;
    }

    public static ShadowRole role(Entity entity) {
        if (entity instanceof ShadowEntity shadow) return shadow.getRole();
        ShadowBond bond = bond(entity);
        return bond == null ? ShadowRole.SWORDSMAN : bond.role;
    }

    public static ArmyOrder order(Mob mob) {
        if (mob instanceof ShadowEntity shadow) return shadow.getOrder();
        ShadowBond bond = bond(mob);
        return bond == null ? ArmyOrder.FOLLOW : bond.order;
    }

    public static void setOrder(Mob mob, ArmyOrder order) {
        if (mob instanceof ShadowEntity shadow) {
            shadow.setOrder(order);
            return;
        }
        ShadowBond bond = bond(mob);
        if (bond == null) return;
        bond.order = order;
        bond.holdPos = order == ArmyOrder.HOLD ? mob.blockPosition() : null;
        if (order == ArmyOrder.HOLD || order == ArmyOrder.GATHER) mob.getNavigation().stop();
        if (order == ArmyOrder.GATHER) mob.setTarget(null);
    }

    @Nullable
    public static BlockPos holdPos(Mob mob) {
        if (mob instanceof ShadowEntity shadow) return shadow.getHoldPos();
        ShadowBond bond = bond(mob);
        return bond == null ? null : bond.holdPos;
    }

    public static void setHoldPos(Mob mob, @Nullable BlockPos pos) {
        if (mob instanceof ShadowEntity shadow) {
            shadow.setHoldPos(pos);
            return;
        }
        ShadowBond bond = bond(mob);
        if (bond != null) bond.holdPos = pos;
    }

    /**
     * Свои: владелец воина или другой воин того же владельца.
     * Воин не нападает на своих, и свои не становятся его целью.
     */
    /** «Собраться»: бить можно только того, кто вплотную, — за дальними целями воин не бежит. */
    public static final double GATHER_REACH = 3.5;

    /**
     * Может ли воин взять эту цель при текущем приказе. При «Собраться» — только вплотную (правки 8:
     * зомби шли к игроку и тут же переключались на монстра в стороне).
     */
    public static boolean mayEngage(Mob mob, @Nullable Entity target) {
        if (target == null) return true;
        return order(mob) != ArmyOrder.GATHER || mob.distanceToSqr(target) <= GATHER_REACH * GATHER_REACH;
    }

    public static boolean isAlly(Entity warrior, @Nullable Entity other) {
        if (other == null) return false;
        UUID owner = owner(warrior);
        if (owner == null) return false;
        if (other.getUUID().equals(owner)) return true;
        return owner.equals(owner(other));
    }
}
