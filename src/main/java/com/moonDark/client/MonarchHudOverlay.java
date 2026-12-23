package com.moonDark.client;

import com.moonDark.MoonDark;
import com.moonDark.client.gui.UiTheme;
import com.moonDark.config.MoonDarkClientConfig;
import com.moonDark.item.ShadowGear;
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
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * HUD Монарха: полоса ауры с числом, амулет и число воинов — значками. Левый нижний угол;
 * выключается в клиентском конфиге. Подложка полупрозрачная — читается и на снегу, и ночью.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public final class MonarchHudOverlay {

    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "monarch_hud");
    private static final int BAR = 80, W = BAR + 8, H = 30;
    private static ItemStack amulet, helmet;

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
        if (amulet == null) {
            amulet = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(ResourceLocation.parse(PlayerTreeNode.AMULET.icon())));
            helmet = new ItemStack(ShadowGear.ITEMS.get(ShadowGear.Grade.DUSK).get(ShadowGear.Piece.HELMET).get());
        }
        MonarchStats stats = MonarchManager.getClientStats(player);
        // На крупном масштабе интерфейса слева от хотбара места нет — поднимаемся над ним
        boolean tight = (g.guiWidth() - 182) / 2 < W + 6;
        int x = 4, y = g.guiHeight() - H - (tight ? 52 : 4);
        g.fill(x, y, x + W, y + H, 0x80100818);
        g.fill(x, y, x + 1, y + H, UiTheme.ACCENT);

        // Амулет: цветной — готов, серый — не надет, не изучен или перезаряжается (тогда рядом секунды)
        int cooldown = ClientHooks.hudAmuletCooldown();
        boolean worn = stats.hasNode(PlayerTreeNode.AMULET) && MonarchDefense.hasAmulet(player);
        boolean ready = worn && cooldown <= 0;
        icon(g, amulet, x + 4, y + 2, ready);
        if (worn && !ready) g.drawString(mc.font, Component.translatable("gui.moon_dark.collection.seconds", (cooldown + 19) / 20), x + 20, y + 6, UiTheme.WARN);
        else g.drawString(mc.font, ready ? "✔" : "—", x + 20, y + 6, ready ? UiTheme.GOOD : UiTheme.DIM);
        int warriors = ClientHooks.hudFieldWarriors();
        icon(g, helmet, x + 48, y + 2, warriors > 0);
        g.drawString(mc.font, Integer.toString(warriors), x + 65, y + 6, warriors > 0 ? 0xFFFFFFFF : UiTheme.DIM);

        // Аура
        boolean asleep = !stats.hasNode(PlayerTreeNode.AURA);
        int auraCd = ClientHooks.hudAuraCooldown();
        float aura = player.getAbsorptionAmount(), max = player.getMaxAbsorption();
        int bx = x + 4, by = y + 19;
        g.fill(bx, by, bx + BAR, by + 9, 0xFF0A060E);
        g.fill(bx + 1, by + 1, bx + BAR - 1, by + 8, 0xFF241A2E);
        int fill = max <= 0 || asleep ? 0 : Math.round((BAR - 2) * Mth.clamp(aura / max, 0, 1));
        if (fill > 0) {
            g.fill(bx + 1, by + 1, bx + 1 + fill, by + 8, auraCd > 0 ? 0xFF5A4A68 : 0xFF7A35D8);
            g.fill(bx + 1, by + 1, bx + 1 + fill, by + 3, auraCd > 0 ? 0xFF74648A : 0xFFA868FF);
        }
        String text = asleep ? Component.translatable("hud.moon_dark.aura_short_asleep").getString()
                : auraCd > 0 ? Component.translatable("hud.moon_dark.aura_short_cooldown", (auraCd + 19) / 20).getString()
                : Math.round(aura) + " / " + Math.round(max);
        g.drawString(mc.font, text, bx + (BAR - mc.font.width(text)) / 2, by + 1, asleep || auraCd > 0 ? 0xFFB8A8C8 : 0xFFFFFFFF);
    }

    /** Предмет 14 × 14; погашенный — под тёмной пеленой. */
    private static void icon(GuiGraphics g, ItemStack stack, int x, int y, boolean lit) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(14 / 16F, 14 / 16F, 1);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
        if (lit) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        g.fill(x, y, x + 14, y + 14, 0xB0181420);
        g.pose().popPose();
    }
}
