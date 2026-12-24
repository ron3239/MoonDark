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
        event.put(ModEntities.SHADOW_HEALER.get(), com.moonDark.entity.shadowType.ShadowTemplateEntity.attributes(com.moonDark.entity.shadowType.ShadowTemplateEntity.Kind.HEALER).build());
        event.put(ModEntities.SHADOW_TANK.get(), com.moonDark.entity.shadowType.ShadowTemplateEntity.attributes(com.moonDark.entity.shadowType.ShadowTemplateEntity.Kind.TANK).build());
        event.put(ModEntities.SHADOW_ARTISAN.get(), com.moonDark.entity.shadowType.ShadowTemplateEntity.attributes(com.moonDark.entity.shadowType.ShadowTemplateEntity.Kind.ARTISAN).build());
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
        event.put(ModEntities.DRAKE_OHOTNIK.get(), com.moonDark.rift.askadar.DrakeOhotnik.createAttributes().build());
        event.put(ModEntities.DRAKON_STRAZH.get(), com.moonDark.rift.askadar.DrakonStrazh.createAttributes().build());
        event.put(ModEntities.ZVEZDNY_ZMEY.get(), com.moonDark.rift.askadar.ZvezdnyZmey.createAttributes().build());
        event.put(ModEntities.ZVEZDNY_STAREJSHINA.get(), com.moonDark.rift.askadar.ZvezdnyStarejshina.createAttributes().build());
        event.put(ModEntities.ZATMENNY_KRISTALL.get(), com.moonDark.rift.askadar.ZatmennyKristall.createAttributes().build());
        event.put(ModEntities.OSKOLOK_PESHKA.get(), com.moonDark.rift.malkhor.Figura.attributes(com.moonDark.rift.malkhor.Figura.Kind.PAWN).build());
        event.put(ModEntities.SLEPOY_SLON.get(), com.moonDark.rift.malkhor.Figura.attributes(com.moonDark.rift.malkhor.Figura.Kind.BISHOP).build());
        event.put(ModEntities.PUSTAYA_LADYA.get(), com.moonDark.rift.malkhor.Figura.attributes(com.moonDark.rift.malkhor.Figura.Kind.ROOK).build());
        event.put(ModEntities.BEZYMYANNY_FERZ.get(), com.moonDark.rift.malkhor.BezymyannyFerz.createAttributes().build());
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
        event.accept(com.moonDark.item.Items.DRAKE_OHOTNIK_SPAWN_EGG.get());
        event.accept(com.moonDark.item.Items.DRAKON_STRAZH_SPAWN_EGG.get());
        event.accept(com.moonDark.item.Items.ZVEZDNY_ZMEY_SPAWN_EGG.get());
        event.accept(com.moonDark.item.Items.ZVEZDNY_STAREJSHINA_SPAWN_EGG.get());
        event.accept(com.moonDark.item.Items.OSKOLOK_PESHKA_SPAWN_EGG.get());
        event.accept(com.moonDark.item.Items.SLEPOY_SLON_SPAWN_EGG.get());
        event.accept(com.moonDark.item.Items.PUSTAYA_LADYA_SPAWN_EGG.get());
        event.accept(com.moonDark.item.Items.BEZYMYANNY_FERZ_SPAWN_EGG.get());
    }
}
