package com.moonDark.domain;

import com.moonDark.network.ClientboundDomainDefsPacket;
import com.moonDark.network.ClientboundDomainStatePacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/** Отправка владельцу состояния его участка и данных зданий. */
public final class DomainSync {

    private DomainSync() {
    }

    public static void send(ServerPlayer player, DomainManager.Plot plot) {
        CompoundTag tag = plot.save();
        tag.putLong("Center", plot.center().asLong());
        tag.putBoolean("Rts", Domain.inRts(player));
        PacketDistributor.sendToPlayer(player, new ClientboundDomainStatePacket(tag));
    }

    /** Без участка: клиент забывает прежний (другой мир) и выходит из режима камеры. */
    public static void sendNone(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new ClientboundDomainStatePacket(new CompoundTag()));
    }

    public static void sendDefs(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new ClientboundDomainDefsPacket(new java.util.HashMap<>(BuildingDefs.raw()), Transmutation.table()));
    }
}
