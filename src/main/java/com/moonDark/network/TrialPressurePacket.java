package com.moonDark.network;

import com.moonDark.MoonDark;
import com.moonDark.client.ClientHooks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Сервер → клиент: насколько близко тень в испытании «Тень» (0 — далеко, 1 — вплотную).
 * Клиент рисует по краям экрана виньетку этой силы.
 */
public record TrialPressurePacket(float pressure) implements CustomPacketPayload {

    public static final Type<TrialPressurePacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "trial_pressure"));

    public static final StreamCodec<ByteBuf, TrialPressurePacket> CODEC = ByteBufCodecs.FLOAT
            .map(TrialPressurePacket::new, TrialPressurePacket::pressure);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(final TrialPressurePacket packet, final IPayloadContext context) {
        context.enqueueWork(() -> ClientHooks.setTrialPressure(packet.pressure()));
    }
}
