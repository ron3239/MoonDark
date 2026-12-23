package com.moonDark.network;

import com.moonDark.MoonDark;
import com.moonDark.domain.BuildingType;
import com.moonDark.domain.Domain;
import com.moonDark.domain.DomainLogic;
import com.moonDark.domain.DomainTransfer;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Клиент → сервер: просьба из режима камеры владений. Сервер всё проверяет сам ({@link DomainLogic});
 * отказ приходит сообщением над хотбаром. Работает, только пока игрок в режиме камеры.
 */
public record ServerboundDomainActionPacket(CompoundTag tag) implements CustomPacketPayload {

    public static final Type<ServerboundDomainActionPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "domain_action"));

    public static final StreamCodec<ByteBuf, ServerboundDomainActionPacket> CODEC =
            ByteBufCodecs.COMPOUND_TAG.map(ServerboundDomainActionPacket::new, ServerboundDomainActionPacket::tag);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static ServerboundDomainActionPacket of(String action) {
        CompoundTag tag = new CompoundTag();
        tag.putString("Action", action);
        return new ServerboundDomainActionPacket(tag);
    }

    public ServerboundDomainActionPacket with(String key, int value) {
        tag.putInt(key, value);
        return this;
    }

    public ServerboundDomainActionPacket with(String key, String value) {
        tag.putString(key, value);
        return this;
    }

    public static void handle(ServerboundDomainActionPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            CompoundTag t = packet.tag();
            String action = t.getString("Action");
            if (action.equals("leave")) {
                if (Domain.isDomain(player.level())) Domain.leave(player);
                return;
            }
            if (!Domain.inRts(player)) return;
            Component error = switch (action) {
                case "research" -> com.moonDark.domain.Scriptorium.research(player, t.getInt("Id"), t.getString("Skill"));
                case "research_stop" -> com.moonDark.domain.Scriptorium.cancel(player, t.getInt("Id"));
                case "place" -> DomainLogic.place(player, BuildingType.byId(t.getString("Type")), t.getInt("X"), t.getInt("Z"), t.getInt("Rot"));
                case "upgrade" -> DomainLogic.upgrade(player, t.getInt("Id"));
                case "cancel" -> DomainLogic.cancel(player, t.getInt("Id"));
                case "demolish" -> DomainLogic.demolish(player, t.getInt("Id"));
                case "assign" -> DomainLogic.assign(player, t.getString("Record"), t.getInt("Id"));
                case "unassign" -> DomainLogic.unassign(player, t.getString("Record"));
                case "transmute" -> DomainLogic.setTransmute(player, t.getInt("Id"), t.getString("Item"), t.getInt("Count"));
                case "withdraw" -> DomainTransfer.requestWithdraw(player, t.getString("Item"), t.getInt("Count"));
                default -> null;
            };
            if (error != null) player.displayClientMessage(error.copy().withStyle(net.minecraft.ChatFormatting.RED), true);
        });
    }
}
