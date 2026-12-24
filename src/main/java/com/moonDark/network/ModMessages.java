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
        // Взмах мечом мимо («Разрезы»)
        registrar.playToServer(
                ServerboundSwingPacket.TYPE,
                ServerboundSwingPacket.CODEC,
                ServerboundSwingPacket::handle
        );
        // Приказ армии из радиального меню
        registrar.playToServer(
                ServerboundArmyOrderPacket.TYPE,
                ServerboundArmyOrderPacket.CODEC,
                ServerboundArmyOrderPacket::handle
        );
        // Окно коллекции: отпустить или переименовать воина
        registrar.playToServer(
                ServerboundCollectionEditPacket.TYPE,
                ServerboundCollectionEditPacket.CODEC,
                ServerboundCollectionEditPacket::handle
        );
        // «Приказ Короля» (способность Монарха 50 уровня)
        registrar.playToServer(
                ServerboundKingsOrderPacket.TYPE,
                ServerboundKingsOrderPacket.CODEC,
                ServerboundKingsOrderPacket::handle
        );
        // Владения Монарха: войти или выйти
        registrar.playToServer(
                ServerboundDomainPacket.TYPE,
                ServerboundDomainPacket.CODEC,
                ServerboundDomainPacket::handle
        );
        // Владения: просьбы из режима камеры
        registrar.playToServer(
                ServerboundDomainActionPacket.TYPE,
                ServerboundDomainActionPacket.CODEC,
                ServerboundDomainActionPacket::handle
        );
        registrar.playToClient(
                ClientboundDomainStatePacket.TYPE,
                ClientboundDomainStatePacket.CODEC,
                ClientboundDomainStatePacket::handle
        );
        registrar.playToClient(
                ClientboundDomainDefsPacket.TYPE,
                ClientboundDomainDefsPacket.CODEC,
                ClientboundDomainDefsPacket::handle
        );
        // Окна строителя и Врат Склада
        registrar.playToServer(
                ServerboundBlockEditPacket.TYPE,
                ServerboundBlockEditPacket.CODEC,
                ServerboundBlockEditPacket::handle
        );
        registrar.playToClient(
                ClientboundNamesPacket.TYPE,
                ClientboundNamesPacket.CODEC,
                ClientboundNamesPacket::handle
        );
        // Дерево развития игрока: вложить очки или сбросить
        registrar.playToServer(
                ServerboundPlayerTreePacket.TYPE,
                ServerboundPlayerTreePacket.CODEC,
                ServerboundPlayerTreePacket::handle
        );
        // Пакет для подсветки
        registrar.playToServer(
                ServerboundGlowPacket.TYPE,
                ServerboundGlowPacket.STREAM_CODEC,
                ServerboundGlowPacket::handle
        );



        // 2. Запуск фарма (упрощенный)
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
                SyncMonarchHudPacket.TYPE,
                SyncMonarchHudPacket.CODEC,
                SyncMonarchHudPacket::handleClient
        );

        registrar.playToClient(
                DungeonHudPacket.TYPE,
                DungeonHudPacket.CODEC,
                DungeonHudPacket::handleClient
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
