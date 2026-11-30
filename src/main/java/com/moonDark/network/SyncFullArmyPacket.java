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

public record SyncFullArmyPacket(CompoundTag data) implements CustomPacketPayload {

    public static final Type<SyncFullArmyPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "sync_full_army")
    );

    public static final StreamCodec<ByteBuf, SyncFullArmyPacket> CODEC = new StreamCodec<>() {
        @Override
        public void encode(ByteBuf buf, SyncFullArmyPacket packet) {
            FriendlyByteBuf fb = new FriendlyByteBuf(buf);
            fb.writeNbt(packet.data());
        }

        @Override
        public SyncFullArmyPacket decode(ByteBuf buf) {
            FriendlyByteBuf fb = new FriendlyByteBuf(buf);
            return new SyncFullArmyPacket(fb.readNbt());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(final SyncFullArmyPacket packet, final IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            if (player == null || packet.data() == null) return;
            player.getPersistentData().put("ShadowArmy", packet.data());
        });
    }
}
