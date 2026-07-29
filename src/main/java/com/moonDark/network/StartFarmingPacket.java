package com.moonDark.network;

import com.moonDark.MoonDark;
import com.moonDark.block.MineController.entity.MineControllerBlockEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record StartFarmingPacket(BlockPos pos) implements CustomPacketPayload {

    public static final Type<StartFarmingPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "start_farming")
    );

    public static final StreamCodec<ByteBuf, StartFarmingPacket> CODEC = new StreamCodec<>() {
        @Override
        public void encode(ByteBuf buf, StartFarmingPacket packet) {
            buf.writeLong(packet.pos().asLong());
        }

        @Override
        public StartFarmingPacket decode(ByteBuf buf) {
            return new StartFarmingPacket(BlockPos.of(buf.readLong()));
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(final StartFarmingPacket packet, final IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            if (player == null) return;

            var level = player.level();
            var be = level.getBlockEntity(packet.pos());

            if (!(be instanceof MineControllerBlockEntity controller)) {
                player.sendSystemMessage(Component.literal("§cБлок контроллера не найден!"));
                return;
            }

            if (!controller.isActive()) {
                player.sendSystemMessage(Component.literal("§cШахта не активирована!"));
                return;
            }

            if (controller.isRaidActive()) {
                player.sendSystemMessage(Component.literal("§cРейд уже идет!"));
                return;
            }

            if (controller.getFarmingManager().isFarming()) {
                player.sendSystemMessage(Component.literal("§cФарм уже идет!"));
                return;
            }

            if (controller.getFarmingManager().getWorkersCount() == 0) {
                player.sendSystemMessage(Component.literal("§cНет воинов в шахте!"));
                return;
            }

            controller.getFarmingManager().startFarming();
            controller.syncToClient();

            player.sendSystemMessage(Component.literal("§6⛏ Фарм начался! Длительность: §f10 минут"));
        });
    }
}