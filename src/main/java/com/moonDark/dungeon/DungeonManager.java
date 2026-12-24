package com.moonDark.dungeon;

import com.moonDark.MoonDark;
import com.moonDark.attachment.DreamData;
import com.moonDark.attachment.ModAttachments;
import com.moonDark.config.MoonDarkConfig;
import com.moonDark.dungeon.chess.ArenaMode;
import com.moonDark.dungeon.chess.ChessArenaController;
import com.moonDark.dungeon.hall.HallLayout;
import com.moonDark.dungeon.hall.PurgatoryArena;
import com.moonDark.dungeon.hall.TrialHalls;
import com.moonDark.dungeon.trial.AltarTrial;
import com.moonDark.dungeon.trial.EchoTrial;
import com.moonDark.dungeon.trial.ShadowTrial;
import com.moonDark.item.Items;
import com.moonDark.network.DungeonHudPacket;
import com.moonDark.playerclass.PlayerClass;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.world.ModDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Данж 20-го дня — Чистилище Малхора (геймкарта, раздел 5).
 * <p>
 * Путь: Пыль Малхора → сон на 20-й день и позже → Чистилище без вещей → испытания
 * «Расчёт», «Тень», «Эхо» → Алтарь → меч и класс Монарха.
 * Каждая смерть гасит факел; погасли все три — игрок возвращается в мир, вещи
 * возвращаются, счётчик дней откатывается.
 * <p>
 * Всё состояние живёт в {@link DungeonSession} на игроке, поэтому переживает смерть,
 * выход из игры и перезапуск сервера. У каждого игрока свой экземпляр Чистилища.
 */
public class DungeonManager {

    private static final DungeonManager INSTANCE = new DungeonManager();

    /** Высота пола арены. */
    private static final int ORIGIN_Y = 99;

    // Смещения от начала экземпляра, см. PurgatoryArena
    private static final BlockPos SPAWN_OFFSET = new BlockPos(4, 1, 21);
    private static final float SPAWN_YAW = -90;
    private static final BlockPos ARENA_CORNER_OFFSET = new BlockPos(7, 2, 1);
    /** В зале Алтаря ждать нечего: меч виден сразу. */
    private static final int ALTAR_DELAY_TICKS = 5;

    /** Построенный зал текущего испытания игрока (не сохраняется: при входе строится заново). */
    private record PreparedHall(DungeonTrial trial, HallLayout layout) {
    }

    private final Map<UUID, PreparedHall> halls = new HashMap<>();
    /** Последнее отправленное состояние HUD. */
    private final Map<UUID, DungeonHudPacket> huds = new HashMap<>();

    public static DungeonManager getInstance() {
        return INSTANCE;
    }

    // ==================== ДАННЫЕ ====================

    public DungeonSession session(Player player) {
        return player.getData(ModAttachments.DUNGEON_SESSION);
    }

    private DreamData dream(Player player) {
        return player.getData(ModAttachments.DREAM_DATA);
    }

    public boolean isInDungeon(Player player) {
        return session(player).isActive();
    }

    /** Угол шахматной доски в экземпляре Чистилища игрока. */
    public BlockPos arenaCorner(Player player) {
        return session(player).getOrigin().offset(ARENA_CORNER_OFFSET);
    }

    private static int dreamDay() {
        return MoonDarkConfig.DREAM_DAY.get();
    }

    // ==================== ПЫЛЬ МАЛХОРА ====================

    /**
     * Почему игрок не может использовать Пыль Малхора, или пусто, если может.
     */
    public Optional<Component> dustRefusal(ServerPlayer player) {
        DreamData dream = dream(player);
        if (dream.isDreamCompleted() || PlayerClasses.isMonarch(player)) {
            return Optional.of(Component.translatable("message.moon_dark.dust.already_monarch"));
        }
        if (isInDungeon(player)) {
            return Optional.of(Component.translatable("message.moon_dark.dust.in_dungeon"));
        }
        if (PlayerClasses.hasClass(player)) {
            return Optional.of(Component.translatable("message.moon_dark.dust.has_class"));
        }
        if (!PlayerClasses.canTake(player.server, PlayerClass.MONARCH, player.getUUID())) {
            return Optional.of(Component.translatable("message.moon_dark.dust.monarch_taken"));
        }
        if (!dream.isDreamDayReached(dreamDay())) {
            return Optional.of(Component.translatable("message.moon_dark.dust.too_early",
                    dream.getDayCount(), dreamDay()));
        }
        if (dream.isDustActive()) {
            return Optional.of(Component.translatable("message.moon_dark.dust.already_active"));
        }
        return Optional.empty();
    }

