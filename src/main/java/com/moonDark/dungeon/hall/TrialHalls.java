package com.moonDark.dungeon.hall;

import com.moonDark.MoonDark;
import com.moonDark.dungeon.DungeonTrial;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/**
 * Какой зал ставить для испытания и где он лежит в экземпляре Чистилища.
 * <p>
 * Если в ресурсах или датапаке есть структура {@code moon_dark:hall/shadow}
 * ({@code hall/echo}, {@code hall/altar}), ставится она; иначе — зал из {@link GeneratedHalls} или {@link AltarHall}.
 * Так автор заменяет помещение, просто добавив файл структуры.
 */
public final class TrialHalls {

    /** Смещения залов от начала экземпляра; шахматная доска занимает Z 0…50. */
    public static final BlockPos SHADOW_OFFSET = new BlockPos(0, 0, 96);
    public static final BlockPos ECHO_OFFSET = new BlockPos(0, 0, 160);
    public static final BlockPos ALTAR_OFFSET = new BlockPos(0, 0, 216);
    private static final AltarHall ALTAR = new AltarHall();

    private TrialHalls() {
    }

    public static ResourceLocation structureId(DungeonTrial trial) {
        return ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "hall/" + trial.id());
    }

    /** Зал для испытания: структура автора или временный. */
    public static TrialHall hallFor(ServerLevel level, DungeonTrial trial) {
        TrialHall fallback = switch (trial) {
            case SHADOW -> GeneratedHalls.SHADOW;
            case ECHO -> GeneratedHalls.ECHO;
            case ALTAR -> ALTAR;
            default -> throw new IllegalArgumentException("У испытания " + trial + " нет зала");
        };
        return StructureHall.find(level, structureId(trial)).<TrialHall>map(h -> h).orElse(fallback);
    }

    public static BlockPos offset(DungeonTrial trial) {
        return switch (trial) {
            case SHADOW -> SHADOW_OFFSET;
            case ECHO -> ECHO_OFFSET;
            case ALTAR -> ALTAR_OFFSET;
            default -> BlockPos.ZERO;
        };
    }

    /** Построить зал испытания заново в экземпляре с началом {@code instanceOrigin}. */
    public static HallLayout build(ServerLevel level, DungeonTrial trial, BlockPos instanceOrigin) {
        TrialHall hall = hallFor(level, trial);
        HallLayout layout = hall.place(level, instanceOrigin.offset(offset(trial)));
        MoonDark.LOGGER.debug("Зал {} построен для испытания {}", hall.id(), trial.id());
        return layout;
    }
}
