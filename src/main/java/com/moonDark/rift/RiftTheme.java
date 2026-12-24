package com.moonDark.rift;

/**
 * Тема разлома: мобы, стиль, боссы и награды (геймкарта, «Темы разломов»).
 * Цвета краёв трещины — по разделу «Сущность разлома». Свои мобы и боссы есть у всех трёх тем
 * (у Малхора — заглушки), поэтому все они появляются в мире сами ({@link #natural}).
 */
public enum RiftTheme {
    CASTELLAN("castellan", 0xF2E8C8, 0x4A7BE0, true),
    ASKADAR("askadar", 0xFFC24A, 0xFFF2B0, true),
    MALKHOR("malkhor", 0x8A3CF0, 0x1A0A2A, true);

    private final String id;
    private final int edgeColor;
    private final int accentColor;
    private final boolean natural;

    RiftTheme(String id, int edgeColor, int accentColor, boolean natural) {
        this.id = id;
        this.edgeColor = edgeColor;
        this.accentColor = accentColor;
        this.natural = natural;
    }

    public String id() {
        return id;
    }

    /** Цвет краёв трещины (RGB). */
    public int edgeColor() {
        return edgeColor;
    }

    /** Второй цвет: линии схем, искры (RGB). */
    public int accentColor() {
        return accentColor;
    }

    /** Появляется сама рядом с игроками (тема наполнена). */
    public boolean natural() {
        return natural;
    }

    public static RiftTheme byId(String id) {
        for (RiftTheme theme : values()) {
            if (theme.id.equals(id)) return theme;
        }
        return CASTELLAN;
    }
}
