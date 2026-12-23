package com.moonDark.client.gui;

import com.moonDark.MoonDark;
import com.moonDark.army.WarriorEquipment;
import com.moonDark.menu.ModMenus;
import com.moonDark.menu.WarriorEquipmentMenu;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowRecord;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Снаряжение теневого воина: броня (слева), руки (справа), модель воина в нём (в центре)
 * и инвентарь игрока. Окно обычного размера интерфейса — как сундук, при любом масштабе.
 * Esc и «Коллекция» возвращают в коллекцию с этим же воином.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public class WarriorEquipmentScreen extends AbstractContainerScreen<WarriorEquipmentMenu> {

    private final WarriorPreview previews = new WarriorPreview();
    private int backWidth = 58;
    @Nullable
    private ShadowRecord record;

    public WarriorEquipmentScreen(WarriorEquipmentMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 186;
        this.inventoryLabelY = WarriorEquipmentMenu.INVENTORY_Y - 11;
        this.titleLabelY = 6;
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(ModMenus.WARRIOR_EQUIPMENT.get(), WarriorEquipmentScreen::new);
    }

    @Override
    protected void init() {
        super.init();
        record = ArmyManager.getClientArmy(Minecraft.getInstance().player).getFromCollection(menu.recordId());
        // Ширина кнопки — по подписи с полями: «Коллекция» на русском вплотную упиралась в края (правки 7)
        Component back = Component.translatable("gui.moon_dark.equipment.back");
        backWidth = font.width(back) + 12;
        addRenderableWidget(Button.builder(back, b -> onClose())
                .bounds(leftPos + imageWidth - 4 - backWidth, topPos + 3, backWidth, 12).build());
    }

    @Override
    protected void renderBg(@NotNull GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        graphics.fill(x, y, x + imageWidth, y + imageHeight, 0xFF0A060E);
        graphics.fill(x + 1, y + 1, x + imageWidth - 1, y + imageHeight - 1, 0xFF7A5A92);
        graphics.fill(x + 2, y + 2, x + imageWidth - 2, y + imageHeight - 2, 0xFF2E2238);
        // Сцена с моделью
        graphics.fill(x + 28, y + 17, x + 148, y + 91, 0xFF1C1424);
        for (Slot slot : menu.slots) {
            graphics.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + 17, y + slot.y + 17, 0xFF120C18);
            graphics.fill(x + slot.x, y + slot.y, x + slot.x + 16, y + slot.y + 16, 0xFF3A2C46);
        }
        LivingEntity preview = record == null ? null : previews.get(record);
        if (preview != null) {
            // Модель — в том, что лежит в слотах сейчас
            if (preview instanceof Mob mob) {
                for (int i = 0; i < WarriorEquipmentMenu.EQUIP_SLOTS; i++) {
                    mob.setItemSlot(WarriorEquipment.SLOTS.get(i), menu.slots.get(i).getItem());
                }
            }
            graphics.enableScissor(x + 28, y + 17, x + 148, y + 91);
            // Воин и маг мода выше своего хитбокса: в полный размер голова уходит за рамку
            WarriorPreview.render(graphics, preview, x + 88, y + 86, preview instanceof com.moonDark.entity.ShadowEntity ? 50 : 62, 30);
            graphics.disableScissor();
        }
    }

    @Override
    protected void renderLabels(@NotNull GuiGraphics graphics, int mouseX, int mouseY) {
        // Имя не заходит под кнопку: длинное — с многоточием
        int room = imageWidth - 4 - backWidth - 3 - titleLabelX;
        Component name = record != null ? record.displayName() : title;
        String text = font.width(name) <= room ? name.getString()
                : font.plainSubstrByWidth(name.getString(), room - font.width("…")) + "…";
        graphics.drawString(font, text, titleLabelX, titleLabelY, 0xFFE0C8FF, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFFB8A8D0, false);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    public void onClose() {
        String recordId = menu.recordId();
        super.onClose();
        Minecraft.getInstance().setScreen(new CollectionScreen(recordId));
    }
}