    /** Пыль использована: следующий сон ночью откроет Чистилище. */
    public void activateDust(ServerPlayer player) {
        dream(player).setDustActive(true);
    }

    /** Сон с действующей пылью: можно ли сейчас уйти в Чистилище. */
    public boolean isDreamReady(Player player) {
        return dream(player).isDreamReady(dreamDay());
    }

    // ==================== ВХОД ====================

    /**
     * Перенести игрока в Чистилище. Если сессия уже идёт — вернуть к началу текущего испытания.
     *
     * @return false, если измерение данжа недоступно
     */
    public boolean enter(ServerPlayer player) {
        ServerLevel dungeon = dungeonLevel(player);
        if (dungeon == null) {
            player.sendSystemMessage(Component.translatable("message.moon_dark.dungeon.no_dimension"));
            return false;
        }

        DungeonSession session = session(player);
        if (session.isActive()) {
            teleportToTrialStart(player, session, dungeon);
            scheduleTrialStart(session, MoonDarkConfig.TRIAL_START_DELAY_TICKS.get());
            return true;
        }

        int slot = DungeonWorldData.get(player.server).slotOf(player.getUUID());
        BlockPos origin = new BlockPos(slot * MoonDarkConfig.INSTANCE_SPACING.get(), ORIGIN_Y, 0);
        PurgatoryArena.build(dungeon, origin);

        // Во сне у человека нет ничего, кроме него самого
        session.start(origin, player.level().dimension(), player.position(), player.getYRot(),
                player.gameMode.getGameModeForPlayer(), InventoryStash.takeAll(player));
        player.removeAllEffects();

        DreamData dream = dream(player);
        dream.setDreamTriggered(true);
        dream.setDustActive(false);

        updateTorches(dungeon, session);
        player.setGameMode(GameType.ADVENTURE);
        teleportToTrialStart(player, session, dungeon);
        scheduleTrialStart(session, MoonDarkConfig.TRIAL_START_DELAY_TICKS.get());

        player.sendSystemMessage(Component.translatable("message.moon_dark.dungeon.enter"));
        player.sendSystemMessage(Component.translatable("message.moon_dark.dungeon.torches", session.getFuel()));
        MoonDark.LOGGER.info("{} вошёл в Чистилище, экземпляр {} в {}", player.getGameProfile().getName(), slot, origin);
        return true;
    }

    // ==================== ТИК ====================

    /** Вызывается каждый серверный тик игрока. */
    public void tick(ServerPlayer player) {
        DungeonSession session = session(player);
        if (!session.isActive()) {
            if (huds.remove(player.getUUID()) != null) PacketDistributor.sendToPlayer(player, DungeonHudPacket.NONE);
            return;
        }

        // Во сне голода нет
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(5.0F);

        int delay = session.getTrialStartDelay();
        if (delay > 0) {
            session.setTrialStartDelay(delay - 1);
            if (delay == 1) {
                startCurrentTrial(player, session);
            }
        }
        ShadowTrial.getInstance().tick(player);
        EchoTrial.getInstance().tick(player);
        AltarTrial.getInstance().tick(player);
        if (!session.isActive()) return;
        DungeonHudPacket hud = hud(player, session);
        if (!hud.equals(huds.put(player.getUUID(), hud))) PacketDistributor.sendToPlayer(player, hud);
    }

    private void scheduleTrialStart(DungeonSession session, int ticks) {
        session.setTrialStartDelay(Math.max(1, ticks));
    }

