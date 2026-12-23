package com.moonDark.block;

import com.moonDark.domain.DomainResource;
import com.moonDark.domain.DomainTransfer;
import com.moonDark.menu.TransmitterMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Передатчик Владений (правки 7). Вход — 9 ячеек для ресурсов, выход — 9 ячеек для выданного со склада.
 * Раз в полсекунды отправляет на склад владельца столько предметов, сколько позволяет ступень.
 * Воронки: к самому Передатчику или через {@link TransmitterPortBlock} — сверху и сбоку во вход, снизу из выхода.
 */
public class TransmitterBlockEntity extends BlockEntity implements com.moonDark.domain.DomainTransfer.FeeAccount, MenuProvider {

    public static final int SLOTS = 9;
    public static final int STATUS_IDLE = 0;
    public static final int STATUS_WORKING = 1;
    public static final int STATUS_NO_DOMAIN = -1;
    public static final int STATUS_FULL = -2;
    public static final int STATUS_NO_FUEL = -3;
    public static final int STATUS_NO_OWNER = -4;
    private static final int PERIOD = 10;

    @Nullable
    private UUID owner;
    private String ownerName = "";
    private int prepaid;
    private int tier = 1;
    private int status = STATUS_IDLE;
    private int sent;
    /** Ступень уже определялась после загрузки — смена ступени настоящая, а не начальная. */
    private boolean tierKnown;

    private final ItemStackHandler input = new ItemStackHandler(SLOTS) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            DomainResource r = DomainResource.of(stack);
            return r != null && r.transferable();
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    private final ItemStackHandler output = new ItemStackHandler(SLOTS) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return false; // только выдача со склада
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    /** Выход изнутри: для выдачи со склада (обычная вставка в выход запрещена). */
    private final IItemHandler outputInternal = new IItemHandler() {
        @Override
        public int getSlots() {
            return SLOTS;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return output.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            ItemStack have = output.getStackInSlot(slot);
            if (!have.isEmpty() && !ItemStack.isSameItemSameComponents(have, stack)) return stack;
            int limit = Math.min(stack.getMaxStackSize(), 64);
            int space = limit - have.getCount();
            if (space <= 0) return stack;
            int put = Math.min(space, stack.getCount());
            if (!simulate) output.setStackInSlot(slot, stack.copyWithCount(have.getCount() + put));
            return stack.copyWithCount(stack.getCount() - put);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return output.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return true;
        }
    };

    /** Данные для окна: ступень, состояние, отправлено за сессию. */
    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> tier;
                case 1 -> status;
                case 2 -> sent;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return 3;
        }
    };

    public TransmitterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TRANSMITTER.get(), pos, state);
    }

    public ItemStackHandler input() {
        return input;
    }

    /** Выход для выдачи со склада (вставка разрешена только изнутри мода). */
    public IItemHandler output() {
        return outputInternal;
    }

    /** Выход снаружи: только забрать. */
    public IItemHandler outputView() {
        return output;
    }

    @Nullable
    public UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName;
    }

    public int prepaid() {
        return prepaid;
    }

    public void setPrepaid(int prepaid) {
        this.prepaid = Math.max(0, prepaid);
        setChanged();
    }

    public int tier() {
        return tier;
    }

    public void setOwner(Player player) {
        this.owner = player.getUUID();
        this.ownerName = player.getGameProfile().getName();
        setChanged();
    }

    /** Сколько предметов за полсекунды на ступени. TODO(balance) */
    public static int rate(int tier) {
        return switch (tier) {
            case 3 -> 16;
            case 2 -> 4;
            default -> 1;
        };
    }

    /** Вспышка сборки: лучи от кристаллов пилонов к ядру, звук маяка. */
    private static void completed(ServerLevel level, BlockPos pos) {
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.BEACON_ACTIVATE, net.minecraft.sounds.SoundSource.BLOCKS, 1F, 0.8F);
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_RESONATE, net.minecraft.sounds.SoundSource.BLOCKS, 1F, 0.6F);
        net.minecraft.world.phys.Vec3 core = net.minecraft.world.phys.Vec3.atCenterOf(pos);
        for (int sx = -2; sx <= 2; sx += 4)
            for (int sz = -2; sz <= 2; sz += 4) {
                net.minecraft.world.phys.Vec3 top = new net.minecraft.world.phys.Vec3(pos.getX() + sx + 0.5, pos.getY() + 1.9, pos.getZ() + sz + 0.5);
                for (int i = 0; i <= 12; i++) {
                    net.minecraft.world.phys.Vec3 p = top.lerp(core, i / 12.0);
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0, 0, 0, 0);
                }
            }
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.REVERSE_PORTAL, core.x, core.y + 0.3, core.z, 60, 0.4, 0.5, 0.4, 0.15);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, TransmitterBlockEntity be) {
        if (!(level instanceof ServerLevel server) || level.getGameTime() % PERIOD != Math.floorMod(pos.asLong(), PERIOD)) return;
        if (level.getGameTime() % 40 < PERIOD) {
            int was = be.tier;
            be.tier = detectTier(level, pos);
            // Алтарь собран: вспышка и звук один раз — не при загрузке чанка
            if (be.tierKnown && be.tier == 3 && was < 3) completed(server, pos);
            else if (be.tierKnown && be.tier < was) TransmitterBlock.dim(server, pos, state);
            be.tierKnown = true;
        }
        if (be.owner == null) {
            be.status = STATUS_NO_OWNER;
            return;
        }
        boolean any = false;
        for (int i = 0; i < SLOTS; i++) any |= !be.input.getStackInSlot(i).isEmpty();
        if (!any) {
            be.status = STATUS_IDLE;
            return;
        }
        int moved = DomainTransfer.deposit(server.getServer(), be, rate(be.tier));
        if (moved > 0) {
            be.status = STATUS_WORKING;
            be.sent += moved;
            be.setChanged();
            if (level.random.nextInt(3) == 0) {
                server.sendParticles(net.minecraft.core.particles.ParticleTypes.REVERSE_PORTAL,
                        pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 6, 0.2, 0.3, 0.2, 0.02);
            }
        } else {
            be.status = moved;
        }
    }

    /** Ступень по постройке вокруг — схема «Алтаря» в {@link TransmitterStructure}. */
    public static int detectTier(Level level, BlockPos pos) {
        return TransmitterStructure.tier(level, pos);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Input", input.serializeNBT(registries));
        tag.put("Output", output.serializeNBT(registries));
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putString("OwnerName", ownerName);
        tag.putInt("Prepaid", prepaid);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        input.deserializeNBT(registries, tag.getCompound("Input"));
        output.deserializeNBT(registries, tag.getCompound("Output"));
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        ownerName = tag.getString("OwnerName");
        prepaid = tag.getInt("Prepaid");
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new TransmitterMenu(id, inventory, this, data);
    }

    /** Сам Передатчик для воронок и труб: вставить — во вход, забрать — из выхода; снизу только забрать. */
    private final IItemHandler sides = new net.neoforged.neoforge.items.wrapper.CombinedInvWrapper(input, output) {
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return slot < SLOTS ? ItemStack.EMPTY : super.extractItem(slot, amount, simulate); // отправляемое не вытягивать
        }
    };

    public IItemHandler coreHandler(@Nullable Direction side) {
        return side == Direction.DOWN ? output : sides;
    }

    /** Порт у этой стороны: вставка во вход, снизу — забрать из выхода. */
    public IItemHandler portHandler(@Nullable Direction side) {
        return side == Direction.DOWN ? output : input;
    }
}
