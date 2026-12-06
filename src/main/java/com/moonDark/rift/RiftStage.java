package com.moonDark.rift;

/**
 * Стадия заражения — ось сложности разлома (геймкарта, «Две оси разлома»):
 * выбирается по уровню игрока, каждые 20 уровней — новая ступень.
 */
public enum RiftStage {
    SCRATCH("scratch", 1),
    CRACK("crack", 20),
    CLEFT("cleft", 40),
    CHASM("chasm", 60),
    ABYSS("abyss", 80);

    private final String id;
    private final int minLevel;

    RiftStage(String id, int minLevel) {
        this.id = id;
        this.minLevel = minLevel;
    }

    public String id() {
        return id;
    }

    public int minLevel() {
        return minLevel;
    }

    public static RiftStage forLevel(int level) {
        RiftStage result = SCRATCH;
        for (RiftStage stage : values()) {
            if (level >= stage.minLevel) result = stage;
        }
        return result;
    }

    public static RiftStage byId(String id) {
        for (RiftStage stage : values()) {
            if (stage.id.equals(id)) return stage;
        }
        return SCRATCH;
    }

    public static RiftStage byIndex(int index) {
        return values()[Math.max(0, Math.min(values().length - 1, index))];
    }
}
