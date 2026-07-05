package com.moonDark.network;

import com.moonDark.MoonDark;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record ServerboundGlowPacket(int entityId, boolean glow) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ServerboundGlowPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.parse(MoonDark.MOD_ID + ":glow"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundGlowPacket> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.INT,
                    ServerboundGlowPacket::entityId,
                    ByteBufCodecs.BOOL,
                    ServerboundGlowPacket::glow,
                    ServerboundGlowPacket::new
            );

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerboundGlowPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = (ServerPlayer) context.player();
            if (player == null) return;

            Entity entity = player.level().getEntity(packet.entityId());
            if (entity != null) {
                entity.setGlowingTag(packet.glow());
            }
        });
    }
}