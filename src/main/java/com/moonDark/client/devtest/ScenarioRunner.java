package com.moonDark.client.devtest;

import com.moonDark.MoonDark;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Сценарные проверки в настоящем клиенте: {@code ./gradlew runScenarioTest}.
 * <p>
 * Создаёт плоский мир, выполняет сценарий по шагам (действия на сервере и клиенте,
 * ожидания условий, снимки), пишет отчёт в {@code run-scenario/scenario/<имя>/report.txt}
 * и закрывает игру. Включается свойством {@code -Dmoondark.scenario=<имя>}.
 * Нужен там, где GameTest не хватает: смерть и возрождение, смена измерения, ввод с клавиатуры.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public final class ScenarioRunner {

    public static final String SCENARIO = System.getProperty("moondark.scenario", "");
    /**
     * Очередь сценариев (правки 8: реже открывать игру): {@code -Pscenario=domain,growth,travel} проходит
     * все за один запуск — после каждого выход в меню и новый мир под следующий.
     */
    private static final Deque<String> QUEUE = new ArrayDeque<>(SCENARIO.isEmpty() ? List.of() : List.of(SCENARIO.split(",")));
    /** Сценарий, который идёт сейчас. */
    private static String current = QUEUE.isEmpty() ? "" : QUEUE.peek().trim();

    /** Сценарии по имени. */
    private static final Map<String, Consumer<ScenarioRunner>> SCENARIOS = Map.ofEntries(
            Map.entry("dungeon", DungeonScenario::build),
            Map.entry("monarch", MonarchScenario::build),
            Map.entry("hack", HackScenario::build),
            Map.entry("army", ArmyScenario::build),
            Map.entry("growth", GrowthScenario::build),
            Map.entry("rift", RiftScenario::build),
            Map.entry("rooms", RoomsScenario::build),
            Map.entry("domain", DomainScenario::build),
            Map.entry("skills", SkillsScenario::build),
            Map.entry("castellan", CastellanScenario::build),
            Map.entry("boss", BossScenario::build),
            Map.entry("travel", TravelScenario::build),
            Map.entry("model", ModelScenario::build),
            Map.entry("mobs", MobsScenario::build),
            Map.entry("sword", SwordScenario::build),
            Map.entry("edits", EditsScenario::build),
            Map.entry("effects", EffectsScenario::build),
            Map.entry("visual", VisualScenario::build),
            Map.entry("exit", ExitScenario::build));

    private interface Step {
        /** @return true, когда шаг закончен */
        boolean tick(Minecraft mc, MinecraftServer server, int ticksInStep);
    }

    private record Entry(String name, Step step) {
    }

    private static ScenarioRunner instance;
    private static boolean titleSeen;
    private static boolean worldRequested;
    private static int worldTicks;

    private final Deque<Entry> steps = new ArrayDeque<>();
    private final List<String> report = new ArrayList<>();
    private int ticksInStep;
    private int failures;
    private File outDir;

    // ==================== СОБЫТИЯ ====================

    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) {
        if (!SCENARIO.isEmpty() && !titleSeen && event.getNewScreen() instanceof TitleScreen) titleSeen = true;
    }

    /** Запуск {@code tools/scenario.py -m}: окно свёрнуто с самого начала, фокус и мышь остаются у пользователя. */
    private static final boolean MINIMIZED = Boolean.getBoolean("moondark.minimized");
    private static final int WIDTH = 854, HEIGHT = 480;

    /**
     * Свёрнутому окну система сообщает размер 0 × 0, а рисовать и снимать нужно как обычно: размер
     * задаётся самой игре. Проверяется каждый такт — сценарий мог сменить масштаб или полный экран.
     */
    private static void keepSize(Minecraft mc) {
        if (!MINIMIZED) return;
        mc.options.pauseOnLostFocus = false;
        var window = mc.getWindow();
        if (window.getWidth() == WIDTH && window.getHeight() == HEIGHT && window.getScreenWidth() == WIDTH && window.getScreenHeight() == HEIGHT) return;
        try {
            for (var e : Map.of("width", WIDTH, "height", HEIGHT).entrySet()) {
                var field = window.getClass().getDeclaredField(e.getKey());
                field.setAccessible(true);
                field.setInt(window, e.getValue());
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Размер свёрнутого окна", e);
        }
        window.setWidth(WIDTH);
        window.setHeight(HEIGHT);
        mc.resizeDisplay();
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (SCENARIO.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        keepSize(mc);
        if (titleSeen && !worldRequested) {
            worldRequested = true;
            mc.options.pauseOnLostFocus = false;
            String name = "moondark_scenario_" + System.currentTimeMillis();
            mc.createWorldOpenFlows().createFreshLevel(name,
                    new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, new GameRules(),
                            WorldDataConfiguration.DEFAULT),
                    new WorldOptions(1L, false, false),
                    // Переходы между измерениями проверяются на обычном рельефе, остальное — на плоском мире
                    r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(
                                    "travel".equals(current) ? WorldPresets.NORMAL : WorldPresets.FLAT).value()
                            .createWorldDimensions(),
                    new TitleScreen());
            return;
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.level == null) return;
        if (worldTicks++ == 40) {
            instance = new ScenarioRunner();
            instance.outDir = new File(mc.gameDirectory, "scenario/" + current);
            instance.outDir.mkdirs();
            Consumer<ScenarioRunner> builder = SCENARIOS.get(current);
            if (builder == null) {
                instance.fail("сценарий", "нет сценария " + current);
            } else {
                builder.accept(instance);
            }
            instance.server("отчёт", p -> {
            });
        }
        if (instance != null) instance.tick(mc, server);
    }

    private void tick(Minecraft mc, MinecraftServer server) {
        Entry entry = steps.peek();
        if (entry == null) {
            finish(mc);
            return;
        }
        boolean done;
        try {
            done = entry.step().tick(mc, server, ticksInStep++);
        } catch (Exception e) {
            MoonDark.LOGGER.error("Сценарий: шаг «{}» упал", entry.name(), e);
            fail(entry.name(), "исключение " + e);
            done = true;
        }
        if (done) {
            steps.poll();
            ticksInStep = 0;
        }
    }

    private void finish(Minecraft mc) {
        if (outDir == null) return;
        report.add(0, (failures == 0 ? "ИТОГ: все проверки прошли" : "ИТОГ: провалено проверок: " + failures));
        try {
            Files.writeString(new File(outDir, "report.txt").toPath(), String.join("\n", report) + "\n",
                    StandardCharsets.UTF_8);
        } catch (Exception e) {
            MoonDark.LOGGER.error("Сценарий: не записать отчёт", e);
        }
        MoonDark.LOGGER.info("Сценарий {} завершён, провалов: {}", current, failures);
        outDir = null;
        QUEUE.poll();
        if (QUEUE.isEmpty()) {
            mc.stop();
            return;
        }
        // Следующий сценарий: выйти из мира в меню и создать новый мир
        current = QUEUE.peek().trim();
        instance = null;
        worldTicks = 0;
        worldRequested = false;
        titleSeen = false;
        if (mc.level != null) mc.level.disconnect();
        mc.disconnect(new net.minecraft.client.gui.screens.GenericMessageScreen(net.minecraft.network.chat.Component.literal("…")));
        mc.setScreen(new TitleScreen());
    }

    // ==================== API СЦЕНАРИЯ ====================

    /** Первый игрок на сервере (в одиночной игре — единственный). */
    static ServerPlayer player(MinecraftServer server) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        return players.isEmpty() ? null : players.get(0);
    }

    /** Выполнить на потоке сервера и дождаться результата. */
    static <T> T onServer(MinecraftServer server, Function<ServerPlayer, T> action) {
        CompletableFuture<T> future = server.submit(() -> action.apply(player(server)));
        return future.join();
    }

    void ok(String name, String detail) {
        report.add("OK    " + name + (detail.isEmpty() ? "" : " — " + detail));
    }

    void fail(String name, String detail) {
        failures++;
        report.add("FAIL  " + name + " — " + detail);
    }

    void note(String text) {
        report.add("      " + text);
    }

    /** Действие на сервере. */
    void server(String name, Consumer<ServerPlayer> action) {
        steps.add(new Entry(name, (mc, server, t) -> {
            onServer(server, p -> {
                action.accept(p);
                return null;
            });
            return true;
        }));
    }

    /** Действие на клиенте. */
    void client(String name, Consumer<Minecraft> action) {
        steps.add(new Entry(name, (mc, server, t) -> {
            action.accept(mc);
            return true;
        }));
    }

    /** Сколько тиков идёт текущий шаг. */
    int ticks() {
        return ticksInStep;
    }

    void waitTicks(int ticks) {
        steps.add(new Entry("пауза", (mc, server, t) -> t >= ticks));
    }

    /** Шаг, который выполняется каждый тик, пока не вернёт true (не дольше timeout). */
    void repeat(String name, int timeout, Function<ServerPlayer, Boolean> action) {
        steps.add(new Entry(name, (mc, server, t) -> {
            boolean done = onServer(server, action);
            if (!done && t >= timeout) {
                fail(name, "не закончилось за " + timeout + " тиков");
                return true;
            }
            return done;
        }));
    }

    /** Ждать условия на сервере. В отчёт попадает OK или FAIL с описанием состояния. */
    void expect(String name, int timeout, Predicate<ServerPlayer> condition, Function<ServerPlayer, String> state) {
        steps.add(new Entry(name, (mc, server, t) -> {
            boolean met = onServer(server, p -> p != null && condition.test(p));
            if (met) {
                ok(name, "за " + t + " тиков; " + onServer(server, state));
                return true;
            }
            if (t >= timeout) {
                fail(name, onServer(server, p -> p == null ? "игрока нет" : state.apply(p)));
                return true;
            }
            return false;
        }));
    }

    private int restoredAt = -1;

    /** Снимок экрана в папку сценария. */
    void shot(String name) {
        steps.add(new Entry("снимок " + name, (mc, server, t) -> {
            // Свёрнутое окно даёт снимок 1 × 1: развернуть и дать кадрам прорисоваться
            long window = mc.getWindow().getWindow();
            if (!MINIMIZED && org.lwjgl.glfw.GLFW.glfwGetWindowAttrib(window, org.lwjgl.glfw.GLFW.GLFW_ICONIFIED) != 0) {
                org.lwjgl.glfw.GLFW.glfwRestoreWindow(window);
                restoredAt = t;
                return false;
            }
            if (t < 2 || t - restoredAt < 20 && restoredAt >= 0) return false;
            restoredAt = -1;
            Screenshot.grab(mc.gameDirectory, "../scenario/" + current + "/" + name + ".png",
                    mc.getMainRenderTarget(), msg -> {
                    });
            return true;
        }));
    }
}
