package com.moonDark.dungeon.trial;

import com.moonDark.config.MoonDarkConfig;
import com.moonDark.dungeon.DungeonManager;
import com.moonDark.dungeon.DungeonTrial;
import com.moonDark.dungeon.hall.HallLayout;
import com.moonDark.dungeon.hall.HallMarkers;
import com.moonDark.entity.ModEntities;
import com.moonDark.entity.phantom.TrialPhantomEntity;
import com.moonDark.network.TrialPressurePacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.*;

/**
 * Испытание 2 «Тень» (геймкарта, раздел 5): быстрые решения.
 * <ul>
 *     <li>Тень идёт <b>по записанному следу</b> игрока с задержкой и не ищет путь сама.
 *     Она чуть быстрее бегущего игрока, поэтому остановка опасна. Касание — смерть.</li>
 *     <li>На обучающем участке (до маркера {@code training_end}) тень медленнее.</li>
 *     <li>Три рунных маяка: постоять рядом ~2 с. Активация отбрасывает тень назад по следу,
 *     но после неё тень быстрее. Все три руны открывают дверь к выходу.</li>
 *     <li>Двери {@code timed_door:N} закрываются через N тиков.</li>
 *     <li>Близость тени передают сердцебиение и виньетка.</li>
 * </ul>
 * Форма зала — в {@link HallLayout}; здесь только правила.
 */
public final class ShadowTrial {

    private static final ShadowTrial INSTANCE = new ShadowTrial();

    /** Максимальная скорость игрока бегом, блоков за тик (≈ 5,6 блока/с). */
    public static final double PLAYER_SPRINT_PER_TICK = 0.28;
    /** Касание: расстояние по горизонтали и по высоте. */
    private static final double TOUCH_RADIUS = 0.7;
    private static final double TOUCH_HEIGHT = 1.5;
    /** На каком отставании по следу виньетка и сердце начинают нарастать, блоки. */
    private static final double PRESSURE_RANGE = 18.0;
    private static final double EXIT_RADIUS = 1.5;
    private static final int PRESSURE_SYNC_INTERVAL = 4;

    private final Map<UUID, Run> runs = new HashMap<>();

    private ShadowTrial() {
    }

    public static ShadowTrial getInstance() {
        return INSTANCE;
    }

    /** Состояние одного прохождения. */
    static final class Run {
        final HallLayout hall;
        final ResourceKey<Level> dimension;
        final MovementRecording trail = new MovementRecording();
        final List<BlockPos> runes;
        final boolean[] runeActive;
        final int[] runeHold;
        int ticks;
        boolean training = true;
        double shadowDistance;
        double speedBonus;
        int shadowId = -1;
        int heartbeatCooldown;
        float lastPressure = -1;
        boolean exitOpen;
        final Set<String> closedTimedDoors = new HashSet<>();

        Run(HallLayout hall, ResourceKey<Level> dimension) {
            this.hall = hall;
            this.dimension = dimension;
            this.runes = hall.markers(HallMarkers.RUNE);
            this.runeActive = new boolean[runes.size()];
            this.runeHold = new int[runes.size()];
        }

        int activeRunes() {
            int n = 0;
            for (boolean a : runeActive) if (a) n++;
            return n;
        }
    }

    // ==================== ЖИЗНЕННЫЙ ЦИКЛ ====================

    public void start(ServerPlayer player, HallLayout hall) {
        stop(player);
        Run run = new Run(hall, player.level().dimension());
        runs.put(player.getUUID(), run);
        // Зал без обучающего участка — тень сразу на полной скорости
        run.training = !hall.markers(HallMarkers.TRAINING_END).isEmpty();
        player.sendSystemMessage(Component.translatable("message.moon_dark.shadow.start", run.runes.size()));
    }

    public boolean isRunning(ServerPlayer player) {
        return runs.containsKey(player.getUUID());
    }

    /** Остановить испытание (смерть, выход, конец): убрать тень, погасить виньетку. */
    public void stop(ServerPlayer player) {
        Run run = runs.remove(player.getUUID());
        if (run == null) return;
        ServerLevel level = player.server.getLevel(run.dimension);
        if (level != null && run.shadowId >= 0) {
            Entity shadow = level.getEntity(run.shadowId);
            if (shadow != null) shadow.discard();
        }
        PacketDistributor.sendToPlayer(player, new TrialPressurePacket(0));
    }

