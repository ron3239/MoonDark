package com.moonDark.event;


import com.moonDark.MoonDark;
import com.moonDark.block.MineController.MineControllerRenderer;
import com.moonDark.block.ModBlockEntities;
import com.moonDark.entity.ModEntities;
import com.moonDark.entity.shadowRift.ShadowRiftRenderer;
import com.moonDark.entity.shadowType.ShadowMageRender;
import com.moonDark.entity.shadowType.ShadowWarriorRender;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import static com.moonDark.bind.KeyBindings.*;


@Mod.EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public class ClientEvents {
    //Клиентская регистрация
    //Регистрация рендера существа
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        //Сущности
        event.registerEntityRenderer(ModEntities.SHADOW_WARRIOR.get(), ShadowWarriorRender::new);
        event.registerEntityRenderer(ModEntities.SHADOW_MAGE.get(), ShadowMageRender::new);
        event.registerEntityRenderer(ModEntities.SHADOW_RIFT.get(), ShadowRiftRenderer::new);
        //event.registerEntityRenderer(ModEntities.ENERGY_SPHERE.get(),);



        //Блоки
        event.registerBlockEntityRenderer(ModBlockEntities.MINE_CONTROLLER.get(), MineControllerRenderer::new);

    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(SUMMON_ALL.get());
        event.register(CAPTURE.get());
        event.register(RETURN_ELITE.get());
        event.register(SUMMON_ELITE_ALL.get());
        event.register(OPEN_COLLECTION.get());
    }



}