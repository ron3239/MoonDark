package com.moonDark.network;

import com.moonDark.MoonDark;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.tree.PlayerTree;
import com.moonDark.player.tree.PlayerTreeNode;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Клиент → сервер: дерево развития игрока — изучить узел {@code node} или сбросить дерево
 * ({@code node} пустой). Условия (родители, уровень, очки) проверяет сервер.
 */
public record ServerboundPlayerTreePacket(String node) implements CustomPacketPayload {

    public static final Type<ServerboundPlayerTreePacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "player_tree"));

    public static final StreamCodec<ByteBuf, ServerboundPlayerTreePacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, ServerboundPlayerTreePacket::node,
            ServerboundPlayerTreePacket::new);

    public static ServerboundPlayerTreePacket reset() {
        return new ServerboundPlayerTreePacket("");
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerboundPlayerTreePacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (packet.node().isEmpty()) {
                PlayerTree.reset(player);
            } else {
                PlayerTreeNode node = PlayerTreeNode.byId(packet.node());
                if (node == null || !PlayerTree.learn(player, node)) return;
            }
            MonarchManager.syncToClient(player);
            MonarchManager.get(player).markClean();
        });
    }
}
