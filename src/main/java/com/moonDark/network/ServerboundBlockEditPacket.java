package com.moonDark.network;

import com.moonDark.MoonDark;
import com.moonDark.structure.EditableBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/**
 * Клиент → сервер: правка блока с окном ({@link EditableBlockEntity}). Поле {@code Names} — просьба
 * прислать список имён для подсказок (структуры или таблицы добычи) вместо правки.
 */
public record ServerboundBlockEditPacket(BlockPos pos, CompoundTag tag) implements CustomPacketPayload {

    public static final Type<ServerboundBlockEditPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "block_edit"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundBlockEditPacket> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ServerboundBlockEditPacket::pos,
            ByteBufCodecs.COMPOUND_TAG, ServerboundBlockEditPacket::tag,
            ServerboundBlockEditPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void send(BlockPos pos, CompoundTag tag) {
        PacketDistributor.sendToServer(new ServerboundBlockEditPacket(pos, tag));
    }

    public static void handle(ServerboundBlockEditPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !player.level().isLoaded(packet.pos)
                    || player.distanceToSqr(packet.pos.getCenter()) > 32 * 32
                    || !(player.level().getBlockEntity(packet.pos) instanceof EditableBlockEntity be) || !be.mayEdit(player)) return;
            String names = packet.tag.getString("Names");
            if (names.isEmpty()) {
                be.edit(player, packet.tag);
                return;
            }
            List<String> list = names.equals("loot")
                    ? player.server.reloadableRegistries().getKeys(Registries.LOOT_TABLE).stream().map(ResourceLocation::toString).sorted().toList()
                    : player.server.getStructureManager().listTemplates().map(ResourceLocation::toString).sorted().toList();
            PacketDistributor.sendToPlayer(player, new ClientboundNamesPacket(names, list));
        });
    }
}
