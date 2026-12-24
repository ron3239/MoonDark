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
 * Сервер → клиент: что показать вверху экрана в данже.
 *
 * @param trial номер испытания ({@link com.moonDark.dungeon.DungeonTrial}) или −1 — убрать
 * @param fuel  сколько факелов горит
 * @param done  раунд, зажжённые руны или эхо — по испытанию
 * @param total из скольких; 0 — не показывать
 * @param bar   полоса в сотых долях: время на выбор, руна, запись эха, обряд
 */
public record DungeonHudPacket(int trial, int fuel, int done, int total, int bar) implements CustomPacketPayload {

    public static final DungeonHudPacket NONE = new DungeonHudPacket(-1, 0, 0, 0, 0);

    public static final Type<DungeonHudPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "dungeon_hud"));

    public static final StreamCodec<ByteBuf, DungeonHudPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DungeonHudPacket::trial, ByteBufCodecs.VAR_INT, DungeonHudPacket::fuel,
            ByteBufCodecs.VAR_INT, DungeonHudPacket::done, ByteBufCodecs.VAR_INT, DungeonHudPacket::total,
            ByteBufCodecs.VAR_INT, DungeonHudPacket::bar, DungeonHudPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(final DungeonHudPacket packet, final IPayloadContext context) {
        context.enqueueWork(() -> ClientHooks.setDungeonHud(packet));
    }
}
