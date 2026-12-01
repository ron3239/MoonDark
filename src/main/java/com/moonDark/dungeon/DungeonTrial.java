package com.moonDark.dungeon;

/**
 * Испытания данжа 40-го дня по порядку (геймкарта, раздел 5).
 */
public enum DungeonTrial {
    /** Испытание 1: шахматная доска, стратегия. */
    CALCULATION("calculation"),
    /** Испытание 2: «Тень», быстрые решения. */
    SHADOW("shadow"),
    /** Испытание 3: «Эхо», командование и жертва. */
    ECHO("echo"),
    /** Алтарь с мечом — конец данжа. */
    ALTAR("altar");

    private final String id;

    DungeonTrial(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    /** Следующее испытание; после Алтаря данж окончен. */
    public DungeonTrial next() {
        return switch (this) {
            case CALCULATION -> SHADOW;
            case SHADOW -> ECHO;
            case ECHO, ALTAR -> ALTAR;
        };
    }

    /** Есть ли у испытания свой зал ({@link com.moonDark.dungeon.hall.TrialHalls}). */
    public boolean hasHall() {
        return this == SHADOW || this == ECHO;
    }

    public static DungeonTrial byId(String id) {
        for (DungeonTrial t : values()) {
            if (t.id.equals(id)) return t;
        }
        return CALCULATION;
    }
}
