package com.moonDark.client.tool;

import com.moonDark.client.gui.UiTheme;
import com.moonDark.MoonDark;
import com.moonDark.client.tool.ToolUi.Btn;
import com.moonDark.client.tool.ToolUi.IntBox;
import com.moonDark.menu.LootCacheMenu;
import com.moonDark.menu.ModMenus;
import com.moonDark.network.ServerboundBlockEditPacket;
import com.moonDark.structure.LootCacheBlockEntity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import org.lwjgl.glfw.GLFW;

/** Окно тайника: таблица добычи (или пусто — точное содержимое), вид сундука, своя таблица из предметов. */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public class LootCacheScreen extends AbstractContainerScreen<LootCacheMenu> {

    private NameBox table;
    private IntBox min, max;
    private int container;
    private boolean known, converted;

    public LootCacheScreen(LootCacheMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 178;
        imageHeight = 244;
        NameBox.request(menu.pos(), "loot");
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(ModMenus.LOOT_CACHE.get(), LootCacheScreen::new);
    }

    @Override
    protected void init() {
        super.init();
        LootCacheBlockEntity be = minecraft.level.getBlockEntity(menu.pos()) instanceof LootCacheBlockEntity b ? b : null;
        String name = table != null ? table.getValue() : be == null ? "" : be.table;
        int lo = min != null ? min.value() : be == null ? 3 : be.minRolls, hi = max != null ? max.value() : be == null ? 6 : be.maxRolls;
        if (!known && be != null) container = be.container;
        known = true;
        table = addRenderableWidget(new NameBox(leftPos + 8, topPos + 27, imageWidth - 16, name, Component.translatable("gui.moon_dark.loot_cache.table"),
                () -> NameBox.names("loot"), n -> ""));
        addRenderableWidget(new Btn(leftPos + 8, topPos + 47, 80, 15, kind(), () -> false, () -> {
            container = (container + 1) % LootCacheBlockEntity.CONTAINERS.size();
            rebuildWidgets();
        }).tip("gui.moon_dark.loot_cache.container_tip"));
        addRenderableWidget(new Btn(leftPos + 90, topPos + 47, 80, 15, Component.translatable("gui.moon_dark.loot_cache.convert"), () -> false, () -> {
            push("convert");
            converted = true;
        }).tip("gui.moon_dark.loot_cache.convert_tip"));
        min = addRenderableWidget(new IntBox(leftPos + 8, topPos + 65, 24, lo, 1, LootCacheBlockEntity.SLOTS, Component.translatable("gui.moon_dark.loot_cache.min")));
        max = addRenderableWidget(new IntBox(leftPos + 34, topPos + 65, 24, hi, 1, LootCacheBlockEntity.SLOTS, Component.translatable("gui.moon_dark.loot_cache.max")));
        addRenderableWidget(new Btn(leftPos + 61, topPos + 65, 109, 16, Component.translatable("gui.moon_dark.loot_cache.export"), () -> false, () -> push("export"))
                .tip("gui.moon_dark.loot_cache.export_tip"));
    }

    private Component kind() {
        return LootCacheBlockEntity.CONTAINERS.get(container).getName();
    }

    private void push(String action) {
        CompoundTag tag = new CompoundTag();
        tag.putString("Table", table.getValue());
        tag.putInt("Container", container);
        tag.putInt("Min", min.value());
        tag.putInt("Max", Math.max(min.value(), max.value()));
        tag.putString("Action", action);
        ServerboundBlockEditPacket.send(menu.pos(), tag);
    }

    @Override
    public void removed() {
        if (!converted) push("");
        super.removed();
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        ToolUi.panel(g, leftPos, topPos, imageWidth, imageHeight);
        for (Slot s : menu.slots) ToolUi.slot(g, leftPos + s.x, topPos + s.y);
        // С таблицей предметы в сундук не попадут — ячейки приглушены
        if (!table.getValue().isBlank()) {
            g.fill(leftPos + LootCacheMenu.SLOTS_X - 1, topPos + LootCacheMenu.SLOTS_Y - 1, leftPos + LootCacheMenu.SLOTS_X + 161, topPos + LootCacheMenu.SLOTS_Y + 53, 0x60100818);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        UiTheme.title(g, font, title, 2, 2, imageWidth - 4, 0);
        g.drawString(font, Component.translatable("gui.moon_dark.loot_cache.table"), 8, 17, ToolUi.DIM, false);
        boolean random = !table.getValue().isBlank();
        String text = Component.translatable(random ? "gui.moon_dark.loot_cache.mode_table" : "gui.moon_dark.loot_cache.mode_items").getString();
        g.drawString(font, font.plainSubstrByWidth(text, imageWidth - 16), 8, 82, random ? UiTheme.ACCENT : 0xFFA0FFA0, false);
        g.drawString(font, playerInventoryTitle, 8, LootCacheMenu.INV_Y - 11, ToolUi.DIM, false);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        table.renderList(g, mx, my);
        renderTooltip(g, mx, my);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        return table.clickList(mx, my) || super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        return table.scrollList(mx, my, dy) || super.mouseScrolled(mx, my, dx, dy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        // Пока печатают имя, «E» не закрывает окно
        if (key != GLFW.GLFW_KEY_ESCAPE && getFocused() instanceof net.minecraft.client.gui.components.EditBox box && box.canConsumeInput()) {
            box.keyPressed(key, scan, modifiers);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
}
