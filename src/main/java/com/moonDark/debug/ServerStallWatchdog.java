package com.moonDark.debug;

import com.moonDark.MoonDark;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Только в среде разработки: если такт сервера идёт дольше 5 секунд, в лог пишется стек потока сервера
 * (повторно на 20-й и 60-й секунде). Нужен, чтобы зависание вида «Can't keep up! Running 109712ms behind»
 * (правки 8: после выхода из владений игрок падал, пока сервер стоял) показывало, кто держит сервер.
 * Ничего не меняет в игре; на паузе одиночной игры молчит.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID)
public final class ServerStallWatchdog {

    private static final long[] DUMP_AT_MS = {5_000, 20_000, 60_000};

    private static volatile long lastTick;
    private static volatile Thread watcher;

    private ServerStallWatchdog() {
    }

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent event) {
        if (FMLEnvironment.production) return;
        MinecraftServer server = event.getServer();
        lastTick = System.nanoTime();
        Thread t = new Thread(() -> watch(server), "MoonDark stall watchdog");
        t.setDaemon(true);
        watcher = t;
        t.start();
    }

    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent event) {
        Thread t = watcher;
        watcher = null;
        if (t != null) t.interrupt();
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        lastTick = System.nanoTime();
    }

    private static void watch(MinecraftServer server) {
        int dumped = 0;
        long stallStart = 0;
        while (watcher == Thread.currentThread()) {
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                return;
            }
            long seen = lastTick;
            if (server.isPaused()) {
                lastTick = System.nanoTime();
                dumped = 0;
                continue;
            }
            long gapMs = (System.nanoTime() - seen) / 1_000_000;
            if (gapMs < 1_000) {
                dumped = 0;
                continue;
            }
            if (dumped == 0) stallStart = seen;
            if (dumped < DUMP_AT_MS.length && gapMs >= DUMP_AT_MS[dumped] && seen == stallStart) {
                dumped++;
                StringBuilder sb = new StringBuilder();
                for (StackTraceElement el : server.getRunningThread().getStackTrace()) sb.append("\n\tat ").append(el);
                MoonDark.LOGGER.warn("Такт сервера идёт уже {} мс — стек потока сервера:{}", gapMs, sb);
            }
        }
    }
}
