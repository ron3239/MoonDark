package com.moonDark.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Клиентский конфиг: {@code config/moon_dark-client.toml}. */
public final class MoonDarkClientConfig {

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue SHOW_AURA_LAYER;
    public static final ModConfigSpec.BooleanValue SHOW_HUD;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        SHOW_AURA_LAYER = b.comment("Рисовать ауру Монарха на модели игрока (геймкарта: «выключатель в настройках»)")
                .define("showAuraLayer", true);
        SHOW_HUD = b.comment("Показывать HUD Монарха: аура, амулет, воины на поле").define("showHud", true);
        SPEC = b.build();
    }

    private MoonDarkClientConfig() {
    }

    public static boolean get(ModConfigSpec.BooleanValue value) {
        try {
            return value.get();
        } catch (IllegalStateException notLoaded) {
            return value.getDefault();
        }
    }
}
