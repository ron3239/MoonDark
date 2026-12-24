package com.moonDark.client.gui;

import com.moonDark.MoonDark;
import com.moonDark.army.WarriorEquipment;
import com.moonDark.client.tool.ToolUi;
import com.moonDark.menu.ModMenus;
import com.moonDark.menu.WarriorEquipmentMenu;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowRecord;
import com.moonDark.utils.StatsCalculator;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Снаряжение теневого воина: броня (слева), руки (справа), модель воина в нём (в центре)
 * и инвентарь игрока. Окно обычного размера интерфейса — как сундук, при любом масштабе.
 * Esc и «Коллекция» возвращают в коллекцию с этим же воином.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public class WarriorEquipmentScreen extends AbstractContainerScreen<WarriorEquipmentMenu> {

    private static final int WIN = 176, COLUMN = 116;

    private final WarriorPreview previews = new WarriorPreview();
    private int backWidth = 58;
    @Nullable
    private ShadowRecord record;

    public WarriorEquipmentScreen(WarriorEquipmentMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        // Колонка характеристик — часть окна: JEI ставит свой список правее неё
        this.imageWidth = WIN + 4 + COLUMN;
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
        addRenderableWidget(new ToolUi.Btn(leftPos + WIN - 3 - backWidth, topPos + 3, backWidth, 11, back, () -> false, this::onClose));
    }

    @Override
    protected void renderBg(@NotNull GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        UiTheme.panel(graphics, x, y, WIN, imageHeight);
        UiTheme.titleBar(graphics, x + 2, y + 2, WIN - 4);
        // Сцена с моделью
        graphics.fill(x + 28, y + 17, x + 148, y + 91, UiTheme.DEEP);
        for (Slot slot : menu.slots) {
            UiTheme.slot(graphics, x + slot.x, y + slot.y);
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
        UiTheme.titleText(graphics, font, record != null ? record.displayName() : title, 2, 2, WIN - 4, backWidth + 2);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFFB8A8D0, false);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        ItemStack offered = hoveredSlot != null && hoveredSlot.index >= WarriorEquipmentMenu.EQUIP_SLOTS && menu.getCarried().isEmpty()
                ? hoveredSlot.getItem() : ItemStack.EMPTY;
        renderColumn(graphics, offered);
        renderTooltip(graphics, mouseX, mouseY);
    }

    // ===== Характеристики воина; при наведении на вещь инвентаря — «было → станет» =====

    /** Слот, в который предмет попадёт: броня — свой, прочее — рука. */
    private EquipmentSlot target(ItemStack stack) {
        LivingEntity wearer = record == null ? null : previews.get(record);
        if (wearer == null) return EquipmentSlot.MAINHAND;
        EquipmentSlot slot = wearer.getEquipmentSlotForItem(stack);
        return WarriorEquipment.SLOTS.contains(slot) ? slot : EquipmentSlot.MAINHAND;
    }

    /**
     * Строки «характеристика, значение»: здоровье, урон и броня — итогом воина, как в коллекции, прочее —
     * прибавкой вещей. {@code offered} — вещь под указателем: изменившееся показано как «было → станет».
     */
    private List<Component[]> rows(ItemStack offered) {
        List<Component[]> out = new ArrayList<>();
        if (record == null) return out;
        EquipmentSlot slot = offered.isEmpty() ? null : target(offered);
        Map<Holder<Attribute>, double[]> flat = new LinkedHashMap<>(), share = new LinkedHashMap<>();
        for (Holder<Attribute> main : List.of(Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE, Attributes.ARMOR, Attributes.ARMOR_TOUGHNESS)) flat.put(main, new double[2]);
        for (int i = 0; i < WarriorEquipment.SLOTS.size(); i++) {
            EquipmentSlot s = WarriorEquipment.SLOTS.get(i);
            ItemStack worn = menu.slots.get(i).getItem();
            collect(worn, s, 0, flat, share);
            collect(s == slot ? offered : worn, s, 1, flat, share);
        }
        var player = Minecraft.getInstance().player;
        double[][] base = {{StatsCalculator.calculateHealthForRecord(record, player)}, {StatsCalculator.calculateDamageForRecord(record, player)},
                {record.getArmor() + com.moonDark.domain.DomainLogic.forgeArmor(player)}};
        List<Holder<Attribute>> total = List.of(Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE, Attributes.ARMOR);
        flat.forEach((attribute, v) -> {
            int i = total.indexOf(attribute);
            double add = i < 0 ? 0 : base[i][0];
            java.util.function.DoubleFunction<String> text = i < 0 ? UiTheme::flat : n -> UiTheme.number(Math.round(n * 10) / 10.0);
            out.add(row(attribute, v, text.apply(v[0] + add), text.apply(v[1] + add)));
        });
        share.forEach((attribute, v) -> out.add(row(attribute, v, UiTheme.percent(v[0]), UiTheme.percent(v[1]))));
        return out;
    }

    private static void collect(ItemStack stack, EquipmentSlot slot, int index, Map<Holder<Attribute>, double[]> flat, Map<Holder<Attribute>, double[]> share) {
        if (stack.isEmpty()) return;
        stack.forEachModifier(slot, (attribute, modifier) -> (modifier.operation() == AttributeModifier.Operation.ADD_VALUE ? flat : share)
                .computeIfAbsent(attribute, k -> new double[2])[index] += modifier.amount());
    }

    private static Component[] row(Holder<Attribute> attribute, double[] v, String was, String then) {
        Component name = Component.translatable(attribute.value().getDescriptionId());
        if (Math.abs(v[0] - v[1]) < 1e-6) return new Component[]{name, Component.literal(was)};
        return new Component[]{name, Component.literal(was + " → ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(then).withStyle(v[1] > v[0] ? ChatFormatting.GREEN : ChatFormatting.RED))};
    }

    private void renderColumn(GuiGraphics g, ItemStack offered) {
        int x = leftPos + WIN + 4, y = topPos;
        UiTheme.panel(g, x, y, COLUMN, imageHeight);
        UiTheme.title(g, font, Component.translatable(offered.isEmpty() ? "gui.moon_dark.equipment.stats" : "gui.moon_dark.equipment.changes"),
                x + 2, y + 2, COLUMN - 4, 0);
        ItemStack worn = offered.isEmpty() ? ItemStack.EMPTY : menu.slots.get(WarriorEquipment.SLOTS.indexOf(target(offered))).getItem();
        Component note = offered.isEmpty() ? Component.translatable("gui.moon_dark.equipment.hover")
                : worn.isEmpty() ? Component.translatable("gui.moon_dark.equipment.empty_slot")
                : Component.translatable("gui.moon_dark.equipment.instead", worn.getHoverName());
        int ty = y + 19;
        for (Component[] row : rows(offered)) {
            if (ty > y + imageHeight - 52) break;
            UiTheme.fitted(g, font, row[0], x + 6, ty, COLUMN - 12, UiTheme.DIM);
            g.drawString(font, row[1], x + 10, ty + 10, 0xFFFFFFFF, false);
            ty += 22;
        }
        var lines = font.split(note, COLUMN - 12);
        ty = y + imageHeight - 6 - lines.size() * 9;
        for (var line : lines) {
            g.drawString(font, line, x + 6, ty, offered.isEmpty() ? 0xFF7A7088 : UiTheme.TEXT, false);
            ty += 9;
        }
    }

    @Override
    public void onClose() {
        String recordId = menu.recordId();
        super.onClose();
        Minecraft.getInstance().setScreen(new CollectionScreen(recordId));
    }
}
