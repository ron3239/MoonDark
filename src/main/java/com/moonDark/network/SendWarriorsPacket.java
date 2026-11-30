package com.moonDark.network;

import com.moonDark.MoonDark;
import com.moonDark.block.MineController.entity.MineControllerBlockEntity;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import com.moonDark.stats.ShadowRecord;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

public record SendWarriorsPacket(
        BlockPos pos,
        List<String> warriorIds
) implements CustomPacketPayload {

    public static final Type<SendWarriorsPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "send_warriors")
    );

    // ===== ПРАВИЛЬНЫЙ КОДЕК =====
    public static final StreamCodec<ByteBuf, SendWarriorsPacket> CODEC = new StreamCodec<>() {
        @Override
        public void encode(ByteBuf buf, SendWarriorsPacket packet) {
            // BlockPos
            buf.writeLong(packet.pos().asLong());

            // List<String>
            List<String> ids = packet.warriorIds();
            buf.writeInt(ids.size());
            for (String id : ids) {
                ByteBufCodecs.STRING_UTF8.encode(buf, id);
            }
        }

        @Override
        public SendWarriorsPacket decode(ByteBuf buf) {
            BlockPos pos = BlockPos.of(buf.readLong());
            int size = buf.readInt();
            List<String> ids = new ArrayList<>();
            for (int i = 0; i < size; i++) {
                ids.add(ByteBufCodecs.STRING_UTF8.decode(buf));
            }
            return new SendWarriorsPacket(pos, ids);
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    // ===== ОБРАБОТЧИК НА СЕРВЕРЕ =====
    public static void handleServer(final SendWarriorsPacket packet, final IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            if (player == null) return;

            MoonDark.LOGGER.debug("===== SEND WARRIORS PACKET =====");
            MoonDark.LOGGER.debug("Player: " + player.getName().getString());
            MoonDark.LOGGER.debug("Received warrior IDs: " + packet.warriorIds());

            var level = player.level();
            var be = level.getBlockEntity(packet.pos());

            if (!(be instanceof MineControllerBlockEntity controller)) {
                player.sendSystemMessage(Component.literal("§cБлок контроллера не найден!"));
                return;
            }

            MoonDark.LOGGER.debug("✅ Контроллер найден!");

            // ===== ПРОВЕРКИ =====
            if (!controller.isActive()) {
                MoonDark.LOGGER.debug("❌ Шахта не активирована!");
                player.sendSystemMessage(Component.literal("§cШахта не активирована! Пройдите рейд!"));
                return;
            }

            if (controller.isRaidActive()) {
                MoonDark.LOGGER.debug("❌ Рейд идет!");
                player.sendSystemMessage(Component.literal("§cРейд уже идет! Подождите!"));
                return;
            }

            if (controller.getFarmingManager().isFarming()) {
                MoonDark.LOGGER.debug("❌ Фарм уже идет!");
                player.sendSystemMessage(Component.literal("§cФарм уже идет! Подождите завершения!"));
                return;
            }

            // ===== ПОЛУЧАЕМ АРМИЮ =====
            ShadowArmy army = ArmyManager.getArmy(player);
            if (army == null) {
                MoonDark.LOGGER.debug("❌ Армия не найдена!");
                player.sendSystemMessage(Component.literal("§cОшибка: армия не найдена!"));
                return;
            }

            MoonDark.LOGGER.debug("✅ Армия найдена! Размер коллекции: " + army.getCollectionSize());
            MoonDark.LOGGER.debug("Все ID в коллекции:");
            for (ShadowRecord r : army.getAllRecords()) {
                MoonDark.LOGGER.debug("  - ID: " + r.getId() + ", Name: " + r.getName() + ", isWorking: " + r.isWorking() + ", isReady: " + r.isReady());
            }

            // ===== ПРОВЕРЯЕМ ВОИНОВ =====
            List<ShadowRecord> validWarriors = new ArrayList<>();
            List<String> invalidIds = new ArrayList<>();
            List<String> workingIds = new ArrayList<>();
            List<String> onCooldownIds = new ArrayList<>();

            for (String id : packet.warriorIds()) {
                MoonDark.LOGGER.debug("Проверяем ID: " + id);

                ShadowRecord record = army.getFromCollection(id);

                if (record == null) {
                    MoonDark.LOGGER.debug("  ❌ ID не найден в коллекции!");
                    invalidIds.add(id);
                    continue;
                }

//                System.out.println("  ✅ Найден: " + record.getName());
//                System.out.println("     isWorking: " + record.isWorking());
//                System.out.println("     isReady: " + record.isReady());
//                System.out.println("     isOnCooldown: " + record.isOnCooldown());

                if (record.isWorking()) {
                    MoonDark.LOGGER.debug("  ❌ Воин уже работает!");
                    workingIds.add(id);
                    continue;
                }

                if (!record.isReady()) {
                    MoonDark.LOGGER.debug("  ❌ Воин на перезарядке!");
                    onCooldownIds.add(id);
                    continue;
                }

                MoonDark.LOGGER.debug("  ✅ Воин прошел все проверки!");
                validWarriors.add(record);
            }

//            System.out.println("Результаты проверки:");
//            System.out.println("  validWarriors: " + validWarriors.size());
//            System.out.println("  invalidIds: " + invalidIds);
//            System.out.println("  workingIds: " + workingIds);
//            System.out.println("  onCooldownIds: " + onCooldownIds);

            // ===== ОБРАБОТКА ОШИБОК =====
            if (!invalidIds.isEmpty()) {
                player.sendSystemMessage(Component.literal("§cНекоторые воины не найдены: §f" + String.join(", ", invalidIds)));
                return;
            }

            if (!workingIds.isEmpty()) {
                player.sendSystemMessage(Component.literal("§cНекоторые воины уже работают: §f" + String.join(", ", workingIds)));
                return;
            }

            if (!onCooldownIds.isEmpty()) {
                player.sendSystemMessage(Component.literal("§cНекоторые воины на перезарядке: §f" + String.join(", ", onCooldownIds)));
                return;
            }

            if (validWarriors.isEmpty()) {
                MoonDark.LOGGER.debug("❌ Нет валидных воинов!");
                player.sendSystemMessage(Component.literal("§cНет доступных воинов для отправки!"));
                return;
            }

            // ===== ПРОВЕРКА ЛИМИТА =====
            int maxWorkers = controller.getFarmingManager().getMaxWorkers();
            int currentWorkers = controller.getFarmingManager().getWorkersCount();
            int availableSlots = maxWorkers - currentWorkers;

//            System.out.println("Лимиты:");
//            System.out.println("  maxWorkers: " + maxWorkers);
//            System.out.println("  currentWorkers: " + currentWorkers);
//            System.out.println("  availableSlots: " + availableSlots);

            if (validWarriors.size() > availableSlots) {
                player.sendSystemMessage(Component.literal(
                        "§cСлишком много воинов! Можно отправить максимум §f" + availableSlots +
                                " §c(свободно слотов из §f" + maxWorkers + "§c)"
                ));
                return;
            }

            // ===== ОТПРАВЛЯЕМ ВОИНОВ =====
            int sentCount = 0;
            for (ShadowRecord record : validWarriors) {
                record.setWorking(true);
                if (controller.getFarmingManager().addWorker(record.getId())) {
                    sentCount++;
                } else {
                    record.setWorking(false);
                    break;
                }
            }

// ===== ПОСЛЕ УСПЕШНОГО ДОБАВЛЕНИЯ =====
            if (sentCount > 0) {
                // ===== ОТПРАВЛЯЕМ СИНХРОНИЗАЦИЮ АРМИИ =====
                SyncArmyStatusPacket syncPacket = SyncArmyStatusPacket.fromArmy(army);
                if (player instanceof ServerPlayer serverPlayer) {
                    PacketDistributor.sendToPlayer(serverPlayer, syncPacket);
                }
                MoonDark.LOGGER.debug("📤 Отправлен SyncArmyStatusPacket игроку " + player.getName().getString());

                // Запускаем фарм
                controller.getFarmingManager().startFarming();
                controller.syncToClient();
            }


            player.sendSystemMessage(Component.literal(
                    "§b" + sentCount + " §aвоинов отправлено в шахту! (§f" +
                            controller.getFarmingManager().getWorkersCount() + "§7/§f" + maxWorkers + "§a)"
            ));

            if (controller.getFarmingManager().isFarming()) {
                player.sendSystemMessage(Component.literal("§6⛏ Фарм начался! Длительность: §f10 минут"));
            }

            MoonDark.LOGGER.debug("===== SEND WARRIORS PACKET ЗАВЕРШЕН =====");
        });
    }
}