package com.moonDark.network;

import com.moonDark.MoonDark;
import com.moonDark.playerclass.PlayerClasses;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Сервер → клиент: класс игрока. Клиент хранит копию в PersistentData,
 * как и остальные синхронизированные данные мода.
 */
public record SyncPlayerClassPacket(String classId) implements CustomPacketPayload {

    public static final Type<SyncPlayerClassPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "sync_player_class")
    );

    public static final StreamCodec<ByteBuf, SyncPlayerClassPacket> CODEC = ByteBufCodecs.STRING_UTF8
            .map(SyncPlayerClassPacket::new, SyncPlayerClassPacket::classId);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(final SyncPlayerClassPacket packet, final IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            if (player == null) return;
            player.getPersistentData().putString(PlayerClasses.CLIENT_TAG, packet.classId());
        });
    }
}
