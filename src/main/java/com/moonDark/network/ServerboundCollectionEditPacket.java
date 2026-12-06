package com.moonDark.network;

import com.moonDark.MoonDark;
import com.moonDark.army.Warriors;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import com.moonDark.stats.ShadowRecord;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Клиент → сервер: правка коллекции из её окна — отпустить воина, переименовать, открыть снаряжение,
 * вложить очко развития ({@code name} — id узла) или сбросить дерево.
 * Всё проверяется здесь: окно меняет только свою копию для показа.
 */
public record ServerboundCollectionEditPacket(Action action, String recordId, String name) implements CustomPacketPayload {

    public enum Action { RELEASE, RENAME, OPEN_EQUIPMENT, TREE_INVEST, TREE_RESET }

    public static final Type<ServerboundCollectionEditPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "collection_edit"));

    public static final StreamCodec<ByteBuf, ServerboundCollectionEditPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(i -> Action.values()[Math.floorMod(i, Action.values().length)], Action::ordinal),
            ServerboundCollectionEditPacket::action,
            ByteBufCodecs.STRING_UTF8, ServerboundCollectionEditPacket::recordId,
            ByteBufCodecs.STRING_UTF8, ServerboundCollectionEditPacket::name,
            ServerboundCollectionEditPacket::new);

    public static final int MAX_NAME = 32;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerboundCollectionEditPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            ShadowArmy army = ArmyManager.getArmy(player);
            ShadowRecord record = army.getFromCollection(packet.recordId());
            if (record == null) return;
            switch (packet.action()) {
                case RELEASE -> {
                    // Воин этой записи на поле уходит вместе с ней
                    for (Mob warrior : army.getAllActiveWarriors()) {
                        if (packet.recordId().equals(Warriors.recordId(warrior))) army.returnEliteToCollection(warrior);
                    }
                    com.moonDark.army.WarriorEquipment.giveBack(record, player); // снаряжение не пропадает
                    army.deleteRecord(packet.recordId());
                    player.sendSystemMessage(Component.translatable("message.moon_dark.collection.released", record.getName()));
                }
                case RENAME -> {
                    String name = packet.name().strip();
                    if (name.isEmpty() || name.length() > MAX_NAME || name.equals(record.getName())) return;
                    record.rename(name);
                    army.markDirty();
                    player.sendSystemMessage(Component.translatable("message.moon_dark.collection.renamed", name));
                }
                case OPEN_EQUIPMENT -> player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                                (id, inventory, p) -> new com.moonDark.menu.WarriorEquipmentMenu(id, inventory, packet.recordId()),
                                Component.literal(record.getName())),
                        buf -> buf.writeUtf(packet.recordId()));
                case TREE_INVEST -> {
                    com.moonDark.army.tree.TreeNode node = com.moonDark.army.tree.TreeNode.byId(packet.name());
                    if (node == null) return;
                    int free = com.moonDark.army.tree.WarriorTree.freePoints(record, player);
                    if (com.moonDark.army.tree.WarriorTree.state(record, node, free)
                            != com.moonDark.army.tree.WarriorTree.State.AVAILABLE) return;
                    record.setTreeRank(node, record.getTreeRank(node) + 1);
                    refreshLive(player, record);
                    army.markDirty();
                }
                case TREE_RESET -> {
                    record.resetTree();
                    refreshLive(player, record);
                    army.markDirty();
                }
            }
            ArmyManager.syncToClient(player);
        });
    }

    /** Призванный воин сразу получает новые характеристики; доля здоровья сохраняется (без даровой лечёбы). */
    private static void refreshLive(ServerPlayer player, ShadowRecord record) {
        Mob live = com.moonDark.army.WarriorEquipment.liveWarrior(player, record.getId());
        if (live == null) return;
        float ratio = live.getHealth() / Math.max(1F, live.getMaxHealth());
        if (live instanceof com.moonDark.entity.ShadowEntity template) {
            com.moonDark.utils.StatsCalculator.applyStats(template);
        } else {
            com.moonDark.army.ShadowConversion.applyStats(live, player, record);
        }
        live.setHealth(Math.max(1F, live.getMaxHealth() * ratio));
    }
}
