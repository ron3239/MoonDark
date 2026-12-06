package com.moonDark.rift;

/**
 * Тема разлома: мобы, стиль, боссы и награды (геймкарта, «Темы разломов»).
 * Цвета краёв трещины — по разделу «Сущность разлома». Наполнение тем — этапы 4.2–4.3:
 * пока {@link #natural} только у Кастелана (первая тема по В39).
 */
public enum RiftTheme {
    CASTELLAN("castellan", 0xF2E8C8, 0x4A7BE0, true),
    ASKADAR("askadar", 0xFFC24A, 0xFFF2B0, false),
    MALKHOR("malkhor", 0x8A3CF0, 0x1A0A2A, false);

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
