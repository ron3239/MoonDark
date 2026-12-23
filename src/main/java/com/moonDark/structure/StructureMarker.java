package com.moonDark.structure;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Служебный блок данжа: при сохранении структуры на его место пишется то, что он обозначает — сундук
 * с таблицей добычи или обычный блок и моб на нём. В готовом данже самих служебных блоков нет.
 */
public interface StructureMarker {

    /** Чем станет блок. */
    BlockState result(ServerLevel level);

    /** NBT результата (таблица добычи сундука) или null. */
    @Nullable
    CompoundTag resultNbt(ServerLevel level);

    /** Мобы, которые появятся вместе со структурой; координаты — от центра низа блока. */
    default List<CompoundTag> resultEntities(ServerLevel level) {
        return List.of();
    }

    /** Высота мобов над низом блока: полный блок-замена поднимает их на себя. */
    default double mobHeight(ServerLevel level) {
        return 0;
    }
}
