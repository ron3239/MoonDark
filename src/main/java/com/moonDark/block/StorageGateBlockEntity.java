package com.moonDark.block;

import com.moonDark.domain.DomainTransfer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** Ядро Врат Склада: владелец, оплаченный остаток передачи и собрана ли арка. */
public class StorageGateBlockEntity extends BlockEntity implements DomainTransfer.FeeAccount, com.moonDark.structure.EditableBlockEntity {

    @Nullable
    private UUID owner;
    private String ownerName = "";
    private int prepaid;
    private boolean formed;
    /** Клиент: проявление пелены 0…1. */
    public float veil, veilOld;

    public StorageGateBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.STORAGE_GATE.get(), pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, StorageGateBlockEntity be) {
        if (level.isClientSide) {
            be.veilOld = be.veil;
            be.veil = Math.max(0, Math.min(1, be.veil + (be.formed ? 0.05F : -0.1F)));
            if (be.formed && level.random.nextInt(4) == 0) {
                Direction right = be.facing().getClockWise();
                double along = (level.random.nextDouble() - 0.5) * 2.8;
                level.addParticle(net.minecraft.core.particles.ParticleTypes.REVERSE_PORTAL, pos.getX() + 0.5 + right.getStepX() * along,
                        pos.getY() + 1 + level.random.nextDouble() * 2.8, pos.getZ() + 0.5 + right.getStepZ() * along, 0, 0.01, 0);
            }
            return;
        }
        if (level.getGameTime() % 10 != 0) return;
        boolean now = StorageGateStructure.formed(level, pos, be.facing());
        if (now == be.formed) return;
        be.formed = now;
        be.sync();
        level.playSound(null, pos.above(2), now ? SoundEvents.END_PORTAL_FRAME_FILL : SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 1F, 0.7F);
    }

    public Direction facing() {
        return getBlockState().getValue(StorageGateBlock.FACING);
    }

    public boolean formed() {
        return formed;
    }

    @Nullable
    public UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName;
    }

    public void setOwner(Player player) {
        owner = player.getUUID();
        ownerName = player.getGameProfile().getName();
        sync();
    }

    @Override
    public int prepaid() {
        return prepaid;
    }

    @Override
    public void setPrepaid(int prepaid) {
        this.prepaid = prepaid;
        setChanged();
    }

    /** Просьба из окна: выдать предметы. Владельца, расстояние и постройку проверяет {@link DomainTransfer#takeFromGate}. */
    @Override
    public void edit(net.minecraft.server.level.ServerPlayer player, CompoundTag tag) {
        net.minecraft.network.chat.Component error = DomainTransfer.takeFromGate(player, worldPosition, tag.getString("Item"), tag.getInt("Count"));
        if (error != null) player.displayClientMessage(error, true);
    }

    @Override
    public boolean mayEdit(net.minecraft.server.level.ServerPlayer player) {
        return player.getUUID().equals(owner);
    }

    private void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putString("OwnerName", ownerName);
        tag.putInt("Prepaid", prepaid);
        tag.putBoolean("Formed", formed);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        ownerName = tag.getString("OwnerName");
        prepaid = tag.getInt("Prepaid");
        formed = tag.getBoolean("Formed");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
