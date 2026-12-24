package com.moonDark.utils;

import com.moonDark.entity.WarriorType;
import com.moonDark.entity.shadowType.ShadowMageEntity;
import net.minecraft.world.entity.LivingEntity;

/** Тип уже созданного шаблона для NBT. У оригиналов это только резерв на случай удаления мода. */
public final class WarriorTypeDetector {
    private WarriorTypeDetector() {
    }

    public static WarriorType determineWarriorType(LivingEntity warrior) {
        if (warrior instanceof com.moonDark.entity.shadowType.ShadowTemplateEntity template) return WarriorType.body(switch (template.kind()) {
            case HEALER -> com.moonDark.entity.ShadowRole.HEALER;
            case TANK -> com.moonDark.entity.ShadowRole.TANK;
            case ARTISAN -> com.moonDark.entity.ShadowRole.CRAFTSMAN;
        });
        return warrior instanceof ShadowMageEntity ? WarriorType.MAGE : WarriorType.WARRIOR;
    }
}
