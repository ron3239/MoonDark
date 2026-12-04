package com.moonDark.army;

/**
 * Массовый приказ армии (геймкарта, раздел 5, «Управление воинами»): радиальное меню
 * по удержанию клавиши.
 */
public enum ArmyOrder {
    /** Идти за владельцем и защищать его. */
    FOLLOW("follow"),
    /** Стоять на месте, бить только тех, кто подошёл вплотную. */
    HOLD("hold"),
    /** Атаковать цель под прицелом владельца, затем снова следовать. */
    ATTACK("attack"),
    /** Немедленно собраться у владельца и следовать. */
    GATHER("gather");

    private final String id;

    ArmyOrder(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static ArmyOrder byId(String id) {
        for (ArmyOrder o : values()) {
            if (o.id.equals(id)) return o;
        }
        return FOLLOW;
    }
}