    // ==================== ТИК ====================

    public void tick(ServerPlayer player) {
        Run run = runs.get(player.getUUID());
        if (run == null) return;
        ServerLevel level = player.server.getLevel(run.dimension);
        if (level == null || player.level() != level) return;

        run.ticks++;
        run.trail.add(player.position(), player.getYRot());

        if (run.training && run.hall.standsOnAny(HallMarkers.TRAINING_END, player.getX(), player.getY(), player.getZ())) {
            run.training = false;
            player.sendSystemMessage(Component.translatable("message.moon_dark.shadow.training_over"));
        }

        tickTimedDoors(level, run);
        tickRunes(player, level, run);
        if (!runs.containsKey(player.getUUID())) return;

        if (tickShadow(player, level, run)) return; // игрок погиб

        if (run.exitOpen) {
            for (BlockPos exit : run.hall.markers(HallMarkers.EXIT)) {
                if (horizontalDistance(player.position(), exit) <= EXIT_RADIUS && Math.abs(player.getY() - exit.getY()) < 2) {
                    stop(player);
                    DungeonManager.getInstance().onTrialCompleted(player, DungeonTrial.SHADOW);
                    return;
                }
            }
        }
    }

    private void tickTimedDoors(ServerLevel level, Run run) {
        for (String kind : run.hall.markers().keySet()) {
            if (!kind.startsWith(HallMarkers.TIMED_DOOR) || run.closedTimedDoors.contains(kind)) continue;
            int closeAt;
            try {
                closeAt = Integer.parseInt(HallMarkers.linkId(kind));
            } catch (NumberFormatException e) {
                continue;
            }
            if (run.ticks == closeAt - 60) {
                for (BlockPos p : run.hall.markers(kind)) {
                    level.sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX() + 0.5, p.getY() + 1, p.getZ() + 0.5,
                            12, 0.3, 0.8, 0.3, 0.02);
                }
            }
            if (run.ticks >= closeAt) {
                run.closedTimedDoors.add(kind);
                run.hall.setDoor(level, kind, false);
                BlockPos first = run.hall.markers(kind).get(0);
                level.playSound(null, first, SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 1.0F, 0.6F);
            }
        }
    }

    private void tickRunes(ServerPlayer player, ServerLevel level, Run run) {
        double radius = MoonDarkConfig.SHADOW_RUNE_RADIUS.get();
        int need = MoonDarkConfig.SHADOW_RUNE_TICKS.get();
        for (int i = 0; i < run.runes.size(); i++) {
            if (run.runeActive[i]) continue;
            BlockPos rune = run.runes.get(i);
            boolean near = horizontalDistance(player.position(), rune) <= radius
                    && Math.abs(player.getY() - rune.getY()) < 2.5;
            if (!near) {
                run.runeHold[i] = 0;
                continue;
            }
            int hold = ++run.runeHold[i];
            player.displayClientMessage(Component.translatable("message.moon_dark.shadow.rune_progress",
                    progressBar(hold, need)), true);
            if (hold % 5 == 0) {
                level.sendParticles(ParticleTypes.ENCHANT, rune.getX() + 0.5, rune.getY() + 1.2, rune.getZ() + 0.5,
                        8, 0.4, 0.4, 0.4, 0.6);
            }
            if (hold >= need) activateRune(player, level, run, i);
        }
    }

    private void activateRune(ServerPlayer player, ServerLevel level, Run run, int index) {
        run.runeActive[index] = true;
        BlockPos rune = run.runes.get(index);
        run.hall.style().setRune(level, rune, true);
        run.shadowDistance = Math.max(0, run.shadowDistance - MoonDarkConfig.SHADOW_PUSHBACK.get());
        run.speedBonus += MoonDarkConfig.SHADOW_SPEEDUP.get();
        level.playSound(null, rune, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 1.0F, 0.8F);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, rune.getX() + 0.5, rune.getY() + 1, rune.getZ() + 0.5,
                40, 0.6, 1.0, 0.6, 0.05);

        int active = run.activeRunes();
        player.sendSystemMessage(Component.translatable("message.moon_dark.shadow.rune_activated",
                active, run.runes.size()));
        if (active == run.runes.size()) {
            run.exitOpen = true;
            run.hall.setDoor(level, HallMarkers.EXIT_DOOR, true);
            player.sendSystemMessage(Component.translatable("message.moon_dark.shadow.exit_open"));
            level.playSound(null, player.blockPosition(), SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.BLOCKS, 1.0F, 0.7F);
        }
    }

    /** @return true, если тень коснулась игрока */
    private boolean tickShadow(ServerPlayer player, ServerLevel level, Run run) {
        int delay = MoonDarkConfig.SHADOW_DELAY_TICKS.get();
        if (run.ticks < delay) {
            sendPressure(player, run, 0);
            return false;
        }
        TrialPhantomEntity shadow = shadowEntity(level, run);
        if (shadow == null) return false;

        double factor = run.training
                ? MoonDarkConfig.SHADOW_TRAINING_SPEED.get()
                : MoonDarkConfig.SHADOW_SPEED.get() + run.speedBonus;
        run.shadowDistance = Math.min(run.trail.length(), run.shadowDistance + factor * PLAYER_SPRINT_PER_TICK);

        Vec3 pos = run.trail.positionAtDistance(run.shadowDistance);
        shadow.follow(pos, run.trail.yawAtDistance(run.shadowDistance));
        if (run.ticks % 3 == 0) {
            level.sendParticles(ParticleTypes.SQUID_INK, pos.x, pos.y + 1.0, pos.z, 2, 0.2, 0.5, 0.2, 0.0);
        }

        double gap = run.trail.length() - run.shadowDistance;
        float pressure = (float) Mth.clamp(1.0 - gap / PRESSURE_RANGE, 0, 1);
        sendPressure(player, run, pressure);
        heartbeat(player, run, pressure);

        Vec3 p = player.position();
        double dx = p.x - pos.x;
        double dz = p.z - pos.z;
        if (dx * dx + dz * dz <= TOUCH_RADIUS * TOUCH_RADIUS && Math.abs(p.y - pos.y) <= TOUCH_HEIGHT) {
            player.sendSystemMessage(Component.translatable("message.moon_dark.shadow.caught"));
            stop(player);
            player.hurt(player.damageSources().magic(), Float.MAX_VALUE);
            return true;
        }
        return false;
    }

    private TrialPhantomEntity shadowEntity(ServerLevel level, Run run) {
        if (run.shadowId >= 0 && level.getEntity(run.shadowId) instanceof TrialPhantomEntity existing && existing.isAlive()) {
            return existing;
        }
        TrialPhantomEntity shadow = ModEntities.TRIAL_SHADOW.get().create(level);
        if (shadow == null) return null;
        Vec3 start = run.trail.position(0);
        shadow.follow(start, run.trail.yaw(0));
        level.addFreshEntity(shadow);
        level.playSound(null, BlockPos.containing(start), SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, 0.7F, 1.4F);
        run.shadowId = shadow.getId();
        return shadow;
    }

    private void sendPressure(ServerPlayer player, Run run, float pressure) {
        if (run.ticks % PRESSURE_SYNC_INTERVAL != 0 && Math.abs(pressure - run.lastPressure) < 0.25F) return;
        if (Math.abs(pressure - run.lastPressure) < 0.01F) return;
        run.lastPressure = pressure;
        PacketDistributor.sendToPlayer(player, new TrialPressurePacket(pressure));
    }

    /** Сердцебиение: чем ближе тень, тем чаще и громче. */
    private void heartbeat(ServerPlayer player, Run run, float pressure) {
        if (pressure < 0.15F) return;
        if (--run.heartbeatCooldown > 0) return;
        run.heartbeatCooldown = (int) Mth.lerp(pressure, 30, 7);
        player.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 0.4F + 0.8F * pressure, 1.0F);
    }

    // ==================== ПОМОЩНИКИ ====================

    static double horizontalDistance(Vec3 pos, BlockPos cell) {
        double dx = pos.x - (cell.getX() + 0.5);
        double dz = pos.z - (cell.getZ() + 0.5);
        return Math.sqrt(dx * dx + dz * dz);
    }

    static String progressBar(int current, int max) {
        int bars = 10;
        int filled = Math.min(bars, current * bars / Math.max(1, max));
        return "§d" + "█".repeat(filled) + "§8" + "░".repeat(bars - filled);
    }
}
