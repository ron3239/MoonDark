package com.moonDark.network;

import com.moonDark.MoonDark;
import com.moonDark.block.MineController.entity.MineControllerBlockEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Пакет для синхронизации полного состояния блока
 * Сервер → Клиент
 */
public record SyncBlockStatePacket(
        BlockPos pos,
        boolean isActive,
        boolean isRaidActive,
        int currentWave,
        int totalWaves,
        int mobsAlive,
        boolean isFarming,
        int farmProgress,
        int farmTime,
        int workersCount,
        int maxWorkers,
        int farmDuration
) implements CustomPacketPayload {

    public static final Type<SyncBlockStatePacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "sync_block_state")
    );

    // ===== ПРАВИЛЬНЫЙ КОДЕК С РУЧНОЙ СЕРИАЛИЗАЦИЕЙ =====
    public static final StreamCodec<ByteBuf, SyncBlockStatePacket> CODEC = new StreamCodec<>() {
        @Override
        public void encode(ByteBuf buf, SyncBlockStatePacket packet) {
            // BlockPos
            buf.writeLong(packet.pos().asLong());

            // Booleans
            buf.writeBoolean(packet.isActive());
            buf.writeBoolean(packet.isRaidActive());

            // Integers
            buf.writeInt(packet.currentWave());
            buf.writeInt(packet.totalWaves());
            buf.writeInt(packet.mobsAlive());

            // Boolean
            buf.writeBoolean(packet.isFarming());

            // Integers
            buf.writeInt(packet.farmProgress());
            buf.writeInt(packet.farmTime());
            buf.writeInt(packet.workersCount());
            buf.writeInt(packet.maxWorkers());
            buf.writeInt(packet.farmDuration());
        }

        @Override
        public SyncBlockStatePacket decode(ByteBuf buf) {
            BlockPos pos = BlockPos.of(buf.readLong());
            boolean isActive = buf.readBoolean();
            boolean isRaidActive = buf.readBoolean();
            int currentWave = buf.readInt();
            int totalWaves = buf.readInt();
            int mobsAlive = buf.readInt();
            boolean isFarming = buf.readBoolean();
            int farmProgress = buf.readInt();
            int farmTime = buf.readInt();
            int workersCount = buf.readInt();
            int maxWorkers = buf.readInt();
            int farmDuration = buf.readInt();

            return new SyncBlockStatePacket(
                    pos, isActive, isRaidActive, currentWave, totalWaves,
                    mobsAlive, isFarming, farmProgress, farmTime,
                    workersCount, maxWorkers, farmDuration
            );
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    // ===== ОБРАБОТЧИК НА КЛИЕНТЕ =====
    public static void handleClient(final SyncBlockStatePacket packet, final IPayloadContext context) {
        context.enqueueWork(() -> {
            Level level = context.player().level();
            var be = level.getBlockEntity(packet.pos());

            if (be instanceof MineControllerBlockEntity controller) {
                controller.syncStateFromPacket(packet);
            }
        });
    }

    // ===== СОЗДАНИЕ ИЗ БЛОКА =====
    public static SyncBlockStatePacket fromBlockEntity(MineControllerBlockEntity be) {
        return new SyncBlockStatePacket(
                be.getBlockPos(),
                be.isActive(),
                be.isRaidActive(),
                be.getCurrentWave(),
                be.getTotalWaves(),
                be.getMobsAlive(),
                be.getFarmingManager().isFarming(),
                be.getFarmingManager().getProgress(),
                be.getFarmingManager().getTime(),
                be.getFarmingManager().getWorkersCount(),
                be.getFarmingManager().getMaxWorkers(),
                be.getFarmingManager().getFarmDuration()
        );
    }

    // ===== ПРИМЕНЕНИЕ К КЛИЕНТСКОМУ БЛОКУ =====
    public void applyTo(MineControllerBlockEntity be) {
        be.setActive(isActive);
        be.setRaidActive(isRaidActive);
        be.setCurrentWave(currentWave);
        be.setMobsAlive(mobsAlive);
        be.getFarmingManager().setFarming(isFarming);
        be.getFarmingManager().setFarmProgress(farmProgress);
        be.getFarmingManager().setFarmTime(farmTime);
        be.getFarmingManager().setWorkersCount(workersCount);
        be.setChanged();
    }
}