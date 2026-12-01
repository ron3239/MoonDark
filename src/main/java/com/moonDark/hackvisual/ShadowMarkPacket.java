package com.moonDark.hackvisual;

import com.moonDark.MoonDark;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Сервер → клиент: метка «взломан» у сущности. */
public record ShadowMarkPacket(int entityId, boolean marked) implements CustomPacketPayload {

    public static final Type<ShadowMarkPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "shadow_mark"));

    public static final StreamCodec<ByteBuf, ShadowMarkPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ShadowMarkPacket::entityId,
            ByteBufCodecs.BOOL, ShadowMarkPacket::marked,
            ShadowMarkPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(final ShadowMarkPacket packet, final IPayloadContext context) {
        context.enqueueWork(() -> {
            Entity entity = context.player().level().getEntity(packet.entityId());
            if (entity != null) entity.setData(ShadowMark.MARK, packet.marked());
        });
    }
}
