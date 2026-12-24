package com.moonDark.entity;

import net.minecraft.network.chat.Component;

/**
 * Класс воина армии (геймкарта, раздел 5, «Классы воинов»).
 * <p>
 * Роль определяется убитым мобом ({@link com.moonDark.utils.ShadowRoles}) и меняет
 * характеристики; базовое поведение танка, целителя и ремесленника — {@link com.moonDark.army.WarriorRoles}.
 * Облик — свой или готовый шаблон класса ({@link WarriorType#body}) — задаёт {@link ShadowAssignments}.
 */
public enum ShadowRole {
    SWORDSMAN("swordsman", 1.0, 1.0),
    MAGE("mage", 0.85, 1.0),
    TANK("tank", 1.6, 0.7),
    HEALER("healer", 0.9, 0.6),
    CRAFTSMAN("craftsman", 1.0, 0.6),
    UNASSIGNED("unassigned", 1.0, 1.0);

    private final String id;
    /** Множители здоровья и урона относительно исходного моба. TODO(balance) */
    private final double healthMultiplier;
    private final double damageMultiplier;

    ShadowRole(String id, double healthMultiplier, double damageMultiplier) {
        this.id = id;
        this.healthMultiplier = healthMultiplier;
        this.damageMultiplier = damageMultiplier;
    }

    public String id() {
        return id;
    }

    public double healthMultiplier() {
        return healthMultiplier;
    }

    public double damageMultiplier() {
        return damageMultiplier;
    }

    public Component displayName() {
        return Component.translatable("shadow_role.moon_dark." + id);
    }

    public static ShadowRole byId(String id) {
        for (ShadowRole r : values()) {
            if (r.id.equals(id)) return r;
        }
        return SWORDSMAN;
    }
}
