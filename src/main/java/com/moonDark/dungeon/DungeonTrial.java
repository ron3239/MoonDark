package com.moonDark.dungeon;

/**
 * Испытания данжа 40-го дня по порядку (геймкарта, раздел 5).
 * «Тень» и «Эхо» ещё не реализованы: после «Расчёта» игрок сразу идёт к Алтарю.
 */
public enum DungeonTrial {
    /** Испытание 1: шахматная доска, стратегия. */
    CALCULATION("calculation"),
    /** Испытание 2: «Тень», быстрые решения. TODO(stage 2.3) */
    SHADOW("shadow"),
    /** Испытание 3: «Эхо», командование и жертва. TODO(stage 2.4) */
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

    /**
     * Следующее реализованное испытание. Пока «Тень» и «Эхо» не готовы,
     * после «Расчёта» сразу следует Алтарь.
     */
    public DungeonTrial next() {
        return switch (this) {
            case CALCULATION, SHADOW, ECHO, ALTAR -> ALTAR;
        };
    }

    public static DungeonTrial byId(String id) {
        for (DungeonTrial t : values()) {
            if (t.id.equals(id)) return t;
        }
        return CALCULATION;
    }
}
