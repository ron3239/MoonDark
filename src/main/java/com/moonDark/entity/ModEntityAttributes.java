package com.moonDark.entity;

import com.moonDark.MoonDark;
import com.moonDark.entity.figure.ArenaPawnEntity;
import com.moonDark.entity.phantom.TrialPhantomEntity;
import com.moonDark.entity.reaperKnight.ReaperKnightEntity;
import com.moonDark.entity.shadowType.ShadowMageEntity;
import com.moonDark.entity.shadowType.ShadowWarriorEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;

import static com.moonDark.entity.ModEntities.ARENA_PAWN;

@EventBusSubscriber(modid = MoonDark.MOD_ID)
public class ModEntityAttributes {

    @SubscribeEvent
    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(ModEntities.SHADOW_WARRIOR.get(), ShadowWarriorEntity.createAttributes().build());
        event.put(ModEntities.SHADOW_MAGE.get(), ShadowMageEntity.createAttributes().build());
        event.put(ModEntities.REAPER_KNIGHT.get(), ReaperKnightEntity.createAttributes().build());
        event.put(ModEntities.TRIAL_SHADOW.get(), TrialPhantomEntity.createAttributes().build());
        event.put(ModEntities.TRIAL_ECHO.get(), TrialPhantomEntity.createAttributes().build());
        //event.put(ARENA_PAWN.get(), ArenaPawnEntity.createAttributes().build());

    }
}