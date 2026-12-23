package com.moonDark.army;

import com.moonDark.entity.ShadowRole;
import com.moonDark.player.MonarchManager;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Mob;

import static com.moonDark.entity.ShadowRole.*;

/** Идентификаторы исследований хранятся у владельца, общие для всех воинов класса. */
public enum WarriorSkill {
    DASH("dash", SWORDSMAN, 3),
    PARRY("parry", SWORDSMAN, 5),
    WHIRLWIND("whirlwind", SWORDSMAN, 7),
    EXECUTE("execute", SWORDSMAN, 4),
    VOLLEY("volley", MAGE, 6),
    WITHER("wither", MAGE, 3),
    RAIN("rain", MAGE, 9),
    TAUNT("taunt", TANK, 4),
    BASTION("bastion", TANK, 5),
    COUNTER("counter", TANK, 5),
    SLAM("slam", TANK, 7),
    CLEANSE("cleanse", HEALER, 3),
    THREAD("thread", HEALER, 4),
    DOME("dome", HEALER, 7),
    TRANSFUSE("transfuse", HEALER, 8),
    QUICK_HANDS("quick_hands", CRAFTSMAN, 4),
    THRIFT("thrift", CRAFTSMAN, 4);

    /** Секунд работы одного обычного воина на жемчужину цены. TODO(balance) */
    private static final int WORK_PER_PEARL = 90;

    public final String id;
    public final ShadowRole role;

    public final int pearls;

    WarriorSkill(String id, ShadowRole role, int pearls) {
        this.id = id;
        this.role = role;
        this.pearls = pearls;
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
