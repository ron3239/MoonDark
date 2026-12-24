package com.moonDark.event;

import com.moonDark.MoonDark;
import com.moonDark.entity.ModEntities;
import com.moonDark.entity.figure.ArenaKnightRenderer;
import com.moonDark.entity.figure.ArenaPawnRenderer;
import com.moonDark.entity.figure.ArenaRookRenderer;
import com.moonDark.entity.phantom.TrialPhantomRenderer;
import com.moonDark.entity.projectile.ShadowSkullRenderer;
import com.moonDark.entity.reaperKnight.ReaperKnightRenderer;
import com.moonDark.entity.shadowType.ShadowMageRender;
import com.moonDark.entity.shadowType.ShadowWarriorRender;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public class ClientEvents {

    // ===== АУРА МОНАРХА НА МОДЕЛИ ИГРОКА =====
    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (net.minecraft.client.resources.PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer renderer) {
                renderer.addLayer(new com.moonDark.client.MonarchAuraLayer(renderer));
            }
        }
    }

    // ===== РЕГИСТРАЦИЯ РЕНДЕРЕРОВ =====
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        // Сущности
        event.registerEntityRenderer(ModEntities.SHADOW_WARRIOR.get(), ShadowWarriorRender::new);
        event.registerEntityRenderer(ModEntities.SHADOW_MAGE.get(), ShadowMageRender::new);
        event.registerEntityRenderer(ModEntities.SHADOW_HEALER.get(), c -> new com.moonDark.entity.shadowType.ShadowTemplateRender<>(c, com.moonDark.entity.shadowType.ShadowTemplateEntity.Kind.HEALER));
        event.registerEntityRenderer(ModEntities.SHADOW_TANK.get(), c -> new com.moonDark.entity.shadowType.ShadowTemplateRender<>(c, com.moonDark.entity.shadowType.ShadowTemplateEntity.Kind.TANK));
        event.registerEntityRenderer(ModEntities.SHADOW_ARTISAN.get(), c -> new com.moonDark.entity.shadowType.ShadowTemplateRender<>(c, com.moonDark.entity.shadowType.ShadowTemplateEntity.Kind.ARTISAN));
        event.registerEntityRenderer(ModEntities.REAPER_KNIGHT.get(), ReaperKnightRenderer::new);
        event.registerEntityRenderer(ModEntities.SHADOW_SKULL.get(), ShadowSkullRenderer::new);
        event.registerEntityRenderer(ModEntities.ARENA_PAWN.get(), ArenaPawnRenderer::new);
        event.registerEntityRenderer(ModEntities.ARENA_KNIGHT.get(), ArenaKnightRenderer::new);
        event.registerEntityRenderer(ModEntities.ARENA_ROOK.get(), ArenaRookRenderer::new);
        event.registerEntityRenderer(ModEntities.ARENA_QUEEN.get(), com.moonDark.entity.figure.ArenaQueenRenderer::new);
        event.registerEntityRenderer(ModEntities.TRIAL_SHADOW.get(), TrialPhantomRenderer::shadow);
        event.registerEntityRenderer(ModEntities.TRIAL_ECHO.get(), TrialPhantomRenderer::echo);
        event.registerEntityRenderer(ModEntities.KLINKOVIK.get(), c -> new com.moonDark.client.rift.RiftMobRenderer<>(c, 0.5F));
        event.registerEntityRenderer(ModEntities.TOPORNIK.get(), c -> new com.moonDark.client.rift.RiftMobRenderer<>(c, 0.6F));
        event.registerEntityRenderer(ModEntities.SNAYPER.get(), c -> new com.moonDark.client.rift.RiftMobRenderer<>(c, 0.45F));
        event.registerEntityRenderer(ModEntities.REMONTNY_AVTOMAT.get(), c -> new com.moonDark.client.rift.RiftMobRenderer<>(c, 0.9F));
        event.registerEntityRenderer(ModEntities.PORSHNEVOY_TARAN.get(), c -> new com.moonDark.client.rift.RiftMobRenderer<>(c, 1.0F));
        event.registerEntityRenderer(ModEntities.KOMANDOR_AVTOMAT.get(), c -> new com.moonDark.client.rift.RiftMobRenderer<>(c, 0.9F));
        event.registerEntityRenderer(ModEntities.STRAZH_CITADELI.get(), c -> new com.moonDark.client.rift.RiftMobRenderer<>(c, 1.3F));
        event.registerEntityRenderer(ModEntities.DRAKE_OHOTNIK.get(), c -> new com.moonDark.client.rift.RiftMobRenderer<>(c, 0.5F));
        event.registerEntityRenderer(ModEntities.DRAKON_STRAZH.get(), c -> new com.moonDark.client.rift.RiftMobRenderer<>(c, 1.2F));
        event.registerEntityRenderer(ModEntities.ZVEZDNY_ZMEY.get(), c -> new com.moonDark.client.rift.RiftMobRenderer<>(c, 0.6F));
        event.registerEntityRenderer(ModEntities.ZVEZDNY_STAREJSHINA.get(), c -> new com.moonDark.client.rift.RiftMobRenderer<>(c, 2.0F, 2));
        event.registerEntityRenderer(ModEntities.ZATMENNY_KRISTALL.get(), c -> new com.moonDark.client.rift.RiftMobRenderer<>(c, 0.5F));
        event.registerEntityRenderer(ModEntities.OSKOLOK_PESHKA.get(), c -> new com.moonDark.client.rift.RiftMobRenderer<>(c, 0.4F));
        event.registerEntityRenderer(ModEntities.SLEPOY_SLON.get(), c -> new com.moonDark.client.rift.RiftMobRenderer<>(c, 0.5F));
        event.registerEntityRenderer(ModEntities.PUSTAYA_LADYA.get(), c -> new com.moonDark.client.rift.RiftMobRenderer<>(c, 1.0F));
        event.registerEntityRenderer(ModEntities.BEZYMYANNY_FERZ.get(), c -> new com.moonDark.client.rift.RiftMobRenderer<>(c, 1.0F));
        event.registerEntityRenderer(ModEntities.SLASH.get(), com.moonDark.client.slash.SlashRenderer::new);
        event.registerEntityRenderer(ModEntities.RIFT.get(), com.moonDark.client.RiftRenderer::new);


    }
}