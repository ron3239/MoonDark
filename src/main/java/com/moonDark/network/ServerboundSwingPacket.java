package com.moonDark.network;

import com.moonDark.MoonDark;
import com.moonDark.ability.slash.Slashes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Клиент → сервер: взмах мечом мимо («Разрезы»). Полноту замаха и саму способность проверяет сервер. */
public record ServerboundSwingPacket() implements CustomPacketPayload {

    public static final Type<ServerboundSwingPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "swing"));
    public static final StreamCodec<ByteBuf, ServerboundSwingPacket> CODEC = StreamCodec.unit(new ServerboundSwingPacket());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerboundSwingPacket packet, IPayloadContext context) {
        // Без enqueueWork: обработчик уже в главном потоке, а отложенная задача выполнилась бы после
        // ванильного пакета взмаха, который сбрасывает замах, — и взмах мимо никогда не был бы полным
        if (context.player() instanceof ServerPlayer player) Slashes.onSwing(player);
    }
}
