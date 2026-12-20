package com.moonDark.utils;

import com.moonDark.entity.WarriorType;
import com.moonDark.entity.shadowType.ShadowMageEntity;
import net.minecraft.world.entity.LivingEntity;

/** Тип уже созданного шаблона для NBT. У оригиналов это только резерв на случай удаления мода. */
public final class WarriorTypeDetector {
    private WarriorTypeDetector() {
    }

    public static WarriorType determineWarriorType(LivingEntity warrior) {
        return warrior instanceof ShadowMageEntity ? WarriorType.MAGE : WarriorType.WARRIOR;
    }
}
