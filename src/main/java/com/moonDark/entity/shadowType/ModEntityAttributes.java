package com.moonDark.entity.shadowType;

import com.moonDark.MoonDark;
import com.moonDark.entity.ModEntities;

import com.moonDark.entity.ShadowEntity;
import com.moonDark.entity.ShadowEntityFactory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = MoonDark.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class ModEntityAttributes {

    @SubscribeEvent
    public static void registerAttributes(EntityAttributeCreationEvent event) {
        // Мечник
        event.put(ModEntities.SHADOW_WARRIOR.get(), ShadowWarriorEntity.createAttributes().build());
        event.put(ModEntities.SHADOW_MAGE.get(), ShadowMageEntity.createAttributes().build());


    }
}