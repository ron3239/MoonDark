package com.moonDark.client;

import com.moonDark.MoonDark;
import com.moonDark.client.gui.UiTheme;
import com.moonDark.config.MoonDarkClientConfig;
import com.moonDark.config.MoonDarkConfig;
import com.moonDark.player.MonarchDefense;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import com.moonDark.player.tree.PlayerTreeNode;
import com.moonDark.playerclass.PlayerClass;
import com.moonDark.playerclass.PlayerClasses;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * HUD Монарха в левом нижнем углу: медальон амулета, полоса ауры, строка «Воины». Показывается только то,
 * что игроку доступно: медальон — когда изучен «Амулет», полоса — когда пробуждена аура, строка — когда
 * воины на поле. Картинка — готовый файл {@code textures/gui/hud/monarch.png} ({@code tools/gui_art/gen.py}).
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public final class MonarchHudOverlay {

    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "monarch_hud");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "textures/gui/hud/monarch.png");
    private static final int TEX_W = 256, TEX_H = 64;
    /** Медальон, рамка полосы и её окно — размеры на картинке. */
    private static final int SOCKET = 28, BAR_W = 104, BAR_H = 16, FILL_W = 96, FILL_H = 8;

    private MonarchHudOverlay() {
    }

    @SubscribeEvent
    public static void register(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR, ID, MonarchHudOverlay::render);
    }

    private static void blit(GuiGraphics g, int x, int y, int u, int v, int w, int h) {
        if (w > 0 && h > 0) g.blit(TEXTURE, x, y, u, v, w, h, TEX_W, TEX_H);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.options.hideGui || !MoonDarkClientConfig.get(MoonDarkClientConfig.SHOW_HUD)) return;
        if (PlayerClasses.getClient(player) != PlayerClass.MONARCH) return;
        MonarchStats stats = MonarchManager.getClientStats(player);
        boolean amulet = stats.hasNode(PlayerTreeNode.AMULET), aura = stats.hasNode(PlayerTreeNode.AURA);
        int warriors = ClientHooks.hudFieldWarriors();

        // Рядом с хотбаром тесно (крупный масштаб, вторая рука) — поднимаемся над ним
        int width = (amulet ? SOCKET + 2 : 0) + BAR_W;
        int x = 6, bottom = g.guiHeight() - ((g.guiWidth() - 182) / 2 - 29 < width + 8 ? 56 : 6);
        if (amulet) {
            socket(g, mc, player, x, bottom - SOCKET);
            x += SOCKET + 2;
        }
        if (aura) auraBar(g, mc, player, x, bottom - BAR_H);
        if (warriors > 0) {
            int y = aura ? bottom - BAR_H - 14 : bottom - (amulet ? 20 : 13);
            blit(g, x, y, 116, 0, 13, 12);
            g.drawString(mc.font, Component.translatable("hud.moon_dark.warriors", warriors), x + 16, y + 2, 0xFFE8DCFF);
        }
    }

    /**
     * Медальон: светлый — амулет надет и готов; серый с поднимающимся светом и секундами — перезаряжается;
     * пустой тёмный — не надет.
     */
    private static void socket(GuiGraphics g, Minecraft mc, Player player, int x, int y) {
        boolean worn = MonarchDefense.hasAmulet(player);
        int cooldown = ClientHooks.hudAmuletCooldown();
        blit(g, x, y, worn ? cooldown > 0 ? SOCKET : 0 : SOCKET * 2, 0, SOCKET, SOCKET);
        if (worn && cooldown > 0) {
            int lit = Mth.clamp(Math.round(SOCKET * (1 - cooldown / (float) Math.max(1, MoonDarkConfig.AMULET_COOLDOWN_TICKS.get()))), 0, SOCKET);
            blit(g, x, y + SOCKET - lit, 0, SOCKET - lit, SOCKET, lit);
        }
        if (worn) blit(g, x + 6, y + 6, cooldown > 0 ? 100 : 84, 0, 16, 16);
        if (worn && cooldown > 0) {
            String text = Integer.toString((cooldown + 19) / 20);
            int tx = x + (SOCKET - mc.font.width(text)) / 2 + 1;
            g.drawString(mc.font, text, tx, y + SOCKET - 9, 0xFFFFFFFF);
        }
    }

    private static void auraBar(GuiGraphics g, Minecraft mc, Player player, int x, int y) {
        int cooldown = ClientHooks.hudAuraCooldown();
        float value = player.getAbsorptionAmount(), max = player.getMaxAbsorption();
        blit(g, x, y, 0, 28, BAR_W, BAR_H);
        float share = cooldown > 0 ? 1 - cooldown / (float) Math.max(1, MoonDarkConfig.AURA_COOLDOWN_TICKS.get()) : max <= 0 ? 0 : value / max;
        blit(g, x + 4, y + 4, 0, cooldown > 0 ? 52 : 44, Math.round(FILL_W * Mth.clamp(share, 0, 1)), FILL_H);
        Component text = cooldown > 0 ? Component.translatable("hud.moon_dark.aura_short_cooldown", (cooldown + 19) / 20)
                : Component.literal(Math.round(value) + " / " + Math.round(max));
        g.drawString(mc.font, text, x + (BAR_W - mc.font.width(text)) / 2, y + 4, cooldown > 0 ? UiTheme.WARN : 0xFFFFFFFF);
    }
}
