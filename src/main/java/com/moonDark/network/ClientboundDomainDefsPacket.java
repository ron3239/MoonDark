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

/** Сервер → клиент: данные уровней зданий владений (JSON по зданиям) и курс Трансмутатора — для окна и подсказок. */
public record ClientboundDomainDefsPacket(Map<String, String> defs, Map<String, Integer> rates) implements CustomPacketPayload {

    public static final Type<ClientboundDomainDefsPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "domain_defs"));

    public static final StreamCodec<ByteBuf, ClientboundDomainDefsPacket> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.<ByteBuf, String, String, Map<String, String>>map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.stringUtf8(262144)), ClientboundDomainDefsPacket::defs,
                    ByteBufCodecs.<ByteBuf, String, Integer, Map<String, Integer>>map(java.util.LinkedHashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.VAR_INT), ClientboundDomainDefsPacket::rates,
                    ClientboundDomainDefsPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ClientboundDomainDefsPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            com.moonDark.domain.BuildingDefs.acceptClient(packet.defs());
            com.moonDark.domain.Transmutation.acceptClient(packet.rates());
            com.moonDark.client.ClientHooks.onTransmutationRates();
        });
    }
}
