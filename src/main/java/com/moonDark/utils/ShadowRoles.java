package com.moonDark.utils;

import com.moonDark.army.Warriors;
import com.moonDark.entity.ShadowAssignments;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.entity.ShadowRole;
import net.minecraft.world.entity.LivingEntity;

/** Класс воина: у готового воина — его собственный, у моба — только из назначений ({@link ShadowAssignments}). */
public final class ShadowRoles {

    private ShadowRoles() {
    }

    public static ShadowRole determine(LivingEntity mob) {
        if (mob instanceof ShadowEntity || Warriors.isWarrior(mob)) return Warriors.role(mob);
        return ShadowAssignments.role(mob.getType());
    }
}
