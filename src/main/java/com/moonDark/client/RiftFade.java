package com.moonDark.client;

import com.moonDark.MoonDark;
import com.moonDark.rift.RiftManager;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

/** Вход в разлом: мир проступает из темноты за 0,3 с, тихий звук перехода. */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public final class RiftFade {

    private static final int FADE_MS = 300;

    private static boolean inside;
    /** −1 — затемнения нет, 0 — ждёт первого кадра мира (идёт загрузка), иначе — время начала. */
    private static long startedAt = -1;

    private RiftFade() {
    }

    @SubscribeEvent
    public static void register(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "rift_fade"), RiftFade::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        if (startedAt < 0) return;
        long now = Util.getMillis();
        if (startedAt == 0 && Minecraft.getInstance().screen == null) startedAt = now;
        float left = startedAt == 0 ? 1 : 1 - (now - startedAt) / (float) FADE_MS;
        if (left <= 0) {
            startedAt = -1;
            return;
        }
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), (int) (left * 255) << 24 | 0x05020A);
    }

    @EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
    public static final class Watch {
        private Watch() {
        }

        @SubscribeEvent
        public static void onTick(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            boolean now = mc.level != null && mc.player != null && RiftManager.isRiftLevel(mc.level);
            if (now && !inside) {
                startedAt = 0;
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PORTAL_TRAVEL, 1.0F, 0.2F));
            }
            inside = now;
        }
    }
}
