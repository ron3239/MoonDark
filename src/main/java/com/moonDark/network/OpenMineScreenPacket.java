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

public record OpenMineScreenPacket(BlockPos pos) implements CustomPacketPayload {

    public static final Type<OpenMineScreenPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "open_mine_screen")
    );

    public static final StreamCodec<ByteBuf, OpenMineScreenPacket> CODEC = new StreamCodec<>() {
        @Override
        public void encode(ByteBuf buf, OpenMineScreenPacket packet) {
            buf.writeLong(packet.pos().asLong());
        }

        @Override
        public OpenMineScreenPacket decode(ByteBuf buf) {
            return new OpenMineScreenPacket(BlockPos.of(buf.readLong()));
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(final OpenMineScreenPacket packet, final IPayloadContext context) {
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
                player.sendSystemMessage(Component.literal("§cШахта не активирована! Пройдите рейд!"));
                return;
            }

            if (controller.isRaidActive()) {
                player.sendSystemMessage(Component.literal("§cРейд уже идет!"));
                return;
            }

            // Можно открыть GUI
        });
    }
}