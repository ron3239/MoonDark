//package com.moonDark.dungeon.chess;
//
//import net.minecraft.server.level.ServerPlayer;
//import net.neoforged.bus.api.SubscribeEvent;
//
//import net.neoforged.neoforge.event.entity.player.PlayerEvent;
//
//public class ChessArenaHandler {
//
//    private static final ChessArenaHandler INSTANCE = new ChessArenaHandler();
//
//    private ChessArenaHandler() {}
//
//    public static ChessArenaHandler getInstance() {
//        return INSTANCE;
//    }
//
//    // ===== ТИК ИГРОКА =====
//    @SubscribeEvent
//    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
//        if (event.phase != TickEvent.Phase.END) return;
//        if (event.player.level().isClientSide) return;
//        if (!(event.player instanceof ServerPlayer serverPlayer)) return;
//
//        ChessArenaController controller = ChessArenaController.getInstance();
//        if (controller.isInArena(serverPlayer)) {
//            controller.tick(serverPlayer);
//        }
//    }
//
//    // ===== ВЫХОД ИГРОКА =====
//    @SubscribeEvent
//    public void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
//        if (event.getEntity() instanceof ServerPlayer player) {
//            ChessArenaController.getInstance().exitArena(player);
//        }
//    }
//}