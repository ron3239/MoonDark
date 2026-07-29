package com.moonDark.network;

import com.moonDark.MoonDark;
import com.moonDark.client.gui.MineScreen;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import com.moonDark.stats.ShadowRecord;
import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Пакет для синхронизации статуса воинов (working, cooldown и т.д.)
 * Сервер → Клиент
 */
public record SyncArmyStatusPacket(
        Map<String, Boolean> workingStatus,  // ID -> isWorking
        Map<String, Integer> cooldownStatus  // ID -> cooldownTicks
) implements CustomPacketPayload {

    public static final Type<SyncArmyStatusPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "sync_army_status")
    );

    // ===== КОДЕК =====
    public static final StreamCodec<ByteBuf, SyncArmyStatusPacket> CODEC = new StreamCodec<>() {
        @Override
        public void encode(ByteBuf buf, SyncArmyStatusPacket packet) {
            // Working status
            buf.writeInt(packet.workingStatus().size());
            for (Map.Entry<String, Boolean> entry : packet.workingStatus().entrySet()) {
                ByteBufCodecs.STRING_UTF8.encode(buf, entry.getKey());
                buf.writeBoolean(entry.getValue());
            }

            // Cooldown status
            buf.writeInt(packet.cooldownStatus().size());
            for (Map.Entry<String, Integer> entry : packet.cooldownStatus().entrySet()) {
                ByteBufCodecs.STRING_UTF8.encode(buf, entry.getKey());
                buf.writeInt(entry.getValue());
            }
        }

        @Override
        public SyncArmyStatusPacket decode(ByteBuf buf) {
            Map<String, Boolean> workingStatus = new HashMap<>();
            Map<String, Integer> cooldownStatus = new HashMap<>();

            // Working status
            int workingSize = buf.readInt();
            for (int i = 0; i < workingSize; i++) {
                String id = ByteBufCodecs.STRING_UTF8.decode(buf);
                boolean isWorking = buf.readBoolean();
                workingStatus.put(id, isWorking);
            }

            // Cooldown status
            int cooldownSize = buf.readInt();
            for (int i = 0; i < cooldownSize; i++) {
                String id = ByteBufCodecs.STRING_UTF8.decode(buf);
                int cooldown = buf.readInt();
                cooldownStatus.put(id, cooldown);
            }

            return new SyncArmyStatusPacket(workingStatus, cooldownStatus);
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    // ===== ОБРАБОТЧИК НА КЛИЕНТЕ =====
//    public static void handleClient(final SyncArmyStatusPacket packet, final IPayloadContext context) {
//        context.enqueueWork(() -> {
//            Player player = context.player();
//            if (player == null) return;
//
//            ShadowArmy army = ArmyManager.getArmy(player);
//            if (army == null) return;
//
//            System.out.println("===== SYNC ARMY STATUS =====");
//            System.out.println("Получено обновление статуса воинов");
//
//            // Обновляем working статус
//            for (Map.Entry<String, Boolean> entry : packet.workingStatus().entrySet()) {
//                ShadowRecord record = army.getFromCollection(entry.getKey());
//                if (record != null) {
//                    record.setWorking(entry.getValue());
//                    System.out.println("  " + entry.getKey() + " -> working: " + entry.getValue());
//                }
//            }
//
//            // Обновляем cooldown статус
//            for (Map.Entry<String, Integer> entry : packet.cooldownStatus().entrySet()) {
//                ShadowRecord record = army.getFromCollection(entry.getKey());
//                if (record != null) {
//                    if (entry.getValue() > 0) {
//                        record.startCooldown(entry.getValue());
//                    } else {
//                        record.clearCooldown();
//                    }
//                    System.out.println("  " + entry.getKey() + " -> cooldown: " + entry.getValue());
//                }
//            }
//
//            System.out.println("============================");
//        });
//    }

    public static void handleClient(final SyncArmyStatusPacket packet, final IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            if (player == null) return;

            ShadowArmy army = ArmyManager.getArmy(player);
            if (army == null) return;

            // Обновляем армию
            for (Map.Entry<String, Boolean> entry : packet.workingStatus().entrySet()) {
                ShadowRecord record = army.getFromCollection(entry.getKey());
                if (record != null) {
                    record.setWorking(entry.getValue());
                    System.out.println("  " + entry.getKey() + " -> working: " + entry.getValue());
                }
            }

            // ===== ОБНОВЛЯЕМ GUI =====
            if (Minecraft.getInstance().screen instanceof MineScreen screen) {
                screen.needsRefresh = true;  // ← Устанавливаем флаг!
                System.out.println("🔄 SyncArmyStatusPacket: GUI будет обновлен");
            }
        });
    }

    // ===== СОЗДАНИЕ ИЗ АРМИИ =====
    public static SyncArmyStatusPacket fromArmy(ShadowArmy army) {
        Map<String, Boolean> workingStatus = new HashMap<>();
        Map<String, Integer> cooldownStatus = new HashMap<>();

        for (ShadowRecord record : army.getAllRecords()) {
            workingStatus.put(record.getId(), record.isWorking());
            cooldownStatus.put(record.getId(), record.getCooldownTicks());
        }

        return new SyncArmyStatusPacket(workingStatus, cooldownStatus);
    }
}