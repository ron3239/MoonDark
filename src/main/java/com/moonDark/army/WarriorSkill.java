package com.moonDark.army;

import com.moonDark.entity.ShadowRole;
import com.moonDark.player.MonarchManager;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Mob;

import static com.moonDark.entity.ShadowRole.*;

/** Идентификаторы исследований хранятся у владельца, общие для всех воинов класса. */
public enum WarriorSkill {
    DASH("dash", SWORDSMAN, 3, 1),
    PARRY("parry", SWORDSMAN, 5, 5),
    WHIRLWIND("whirlwind", SWORDSMAN, 7, 7),
    EXECUTE("execute", SWORDSMAN, 4, 3),
    VOLLEY("volley", MAGE, 6, 4),
    WITHER("wither", MAGE, 3, 1),
    RAIN("rain", MAGE, 9, 7),
    TAUNT("taunt", TANK, 4, 1),
    BASTION("bastion", TANK, 5, 3),
    COUNTER("counter", TANK, 5, 5),
    SLAM("slam", TANK, 7, 7),
    CLEANSE("cleanse", HEALER, 3, 1),
    THREAD("thread", HEALER, 4, 3),
    DOME("dome", HEALER, 7, 5),
    TRANSFUSE("transfuse", HEALER, 8, 7),
    QUICK_HANDS("quick_hands", CRAFTSMAN, 4, 1),
    THRIFT("thrift", CRAFTSMAN, 4, 3);

    /** Секунд работы одного обычного воина на жемчужину цены. TODO(balance) */
    private static final int WORK_PER_PEARL = 90;

    public final String id;
    public final ShadowRole role;

    public final int pearls;
    /** С какого уровня Скриптория навык можно изучить. TODO(balance) */
    public final int level;

    WarriorSkill(String id, ShadowRole role, int pearls, int level) {
        this.id = id;
        this.role = role;
        this.pearls = pearls;
        this.level = level;
    }

    /** Секунды изучения одним обычным воином; рабочие Скриптория складывают скорость. */
    public int work() {
        return pearls * WORK_PER_PEARL;
    }

    @javax.annotation.Nullable
    public static WarriorSkill byId(String id) {
        for (WarriorSkill s : values()) if (s.id.equals(id)) return s;
        return null;
    }

    public Component title() {
        return Component.translatable("skill.moon_dark." + id);
    }

    public boolean active(Mob warrior) {
        if (warrior.level().isClientSide || Warriors.role(warrior) != role) return false;
        var owner = Warriors.ownerPlayer(warrior);
        return owner != null && MonarchManager.get(owner).knows(this);
    }
}
