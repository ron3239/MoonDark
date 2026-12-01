package com.moonDark.network;

import com.moonDark.MoonDark;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.DirectionalPayloadHandler;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;


@EventBusSubscriber(modid = MoonDark.MOD_ID)
public class ModMessages {

    @SubscribeEvent
    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar(MoonDark.MOD_ID)
                .versioned("1.0.0");

        // Регистрируем пакет (C2S — клиент → сервер)
        registrar.playToServer(
                ServerboundCastlingPacket.TYPE,
                ServerboundCastlingPacket.STREAM_CODEC,
                ServerboundCastlingPacket::handle
        );
        // Пакет для подсветки
        registrar.playToServer(
                ServerboundGlowPacket.TYPE,
                ServerboundGlowPacket.STREAM_CODEC,
                ServerboundGlowPacket::handle
        );



        // 2. Запуск фарма (упрощенный)
        registrar.playBidirectional(
                StartFarmingPacket.TYPE,
                StartFarmingPacket.CODEC,
                new DirectionalPayloadHandler<>(
                        (packet, context) -> {
                        },
                        StartFarmingPacket::handleServer
                )
        );

        // 3. Открытие GUI
        registrar.playBidirectional(
                OpenMineScreenPacket.TYPE,
                OpenMineScreenPacket.CODEC,
                new DirectionalPayloadHandler<>(
                        (packet, context) -> {
                        },
                        OpenMineScreenPacket::handleServer
                )
        );

        // ===== СЕРВЕР → КЛИЕНТ =====

        // 4. Синхронизация полного состояния
        registrar.playBidirectional(
                SyncBlockStatePacket.TYPE,
                SyncBlockStatePacket.CODEC,
                new DirectionalPayloadHandler<>(
                        SyncBlockStatePacket::handleClient,        // Клиент: обрабатываем
                        (packet, context) -> {
                        }                     // Сервер: игнорируем
                )
        );

        // 5. Синхронизация прогресса фарма (легковесный)
        registrar.playBidirectional(
                SyncFarmingProgressPacket.TYPE,
                SyncFarmingProgressPacket.CODEC,
                new DirectionalPayloadHandler<>(
                        SyncFarmingProgressPacket::handleClient,   // Клиент: обрабатываем
                        (packet, context) -> {
                        }                     // Сервер: игнорируем
                )
        );

        // 1. Отправка воинов в шахту
        // ===== КЛИЕНТ → СЕРВЕР =====
        registrar.playBidirectional(
                SendWarriorsPacket.TYPE,
                SendWarriorsPacket.CODEC,
                new DirectionalPayloadHandler<>(
                        (packet, context) -> {},
                        SendWarriorsPacket::handleServer
                )
        );

        // ===== СЕРВЕР → КЛИЕНТ =====
        registrar.playBidirectional(
                SyncArmyStatusPacket.TYPE,
                SyncArmyStatusPacket.CODEC,
                new DirectionalPayloadHandler<>(
                        SyncArmyStatusPacket::handleClient,
                        (packet, context) -> {}
                )
        );

        // 5. Полная синхронизация армии
        registrar.playBidirectional(
                SyncFullArmyPacket.TYPE,
                SyncFullArmyPacket.CODEC,
                new DirectionalPayloadHandler<>(
                        SyncFullArmyPacket::handleClient,
                        (packet, context) -> {}
                )
        );

        // 7. Открыть экран коллекции (команда /shadowgui)
        registrar.playToClient(
                OpenCollectionScreenPacket.TYPE,
                OpenCollectionScreenPacket.CODEC,
                OpenCollectionScreenPacket::handleClient
        );

        // 8. Класс игрока
        // ЭКСПЕРИМЕНТ (этап 3а): метка «взломан» на настоящем мобе
        registrar.playToClient(
                com.moonDark.hackvisual.ShadowMarkPacket.TYPE,
                com.moonDark.hackvisual.ShadowMarkPacket.CODEC,
                com.moonDark.hackvisual.ShadowMarkPacket::handleClient
        );

        registrar.playToClient(
                TrialPressurePacket.TYPE,
                TrialPressurePacket.CODEC,
                TrialPressurePacket::handleClient
        );

        registrar.playToClient(
                SyncPlayerClassPacket.TYPE,
                SyncPlayerClassPacket.CODEC,
                SyncPlayerClassPacket::handleClient
        );

        // 6. Синхронизация монарха
        registrar.playBidirectional(
                SyncMonarchStatsPacket.TYPE,
                SyncMonarchStatsPacket.CODEC,
                new DirectionalPayloadHandler<>(
                        SyncMonarchStatsPacket::handleClient,
                        (packet, context) -> {}
                )
        );
    }

}
