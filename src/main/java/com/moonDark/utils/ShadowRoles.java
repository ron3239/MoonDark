package com.moonDark.utils;

import com.moonDark.config.MoonDarkConfig;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.entity.ShadowRole;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.AbstractVillager;

/**
 * Правило «по мобу» (геймкарта, раздел 5; вопрос В33): какой класс воина даёт убитый моб.
 * <ol>
 *     <li>Тег датапака {@code moon_dark:shadow_role/<роль>} важнее всего — так правятся исключения
 *     и подхватываются мобы других модов. По умолчанию ведьма и эвокер — целители.</li>
 *     <li>Дальняя атака — маг. Используется существующая проверка {@link WarriorTypeDetector}
 *     (тип моба и оружие в руке по NBT) без изменений.</li>
 *     <li>Житель — ремесленник с шансом из конфига.</li>
 *     <li>Много здоровья или крупный размер — танк.</li>
 *     <li>Остальные — мечники.</li>
 * </ol>
 */
public final class ShadowRoles {

    private ShadowRoles() {
    }

    public static TagKey<EntityType<?>> tag(ShadowRole role) {
        return TagKey.create(Registries.ENTITY_TYPE,
                ResourceLocation.fromNamespaceAndPath("moon_dark", "shadow_role/" + role.id()));
    }

    public static ShadowRole determine(LivingEntity mob) {
        if (mob instanceof ShadowEntity shadow) return shadow.getRole();
        for (ShadowRole role : ShadowRole.values()) {
            if (mob.getType().is(tag(role))) return role;
        }
        if (WarriorTypeDetector.hasRangedAttack(mob)) return ShadowRole.MAGE;
        if (mob instanceof AbstractVillager
                && mob.getRandom().nextDouble() < MoonDarkConfig.CRAFTSMAN_CHANCE.get()) {
            return ShadowRole.CRAFTSMAN;
        }
        if (mob.getMaxHealth() >= MoonDarkConfig.TANK_MIN_HEALTH.get()
                || mob.getBbWidth() + 1.0E-4 >= MoonDarkConfig.TANK_MIN_WIDTH.get()) { // ширина float: 1.4F < 1.4
            return ShadowRole.TANK;
        }
        return ShadowRole.SWORDSMAN;
    }
}
