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
        event.put(ModEntities.KLINKOVIK.get(), com.moonDark.rift.castellan.Klinkovik.createAttributes().build());
        event.put(ModEntities.TOPORNIK.get(), com.moonDark.rift.castellan.Topornik.createAttributes().build());
        event.put(ModEntities.SNAYPER.get(), com.moonDark.rift.castellan.Snayper.createAttributes().build());
        event.put(ModEntities.REMONTNY_AVTOMAT.get(), com.moonDark.rift.castellan.RemontnyAvtomat.createAttributes().build());
        event.put(ModEntities.PORSHNEVOY_TARAN.get(), com.moonDark.rift.castellan.PorshnevoyTaran.createAttributes().build());
        event.put(ModEntities.KOMANDOR_AVTOMAT.get(), com.moonDark.rift.castellan.KomandorAvtomat.createAttributes().build());
        event.put(ModEntities.STRAZH_CITADELI.get(), com.moonDark.rift.castellan.StrazhCitadeli.createAttributes().build());
        //event.put(ARENA_PAWN.get(), ArenaPawnEntity.createAttributes().build());

    }

    /** Яйца призыва конструктов Цитадели — во вкладке яиц призыва. */
    @SubscribeEvent
    public static void creativeTabs(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() != net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS) return;
        event.accept(com.moonDark.item.Items.KLINKOVIK_SPAWN_EGG.get());
        event.accept(com.moonDark.item.Items.TOPORNIK_SPAWN_EGG.get());
        event.accept(com.moonDark.item.Items.SNAYPER_SPAWN_EGG.get());
        event.accept(com.moonDark.item.Items.REMONTNY_AVTOMAT_SPAWN_EGG.get());
        event.accept(com.moonDark.item.Items.PORSHNEVOY_TARAN_SPAWN_EGG.get());
        event.accept(com.moonDark.item.Items.KOMANDOR_AVTOMAT_SPAWN_EGG.get());
        event.accept(com.moonDark.item.Items.STRAZH_CITADELI_SPAWN_EGG.get());
    }
}
