package com.moonDark.event;

import com.moonDark.MoonDark;
import com.moonDark.block.MineController.MineControllerRenderer;
import com.moonDark.block.ModBlockEntities;
import com.moonDark.entity.ModEntities;
import com.moonDark.entity.null_shadowRift.ShadowRiftRenderer;
import com.moonDark.entity.projectile.ShadowSkullRenderer;
import com.moonDark.entity.shadowType.ShadowMageRender;
import com.moonDark.entity.shadowType.ShadowWarriorRender;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public class ClientEvents {

    // ===== РЕГИСТРАЦИЯ РЕНДЕРЕРОВ =====
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        // Сущности
        event.registerEntityRenderer(ModEntities.SHADOW_WARRIOR.get(), ShadowWarriorRender::new);
        event.registerEntityRenderer(ModEntities.SHADOW_MAGE.get(), ShadowMageRender::new);
        event.registerEntityRenderer(ModEntities.SHADOW_RIFT.get(), ShadowRiftRenderer::new);
        event.registerEntityRenderer(ModEntities.SHADOW_SKULL.get(), ShadowSkullRenderer::new);


        // Блоки
        event.registerBlockEntityRenderer(ModBlockEntities.MINE_CONTROLLER.get(), MineControllerRenderer::new);
    }
}