    /** Крупная надпись посреди экрана. */
    public static void title(ServerPlayer player, Component title, Component subtitle) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 50, 20));
        player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
        player.connection.send(new ClientboundSetTitleTextPacket(title));
    }

    /** Что показать в HUD: счёт и полоса — по испытанию. */
    private DungeonHudPacket hud(ServerPlayer player, DungeonSession session) {
        int[] v = switch (session.getTrial()) {
            case CALCULATION -> ChessArenaController.getInstance().hud(player);
            case SHADOW -> ShadowTrial.getInstance().hud(player);
            case ECHO -> EchoTrial.getInstance().hud(player);
            case ALTAR -> new int[]{0, 0, Math.round(100 * AltarTrial.getInstance().progress(player))};
        };
        return new DungeonHudPacket(session.getTrial().ordinal(), session.getFuel(), v[0], v[1], v[2]);
    }

    private void startCurrentTrial(ServerPlayer player, DungeonSession session) {
        title(player, Component.translatable("trial.moon_dark." + session.getTrial().id()),
                Component.translatable("trial.moon_dark." + session.getTrial().id() + ".sub"));
        switch (session.getTrial()) {
            case CALCULATION -> {
                ChessArenaController chess = ChessArenaController.getInstance();
                if (!chess.isInArena(player)) {
                    chess.startArena(player, session.getOrigin().offset(ARENA_CORNER_OFFSET), ArenaMode.RAID);
                }
            }
            case SHADOW -> {
                HallLayout hall = hall(player, session, DungeonTrial.SHADOW);
                if (hall != null) ShadowTrial.getInstance().start(player, hall);
            }
            case ECHO -> {
                HallLayout hall = hall(player, session, DungeonTrial.ECHO);
                if (hall != null) EchoTrial.getInstance().start(player, hall);
            }
            case ALTAR -> {
                HallLayout hall = hall(player, session, DungeonTrial.ALTAR);
                if (hall != null) AltarTrial.getInstance().start(player, hall);
            }
        }
    }

    /** Испытание пройдено: переход к следующему. */
    public void onTrialCompleted(ServerPlayer player, DungeonTrial trial) {
        DungeonSession session = session(player);
        if (!session.isActive() || session.getTrial() != trial) return;

        DungeonTrial next = trial.next();
        session.setTrial(next);
        player.sendSystemMessage(Component.translatable("message.moon_dark.dungeon.trial_passed",
                Component.translatable("trial.moon_dark." + trial.id())));
        if (next.hasHall()) {
            ServerLevel dungeon = dungeonLevel(player);
            if (dungeon != null) teleportToTrialStart(player, session, dungeon);
        }
        scheduleTrialStart(session, next == DungeonTrial.ALTAR
                ? ALTAR_DELAY_TICKS
                : MoonDarkConfig.TRIAL_START_DELAY_TICKS.get());
    }

    // ==================== СМЕРТЬ И ВОЗРОЖДЕНИЕ ====================

    /** Смерть внутри данжа гасит один факел. */
    public void onDeath(ServerPlayer player) {
        DungeonSession session = session(player);
        if (!session.isActive() || session.isFailPending()) return;

        stopTrials(player);
        int left = session.extinguishOne();

        ServerLevel dungeon = dungeonLevel(player);
        if (dungeon != null) {
            updateTorches(dungeon, session, player);
        }

        if (left <= 0) {
            session.setFailPending(true);
            player.sendSystemMessage(Component.translatable("message.moon_dark.dungeon.all_torches_out"));
        } else {
            player.sendSystemMessage(Component.translatable("message.moon_dark.dungeon.torch_out", left));
        }
    }

    /** После возрождения — к началу текущего испытания или, при провале, обратно в мир. */
    public void onRespawn(ServerPlayer player) {
        DungeonSession session = session(player);
        if (!session.isActive()) return;

        if (session.isFailPending()) {
            exitWithFailure(player);
            return;
        }
        ServerLevel dungeon = dungeonLevel(player);
        if (dungeon == null) return;
        player.setGameMode(GameType.ADVENTURE);
        teleportToTrialStart(player, session, dungeon);
        scheduleTrialStart(session, MoonDarkConfig.TRIAL_START_DELAY_TICKS.get());
    }

    /** Вход в игру посреди испытания (или после перезапуска сервера): испытание начинается заново. */
    public void onLogin(ServerPlayer player) {
        DungeonSession session = session(player);
        if (!session.isActive()) return;

        if (session.isFailPending()) {
            exitWithFailure(player);
            return;
        }
        ServerLevel dungeon = dungeonLevel(player);
        if (dungeon == null) return;
        teleportToTrialStart(player, session, dungeon);
        scheduleTrialStart(session, MoonDarkConfig.TRIAL_START_DELAY_TICKS.get());
        player.sendSystemMessage(Component.translatable("message.moon_dark.dungeon.resume", session.getFuel()));
    }

    // ==================== ВЫХОД ====================

    /** Алтарь: игрок просыпается с мечом «Чёрная Луна» и становится Монархом. */
    public void complete(ServerPlayer player) {
        if (!isInDungeon(player)) return;
        restoreAndReturn(player);

        DreamData dream = dream(player);
        dream.setDreamTriggered(false);
        dream.setDreamCompleted(true);

        PlayerClasses.AssignResult result = PlayerClasses.assign(player, PlayerClass.MONARCH);
        if (result == PlayerClasses.AssignResult.TAKEN) {
            // Пыль не даёт войти, если класс занят; сюда попадаем только при гонке двух игроков
            MoonDark.LOGGER.warn("{} прошёл Чистилище, но класс Монарха уже занят", player.getGameProfile().getName());
        }

        ItemStack sword = new ItemStack(Items.MOONDARK_SWORD.get());
        if (!player.getInventory().add(sword)) {
            player.drop(sword, false);
        }

        wakeAtDawn(player.serverLevel());
        player.level().playSound(null, player.blockPosition(), SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 0.6F, 1.2F);
        player.sendSystemMessage(Component.translatable("message.moon_dark.dungeon.complete"));
        MoonDark.LOGGER.info("{} прошёл Чистилище и стал Монархом", player.getGameProfile().getName());
    }

    /** Сон окончен — наступает утро 21-го дня; если в мире не спят другие игроки, время не трогаем. */
    private static void wakeAtDawn(ServerLevel level) {
        if (level.dimension() != net.minecraft.world.level.Level.OVERWORLD || level.isDay()) return;
        if (level.players().stream().filter(p -> !p.isSpectator() && !p.isSleeping()).count() > 1) return;
        level.setDayTime((level.getDayTime() / 24000 + 1) * 24000);
    }

    /** Все факелы погасли: вещи возвращаются, дни откатываются, пыль сгорает. */
    public void exitWithFailure(ServerPlayer player) {
        if (!isInDungeon(player)) return;
        restoreAndReturn(player);
        int rollback = MoonDarkConfig.FAIL_ROLLBACK_DAYS.get();
        dream(player).failAndRollback(rollback);
        player.sendSystemMessage(Component.translatable("message.moon_dark.dungeon.failed", rollback));
    }

    /** Выход по команде администратора: вещи возвращаются, прогресс сна не меняется, можно войти снова. */
    public void exitByAdmin(ServerPlayer player) {
        if (!isInDungeon(player)) return;
        restoreAndReturn(player);
        dream(player).setDreamTriggered(false);
        player.sendSystemMessage(Component.translatable("message.moon_dark.dungeon.admin_exit"));
    }

    /**
     * Перейти к испытанию (команда для проверки): текущее прерывается, игрок переносится
     * к началу выбранного, оно стартует после обычной паузы.
     *
     * @return false, если игрок не в данже
     */
    public boolean jumpToTrial(ServerPlayer player, DungeonTrial trial) {
        DungeonSession session = session(player);
        if (!session.isActive()) return false;
        ServerLevel dungeon = dungeonLevel(player);
        if (dungeon == null) return false;
        stopTrials(player);
        halls.remove(player.getUUID());
        session.setTrial(trial);
        teleportToTrialStart(player, session, dungeon);
        scheduleTrialStart(session, MoonDarkConfig.TRIAL_START_DELAY_TICKS.get());
        return true;
    }

    /** Зал текущего испытания игрока или {@code null} (для проверок и отладки). */
    @javax.annotation.Nullable
    public HallLayout currentHall(Player player) {
        PreparedHall prepared = halls.get(player.getUUID());
        return prepared == null ? null : prepared.layout();
    }

    /** Игрок вышел из игры: испытание прерывается, при входе начнётся заново. */
    public void onLogout(ServerPlayer player) {
        huds.remove(player.getUUID());
        stopTrials(player);
        halls.remove(player.getUUID());
    }

    /**
     * Добровольно погасить факел (алтарь в «Эхе»). Последний факел гасить нельзя.
     *
     * @return false, если остался последний факел
     */
    public boolean extinguishVoluntarily(ServerPlayer player) {
        DungeonSession session = session(player);
        if (!session.isActive() || session.getFuel() <= 1) return false;
        int left = session.extinguishOne();
        ServerLevel dungeon = dungeonLevel(player);
        if (dungeon != null) updateTorches(dungeon, session, player);
        player.sendSystemMessage(Component.translatable("message.moon_dark.dungeon.torch_given", left));
        return true;
    }

    private void stopTrials(ServerPlayer player) {
        ChessArenaController.getInstance().exitArena(player);
        ShadowTrial.getInstance().stop(player);
        EchoTrial.getInstance().stop(player);
        AltarTrial.getInstance().stop(player);
    }

    private void restoreAndReturn(ServerPlayer player) {
        DungeonSession session = session(player);
        stopTrials(player);
        halls.remove(player.getUUID());

        ServerLevel target = session.getReturnDimension() != null
                ? player.server.getLevel(session.getReturnDimension())
                : null;
        Vec3 pos = session.getReturnPos();
        if (target == null) {
            target = player.server.overworld();
            BlockPos spawn = target.getSharedSpawnPos();
            pos = new Vec3(spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5);
        }
        player.teleportTo(target, pos.x, pos.y, pos.z, session.getReturnYRot(), 0);
        player.setGameMode(session.getReturnGameMode());
        InventoryStash.restore(player, session.getStash());
        session.clear();
    }

    // ==================== ПОМОЩНИКИ ====================

    private ServerLevel dungeonLevel(ServerPlayer player) {
        return player.server.getLevel(ModDimensions.DUNGEON_LEVEL);
    }

    /**
     * Перенести игрока к началу текущего испытания. Зал «Тени» или «Эха» при этом
     * строится заново, поэтому после смерти все двери, плиты и руны сброшены.
     */
    private void teleportToTrialStart(ServerPlayer player, DungeonSession session, ServerLevel dungeon) {
        DungeonTrial trial = session.getTrial();
        if (trial.hasHall()) {
            HallLayout hall = TrialHalls.build(dungeon, trial, session.getOrigin());
            halls.put(player.getUUID(), new PreparedHall(trial, hall));
            hall.setTorches(dungeon, session.getFuel());
            BlockPos spawn = hall.spawn();
            player.teleportTo(dungeon, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, hall.spawnYaw(), 0);
            return;
        }
        BlockPos spawn = session.getOrigin().offset(SPAWN_OFFSET);
        player.teleportTo(dungeon, spawn.getX(), spawn.getY(), spawn.getZ(), SPAWN_YAW, 0);
    }

    /** Зал испытания: уже построенный при телепорте или новый. */
    private HallLayout hall(ServerPlayer player, DungeonSession session, DungeonTrial trial) {
        PreparedHall prepared = halls.get(player.getUUID());
        if (prepared != null && prepared.trial() == trial) return prepared.layout();
        ServerLevel dungeon = dungeonLevel(player);
        if (dungeon == null) return null;
        HallLayout hall = TrialHalls.build(dungeon, trial, session.getOrigin());
        halls.put(player.getUUID(), new PreparedHall(trial, hall));
        return hall;
    }

    /** Факелы у входа в Чистилище и в зале текущего испытания. */
    private void updateTorches(ServerLevel level, DungeonSession session, ServerPlayer player) {
        updateTorches(level, session);
        PreparedHall prepared = halls.get(player.getUUID());
        if (prepared != null) prepared.layout().setTorches(level, session.getFuel());
    }

    private void updateTorches(ServerLevel level, DungeonSession session) {
        PurgatoryArena.setTorches(level, session.getOrigin(), session.getFuel());
    }

    // ==================== ДНИ СНА (для DreamEvents и команд) ====================

    public int getDayCount(Player player) { return dream(player).getDayCount(); }
    public void setDayCount(Player player, int count) { dream(player).setDayCount(count); }

    public long getLastDayTime(Player player) { return dream(player).getLastDayTime(); }
    public void setLastDayTime(Player player, long time) { dream(player).setLastDayTime(time); }

    public boolean isDreamTriggered(Player player) { return dream(player).isDreamTriggered(); }
    public boolean isDreamCompleted(Player player) { return dream(player).isDreamCompleted(); }
}
