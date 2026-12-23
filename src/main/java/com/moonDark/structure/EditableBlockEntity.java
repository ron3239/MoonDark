package com.moonDark.structure;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

/** Блок с окном настроек: принимает правки игрока. Права и расстояние проверены до вызова. */
public interface EditableBlockEntity {

    void edit(ServerPlayer player, CompoundTag tag);

    /** Инструменты строителя — только тем, кому доступны командные блоки. */
    default boolean mayEdit(ServerPlayer player) {
        return player.canUseGameMasterBlocks();
    }
}
