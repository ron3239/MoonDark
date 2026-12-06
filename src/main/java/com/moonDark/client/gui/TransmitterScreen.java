package com.moonDark.client.gui;

import com.moonDark.MoonDark;
import com.moonDark.block.TransmitterBlockEntity;
import com.moonDark.domain.DomainClientState;
import com.moonDark.domain.DomainManager;
import com.moonDark.domain.DomainResource;
import com.moonDark.domain.DomainTransfer;
import com.moonDark.menu.ModMenus;
import com.moonDark.menu.TransmitterMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import org.jetbrains.annotations.NotNull;

/**
 * Окно Передатчика Владений (правки 7). Слева — что уйдёт на склад, справа — что пришло со склада,
 * между ними — ступень, скорость и состояние передачи. Справа от окна — таблица ресурсов: сколько
 * у игрока в инвентаре, сколько в Передатчике и сколько уже на складе владений.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public class TransmitterScreen extends AbstractContainerScreen<TransmitterMenu> {

    private static final int TABLE_W = 150;

    public TransmitterScreen(TransmitterMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = TransmitterMenu.WIDTH;
        this.imageHeight = 192;
        this.inventoryLabelX = TransmitterMenu.INV_X;
        this.inventoryLabelY = TransmitterMenu.INV_Y - 11;
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(ModMenus.TRANSMITTER.get(), TransmitterScreen::new);
    }

    @Override
    protected void init() {
        super.init();
        // Окно вместе с таблицей — по центру экрана
        leftPos = (width - imageWidth - TABLE_W - 4) / 2;
    }

    @Override
    protected void renderBg(@NotNull GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        panel(g, x, y, imageWidth, imageHeight);
        for (Slot slot : menu.slots) {
            g.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + 17, y + slot.y + 17, 0xFF120C18);
            g.fill(x + slot.x, y + slot.y, x + slot.x + 16, y + slot.y + 16, slot.index < TransmitterBlockEntity.SLOTS * 2 ? 0xFF3A2456 : 0xFF3A2C46);
        }
        // Поток между входом и выходом
        int cx = x + imageWidth / 2;
        int status = menu.status();
        boolean working = status == TransmitterBlockEntity.STATUS_WORKING;
        long t = minecraft.level.getGameTime();
        for (int i = 0; i < 5; i++) {
            int px = cx - 22 + (int) ((t * 2 + i * 9) % 44);
            g.fill(px, y + 43, px + 3, y + 46, working ? 0xFFC9A6FF : 0xFF4A3A5A);
        }
        // Таблица ресурсов
        int tx = x + imageWidth + 4;
        panel(g, tx, y, TABLE_W, imageHeight);
    }

    private static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF0A060E);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF7A5A92);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0xFF2E2238);
    }

    @Override
    protected void renderLabels(@NotNull GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 8, 6, 0xFFE0C8FF, false);
        g.drawString(font, Component.translatable("gui.moon_dark.transmitter.to_domain"), TransmitterMenu.INPUT_X, 19, 0xFFB8A8D0, false);
        Component from = Component.translatable("gui.moon_dark.transmitter.from_domain");
        g.drawString(font, from, imageWidth - 8 - font.width(from), 19, 0xFFB8A8D0, false);
        int cx = imageWidth / 2;
        int half = (TransmitterMenu.OUTPUT_X - TransmitterMenu.INPUT_X - 54) / 2 - 3;
        clipped(g, Component.translatable("gui.moon_dark.transmitter.tier", roman(menu.tier())), cx, 31, half, 0xFFE8D8FF);
        clipped(g, Component.translatable("gui.moon_dark.transmitter.speed", TransmitterBlockEntity.rate(menu.tier()) * 2), cx, 50, half, 0xFF9A90AA);
        Component status = switch (menu.status()) {
            case TransmitterBlockEntity.STATUS_WORKING -> Component.translatable("gui.moon_dark.transmitter.working");
            case TransmitterBlockEntity.STATUS_NO_DOMAIN -> Component.translatable("gui.moon_dark.transmitter.no_domain");
            case TransmitterBlockEntity.STATUS_FULL -> Component.translatable("gui.moon_dark.transmitter.full");
            case TransmitterBlockEntity.STATUS_NO_FUEL -> Component.translatable("gui.moon_dark.transmitter.no_fuel");
            case TransmitterBlockEntity.STATUS_NO_OWNER -> Component.translatable("gui.moon_dark.transmitter.no_owner");
            default -> Component.translatable("gui.moon_dark.transmitter.idle");
        };
        int color = menu.status() < 0 ? 0xFFFF8080 : menu.status() > 0 ? 0xFFA0FFA0 : 0xFFCFC4E0;
        clipped(g, status, cx, 61, half, color);
        clipped(g, Component.translatable("gui.moon_dark.transmitter.sent", menu.sent()), cx, 72, half, 0xFF9A90AA);
        // Плата — над инвентарём во всю ширину окна
        clipped(g, Component.translatable("gui.moon_dark.transmitter.fee", DomainTransfer.ITEMS_PER_FEE), cx, 87, imageWidth / 2 - 8, 0xFF7A7090);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFFB8A8D0, false);
        renderTable(g);
    }

    /** Подпись по центру, не шире {@code half} в каждую сторону: длинная — уменьшенным шрифтом. */
    private void clipped(GuiGraphics g, Component text, int cx, int y, int half, int color) {
        int w = font.width(text);
        if (w <= half * 2) {
            g.drawCenteredString(font, text, cx, y, color);
            return;
        }
        float k = Math.max(0.6F, half * 2F / w);
        g.pose().pushPose();
        g.pose().translate(cx, y + (1 - k) * 4, 0);
        g.pose().scale(k, k, 1);
        g.drawCenteredString(font, font.plainSubstrByWidth(text.getString(), (int) (half * 2 / k)), 0, 0, color);
        g.pose().popPose();
    }

    private void renderTable(GuiGraphics g) {
        int x = imageWidth + 4 + 6;
        int y = 6;
        g.drawString(font, Component.translatable("gui.moon_dark.transmitter.table"), x, y, 0xFFE0C8FF, false);
        y += 12;
        int c1 = x + 18, c2 = x + 62, c3 = x + 102;
        g.drawString(font, Component.translatable("gui.moon_dark.transmitter.col_inv"), c1, y, 0xFF9A90AA, false);
        g.drawString(font, Component.translatable("gui.moon_dark.transmitter.col_tx"), c2, y, 0xFF9A90AA, false);
        g.drawString(font, Component.translatable("gui.moon_dark.transmitter.col_domain"), c3, y, 0xFF9A90AA, false);
        y += 11;
        DomainManager.Plot plot = DomainClientState.plot();
        long capacity = plot == null ? 0 : plot.capacity(true);
        for (DomainResource r : DomainResource.values()) {
            long inv = 0, tx = 0;
            for (ItemStack s : minecraft.player.getInventory().items) if (DomainResource.of(s) == r) inv += s.getCount();
            for (ItemStack s : menu.inputStacks()) if (DomainResource.of(s) == r) tx += s.getCount();
            long dom = plot == null ? 0 : plot.storage.get(r);
            g.renderItem(r.icon(), x - 2, y - 4);
            g.drawString(font, compact(inv), c1, y, inv > 0 ? 0xFFFFFFFF : 0xFF6A6078, false);
            g.drawString(font, compact(tx), c2, y, tx > 0 ? 0xFFC9A6FF : 0xFF6A6078, false);
            boolean full = r != DomainResource.VOID_PEARL && dom >= capacity && capacity > 0;
            g.drawString(font, compact(dom), c3, y, full ? 0xFFFF8080 : dom > 0 ? 0xFFA0FFA0 : 0xFF6A6078, false);
            y += 13;
        }
        y += 2;
        Component cap = plot == null ? Component.translatable("gui.moon_dark.transmitter.no_domain")
                : Component.translatable("gui.moon_dark.transmitter.capacity", compact(capacity));
        g.drawString(font, cap, x, y, 0xFF9A90AA, false);
    }

    static String compact(long n) {
        if (n >= 1_000_000) return String.format("%.1fM", n / 1_000_000.0);
        if (n >= 10_000) return String.format("%.1fk", n / 1000.0);
        return Long.toString(n);
    }

    private static String roman(int n) {
        return switch (n) {
            case 3 -> "III";
            case 2 -> "II";
            default -> "I";
        };
    }

    @Override
    public void render(@NotNull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }
}
