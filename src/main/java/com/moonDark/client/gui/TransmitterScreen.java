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
        // Таблица ресурсов или сборка — вкладки над панелью
        int tx = x + imageWidth + 4;
        panel(g, tx, y + TAB_H, TABLE_W, imageHeight);
        tab(g, tx, y, TABLE_W / 2 - 1, !assembly, mouseX, mouseY);
        tab(g, tx + TABLE_W / 2 + 1, y, TABLE_W / 2 - 1, assembly, mouseX, mouseY);
    }

    private static final int TAB_H = 14;
    /** Вкладка «Сборка» (правки 8): чек-лист, схема по слоям, призрак в мире. */
    private boolean assembly;

    /** Для сценариев проверки: открыть вкладку «Сборка». */
    public void showAssembly() {
        assembly = true;
    }

    private void tab(GuiGraphics g, int x, int y, int w, boolean active, int mx, int my) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + TAB_H;
        g.fill(x, y, x + w, y + TAB_H, 0xFF0A060E);
        g.fill(x + 1, y + 1, x + w - 1, y + TAB_H, active ? 0xFF2E2238 : hover ? 0xFF241A2C : 0xFF181020);
        if (active) g.fill(x + 1, y + 1, x + w - 1, y + 2, 0xFFC9A6FF);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int tx = leftPos + imageWidth + 4;
        if (my >= topPos && my < topPos + TAB_H && mx >= tx && mx < tx + TABLE_W) {
            assembly = mx >= tx + TABLE_W / 2;
            return true;
        }
        if (assembly && ghostButton != null && mx >= ghostButton[0] && mx < ghostButton[2] && my >= ghostButton[1] && my < ghostButton[3]) {
            com.moonDark.client.TransmitterGhost.toggle(menu.pos());
            minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1F));
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    /** Кнопка призрака в координатах экрана: x0, y0, x1, y1. */
    private int[] ghostButton;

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
        int tabX = imageWidth + 4;
        tabLabel(g, Component.translatable("gui.moon_dark.transmitter.tab_resources"), tabX, TABLE_W / 2 - 1, !assembly);
        tabLabel(g, Component.translatable("gui.moon_dark.transmitter.tab_assembly"), tabX + TABLE_W / 2 + 1, TABLE_W / 2 - 1, assembly);
        if (assembly) renderAssembly(g);
        else renderTable(g);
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

    private void tabLabel(GuiGraphics g, Component text, int x, int w, boolean active) {
        String t = font.plainSubstrByWidth(text.getString(), w - 6);
        g.drawString(font, t, x + (w - font.width(t)) / 2, 4, active ? 0xFFE8D8FF : 0xFF8A7A9A, false);
    }

    private static final int CELL = 11;

    /**
     * Сборка Алтаря: ступени по шагам с числом готовых частей, схема двух слоёв сверху (пол и уровень
     * Передатчика) — зелёным готовое, фиолетовым недостающее, красным чужой блок на месте схемы.
     */
    private void renderAssembly(GuiGraphics g) {
        int x = imageWidth + 4 + 6, y = TAB_H + 5, w = TABLE_W - 12;
        net.minecraft.core.BlockPos core = menu.pos();
        var checks = com.moonDark.block.TransmitterStructure.check(minecraft.level, core);
        int tier = com.moonDark.block.TransmitterStructure.tier(minecraft.level, core);
        g.drawString(font, font.plainSubstrByWidth(Component.translatable("gui.moon_dark.transmitter.altar", roman(tier)).getString(), w), x, y, 0xFFE0C8FF, false);
        y += 12;
        y = step(g, x, y, w, 1, Component.translatable("gui.moon_dark.transmitter.step1"), 1, 1, 0);
        for (int t = 2; t <= 3; t++) {
            int[] pr = com.moonDark.block.TransmitterStructure.progress(checks, t);
            int wrong = 0;
            for (var c : checks) if (c.part().tier() == t && c.state() == com.moonDark.block.TransmitterStructure.State.WRONG) wrong++;
            y = step(g, x, y, w, t, Component.translatable("gui.moon_dark.transmitter.step" + t), pr[0], pr[1], wrong);
        }
        // Схема: слой пола (−1) и слой Передатчика (0 и +1)
        y += 2;
        int gx0 = x + 2, gx1 = x + 2 + CELL * 5 + 10;
        g.drawString(font, Component.translatable("gui.moon_dark.transmitter.layer_floor"), gx0, y, 0xFF9A90AA, false);
        g.drawString(font, Component.translatable("gui.moon_dark.transmitter.layer_core"), gx1, y, 0xFF9A90AA, false);
        y += 10;
        for (int dz = -2; dz <= 2; dz++)
            for (int dx = -2; dx <= 2; dx++) {
                cell(g, gx0 + (dx + 2) * CELL, y + (dz + 2) * CELL, checks, dx, -1, dz, false);
                cell(g, gx1 + (dx + 2) * CELL, y + (dz + 2) * CELL, checks, dx, 0, dz, dx == 0 && dz == 0);
            }
        y += CELL * 5 + 4;
        // Кнопка призрака
        boolean on = com.moonDark.client.TransmitterGhost.shownFor(core);
        Component label = Component.translatable(tier >= 3 ? "gui.moon_dark.transmitter.ghost_done"
                : on ? "gui.moon_dark.transmitter.ghost_off" : "gui.moon_dark.transmitter.ghost_on");
        int bx0 = x, by0 = y, bx1 = x + w, by1 = y + 14;
        ghostButton = tier >= 3 ? null : new int[]{leftPos + bx0, topPos + by0, leftPos + bx1, topPos + by1};
        g.fill(bx0, by0, bx1, by1, tier >= 3 ? 0xFF1E3A24 : on ? 0xFF5A3A90 : 0xFF3A2456);
        g.renderOutline(bx0, by0, w, 14, tier >= 3 ? 0xFF60C070 : 0xFF9A70D0);
        String lt = font.plainSubstrByWidth(label.getString(), w - 4);
        g.drawString(font, lt, x + (w - font.width(lt)) / 2, y + 3, 0xFFFFFFFF, false);
    }

    /** Строка шага: значок готовности, номер, текст с переносом, счётчик частей. */
    private int step(GuiGraphics g, int x, int y, int w, int n, Component text, int ok, int all, int wrong) {
        boolean done = ok >= all;
        g.drawString(font, done ? "✔" : "•", x, y, done ? 0xFF70E080 : 0xFFC9A6FF, false);
        String count = all > 1 ? ok + "/" + all : "";
        int cw = font.width(count);
        var lines = font.split(Component.literal(n + ". ").append(text), w - 10 - cw - 4);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, lines.get(i), x + 9, y + i * 9, done ? 0xFFB0D8B8 : 0xFFE8D8FF, false);
        }
        if (!count.isEmpty()) g.drawString(font, count, x + w - cw, y, done ? 0xFF70E080 : 0xFFFFC070, false);
        y += Math.max(1, lines.size()) * 9;
        if (wrong > 0) {
            g.drawString(font, font.plainSubstrByWidth(Component.translatable("gui.moon_dark.transmitter.wrong", wrong).getString(), w - 9), x + 9, y, 0xFFFF7070, false);
            y += 9;
        }
        return y + 2;
    }

    private void cell(GuiGraphics g, int x, int y, java.util.List<com.moonDark.block.TransmitterStructure.Check> checks, int dx, int dy, int dz, boolean core) {
        g.fill(x, y, x + CELL - 1, y + CELL - 1, 0xFF181020);
        if (core) {
            g.fill(x + 1, y + 1, x + CELL - 2, y + CELL - 2, 0xFFB070F0);
            return;
        }
        com.moonDark.block.TransmitterStructure.Check found = null;
        for (var c : checks) {
            var o = c.part().offset();
            if (o.getX() == dx && o.getZ() == dz && o.getY() == dy) found = c;
        }
        if (found == null) return;
        int color = switch (found.state()) {
            case OK -> 0xFF50C060;
            case MISSING -> 0xFF6A4A8A;
            case WRONG -> 0xFFE04848;
        };
        g.fill(x + 1, y + 1, x + CELL - 2, y + CELL - 2, color);
        String glyph = found.part().block() instanceof com.moonDark.block.PylonBlock ? "П" : "";
        if (!glyph.isEmpty()) g.drawString(font, glyph, x + (CELL - 1 - font.width(glyph)) / 2, y + 2, 0xFFFFFFFF, false);
    }

    private void renderTable(GuiGraphics g) {
        int x = imageWidth + 4 + 6;
        int y = TAB_H + 5;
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

    public static String compact(long n) {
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
