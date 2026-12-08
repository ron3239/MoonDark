package com.moonDark.network;

import com.moonDark.MoonDark;
import com.moonDark.player.KingsOrder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Клиент → сервер: клавиша «Приказ Короля». Уровень и перезарядку проверяет сервер. */
public record ServerboundKingsOrderPacket() implements CustomPacketPayload {

    public static final ServerboundKingsOrderPacket INSTANCE = new ServerboundKingsOrderPacket();

    public static final Type<ServerboundKingsOrderPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "kings_order"));

    public static final StreamCodec<ByteBuf, ServerboundKingsOrderPacket> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerboundKingsOrderPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) KingsOrder.activate(player);
        });
    }
}
