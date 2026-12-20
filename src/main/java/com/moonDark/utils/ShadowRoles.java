package com.moonDark.utils;

import com.moonDark.army.Warriors;
import com.moonDark.entity.ShadowAssignments;
import com.moonDark.entity.WarriorType;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.entity.ShadowRole;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/**
 * Шаблон задаётся явно. Теги назначают роль без замены оригинальной сущности.
 */
public final class ShadowRoles {

    private ShadowRoles() {
    }

    public static TagKey<EntityType<?>> tag(ShadowRole role) {
        return TagKey.create(Registries.ENTITY_TYPE,
                ResourceLocation.fromNamespaceAndPath("moon_dark", "shadow_role/" + role.id()));
    }

    public static ShadowRole determine(LivingEntity mob) {
        if (mob instanceof ShadowEntity || Warriors.isWarrior(mob)) return Warriors.role(mob);
        WarriorType template = ShadowAssignments.template(mob.getType());
        if (template != null) return template == WarriorType.MAGE ? ShadowRole.MAGE : ShadowRole.SWORDSMAN;
        for (ShadowRole role : ShadowRole.values()) {
            if (mob.getType().is(tag(role))) return role;
        }
        return ShadowRole.UNASSIGNED;
    }
}
