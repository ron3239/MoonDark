package com.moonDark.dungeon.trial;

import com.moonDark.config.MoonDarkConfig;
import com.moonDark.dungeon.DungeonManager;
import com.moonDark.dungeon.DungeonTrial;
import com.moonDark.dungeon.hall.HallLayout;
import com.moonDark.dungeon.hall.HallMarkers;
import com.moonDark.dungeon.hall.HallStyle;
import com.moonDark.entity.ModEntities;
import com.moonDark.entity.phantom.TrialPhantomEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Испытание 3 «Эхо» (геймкарта, раздел 5): командование и жертва.
 * <ul>
 *     <li><b>Запись:</b> игрок встаёт на круг записи и проходит маршрут (до 15 с, Shift — закончить).
 *     Затем он возвращается на круг, а его эхо повторяет записанное.</li>
 *     <li><b>Плиты:</b> пока на плите {@code plate:x} стоит игрок или эхо, открыта дверь {@code door:x};
 *     пока на заслонке {@code jam:x} кто-то стоит, ловушка {@code trap:x} выключена.</li>
 *     <li><b>Ловушки</b> периодически становятся смертельными; эхо, зашедшее в работающую ловушку, гибнет.</li>
 *     <li><b>Жертва:</b> Shift рядом с эхо, стоящим на плите, — эхо остаётся на плите навсегда и гибнет;
 *     плита зажата до конца испытания, а эхо больше не вернуть (одновременно их меньше на одно).
 *     Дверь у плиты жертвы {@code sacrifice:x} открывает только жертва.</li>
 *     <li><b>Финальный выбор:</b> алтарь {@code torch_gate:x} гасит факел и открывает короткий путь;
 *     длинный путь проходит через ловушки без потери факела.</li>
 * </ul>
 */
public final class EchoTrial {

    private static final EchoTrial INSTANCE = new EchoTrial();

    /** Минимальная длина записи, после которой Shift её заканчивает, тики. */
    private static final int MIN_RECORD_TICKS = 10;
    private static final double SACRIFICE_REACH = 3.0;
    private static final double EXIT_RADIUS = 1.5;
    /** За сколько тиков до срабатывания ловушка предупреждает. */
    private static final int TRAP_WARNING_TICKS = 12;

    private final Map<UUID, Run> runs = new HashMap<>();

    private EchoTrial() {
    }

    public static EchoTrial getInstance() {
        return INSTANCE;
    }

    /** Одно эхо: запись, позиция воспроизведения и сколько ему осталось стоять. */
    static final class Echo {
        final MovementRecording recording;
        final int entityId;
        int tick;
        int holdLeft;

        Echo(MovementRecording recording, int entityId, int holdTicks) {
            this.recording = recording;
            this.entityId = entityId;
            this.holdLeft = holdTicks;
        }

        boolean replaying() {
            return tick < recording.size();
        }
    }

    static final class Run {
        final HallLayout hall;
        final ResourceKey<Level> dimension;
        int ticks;

        // Запись
        MovementRecording recording;
        Vec3 recordStart;
        float recordYaw;
        boolean wasOnRecordCircle = true;

        final List<Echo> echoes = new ArrayList<>();
        int sacrificed;
        /** id связей, зажатых навсегда (жертва, алтарь факела). */
        final Set<String> permanent = new HashSet<>();
        /** Текущее состояние нажатий, чтобы менять блоки только при изменении. */
        final Map<String, Boolean> pressed = new HashMap<>();
        final Map<String, Boolean> doorOpen = new HashMap<>();

        int sacrificeTicks;
        int gateTicks;

        Run(HallLayout hall, ResourceKey<Level> dimension) {
            this.hall = hall;
            this.dimension = dimension;
        }

        boolean recording() {
            return recording != null;
        }
    }

    // ==================== ЖИЗНЕННЫЙ ЦИКЛ ====================

