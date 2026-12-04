package com.moonDark.network;

import com.moonDark.MoonDark;
import com.moonDark.army.ArmyOrder;
import com.moonDark.army.ArmyOrders;
import com.moonDark.entity.ShadowRole;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Клиент → сервер: приказ из радиального меню. Пустой {@code role} — всем воинам. */
public record ServerboundArmyOrderPacket(String order, String role) implements CustomPacketPayload {

    public static final Type<ServerboundArmyOrderPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "army_order"));

    public static final StreamCodec<ByteBuf, ServerboundArmyOrderPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, ServerboundArmyOrderPacket::order,
            ByteBufCodecs.STRING_UTF8, ServerboundArmyOrderPacket::role,
            ServerboundArmyOrderPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerboundArmyOrderPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            ShadowRole filter = packet.role().isEmpty() ? null : ShadowRole.byId(packet.role());
            ArmyOrders.apply(player, ArmyOrder.byId(packet.order()), filter);
        });
    }
}
