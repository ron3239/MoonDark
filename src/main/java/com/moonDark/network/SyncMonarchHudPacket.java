package com.moonDark.network;

import com.moonDark.MoonDark;
import com.moonDark.client.ClientHooks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Сервер → клиент: данные HUD Монарха (КД ауры и амулета в тиках, воинов на поле). */
public record SyncMonarchHudPacket(int auraCooldown, int amuletCooldown, int fieldWarriors) implements CustomPacketPayload {

    public static final Type<SyncMonarchHudPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "monarch_hud"));

    public static final StreamCodec<ByteBuf, SyncMonarchHudPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SyncMonarchHudPacket::auraCooldown,
            ByteBufCodecs.VAR_INT, SyncMonarchHudPacket::amuletCooldown,
            ByteBufCodecs.VAR_INT, SyncMonarchHudPacket::fieldWarriors,
            SyncMonarchHudPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(SyncMonarchHudPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> ClientHooks.setMonarchHud(packet.auraCooldown(), packet.amuletCooldown(), packet.fieldWarriors()));
    }
}
