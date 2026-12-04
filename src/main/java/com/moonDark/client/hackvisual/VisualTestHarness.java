package com.moonDark.client.hackvisual;

import com.moonDark.MoonDark;
import com.moonDark.hackvisual.ShadowMark;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.function.Consumer;

/**
 * ЭКСПЕРИМЕНТ (этап 3а): автоматическая съёмка взломанных мобов для сравнения вариантов.
 * <p>
 * Включается только свойством {@code -Dmoondark.visualTest=true} (задача {@code runVisualTest}).
 * Создаёт плоский мир, строит фотостудию, по очереди ставит мобов и снимает
 * «оригинал» и «взломанный» вид, затем замеряет время кадра на 400 мобах
 * без метки и с меткой. Результат — {@code run-visualtest/screenshots/hackvisual/<вариант>/}.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public final class VisualTestHarness {

    /** showcase — подборка мобов и замер; compat — все мобы тестовых модов по очереди. */
    public static final String MODE = System.getProperty("moondark.visualTest", "");
    public static final boolean ENABLED = !MODE.isEmpty() && !MODE.equals("false");
    /** Пространства имён модов, мобов которых обходит режим compat. */
    private static final List<String> COMPAT_MODS = List.of("mowziesmobs", "twilightforest");

    private static final int FLOOR_Y = -60;
    private static final int PERF_FRAMES = 400;

    /** Моб для съёмки: id типа, рост (для камеры) и настройка снаряжения. */
    private record Case(String name, String entityId, float height, boolean finalizeSpawn, Consumer<Mob> setup) {
    }

    private static final List<Case> CASES = List.of(
            new Case("zombie", "minecraft:zombie", 1.95F, false, m -> ((Zombie) m).setBaby(false)),
            new Case("skeleton", "minecraft:skeleton", 1.99F, false,
                    m -> m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW))),
            new Case("witch", "minecraft:witch", 1.95F, false, m -> {
            }),
            new Case("armored_zombie", "minecraft:zombie", 1.95F, false, m -> {
                ((Zombie) m).setBaby(false);
                m.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                m.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                m.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.GOLDEN_LEGGINGS));
                m.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.CHAINMAIL_BOOTS));
                m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            }),
            new Case("creeper", "minecraft:creeper", 1.7F, false, m -> {
            }),
            new Case("piglin", "minecraft:piglin", 1.95F, false,
                    m -> m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_SWORD))),
            // Мобы сторонних модов (подключены только для этого эксперимента, см. build.gradle)
            new Case("guardvillagers_guard", "guardvillagers:guard", 1.95F, true, m -> {
            }),
            new Case("mowziesmobs_umvuthana", "mowziesmobs:umvuthana", 1.9F, false, m -> {
            }),
            new Case("mowziesmobs_wroughtnaut", "mowziesmobs:ferrous_wroughtnaut", 3.4F, false, m -> {
            })
    );

    /** Шаг сценария: вызывается каждый тик, пока не вернёт true. */
    private interface Step {
        boolean run(Minecraft mc, MinecraftServer server);
    }

    private static final Deque<Object[]> script = new ArrayDeque<>();
    private static boolean titleSeen;
    private static boolean worldRequested;
    private static int wait;
    private static int worldTicks;
    private static File outDir;
    private static final List<String> report = new ArrayList<>();

    // Замер кадров
    private static boolean measuring;
    private static long lastFrameNanos;
    private static final List<Long> frameTimes = new ArrayList<>();

    private VisualTestHarness() {
    }

    // ==================== СОБЫТИЯ ====================

    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) {
        if (ENABLED && !titleSeen && event.getNewScreen() instanceof TitleScreen) {
            titleSeen = true;
        }
    }

    @SubscribeEvent
    public static void onRenderFrame(RenderFrameEvent.Post event) {
        if (!measuring) return;
        long now = System.nanoTime();
        if (lastFrameNanos != 0) frameTimes.add(now - lastFrameNanos);
        lastFrameNanos = now;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!ENABLED) return;
        Minecraft mc = Minecraft.getInstance();
        if (titleSeen && !worldRequested) {
            worldRequested = true;
            createWorld(mc);
            return;
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.player == null || mc.level == null || server == null) return;
        if (worldTicks++ == 40) buildScript(mc);
        if (worldTicks < 40) return;

        if (wait > 0) {
            wait--;
            return;
        }
        Object[] next = script.peek();
        if (next == null) return;
        try {
            if (((Step) next[1]).run(mc, server)) {
                script.poll();
                Object[] following = script.peek();
                if (following != null) wait = (int) following[0];
            }
        } catch (Exception e) {
            MoonDark.LOGGER.error("Съёмка: шаг упал", e);
            report.add("error=" + e);
            script.poll();
        }
    }

    // ==================== СЦЕНАРИЙ ====================

    private static void step(int waitBefore, Step step) {
        script.add(new Object[]{waitBefore, step});
    }

    private static void once(int waitBefore, java.util.function.BiConsumer<Minecraft, MinecraftServer> action) {
        step(waitBefore, (mc, server) -> {
            action.accept(mc, server);
            return true;
        });
    }

    private static void createWorld(Minecraft mc) {
        mc.options.pauseOnLostFocus = false;
        mc.options.hideGui = true;
        mc.options.bobView().set(false);
        mc.options.enableVsync().set(false);
        mc.options.framerateLimit().set(260);
        mc.options.fov().set(30);
        String name = "moondark_visualtest_" + System.currentTimeMillis();
        LevelSettings settings = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.NORMAL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(1L, false, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }

    private static void buildScript(Minecraft mc) {
        String variant = HackVisuals.active().id();
        outDir = new File(mc.gameDirectory, "screenshots/hackvisual/" + variant);
        outDir.mkdirs();
        report.add("variant=" + variant);
        report.add("gpu=" + com.mojang.blaze3d.platform.GlUtil.getRenderer());
        report.add("window=" + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight());

        once(0, (m, s) -> commands(s,
                "gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false",
                "time set 18000", "weather clear",
                "fill -12 -61 -8 12 -61 18 minecraft:smooth_stone",
                "fill -10 -60 -5 10 -47 -5 minecraft:light_gray_concrete",
                "fill -12 -60 -4 12 -50 17 minecraft:light[level=15] replace air",
                "kill @e[type=!player]",
                "gamemode spectator @a"));

        if (MODE.equals("compat")) {
            buildCompat(variant);
            return;
        }

        for (Case c : CASES) {
            Optional<EntityType<?>> type = EntityType.byString(c.entityId());
            if (type.isEmpty()) {
                report.add("case." + c.name() + "=skipped (нет мода)");
                continue;
            }
            // Узкий угол обзора (30°): почти без перспективы, моб занимает ~2/3 кадра по высоте
            double distance = Math.max(3.5, 2.9 * c.height());
            double eyeY = FLOOR_Y + c.height() * 0.5;
            once(10, (m, s) -> commands(s, String.format(Locale.ROOT, "tp @a 0.5 %.2f %.2f 180 0",
                    eyeY - 1.62, 0.5 + distance)));
            once(5, (m, s) -> s.execute(() -> spawnCase(s.overworld(), c, type.get())));
            step(40, (m, s) -> shot(m, c.name() + "_original"));
            once(0, (m, s) -> s.execute(() -> markAll(s.overworld(), "mdvt", true)));
            step(30, (m, s) -> shot(m, c.name() + "_" + variant));
            once(5, (m, s) -> s.execute(() -> discardTagged(s.overworld())));
        }

        // F3+T: перезагрузка ресурсов пересоздаёт теневые текстуры
        Case reloadCase = CASES.get(0);
        EntityType<?> reloadType = EntityType.byString(reloadCase.entityId()).orElseThrow();
        once(10, (m, s) -> m.reloadResourcePacks());
        step(20, (m, s) -> m.getOverlay() == null);
        once(10, (m, s) -> commands(s, String.format(Locale.ROOT, "tp @a 0.5 %.2f %.2f 180 0",
                FLOOR_Y + reloadCase.height() * 0.5 - 1.62, 0.5 + Math.max(3.5, 2.9 * reloadCase.height()))));
        once(5, (m, s) -> s.execute(() -> spawnCase(s.overworld(), reloadCase, reloadType)));
        once(5, (m, s) -> s.execute(() -> markAll(s.overworld(), "mdvt", true)));
        step(40, (m, s) -> shot(m, reloadCase.name() + "_after_reload"));
        once(5, (m, s) -> s.execute(() -> discardTagged(s.overworld())));

        // Производительность: 400 зомби без метки и с меткой
        once(10, (m, s) -> commands(s, "tp @a 0.5 -48 48 180 15"));
        once(5, (m, s) -> s.execute(() -> spawnCrowd(s.overworld())));
        step(60, (m, s) -> measure("perf.unmarked"));
        once(0, (m, s) -> s.execute(() -> markAll(s.overworld(), "mdvt", true)));
        step(60, (m, s) -> measure("perf.marked"));
        once(0, (m, s) -> s.execute(() -> discardTagged(s.overworld())));
        once(20, (m, s) -> writeReport());
        once(40, (m, s) -> m.stop());
    }

    /**
     * Обход всех мобов тестовых модов: моб ставится, снимается, помечается той же командой
     * {@code /md shadowmark}, что использует игрок, и снимается ещё раз. Если игра упадёт,
     * в отчёте будет последний начатый моб.
     */
    private static void buildCompat(String variant) {
        for (String mod : COMPAT_MODS) {
            List<EntityType<?>> types = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.stream()
                    .filter(t -> net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(t).getNamespace().equals(mod))
                    .filter(t -> t.getCategory() != net.minecraft.world.entity.MobCategory.MISC)
                    .toList();
            for (EntityType<?> type : types) {
                String id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
                String name = "compat/" + id.replace(':', '_');
                float height = Math.min(12F, Math.max(0.8F, type.getDimensions().height()));
                double distance = Math.max(3.5, 2.9 * height);
                double eyeY = FLOOR_Y + height * 0.5;
                once(5, (m, s) -> {
                    report.add("compat.start=" + id);
                    flushReport();
                    commands(s, String.format(Locale.ROOT, "tp @a 0.5 %.2f %.2f 180 0", eyeY - 1.62, 0.5 + distance));
                });
                once(5, (m, s) -> s.execute(() -> spawnCase(s.overworld(),
                        new Case(id, id, height, false, mob -> {
                        }), type)));
                step(25, (m, s) -> shot(m, name + "_original"));
                once(0, (m, s) -> commands(s, "md shadowmark @e[tag=mdvt] true"));
                step(25, (m, s) -> shot(m, name + "_" + variant));
                once(0, (m, s) -> {
                    report.add("compat.ok=" + id);
                    s.execute(() -> discardTagged(s.overworld()));
                });
            }
        }
        once(20, (m, s) -> writeReport());
        once(40, (m, s) -> m.stop());
    }

    /** Записать отчёт сразу: при вылете в нём останется последний шаг. */
    private static void flushReport() {
        try {
            new File(outDir, "compat").mkdirs();
            Files.writeString(new File(outDir, "report.txt").toPath(), String.join(System.lineSeparator(), report)
                            + System.lineSeparator(),
                    StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    // ==================== ДЕЙСТВИЯ ====================

    private static void commands(MinecraftServer server, String... commands) {
        server.execute(() -> {
            for (String cmd : commands) {
                server.getCommands().performPrefixedCommand(
                        server.createCommandSourceStack().withSuppressedOutput().withPermission(4), cmd);
            }
        });
    }

    private static void spawnCase(ServerLevel level, Case c, EntityType<?> type) {
        Entity entity = type.create(level);
        if (!(entity instanceof Mob mob)) {
            report.add("case." + c.name() + "=not a mob");
            return;
        }
        float yaw = 25;
        mob.moveTo(0.5, FLOOR_Y, 0.5, yaw, 0);
        if (c.finalizeSpawn()) {
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(0, FLOOR_Y, 0)),
                    MobSpawnType.COMMAND, null);
        }
        c.setup().accept(mob);
        prepare(mob, yaw);
        level.addFreshEntity(mob);
    }

    private static void spawnCrowd(ServerLevel level) {
        for (int x = -10; x <= 9; x++) {
            for (int z = -4; z <= 15; z++) {
                Zombie zombie = EntityType.ZOMBIE.create(level);
                if (zombie == null) continue;
                zombie.setBaby(false);
                zombie.moveTo(x + 0.5, FLOOR_Y, z + 0.5, 0, 0);
                prepare(zombie, 0);
                level.addFreshEntity(zombie);
            }
        }
    }

    private static void prepare(Mob mob, float yaw) {
        mob.setNoAi(true);
        mob.setSilent(true);
        mob.setPersistenceRequired();
        mob.setYRot(yaw);
        mob.setYBodyRot(yaw);
        mob.setYHeadRot(yaw);
        mob.addTag("mdvt");
    }

    /** Убрать мобов съёмки без лута (команда kill оставила бы выпавшие вещи в кадре). */
    private static void discardTagged(ServerLevel level) {
        List<Entity> toRemove = new ArrayList<>();
        for (Entity e : level.getAllEntities()) {
            if (e.getTags().contains("mdvt")) toRemove.add(e);
        }
        toRemove.forEach(Entity::discard);
    }

    private static void markAll(ServerLevel level, String tag, boolean marked) {
        for (Entity e : level.getAllEntities()) {
            if (e.getTags().contains(tag)) ShadowMark.set(e, marked);
        }
    }

    private static boolean shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "hackvisual/" + HackVisuals.active().id() + "/" + name + ".png",
                mc.getMainRenderTarget(), msg -> {
                });
        report.add("shot=" + name);
        return true;
    }

    private static boolean measure(String label) {
        if (!measuring) {
            frameTimes.clear();
            lastFrameNanos = 0;
            measuring = true;
            return false;
        }
        if (frameTimes.size() < PERF_FRAMES) return false;
        measuring = false;
        List<Long> sorted = new ArrayList<>(frameTimes);
        Collections.sort(sorted);
        double avg = sorted.stream().mapToLong(Long::longValue).average().orElse(0) / 1e6;
        double p95 = sorted.get((int) (sorted.size() * 0.95)) / 1e6;
        report.add(String.format(Locale.ROOT, "%s.avg_ms=%.3f", label, avg));
        report.add(String.format(Locale.ROOT, "%s.p95_ms=%.3f", label, p95));
        report.add(String.format(Locale.ROOT, "%s.fps=%.1f", label, 1000.0 / avg));
        return true;
    }

    private static void writeReport() {
        String stats = HackVisuals.active() instanceof HackVisualStats s ? s.stats() : "";
        if (!stats.isEmpty()) report.add(stats);
        try {
            Files.writeString(new File(outDir, "report.txt").toPath(), String.join("\n", report) + "\n",
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            MoonDark.LOGGER.error("Съёмка: не удалось записать отчёт", e);
        }
        MoonDark.LOGGER.info("Съёмка завершена: {}", outDir);
    }

    /** Вариант может добавить в отчёт свою статистику (время обработки текстур и т.п.). */
    public interface HackVisualStats {
        String stats();
    }
}