    public void start(ServerPlayer player, HallLayout hall) {
        stop(player);
        runs.put(player.getUUID(), new Run(hall, player.level().dimension()));
        player.sendSystemMessage(Component.translatable("message.moon_dark.echo.start",
                MoonDarkConfig.ECHO_RECORD_TICKS.get() / 20));
    }

    /** Для HUD: сколько эхо идёт, сколько можно, полоса — остаток записи, жертва или алтарь факела. */
    public int[] hud(ServerPlayer player) {
        Run run = runs.get(player.getUUID());
        if (run == null) return new int[3];
        int bar;
        if (run.recording()) {
            int max = MoonDarkConfig.ECHO_RECORD_TICKS.get();
            bar = 100 * (max - run.recording.size()) / Math.max(1, max);
        } else {
            bar = Math.max(100 * run.sacrificeTicks / Math.max(1, MoonDarkConfig.ECHO_SACRIFICE_TICKS.get()),
                    100 * run.gateTicks / Math.max(1, MoonDarkConfig.ECHO_TORCH_GATE_TICKS.get()));
        }
        return new int[]{run.echoes.size(), capacity(run), Math.max(0, Math.min(100, bar))};
    }

    public boolean isRunning(ServerPlayer player) {
        return runs.containsKey(player.getUUID());
    }

    /** Состояние прохождения одной строкой (для проверок и отладки). */
    public String debugState(ServerPlayer player) {
        Run run = runs.get(player.getUUID());
        if (run == null) return "не идёт";
        return "тик=" + run.ticks + " запись=" + (run.recording() ? run.recording.size() : -1)
                + " эхо=" + run.echoes.size() + "/" + capacity(run) + " жертв=" + run.sacrificed
                + " навсегда=" + run.permanent + " двери=" + run.doorOpen;
    }

    public void stop(ServerPlayer player) {
        Run run = runs.remove(player.getUUID());
        if (run == null) return;
        ServerLevel level = player.server.getLevel(run.dimension);
        if (level == null) return;
        for (Echo echo : run.echoes) {
            Entity e = level.getEntity(echo.entityId);
            if (e != null) e.discard();
        }
        run.echoes.clear();
    }

    /** Сколько эхо может существовать одновременно сейчас. */
    static int capacity(Run run) {
        return Math.max(0, MoonDarkConfig.ECHO_MAX.get() - run.sacrificed);
    }

    // ==================== ТИК ====================

    public void tick(ServerPlayer player) {
        Run run = runs.get(player.getUUID());
        if (run == null) return;
        ServerLevel level = player.server.getLevel(run.dimension);
        if (level == null || player.level() != level) return;
        run.ticks++;

        tickRecording(player, level, run);
        tickEchoes(level, run);
        updateLinks(player, level, run);
        if (tickTraps(player, level, run)) return; // игрок погиб
        tickSacrifice(player, level, run);
        tickTorchGate(player, level, run);

        for (BlockPos exit : run.hall.markers(HallMarkers.EXIT)) {
            if (ShadowTrial.horizontalDistance(player.position(), exit) <= EXIT_RADIUS
                    && Math.abs(player.getY() - exit.getY()) < 2) {
                stop(player);
                DungeonManager.getInstance().onTrialCompleted(player, DungeonTrial.ECHO);
                return;
            }
        }
    }

    // ---------- Запись ----------

