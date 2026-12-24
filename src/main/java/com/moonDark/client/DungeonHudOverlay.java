package com.moonDark.client;

import com.moonDark.MoonDark;
import com.moonDark.dungeon.DungeonSession;
import com.moonDark.dungeon.DungeonTrial;
import com.moonDark.network.DungeonHudPacket;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * HUD данжа вверху экрана: три факела, название испытания со счётом и полоса — время на выбор клетки,
 * руна под рукой, запись эха или обряд. Картинка — {@code textures/gui/hud/dungeon.png}
 * ({@code tools/gui_art/dungeon_hud.py}).
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public final class DungeonHudOverlay {

    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "dungeon_hud");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "textures/gui/hud/dungeon.png");
    private static final int TEX_W = 256, TEX_H = 64, PANEL_W = 170, PANEL_H = 32, FILL_W = 120, FILL_H = 5;

    private static float shown;

    private DungeonHudOverlay() {
    }

    @SubscribeEvent
    public static void register(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, ID, DungeonHudOverlay::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        DungeonHudPacket hud = ClientHooks.dungeonHud();
        if (hud.trial() < 0 || hud.trial() >= DungeonTrial.values().length || mc.player == null || mc.options.hideGui) return;
        DungeonTrial trial = DungeonTrial.values()[hud.trial()];
        int x = (g.guiWidth() - PANEL_W) / 2, y = 4;
        g.blit(TEXTURE, x, y, 0, 0, PANEL_W, PANEL_H, TEX_W, TEX_H);
        for (int i = 0; i < DungeonSession.MAX_FUEL; i++) g.blit(TEXTURE, x + 6 + i * 11, y + 7, i < hud.fuel() ? 176 : 188, 0, 11, 18, TEX_W, TEX_H);

        Component name = Component.translatable("trial.moon_dark." + trial.id());
        g.drawString(mc.font, name, x + 44, y + 7, 0xFFE8DCFF);
        if (hud.total() > 0) {
            String count = hud.done() + " / " + hud.total();
            g.drawString(mc.font, count, x + PANEL_W - 7 - mc.font.width(count), y + 7, 0xFFB98CFF);
        }
        float bar = hud.bar() / 100F;
        shown = Math.abs(shown - bar) > 0.4F ? bar : Mth.lerp(0.3F, shown, bar);
        int w = Math.round(FILL_W * Mth.clamp(shown, 0, 1));
        // Время на выбор кончается — полоса краснеет
        boolean hurry = trial == DungeonTrial.CALCULATION && bar < 0.3F;
        if (w > 0) g.blit(TEXTURE, x + 44, y + 20, 0, hurry ? 40 : 34, w, FILL_H, TEX_W, TEX_H);
    }

    @EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
    public static final class Reset {
        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            ClientHooks.setDungeonHud(DungeonHudPacket.NONE);
        }
    }
}
