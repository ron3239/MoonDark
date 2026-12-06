package com.moonDark.network;

import com.moonDark.MoonDark;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.Map;

/** Сервер → клиент: данные уровней зданий владений (JSON по зданиям) — для окна и подсказок. */
public record ClientboundDomainDefsPacket(Map<String, String> defs) implements CustomPacketPayload {

    public static final Type<ClientboundDomainDefsPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "domain_defs"));

    public static final StreamCodec<ByteBuf, ClientboundDomainDefsPacket> CODEC =
            ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.stringUtf8(262144))
                    .map(ClientboundDomainDefsPacket::new, p -> new HashMap<>(p.defs()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ClientboundDomainDefsPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> com.moonDark.domain.BuildingDefs.acceptClient(packet.defs()));
    }
}
