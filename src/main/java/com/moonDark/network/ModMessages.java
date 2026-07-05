package com.moonDark.network;

import com.moonDark.MoonDark;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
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
    }
}