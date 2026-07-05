package com.moonDark.entity.shadowType;

import com.moonDark.MoonDark;
import com.moonDark.entity.ModEntities;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;

@EventBusSubscriber(modid = MoonDark.MOD_ID)
public class ModEntityAttributes {

    @SubscribeEvent
    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(ModEntities.SHADOW_WARRIOR.get(), ShadowWarriorEntity.createAttributes().build());
        event.put(ModEntities.SHADOW_MAGE.get(), ShadowMageEntity.createAttributes().build());
    }
}