    private void tickRecording(ServerPlayer player, ServerLevel level, Run run) {
        if (run.recording()) {
            run.recording.add(player.position(), player.getYRot());
            int ticks = run.recording.size();
            int max = MoonDarkConfig.ECHO_RECORD_TICKS.get();
            player.displayClientMessage(Component.translatable("message.moon_dark.echo.recording",
                    (max - ticks + 19) / 20), true);
            if (ticks % 4 == 0) {
                level.sendParticles(ParticleTypes.END_ROD, run.recordStart.x, run.recordStart.y + 0.1, run.recordStart.z,
                        3, 0.5, 0.0, 0.5, 0.0);
            }
            if (ticks >= max || (player.isShiftKeyDown() && ticks >= MIN_RECORD_TICKS)) {
                finishRecording(player, level, run);
            }
            return;
        }

        boolean onCircle = run.hall.standsOnAny(HallMarkers.RECORD, player.getX(), player.getY(), player.getZ());
        if (onCircle && !run.wasOnRecordCircle) {
            if (capacity(run) <= 0) {
                player.displayClientMessage(Component.translatable("message.moon_dark.echo.no_echoes"), true);
            } else {
                run.recording = new MovementRecording();
                run.recordStart = player.position();
                run.recordYaw = player.getYRot();
                level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 0.6F);
                player.sendSystemMessage(Component.translatable("message.moon_dark.echo.record_start"));
            }
        }
        run.wasOnRecordCircle = onCircle;
    }

    private void finishRecording(ServerPlayer player, ServerLevel level, Run run) {
        MovementRecording recording = run.recording;
        run.recording = null;

        // Игрок возвращается к началу записи, а эхо идёт его маршрутом
        player.teleportTo(level, run.recordStart.x, run.recordStart.y, run.recordStart.z, run.recordYaw, player.getXRot());
        run.wasOnRecordCircle = true;

        while (run.echoes.size() >= capacity(run) && !run.echoes.isEmpty()) {
            removeEcho(level, run, run.echoes.get(0), false);
        }
        TrialPhantomEntity entity = ModEntities.TRIAL_ECHO.get().create(level);
        if (entity == null) return;
        entity.follow(recording.position(0), recording.yaw(0));
        level.addFreshEntity(entity);
        run.echoes.add(new Echo(recording, entity.getId(), MoonDarkConfig.ECHO_HOLD_TICKS.get()));
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.0F, 1.2F);
        player.sendSystemMessage(Component.translatable("message.moon_dark.echo.record_done",
                recording.size() / 20, run.echoes.size(), capacity(run)));
    }

    // ---------- Эхо ----------

    private void tickEchoes(ServerLevel level, Run run) {
        for (Echo echo : List.copyOf(run.echoes)) {
            Entity entity = level.getEntity(echo.entityId);
            if (!(entity instanceof TrialPhantomEntity phantom)) {
                run.echoes.remove(echo);
                continue;
            }
            if (echo.replaying()) {
                phantom.follow(echo.recording.position(echo.tick), echo.recording.yaw(echo.tick));
                echo.tick++;
            } else if (--echo.holdLeft <= 0) {
                removeEcho(level, run, echo, false);
            }
        }
    }

    private void removeEcho(ServerLevel level, Run run, Echo echo, boolean violent) {
        run.echoes.remove(echo);
        Entity entity = level.getEntity(echo.entityId);
        if (entity == null) return;
        level.sendParticles(violent ? ParticleTypes.SOUL : ParticleTypes.END_ROD,
                entity.getX(), entity.getY() + 1, entity.getZ(), 20, 0.3, 0.6, 0.3, 0.02);
        entity.discard();
    }

    /** Позиции ног всех, кто может нажать плиту: игрок и эхо. */
    private List<Vec3> actors(ServerLevel level, Run run, ServerPlayer player) {
        List<Vec3> list = new ArrayList<>();
        list.add(player.position());
        for (Echo echo : run.echoes) {
            Entity e = level.getEntity(echo.entityId);
            if (e != null) list.add(e.position());
        }
        return list;
    }

    // ---------- Плиты и двери ----------

    private void updateLinks(ServerPlayer player, ServerLevel level, Run run) {
        List<Vec3> actors = actors(level, run, player);

        for (String kind : run.hall.markers().keySet()) {
            String prefix = HallMarkers.prefix(kind);
            if (!prefix.equals(HallMarkers.PLATE) && !prefix.equals(HallMarkers.JAM)
                    && !prefix.equals(HallMarkers.SACRIFICE)) continue;
            String id = HallMarkers.linkId(kind);
            boolean isPermanent = run.permanent.contains(id);
            boolean pressed = isPermanent || anyStandsOn(run.hall, kind, actors);
            if (!Objects.equals(run.pressed.put(kind, pressed), pressed)) {
                HallStyle.PlateState state = isPermanent ? HallStyle.PlateState.SACRIFICED
                        : pressed ? HallStyle.PlateState.PRESSED : HallStyle.PlateState.IDLE;
                for (BlockPos pos : run.hall.markers(kind)) run.hall.style().setPlate(level, pos, state);
                if (pressed) {
                    level.playSound(null, run.hall.markers(kind).get(0), SoundEvents.STONE_PRESSURE_PLATE_CLICK_ON,
                            SoundSource.BLOCKS, 0.6F, 0.8F);
                }
            }
        }

        for (String id : run.hall.linkIds(HallMarkers.DOOR)) {
            String door = HallMarkers.DOOR + id;
            boolean open = run.permanent.contains(id)
                    || Boolean.TRUE.equals(run.pressed.get(HallMarkers.PLATE + id));
            if (!Objects.equals(run.doorOpen.put(door, open), open)) {
                run.hall.setDoor(level, door, open);
                BlockPos first = run.hall.markers(door).get(0);
                level.playSound(null, first, open ? SoundEvents.IRON_DOOR_OPEN : SoundEvents.IRON_DOOR_CLOSE,
                        SoundSource.BLOCKS, 0.8F, 0.7F);
            }
        }
    }

    private static boolean anyStandsOn(HallLayout hall, String kind, List<Vec3> actors) {
        for (Vec3 a : actors) {
            if (hall.standsOnAny(kind, a.x, a.y, a.z)) return true;
        }
        return false;
    }

    // ---------- Ловушки ----------

    /** Фаза ловушек общая для зала: сначала безопасный промежуток, затем срабатывание. */
    static boolean trapArmed(int ticks) {
        int safe = MoonDarkConfig.ECHO_TRAP_SAFE_TICKS.get();
        int armed = MoonDarkConfig.ECHO_TRAP_ARMED_TICKS.get();
        return ticks % (safe + armed) >= safe;
    }

    private static boolean trapWarning(int ticks) {
        int safe = MoonDarkConfig.ECHO_TRAP_SAFE_TICKS.get();
        int armed = MoonDarkConfig.ECHO_TRAP_ARMED_TICKS.get();
        int phase = ticks % (safe + armed);
        return phase < safe && phase >= safe - TRAP_WARNING_TICKS;
    }

    /** @return true, если ловушка убила игрока */
    private boolean tickTraps(ServerPlayer player, ServerLevel level, Run run) {
        boolean armed = trapArmed(run.ticks);
        boolean warning = trapWarning(run.ticks);
        for (String id : run.hall.linkIds(HallMarkers.TRAP)) {
            String trap = HallMarkers.TRAP + id;
            boolean jammed = Boolean.TRUE.equals(run.pressed.get(HallMarkers.JAM + id));
            if (jammed) continue;

            if (run.ticks % 4 == 0 && (armed || warning)) {
                for (BlockPos cell : run.hall.markers(trap)) {
                    if (armed) {
                        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, cell.getX() + 0.5, cell.getY() + 0.2,
                                cell.getZ() + 0.5, 1, 0.3, 0.3, 0.3, 0.01);
                    } else if ((cell.getX() + cell.getZ()) % 2 == 0) {
                        level.sendParticles(ParticleTypes.SMOKE, cell.getX() + 0.5, cell.getY() + 0.1,
                                cell.getZ() + 0.5, 1, 0.2, 0.0, 0.2, 0.0);
                    }
                }
            }
            if (!armed) continue;

            for (Echo echo : List.copyOf(run.echoes)) {
                Entity e = level.getEntity(echo.entityId);
                if (e != null && run.hall.standsOnAny(trap, e.getX(), e.getY(), e.getZ())) {
                    removeEcho(level, run, echo, true);
                }
            }
            if (run.hall.standsOnAny(trap, player.getX(), player.getY(), player.getZ())) {
                player.sendSystemMessage(Component.translatable("message.moon_dark.echo.trap"));
                stop(player);
                player.hurt(player.damageSources().magic(), Float.MAX_VALUE);
                return true;
            }
        }
        return false;
    }

    // ---------- Жертва ----------

    private void tickSacrifice(ServerPlayer player, ServerLevel level, Run run) {
        // Подсказка у плиты жертвы: без неё дверь «не открывается», и неясно почему
        if (!run.recording() && run.ticks % 40 == 0 && !player.isShiftKeyDown()) {
            for (String id : run.hall.linkIds(HallMarkers.SACRIFICE)) {
                if (run.permanent.contains(id)) continue;
                for (BlockPos plate : run.hall.markers(HallMarkers.SACRIFICE + id)) {
                    if (ShadowTrial.horizontalDistance(player.position(), plate) < 5) {
                        player.displayClientMessage(Component.translatable("message.moon_dark.echo.sacrifice_hint"), true);
                    }
                    level.sendParticles(ParticleTypes.SOUL, plate.getX() + 0.5, plate.getY() + 0.2, plate.getZ() + 0.5,
                            3, 0.25, 0.1, 0.25, 0.01);
                }
            }
        }
        if (run.recording() || !player.isShiftKeyDown()) {
            run.sacrificeTicks = 0;
            return;
        }
        Echo target = null;
        String targetId = null;
        for (Echo echo : run.echoes) {
            if (echo.replaying()) continue;
            Entity e = level.getEntity(echo.entityId);
            if (e == null || e.distanceTo(player) > SACRIFICE_REACH) continue;
            String plate = plateUnder(run.hall, e.position());
            if (plate != null) {
                target = echo;
                targetId = HallMarkers.linkId(plate);
                break;
            }
        }
        if (target == null) {
            run.sacrificeTicks = 0;
            return;
        }
        int need = MoonDarkConfig.ECHO_SACRIFICE_TICKS.get();
        run.sacrificeTicks++;
        if (run.sacrificeTicks < need) return;

        run.sacrificeTicks = 0;
        run.permanent.add(targetId);
        run.sacrificed++;
        removeEcho(level, run, target, true);
        level.playSound(null, player.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 1.5F, 0.7F);
        player.sendSystemMessage(Component.translatable("message.moon_dark.echo.sacrificed", capacity(run)));
    }

    /** Плита (обычная или жертвы) под точкой или {@code null}. */
    private static String plateUnder(HallLayout hall, Vec3 pos) {
        for (String kind : hall.markers().keySet()) {
            String prefix = HallMarkers.prefix(kind);
            if ((prefix.equals(HallMarkers.PLATE) || prefix.equals(HallMarkers.SACRIFICE) || prefix.equals(HallMarkers.JAM))
                    && hall.standsOnAny(kind, pos.x, pos.y, pos.z)) {
                return kind;
            }
        }
        return null;
    }

    // ---------- Алтарь факела ----------

    private void tickTorchGate(ServerPlayer player, ServerLevel level, Run run) {
        String gate = null;
        for (String id : run.hall.linkIds(HallMarkers.TORCH_GATE)) {
            String kind = HallMarkers.TORCH_GATE + id;
            if (!run.permanent.contains(id) && run.hall.standsOnAny(kind, player.getX(), player.getY(), player.getZ())) {
                gate = id;
                break;
            }
        }
        if (gate == null || !player.isShiftKeyDown()) {
            if (gate != null && run.ticks % 40 == 0) {
                player.displayClientMessage(Component.translatable("message.moon_dark.echo.torch_gate_hint"), true);
            }
            run.gateTicks = 0;
            return;
        }
        int need = MoonDarkConfig.ECHO_TORCH_GATE_TICKS.get();
        run.gateTicks++;
        if (run.gateTicks < need) return;
        run.gateTicks = 0;

        if (!DungeonManager.getInstance().extinguishVoluntarily(player)) {
            player.sendSystemMessage(Component.translatable("message.moon_dark.echo.torch_gate_last"));
            return;
        }
        run.permanent.add(gate);
        level.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1.0F, 0.6F);
        player.sendSystemMessage(Component.translatable("message.moon_dark.echo.torch_gate_open"));
    }
}
