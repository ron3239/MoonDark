package com.moonDark.client;

import com.moonDark.MoonDark;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * Виньетка «Тени»: чем ближе тень, тем темнее и фиолетовее края экрана
 * (геймкарта: «расстояние до тени передают сердцебиение и виньетка»).
 * Сердцебиение играет сервер, см. {@code ShadowTrial}.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public final class TrialPressureOverlay {

    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "trial_pressure");
    private static final ResourceLocation VIGNETTE = ResourceLocation.withDefaultNamespace("textures/misc/vignette.png");

    /** Сглаженное значение, чтобы виньетка не дёргалась между пакетами. */
    private static float shown;

    private TrialPressureOverlay() {
    }

    @SubscribeEvent
    public static void register(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, ID, TrialPressureOverlay::render);
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        float target = ClientHooks.trialPressure();
        shown += (target - shown) * 0.15F;
        if (shown < 0.01F) return;

        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        float p = Math.min(1, shown);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        // Как у ванильной виньетки: затемняем экран; зелёный сильнее — получается фиолетовый оттенок
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        for (int i = 0; i < 2; i++) {
            graphics.setColor(0.55F * p, 0.95F * p, 0.45F * p, 1.0F);
            graphics.blit(VIGNETTE, 0, 0, -90, 0.0F, 0.0F, w, h, w, h);
        }
        graphics.setColor(1, 1, 1, 1);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    /** При выходе из мира виньетка не должна остаться. */
    @EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
    public static final class Reset {
        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            ClientHooks.setTrialPressure(0);
            shown = 0;
        }
    }
}
