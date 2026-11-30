package com.moonDark.network;

import com.moonDark.MoonDark;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SyncMonarchStatsPacket(CompoundTag data) implements CustomPacketPayload {

    public static final Type<SyncMonarchStatsPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "sync_monarch_stats")
    );

    public static final StreamCodec<ByteBuf, SyncMonarchStatsPacket> CODEC = new StreamCodec<>() {
        @Override
        public void encode(ByteBuf buf, SyncMonarchStatsPacket packet) {
            FriendlyByteBuf fb = new FriendlyByteBuf(buf);
            fb.writeNbt(packet.data());
        }

        @Override
        public SyncMonarchStatsPacket decode(ByteBuf buf) {
            FriendlyByteBuf fb = new FriendlyByteBuf(buf);
            return new SyncMonarchStatsPacket(fb.readNbt());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(final SyncMonarchStatsPacket packet, final IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            if (player == null || packet.data() == null) return;
            player.getPersistentData().put("MonarchStats", packet.data());
        });
    }
}
