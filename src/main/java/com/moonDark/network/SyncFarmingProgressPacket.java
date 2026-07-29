package com.moonDark.network;

import com.moonDark.MoonDark;
import com.moonDark.block.MineController.entity.MineControllerBlockEntity;
import com.moonDark.client.gui.MineScreen;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SyncFarmingProgressPacket(
        BlockPos pos,
        boolean isFarming,
        int farmProgress,
        int farmTime,
        int workersCount
) implements CustomPacketPayload {

    public static final Type<SyncFarmingProgressPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "sync_farming_progress")
    );

    public static final StreamCodec<ByteBuf, SyncFarmingProgressPacket> CODEC = new StreamCodec<>() {
        @Override
        public void encode(ByteBuf buf, SyncFarmingProgressPacket packet) {
            buf.writeLong(packet.pos().asLong());
            buf.writeBoolean(packet.isFarming());
            buf.writeInt(packet.farmProgress());
            buf.writeInt(packet.farmTime());
            buf.writeInt(packet.workersCount());
        }

        @Override
        public SyncFarmingProgressPacket decode(ByteBuf buf) {
            BlockPos pos = BlockPos.of(buf.readLong());
            boolean isFarming = buf.readBoolean();
            int farmProgress = buf.readInt();
            int farmTime = buf.readInt();
            int workersCount = buf.readInt();
            return new SyncFarmingProgressPacket(pos, isFarming, farmProgress, farmTime, workersCount);
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    // ===== ОБРАБОТЧИК НА КЛИЕНТЕ =====
    public static void handleClient(final SyncFarmingProgressPacket packet, final IPayloadContext context) {
        context.enqueueWork(() -> {
            System.out.println("===== SyncFarmingProgressPacket RECEIVED =====");
            System.out.println("isFarming: " + packet.isFarming());
            System.out.println("progress: " + packet.farmProgress());

            Level level = context.player().level();
            var be = level.getBlockEntity(packet.pos());

            if (be instanceof MineControllerBlockEntity controller) {
                // Обновляем FarmingManager
                controller.getFarmingManager().setFarming(packet.isFarming());
                controller.getFarmingManager().setFarmProgress(packet.farmProgress());
                controller.getFarmingManager().setFarmTime(packet.farmTime());
                controller.getFarmingManager().setWorkersCount(packet.workersCount());

                // Обновляем State
                controller.getState().setFarming(packet.isFarming());
                controller.getState().setFarmProgress(packet.farmProgress());
                controller.getState().setFarmTime(packet.farmTime());
                controller.getState().setWorkersCount(packet.workersCount());

                // ===== ОБНОВЛЯЕМ GUI =====
                if (net.minecraft.client.Minecraft.getInstance().screen instanceof MineScreen screen) {
                    screen.needsRefresh = true;
                }
            }
        });
    }
}