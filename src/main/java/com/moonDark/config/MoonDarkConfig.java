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
