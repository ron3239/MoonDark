package com.moonDark.menu;

import com.moonDark.block.TransmitterBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

/** Окно Передатчика: вход 3 × 3 (на склад), выход 3 × 3 (со склада), инвентарь игрока. */
public class TransmitterMenu extends AbstractContainerMenu {

    public static final int WIDTH = 230;
    public static final int INPUT_X = 8, OUTPUT_X = WIDTH - 8 - 54, GRID_Y = 30;
    /** Инвентарь игрока — по центру окна. */
    public static final int INV_X = (WIDTH - 162) / 2, INV_Y = 110;

    private final ContainerData data;
    private final BlockPos pos;

    /** Клиент: ячейки пустые, содержимое придёт синхронизацией меню. */
    public TransmitterMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, buf.readBlockPos(), new ItemStackHandler(TransmitterBlockEntity.SLOTS),
                new ItemStackHandler(TransmitterBlockEntity.SLOTS), new SimpleContainerData(3));
    }

    public TransmitterMenu(int id, Inventory inventory, TransmitterBlockEntity be, ContainerData data) {
        this(id, inventory, be.getBlockPos(), be.input(), be.outputView(), data);
    }

    private TransmitterMenu(int id, Inventory inventory, BlockPos pos, IItemHandler input, IItemHandler output, ContainerData data) {
        super(ModMenus.TRANSMITTER.get(), id);
        this.data = data;
        this.pos = pos;
        for (int i = 0; i < TransmitterBlockEntity.SLOTS; i++) {
            addSlot(new SlotItemHandler(input, i, INPUT_X + (i % 3) * 18, GRID_Y + (i / 3) * 18));
        }
        for (int i = 0; i < TransmitterBlockEntity.SLOTS; i++) {
            addSlot(new SlotItemHandler(output, i, OUTPUT_X + (i % 3) * 18, GRID_Y + (i / 3) * 18) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }
            });
        }
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col + row * 9 + 9, INV_X + col * 18, INV_Y + row * 18));
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, INV_X + col * 18, INV_Y + 58));
        addDataSlots(data);
    }

    public int tier() {
        return data.get(0);
    }

    public int status() {
        return data.get(1);
    }

    public int sent() {
        return data.get(2);
    }

    public BlockPos pos() {
        return pos;
    }

    /** Предметы во входе (для таблицы «в мире / в Передатчике / на складе»). */
    public java.util.List<ItemStack> inputStacks() {
        java.util.List<ItemStack> out = new java.util.ArrayList<>();
        for (int i = 0; i < TransmitterBlockEntity.SLOTS; i++) out.add(slots.get(i).getItem());
        return out;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        int machine = TransmitterBlockEntity.SLOTS * 2;
        if (index < machine) {
            if (!moveItemStackTo(stack, machine, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, 0, TransmitterBlockEntity.SLOTS, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) < 64
                && player.level().getBlockEntity(pos) instanceof TransmitterBlockEntity;
    }
}
