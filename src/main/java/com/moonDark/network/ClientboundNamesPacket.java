package com.moonDark.network;

import com.moonDark.MoonDark;
import com.moonDark.client.ClientHooks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/** Сервер → клиент: имена для подсказок в окнах строителя (структуры, таблицы добычи). */
public record ClientboundNamesPacket(String kind, List<String> names) implements CustomPacketPayload {

    public static final Type<ClientboundNamesPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "names"));

    public static final StreamCodec<ByteBuf, ClientboundNamesPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, ClientboundNamesPacket::kind,
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), ClientboundNamesPacket::names,
            ClientboundNamesPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ClientboundNamesPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> ClientHooks.acceptNames(packet.kind, packet.names));
    }
}
