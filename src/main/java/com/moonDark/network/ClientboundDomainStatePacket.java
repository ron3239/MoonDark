package com.moonDark.network;

import com.moonDark.MoonDark;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Сервер → клиент: участок владений (здания, склад, рабочие) и включён ли режим камеры сверху. */
public record ClientboundDomainStatePacket(CompoundTag tag) implements CustomPacketPayload {

    public static final Type<ClientboundDomainStatePacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "domain_state"));

    public static final StreamCodec<ByteBuf, ClientboundDomainStatePacket> CODEC =
            ByteBufCodecs.COMPOUND_TAG.map(ClientboundDomainStatePacket::new, ClientboundDomainStatePacket::tag);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ClientboundDomainStatePacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            com.moonDark.domain.DomainClientState.accept(packet.tag());
            com.moonDark.client.ClientHooks.onDomainState();
        });
    }
}
