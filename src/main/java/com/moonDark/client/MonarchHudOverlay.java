package com.moonDark.client;

import com.moonDark.MoonDark;
import com.moonDark.config.MoonDarkClientConfig;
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
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * HUD Монарха (этап 3 плана): аура, амулет, число воинов на поле.
 * Левый нижний угол над хотбаром; выключается в клиентском конфиге.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public final class MonarchHudOverlay {

    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "monarch_hud");

    private MonarchHudOverlay() {
    }

    @SubscribeEvent
    public static void register(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR, ID, MonarchHudOverlay::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.options.hideGui || !MoonDarkClientConfig.get(MoonDarkClientConfig.SHOW_HUD)) return;
        if (PlayerClasses.getClient(player) != PlayerClass.MONARCH) return;

        MonarchStats stats = MonarchManager.getClientStats(player);
        int x = 6;
        int y = g.guiHeight() - 46;

        int auraCd = ClientHooks.hudAuraCooldown();
        float aura = player.getAbsorptionAmount();
        float auraMax = player.getMaxAbsorption();
        Component auraLine = !stats.hasNode(PlayerTreeNode.AURA) ? Component.translatable("hud.moon_dark.aura_asleep") : auraCd > 0
                ? Component.translatable("hud.moon_dark.aura_cooldown", (auraCd + 19) / 20)
                : Component.translatable("hud.moon_dark.aura", String.format("%.0f", aura), String.format("%.0f", auraMax));
        line(g, mc, auraLine, x, y, auraCd > 0 || !stats.hasNode(PlayerTreeNode.AURA) ? 0xFF8C7A99 : 0xFFC9A6FF);

        // Амулет работает, только когда надет в слот Curios: без него HUD не должен писать «готов»
        Component amulet = !stats.hasNode(PlayerTreeNode.AMULET)
                ? Component.translatable("hud.moon_dark.amulet_locked")
                : !com.moonDark.player.MonarchDefense.hasAmulet(player)
                ? Component.translatable("hud.moon_dark.amulet_missing")
                : ClientHooks.hudAmuletCooldown() > 0
                ? Component.translatable("hud.moon_dark.amulet_cooldown", (ClientHooks.hudAmuletCooldown() + 19) / 20)
                : Component.translatable("hud.moon_dark.amulet_ready");
        line(g, mc, amulet, x, y + 11, 0xFFD8CFE6);

        line(g, mc, Component.translatable("hud.moon_dark.warriors", ClientHooks.hudFieldWarriors()), x, y + 22, 0xFFD8CFE6);
    }

    private static void line(GuiGraphics g, Minecraft mc, Component text, int x, int y, int color) {
        g.fill(x - 2, y - 1, x + mc.font.width(text) + 2, y + 9, 0x90000000);
        g.drawString(mc.font, text, x, y, color, false);
    }
}
