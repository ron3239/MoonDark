package com.moonDark.client.devtest;

import com.moonDark.bind.KeyBindings;
import com.moonDark.domain.DomainManager;
import com.moonDark.network.ServerboundDomainActionPacket;
import com.moonDark.network.ServerboundDomainPacket;
import com.moonDark.player.MonarchManager;
import com.moonDark.playerclass.PlayerClass;
import com.moonDark.playerclass.PlayerClasses;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * Сценарий {@code exit}: путь игрока из отчёта об ошибке «после выхода из владений бесконечно падаю».
 * Новый плоский мир, креатив, Монарх 100; вход и выход — как у живого игрока (клавиша H, клавиша H в окне
 * владений, кнопка «Выйти»). Сторож вне потока сервера замечает долгие такты и снимает стек сервера.
 */
final class ExitScenario {

    private static volatile long lastTick = System.nanoTime();
    private static long maxGapMs;
    private static final List<String> stalls = new ArrayList<>();
    private static boolean installed;
    private static double startY, minClientY, minServerY;
    private static net.minecraft.core.BlockPos platform;
    private static int ticks;

    private ExitScenario() {
    }

    private static void install(MinecraftServer server) {
        lastTick = System.nanoTime();
        maxGapMs = 0;
        synchronized (stalls) {
            stalls.clear();
        }
        if (installed) return;
        installed = true;
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            long now = System.nanoTime();
            maxGapMs = Math.max(maxGapMs, (now - lastTick) / 1_000_000);
            lastTick = now;
        });
        Thread watch = new Thread(() -> {
            boolean dumped = false;
            while (server.isRunning()) {
                try {
                    Thread.sleep(250);
                } catch (InterruptedException ex) {
                    return;
                }
                long gap = (System.nanoTime() - lastTick) / 1_000_000;
                if (gap > 2000 && !dumped) {
                    dumped = true;
                    Thread t = server.getRunningThread();
                    StringBuilder sb = new StringBuilder("такт сервера идёт " + gap + " мс, стек:");
                    for (StackTraceElement el : t.getStackTrace()) sb.append("\n        at ").append(el);
                    synchronized (stalls) {
                        stalls.add(sb.toString());
                    }
                    com.moonDark.MoonDark.LOGGER.warn("[exit] {}", sb);
                } else if (gap < 500) {
                    dumped = false;
                }
            }
        }, "MoonDark exit-watchdog");
        watch.setDaemon(true);
        watch.start();
    }

    private static void command(ServerPlayer p, String command) {
        p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withSuppressedOutput().withPermission(4), command);
    }

    private static String stallReport() {
        synchronized (stalls) {
            return stalls.isEmpty() ? "" : String.join("\n", stalls);
        }
    }

    /** Начинаем до отправки пакета: ожидание подтверждения выхода тоже может зависнуть. */
    private static void beforeExit(ScenarioRunner r) {
        r.server("начать замер выхода", p -> {
            platform = p.blockPosition().below();
            if (p.server.overworld().hasChunkAt(platform)) {
                r.fail("до выхода", "чанк площадки уже загружен в обычном мире: " + platform);
            }
            maxGapMs = 0;
            lastTick = System.nanoTime();
            synchronized (stalls) {
                stalls.clear();
            }
        });
    }

    /** Десять секунд после выхода: клиент и сервер не падают, сервер не подвисает. */
    private static void watch(ScenarioRunner r, String what) {
        r.server(what + ": начать наблюдение", p -> {
            if (p.server.overworld().hasChunkAt(platform)) {
                r.fail(what, "загружен удалённый чанк по координатам опоры из владений: " + platform);
            }
            startY = p.getY();
            minServerY = p.getY();
            var c = Minecraft.getInstance().player;
            minClientY = c == null ? p.getY() : c.getY();
            ticks = 0;
        });
        r.repeat(what + ": 10 секунд", 400, p -> {
            minServerY = Math.min(minServerY, p.getY());
            var c = Minecraft.getInstance().player;
            if (c != null && c.level().dimension() == Level.OVERWORLD) minClientY = Math.min(minClientY, c.getY());
            return ++ticks >= 200;
        });
        r.expect(what + ": сервер не подвисал (такт < 1 с)", 5, p -> maxGapMs < 1000,
                p -> "самый долгий такт " + maxGapMs + " мс\n" + stallReport());
        r.expect(what + ": игрок стоит (сервер и клиент)", 5,
                p -> p.isAlive() && p.level().dimension() == Level.OVERWORLD && minServerY > startY - 1.5 && minClientY > startY - 1.5,
                p -> String.format("старт %.2f, минимум сервер %.2f, клиент %.2f, мир %s", startY, minServerY, minClientY,
                        p.level().dimension().location()));
        r.expect(what + ": обычная камера, окна нет", 40, p -> {
            Minecraft mc = Minecraft.getInstance();
            return mc.screen == null && mc.getCameraEntity() == mc.player;
        }, p -> {
            Minecraft mc = Minecraft.getInstance();
            return "окно " + (mc.screen == null ? "-" : mc.screen.getClass().getSimpleName()) + ", камера "
                    + (mc.getCameraEntity() == null ? "-" : mc.getCameraEntity().getType().toShortString());
        });
    }

    private static void enter(ScenarioRunner r, String what, int stay) {
        r.client(what + ": H", mc -> PacketDistributor.sendToServer(ServerboundDomainPacket.INSTANCE));
        r.expect(what + ": во владениях", 200, p -> DomainManager.isDomainLevel(p.level()), p -> p.level().dimension().location().toString());
        r.waitTicks(stay);
    }

    static void build(ScenarioRunner r) {
        r.server("новый плоский мир: креатив, Монарх 100", p -> {
            install(p.server);
            command(p, "gamemode creative");
            command(p, "gamerule doDaylightCycle false");
            PlayerClasses.assign(p, PlayerClass.MONARCH);
            MonarchManager.setLevel(p, 100);
            com.moonDark.player.tree.PlayerTree.grant(p, com.moonDark.player.tree.PlayerTreeNode.DOMAIN);
        });
        r.waitTicks(40);

        // 1. Первый вход (участок строится), 8 секунд, выход клавишей H в окне владений
        enter(r, "первый вход", 160);
        r.shot("exit_in_domain");
        beforeExit(r);
        r.client("H в окне владений", mc -> {
            if (mc.screen != null) mc.screen.keyPressed(KeyBindings.DOMAIN.getKey().getValue(), 0, 0);
        });
        r.expect("дома после H", 200, p -> p.level().dimension() == Level.OVERWORLD, p -> p.level().dimension().location().toString());
        watch(r, "после H");
        r.shot("exit_after_h");

        // 2. Вход, выход кнопкой «Выйти»
        enter(r, "второй вход", 100);
        beforeExit(r);
        r.client("кнопка «Выйти»", mc -> PacketDistributor.sendToServer(ServerboundDomainActionPacket.of("leave")));
        r.expect("дома после кнопки", 200, p -> p.level().dimension() == Level.OVERWORLD, p -> "");
        watch(r, "после кнопки");

        // 3. Выход почти сразу, пока остров ещё появляется
        enter(r, "третий вход", 10);
        beforeExit(r);
        r.client("H сразу", mc -> {
            if (mc.screen != null) mc.screen.keyPressed(KeyBindings.DOMAIN.getKey().getValue(), 0, 0);
            else PacketDistributor.sendToServer(ServerboundDomainActionPacket.of("leave"));
        });
        r.expect("дома после быстрого выхода", 200, p -> p.level().dimension() == Level.OVERWORLD, p -> "");
        watch(r, "после быстрого выхода");
        r.shot("exit_after_fast");

        // 4. Сторож зависаний (ServerStallWatchdog) пишет стек, если такт идёт дольше 5 секунд
        r.server("сервер занят 6 секунд", p -> {
            try {
                Thread.sleep(6000);
            } catch (InterruptedException ignored) {
            }
        });
        r.expect("сторож записал стек зависания в лог", 60, p -> {
            try {
                String log = java.nio.file.Files.readString(Minecraft.getInstance().gameDirectory.toPath().resolve("logs/latest.log"));
                return log.contains("Такт сервера идёт уже") && log.contains("ExitScenario");
            } catch (java.io.IOException e) {
                return false;
            }
        }, p -> "стек в logs/latest.log (ищите «Такт сервера идёт уже»)");

        r.server("уборка", p -> PlayerClasses.reset(p));
    }
}
