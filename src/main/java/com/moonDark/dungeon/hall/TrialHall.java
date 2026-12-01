package com.moonDark.dungeon.hall;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * Помещение испытания. Две реализации:
 * <ul>
 *     <li>{@link AsciiHall} — временный зал, построенный кодом по текстовому плану;</li>
 *     <li>{@link StructureHall} — зал автора из NBT-структуры с маркерами-блоками данных.</li>
 * </ul>
 * Испытание получает только {@link HallLayout}, поэтому замена зала не трогает механику.
 */
public interface TrialHall {

    /** Имя зала для логов. */
    String id();

    /**
     * Построить зал заново (сбросив прошлое состояние) с началом в {@code origin}.
     *
     * @return расположение маркеров в мировых координатах
     */
    HallLayout place(ServerLevel level, BlockPos origin);
}
