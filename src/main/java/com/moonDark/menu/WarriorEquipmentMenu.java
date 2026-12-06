package com.moonDark.menu;

import com.moonDark.army.WarriorEquipment;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import com.moonDark.stats.ShadowRecord;
import com.mojang.datafixers.util.Pair;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Окно снаряжения воина коллекции: 4 слота брони и 2 руки + инвентарь игрока.
 * <p>
 * Источник правды — запись воина на сервере: содержимое берётся из неё при открытии и пишется
 * обратно при каждом изменении слота; призванный воин переодевается сразу. Клиентская копия
 * только показывает слоты, всё перекладывание проверяет сервер (как в любом сундуке).
 */
public class WarriorEquipmentMenu extends AbstractContainerMenu {

    public static final int EQUIP_SLOTS = WarriorEquipment.SLOTS.size();
    /** Положение слотов в окне (см. {@code WarriorEquipmentScreen}). */
    public static final int ARMOR_X = 8, HAND_X = 152, SLOTS_Y = 18, INVENTORY_Y = 104;

    private final String recordId;
    private final Player player;
    private final SimpleContainer container = new SimpleContainer(EQUIP_SLOTS) {
        @Override
        public int getMaxStackSize() {
            return 1;
        }
    };
    private boolean loading;

    /** Клиент: из пакета открытия. */
    public WarriorEquipmentMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, buf.readUtf());
    }

    public WarriorEquipmentMenu(int id, Inventory inventory, String recordId) {
        super(ModMenus.WARRIOR_EQUIPMENT.get(), id);
        this.recordId = recordId;
        this.player = inventory.player;

        ShadowRecord record = record();
        if (record != null) {
            loading = true;
            for (int i = 0; i < EQUIP_SLOTS; i++) {
                container.setItem(i, WarriorEquipment.get(record, WarriorEquipment.SLOTS.get(i), player.registryAccess()));
            }
            loading = false;
        }
        container.addListener(c -> saveToRecord());

        for (int i = 0; i < EQUIP_SLOTS; i++) {
            EquipmentSlot slot = WarriorEquipment.SLOTS.get(i);
            boolean hand = slot.getType() == EquipmentSlot.Type.HAND;
            int x = hand ? HAND_X : ARMOR_X;
            int y = SLOTS_Y + (hand ? (i - 4 + 2) : i) * 18;
            addSlot(new EquipSlot(container, i, x, y, slot));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, INVENTORY_Y + 58));
        }
    }

    public String recordId() {
        return recordId;
    }

    /** Запись воина: на сервере — коллекция, на клиенте — её синхронизированная копия (для модели и имени). */
    @Nullable
    public ShadowRecord record() {
        ShadowArmy army = player.level().isClientSide ? ArmyManager.getClientArmy(player) : ArmyManager.getArmy(player);
        return army.getFromCollection(recordId);
    }

    private void saveToRecord() {
        if (loading || player.level().isClientSide) return;
        ShadowRecord record = record();
        if (record == null) return;
        Mob live = WarriorEquipment.liveWarrior(player, recordId);
        for (int i = 0; i < EQUIP_SLOTS; i++) {
            EquipmentSlot slot = WarriorEquipment.SLOTS.get(i);
            ItemStack stack = container.getItem(i);
            WarriorEquipment.set(record, slot, stack, player.registryAccess());
            if (live != null) {
                live.setItemSlot(slot, stack.copy());
                live.setDropChance(slot, 0);
            }
        }
        ArmyManager.getArmy(player).markDirty();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot source = slots.get(index);
        if (!source.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = source.getItem();
        ItemStack copy = stack.copy();
        int playerStart = EQUIP_SLOTS;
        int playerEnd = slots.size();
        if (index < EQUIP_SLOTS) {
            if (!moveItemStackTo(stack, playerStart, playerEnd, true)) return ItemStack.EMPTY;
        } else {
            boolean moved = false;
            for (int i = 0; i < EQUIP_SLOTS && !moved; i++) {
                Slot target = slots.get(i);
                if (!target.hasItem() && target.mayPlace(stack)) moved = moveItemStackTo(stack, i, i + 1, false);
            }
            if (!moved) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) source.setByPlayer(ItemStack.EMPTY);
        else source.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.isAlive() && (player.level().isClientSide || record() != null);
    }

    private class EquipSlot extends Slot {
        private final EquipmentSlot equipmentSlot;

        EquipSlot(SimpleContainer container, int index, int x, int y, EquipmentSlot equipmentSlot) {
            super(container, index, x, y);
            this.equipmentSlot = equipmentSlot;
        }

        public EquipmentSlot equipmentSlot() {
            return equipmentSlot;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return WarriorEquipment.fits(equipmentSlot, stack, player);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Nullable
        @Override
        public Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
            ResourceLocation icon = switch (equipmentSlot) {
                case HEAD -> InventoryMenu.EMPTY_ARMOR_SLOT_HELMET;
                case CHEST -> InventoryMenu.EMPTY_ARMOR_SLOT_CHESTPLATE;
                case LEGS -> InventoryMenu.EMPTY_ARMOR_SLOT_LEGGINGS;
                case FEET -> InventoryMenu.EMPTY_ARMOR_SLOT_BOOTS;
                case OFFHAND -> InventoryMenu.EMPTY_ARMOR_SLOT_SHIELD;
                default -> null;
            };
            return icon == null ? null : Pair.of(InventoryMenu.BLOCK_ATLAS, icon);
        }
    }
}
