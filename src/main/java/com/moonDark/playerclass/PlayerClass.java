package com.moonDark.playerclass;

import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;

/**
 * Класс игрока — дар одного из Пантеонов (геймкарта, раздел 2).
 * <p>
 * У игрока ровно один класс или {@link #NONE}. Идентификатор хранится в NBT,
 * поэтому менять {@link #id} существующих значений нельзя.
 */
public enum PlayerClass {
    NONE("none"),
    /** Теневой Монарх — Пантеон Малхора. */
    MONARCH("monarch"),
    /** Тинкер — Пантеон Кастелана. */
    TINKER("tinker"),
    /** Драконовод — Пантеон Аскадара. */
    DRAGON_KEEPER("dragon_keeper"),
    /** Договорщик — Пантеон Сделки. */
    CONTRACTOR("contractor"),
    /** Живописец — Пантеон Красок. */
    PAINTER("painter");

    private final String id;

    PlayerClass(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public boolean isNone() {
        return this == NONE;
    }

    public Component displayName() {
        return Component.translatable("class.moon_dark." + id);
    }

    /** Класс по идентификатору; неизвестный или пустой — {@link #NONE}. */
    public static PlayerClass byId(@Nullable String id) {
        if (id != null) {
            for (PlayerClass value : values()) {
                if (value.id.equals(id)) return value;
            }
        }
        return NONE;
    }
}
