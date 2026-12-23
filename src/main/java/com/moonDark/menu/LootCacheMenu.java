package com.moonDark.menu;

import com.moonDark.structure.LootCacheBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Окно тайника данжа: 27 ячеек содержимого и инвентарь; настройки идут отдельным пакетом. */
public class LootCacheMenu extends AbstractContainerMenu {

    public static final int SLOTS_X = 9, SLOTS_Y = 92, INV_Y = 162;

    private final BlockPos pos;

    public LootCacheMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, buf.readBlockPos(), new SimpleContainer(LootCacheBlockEntity.SLOTS));
    }

    public LootCacheMenu(int id, Inventory inventory, BlockPos pos, Container items) {
        super(ModMenus.LOOT_CACHE.get(), id);
        this.pos = pos;
        for (int i = 0; i < LootCacheBlockEntity.SLOTS; i++) addSlot(new Slot(items, i, SLOTS_X + i % 9 * 18, SLOTS_Y + i / 9 * 18));
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col + row * 9 + 9, SLOTS_X + col * 18, INV_Y + row * 18));
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, SLOTS_X + col * 18, INV_Y + 58));
    }

    public BlockPos pos() {
        return pos;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), copy = stack.copy();
        int own = LootCacheBlockEntity.SLOTS;
        if (!(index < own ? moveItemStackTo(stack, own, slots.size(), true) : moveItemStackTo(stack, 0, own, false))) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.distanceToSqr(pos.getCenter()) < 64 && (player.level().isClientSide || player.level().getBlockEntity(pos) instanceof LootCacheBlockEntity);
    }
}
