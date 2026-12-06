package com.moonDark.network;

import com.moonDark.MoonDark;
import com.moonDark.domain.Domain;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Клиент → сервер: кнопка «Владения» — войти в свои владения или выйти из них. Условия проверяет сервер. */
public record ServerboundDomainPacket() implements CustomPacketPayload {

    public static final ServerboundDomainPacket INSTANCE = new ServerboundDomainPacket();

    public static final Type<ServerboundDomainPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "domain"));

    public static final StreamCodec<ByteBuf, ServerboundDomainPacket> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerboundDomainPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) Domain.toggle(player);
        });
    }
}
