package com.moonDark.playerclass;

import net.minecraft.nbt.CompoundTag;

/**
 * Класс игрока (attachment {@code moon_dark:player_class}, копируется при смерти).
 * <p>
 * Уровень и опыт класса пока хранятся в {@code MonarchStats}: система прокачки
 * одна для всех классов, поэтому общий уровень — это уровень текущего класса.
 */
public class PlayerClassData {

    private PlayerClass playerClass = PlayerClass.NONE;
    /** Миграция старых сохранений выполнена (см. {@link PlayerClasses#migrateLegacy}). */
    private boolean legacyChecked = false;

    public PlayerClass getPlayerClass() {
        return playerClass;
    }

    public void setPlayerClass(PlayerClass playerClass) {
        this.playerClass = playerClass;
    }

    public boolean isLegacyChecked() {
        return legacyChecked;
    }

    public void setLegacyChecked(boolean legacyChecked) {
        this.legacyChecked = legacyChecked;
    }

    public CompoundTag serialize() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Class", playerClass.id());
        tag.putBoolean("LegacyChecked", legacyChecked);
        return tag;
    }

    public static PlayerClassData deserialize(CompoundTag tag) {
        PlayerClassData data = new PlayerClassData();
        data.playerClass = PlayerClass.byId(tag.getString("Class"));
        data.legacyChecked = tag.getBoolean("LegacyChecked");
        return data;
    }
}
