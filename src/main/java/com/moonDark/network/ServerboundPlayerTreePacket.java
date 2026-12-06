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
 * Клиент → сервер: дерево развития игрока — вложить {@code times} очков в узел {@code node}
 * или сбросить дерево ({@code node} пустой). Условия проверяет сервер на каждое очко.
 */
public record ServerboundPlayerTreePacket(String node, int times) implements CustomPacketPayload {

    public static final Type<ServerboundPlayerTreePacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "player_tree"));

    public static final StreamCodec<ByteBuf, ServerboundPlayerTreePacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, ServerboundPlayerTreePacket::node,
            ByteBufCodecs.VAR_INT, ServerboundPlayerTreePacket::times,
            ServerboundPlayerTreePacket::new);

    public static ServerboundPlayerTreePacket reset() {
        return new ServerboundPlayerTreePacket("", 0);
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
                if (node == null) return;
                for (int i = 0; i < Math.min(packet.times(), node.maxRank()); i++) {
                    if (!PlayerTree.invest(player, node)) break;
                }
            }
            MonarchManager.syncToClient(player);
            MonarchManager.get(player).markClean();
        });
    }
}
