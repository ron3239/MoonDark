package com.moonDark.domain;

import com.moonDark.block.TransmitterBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Передача между обычным миром и складом владений (правки 7). Обе стороны меняются в одном серверном
 * такте: предмет либо в Передатчике, либо на складе — третьего места (и копии) нет. Передатчик
 * привязан к одному владельцу и работает, только пока его чанк загружен; содержимое лежит в блоке
 * и сохраняется с чанком, склад — в данных мира.
 * <p>
 * Прогрессия: скорость задаёт ступень Передатчика (одиночный блок, пилоны, основание из плачущего
 * обсидиана), за каждые {@link #ITEMS_PER_FEE} предметов берётся единица Тёмной материи со склада —
 * без Шахты Передатчик быстро встаёт. Новому участку даётся {@link #STARTER_DARK_MATTER} материи.
 */
public final class DomainTransfer {

    public static final int ITEMS_PER_FEE = 32;
    public static final int STARTER_DARK_MATTER = 64;
    /** Сколько Передатчиков может быть у одного владельца. TODO(balance) */
    public static final int MAX_TRANSMITTERS = 3;

    /** Сколько предметов за полсекунды отдают Врата в воронку или трубу. TODO(balance) */
    public static final int GATE_RATE = 16;

    /** Оплаченный, но ещё не использованный остаток передачи: у каждого Передатчика и Врат свой. */
    public interface FeeAccount {
        int prepaid();

        void setPrepaid(int prepaid);
    }

    private DomainTransfer() {
    }

    @Nullable
    public static DomainManager.Plot plot(MinecraftServer server, @Nullable UUID owner) {
        return owner == null ? null : DomainManager.get(server).existing(owner);
    }

    /** Привязать Передатчик к участку владельца. @return ошибка или null */
    @Nullable
    public static Component register(ServerLevel level, BlockPos pos, UUID owner) {
        DomainManager.Plot plot = plot(level.getServer(), owner);
        if (plot == null) return Component.translatable("message.moon_dark.transmitter.no_domain");
        GlobalPos gp = GlobalPos.of(level.dimension(), pos);
        plot.transmitters.removeIf(t -> !stillThere(level.getServer(), t));
        if (!plot.transmitters.contains(gp) && plot.transmitters.size() >= MAX_TRANSMITTERS) {
            return Component.translatable("message.moon_dark.transmitter.limit", MAX_TRANSMITTERS);
        }
        plot.transmitters.add(gp);
        DomainManager.get(level.getServer()).setDirty();
        return null;
    }

    public static void unregister(ServerLevel level, BlockPos pos, @Nullable UUID owner) {
        DomainManager.Plot plot = plot(level.getServer(), owner);
        if (plot != null && plot.transmitters.remove(GlobalPos.of(level.dimension(), pos))) {
            DomainManager.get(level.getServer()).setDirty();
        }
    }

    /** Записанный Передатчик ещё стоит (или его чанк выгружен — тогда считаем, что стоит). */
    private static boolean stillThere(MinecraftServer server, GlobalPos gp) {
        ServerLevel level = server.getLevel(gp.dimension());
        if (level == null) return false;
        if (!level.isLoaded(gp.pos())) return true;
        return level.getBlockEntity(gp.pos()) instanceof TransmitterBlockEntity;
    }

    /**
     * Отправить на склад до {@code budget} предметов из входа Передатчика.
     *
     * @return сколько ушло; отрицательное — код причины остановки (см. {@link TransmitterBlockEntity})
     */
    public static int deposit(MinecraftServer server, TransmitterBlockEntity be, int budget) {
        DomainManager.Plot plot = plot(server, be.owner());
        if (plot == null) return TransmitterBlockEntity.STATUS_NO_DOMAIN;
        long capacity = plot.capacity(false);
        int moved = 0;
        boolean full = false, noFuel = false;
        for (int slot = 0; slot < be.input().getSlots() && moved < budget; slot++) {
            ItemStack stack = be.input().getStackInSlot(slot);
            DomainResource resource = DomainResource.of(stack);
            if (resource == null || !resource.transferable()) continue;
            int n = Math.min(stack.getCount(), budget - moved);
            n = Math.min(n, affordable(plot, be));
            if (n <= 0) {
                noFuel = true;
                break;
            }
            long put = plot.storage.add(resource, n, capacity);
            if (put <= 0) {
                full = true;
                continue;
            }
            // Одним тактом: со склада учтено — из Передатчика убрано
            be.input().extractItem(slot, (int) put, false);
            charge(plot, be, (int) put);
            moved += (int) put;
        }
        if (moved > 0) DomainLogic.changed(server, plot);
        if (moved == 0 && noFuel) return TransmitterBlockEntity.STATUS_NO_FUEL;
        if (moved == 0 && full) return TransmitterBlockEntity.STATUS_FULL;
        return moved;
    }

    /** Сколько предметов можно передать на имеющуюся материю (с учётом уже оплаченного остатка). */
    private static int affordable(DomainManager.Plot plot, FeeAccount be) {
        long fuel = plot.storage.get(DomainResource.DARK_MATTER);
        return (int) Math.min(Integer.MAX_VALUE, fuel * ITEMS_PER_FEE + be.prepaid());
    }

    private static void charge(DomainManager.Plot plot, FeeAccount be, int items) {
        int prepaid = be.prepaid();
        int left = items - prepaid;
        if (left <= 0) {
            be.setPrepaid(prepaid - items);
            return;
        }
        int fees = (left + ITEMS_PER_FEE - 1) / ITEMS_PER_FEE;
        plot.storage.takeOne(DomainResource.DARK_MATTER, fees);
        be.setPrepaid(fees * ITEMS_PER_FEE - left);
    }

    /**
     * Выдать со склада в Передатчик (просьба из окна склада в режиме камеры). Предмет снимается со
     * склада ровно в том количестве, которое поместилось в выход Передатчика.
     */
    @Nullable
    public static Component requestWithdraw(ServerPlayer player, String itemId, int count) {
        DomainManager.Plot plot = plot(player.server, player.getUUID());
        if (plot == null) return Component.translatable("message.moon_dark.transmitter.no_domain");
        ResourceLocation id = ResourceLocation.tryParse(itemId);
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id) || count <= 0) return null;
        Item item = BuiltInRegistries.ITEM.get(id);
        DomainResource resource = resourceFor(item);
        long have = resource != null ? plot.storage.get(resource) : plot.storage.goods(item);
        int want = (int) Math.min(Math.min(count, have), 64 * 9);
        if (want <= 0) return Component.translatable("message.moon_dark.transmitter.empty");
        for (GlobalPos gp : plot.transmitters) {
            ServerLevel level = player.server.getLevel(gp.dimension());
            if (level == null) continue;
            // Владелец сейчас во владениях, поэтому чанк Передатчика обычно выгружен: getBlockEntity подгружает его
            // на миг. Раньше такой Передатчик пропускался, и забрать со склада было нельзя
            BlockEntity be = level.getBlockEntity(gp.pos());
            if (!(be instanceof TransmitterBlockEntity tx) || !player.getUUID().equals(tx.owner())) continue;
            int fit = Math.min(want, affordable(plot, tx));
            if (fit <= 0) return Component.translatable("message.moon_dark.transmitter.no_fuel");
            ItemStack rest = ItemHandlerHelper.insertItemStacked(tx.output(), new ItemStack(item, fit), true);
            int put = fit - rest.getCount();
            if (put <= 0) continue;
            boolean taken = resource != null ? plot.storage.takeOne(resource, put) : plot.storage.takeGoods(item, put);
            if (!taken) return null;
            ItemHandlerHelper.insertItemStacked(tx.output(), new ItemStack(item, put), false);
            charge(plot, tx, put);
            tx.setChanged();
            DomainLogic.changed(player.server, plot);
            player.displayClientMessage(Component.translatable("message.moon_dark.transmitter.sent", put, item.getDescription()), true);
            return null;
        }
        return Component.translatable("message.moon_dark.transmitter.none_loaded");
    }

    /**
     * Забрать со склада через Врата прямо в инвентарь: берётся не больше, чем помещается у игрока и чем
     * хватает материи на плату. @return ошибка или null
     */
    @Nullable
    public static Component takeFromGate(ServerPlayer player, BlockPos pos, String itemId, int count) {
        if (player.distanceToSqr(pos.getCenter()) > 100 || !player.level().isLoaded(pos)
                || !(player.level().getBlockEntity(pos) instanceof com.moonDark.block.StorageGateBlockEntity gate)
                || !player.getUUID().equals(gate.owner())) return null;
        if (!gate.formed()) return Component.translatable("message.moon_dark.storage_gate.not_built");
        DomainManager.Plot plot = plot(player.server, player.getUUID());
        if (plot == null) return Component.translatable("message.moon_dark.transmitter.no_domain");
        ResourceLocation id = ResourceLocation.tryParse(itemId);
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id) || count <= 0) return null;
        Item item = BuiltInRegistries.ITEM.get(id);
        DomainResource resource = resourceFor(item);
        long have = resource != null ? plot.storage.get(resource) : plot.storage.goods(item);
        if (have <= 0) return Component.translatable("message.moon_dark.transmitter.empty");
        int room = roomFor(player, item);
        if (room <= 0) return Component.translatable("message.moon_dark.storage_gate.no_room");
        int n = (int) Math.min(Math.min(count, have), room);
        n = Math.min(n, affordable(plot, gate));
        if (n <= 0) return Component.translatable("message.moon_dark.transmitter.no_fuel");
        if (!(resource != null ? plot.storage.takeOne(resource, n) : plot.storage.takeGoods(item, n))) return null;
        charge(plot, gate, n);
        for (int left = n; left > 0; ) {
            ItemStack stack = new ItemStack(item, Math.min(left, item.getDefaultMaxStackSize()));
            left -= stack.getCount();
            if (!player.getInventory().add(stack) && !stack.isEmpty()) player.drop(stack, false);
        }
        DomainLogic.changed(player.server, plot);
        player.level().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.ITEM_PICKUP, net.minecraft.sounds.SoundSource.PLAYERS, 0.6F, 0.8F);
        return null;
    }

    /**
     * Выход Врат: взять со склада до {@code amount} выбранного предмета. Склад и плата меняются в том же
     * такте, что и выдача; {@code simulate} — только посмотреть, сколько дадут.
     */
    public static ItemStack gateOutput(com.moonDark.block.StorageGateBlockEntity gate, int amount, boolean simulate) {
        Item item = gate.exported();
        if (item == null || amount <= 0 || !gate.formed() || !(gate.getLevel() instanceof ServerLevel level)) return ItemStack.EMPTY;
        DomainManager.Plot plot = plot(level.getServer(), gate.owner());
        if (plot == null) return ItemStack.EMPTY;
        DomainResource resource = resourceFor(item);
        long have = resource != null ? plot.storage.get(resource) : plot.storage.goods(item);
        int n = (int) Math.min(Math.min(amount, item.getDefaultMaxStackSize()), Math.max(0, have));
        n = Math.min(Math.min(n, affordable(plot, gate)), gate.exportBudget());
        if (n <= 0) return ItemStack.EMPTY;
        if (!simulate) {
            if (!(resource != null ? plot.storage.takeOne(resource, n) : plot.storage.takeGoods(item, n))) return ItemStack.EMPTY;
            charge(plot, gate, n);
            gate.spendBudget(n);
            DomainLogic.changed(level.getServer(), plot);
        }
        return new ItemStack(item, n);
    }

    /** Сколько таких предметов ещё поместится в инвентарь. */
    public static int roomFor(net.minecraft.world.entity.player.Player player, Item item) {
        ItemStack sample = new ItemStack(item);
        int room = 0;
        for (ItemStack s : player.getInventory().items) {
            if (s.isEmpty()) room += sample.getMaxStackSize();
            else if (ItemStack.isSameItemSameComponents(s, sample)) room += Math.max(0, s.getMaxStackSize() - s.getCount());
        }
        return room;
    }

    /** Ресурс склада, который выдаётся этим предметом (бревно дуба — «Дерево»), или null — товар Трансмутатора. */
    @Nullable
    public static DomainResource resourceFor(Item item) {
        for (DomainResource r : DomainResource.values()) {
            if (r.transferable() && r.item() == item) return r;
        }
        return null;
    }
}
