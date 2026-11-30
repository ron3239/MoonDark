package com.moonDark.network;

import com.moonDark.MoonDark;
import com.moonDark.client.ClientHooks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Сервер → клиент: открыть экран коллекции теней (команда /shadowgui).
 */
public record OpenCollectionScreenPacket() implements CustomPacketPayload {

    public static final OpenCollectionScreenPacket INSTANCE = new OpenCollectionScreenPacket();

    public static final Type<OpenCollectionScreenPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "open_collection_screen")
    );

    public static final StreamCodec<ByteBuf, OpenCollectionScreenPacket> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(final OpenCollectionScreenPacket packet, final IPayloadContext context) {
        context.enqueueWork(ClientHooks::openCollectionScreen);
    }
}
