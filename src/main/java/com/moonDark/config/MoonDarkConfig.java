package com.moonDark.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Серверный конфиг мода: {@code config/moon_dark-server.toml}, для отдельного мира
 * переопределяется файлом {@code <мир>/serverconfig/moon_dark-server.toml}.
 * Синхронизируется с клиентом.
 * <p>
 * Здесь живут балансные числа. Значения с пометкой {@code TODO(balance)}
 * в геймкарте не утверждены и подбираются тестами.
 */
public final class MoonDarkConfig {

    public static final ModConfigSpec SPEC;

    // ===== Классы =====
    public static final ModConfigSpec.BooleanValue CLASSES_UNIQUE_PER_WORLD;

    // ===== Данж 40-го дня =====
    public static final ModConfigSpec.IntValue DREAM_DAY;
    public static final ModConfigSpec.IntValue FAIL_ROLLBACK_DAYS;
    public static final ModConfigSpec.IntValue TRIAL_START_DELAY_TICKS;
    public static final ModConfigSpec.IntValue INSTANCE_SPACING;
    public static final ModConfigSpec.IntValue CALCULATION_SELECT_TICKS;
    public static final ModConfigSpec.IntValue CALCULATION_MOVE_TICKS;

    // ===== Рокировка =====
    public static final ModConfigSpec.IntValue CASTLING_COOLDOWN_TICKS;
    public static final ModConfigSpec.DoubleValue CASTLING_MAX_DISTANCE;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.comment("Классы игроков (Монарх, Тинкер, Драконовод, Договорщик, Живописец)").push("classes");
        CLASSES_UNIQUE_PER_WORLD = b
                .comment("Каждый класс в мире может занимать только один игрок.",
                        "Геймкарта: «утверждено ранее, нужно подтвердить». TODO(author)")
                .define("uniquePerWorld", true);
        b.pop();

        b.comment("Данж 40-го дня (Чистилище Малхора)").push("dungeon");
        DREAM_DAY = b
                .comment("С какого личного дня Пыль Малхора открывает Чистилище во сне")
                .defineInRange("dreamDay", 40, 1, 1000);
        FAIL_ROLLBACK_DAYS = b
                .comment("На сколько дней откатывается счётчик, когда погасли все три факела. TODO(balance)")
                .defineInRange("failRollbackDays", 10, 0, 1000);
        TRIAL_START_DELAY_TICKS = b
                .comment("Пауза перед стартом испытания после входа или возрождения, тики")
                .defineInRange("trialStartDelayTicks", 100, 0, 20 * 60);
        INSTANCE_SPACING = b
                .comment("Расстояние по X между экземплярами Чистилища разных игроков, блоки")
                .defineInRange("instanceSpacing", 1024, 256, 1 << 20);

        b.comment("Испытание «Расчёт» (шахматная доска)").push("calculation");
        CALCULATION_SELECT_TICKS = b
                .comment("Время на выбор клетки после показа ходов, тики. TODO(balance)")
                .defineInRange("selectTicks", 120, 20, 20 * 60);
        CALCULATION_MOVE_TICKS = b
                .comment("Время хода фигур, тики. Ферзь через всю доску идёт ~70 тиков. TODO(balance)")
                .defineInRange("moveTicks", 90, 40, 20 * 30);
        b.pop();
        b.pop();

        b.comment("Рокировка: обмен местами с теневым воином через меч «Чёрная Луна»").push("castling");
        CASTLING_COOLDOWN_TICKS = b
                .comment("Перезарядка меча после рокировки, тики (20 тиков = 1 с). TODO(balance)")
                .defineInRange("cooldownTicks", 60, 0, 20 * 600);
        CASTLING_MAX_DISTANCE = b
                .comment("Максимальная дальность рокировки, блоки. TODO(balance)")
                .defineInRange("maxDistance", 64.0, 1.0, 512.0);
        b.pop();

        SPEC = b.build();
    }

    private MoonDarkConfig() {
    }
}
