package com.moonDark.gametest;

import com.moonDark.MoonDark;
import com.moonDark.army.WarriorSkill;
import com.moonDark.attachment.ModAttachments;
import com.moonDark.attachment.DreamData;
import com.moonDark.dungeon.DungeonSession;
import com.moonDark.dungeon.DungeonTrial;
import com.moonDark.dungeon.InventoryStash;
import com.moonDark.dungeon.chess.CalculationRounds;
import com.moonDark.dungeon.chess.ChessPieceType;
import com.moonDark.dungeon.hall.AsciiHall;
import com.moonDark.dungeon.hall.GeneratedHalls;
import com.moonDark.dungeon.hall.HallLayout;
import com.moonDark.dungeon.hall.HallMarkers;
import com.moonDark.dungeon.hall.HallStyle;
import com.moonDark.dungeon.hall.TrialHalls;
import com.moonDark.dungeon.trial.MovementRecording;
import net.minecraft.world.level.block.Blocks;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import com.moonDark.entity.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import com.moonDark.entity.WarriorType;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import com.moonDark.playerclass.PlayerClass;
import com.moonDark.playerclass.PlayerClasses;
import net.minecraft.server.MinecraftServer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Серверные smoke-тесты мода. Запуск: {@code ./gradlew runGameTestServer}.
 * <p>
 * Проверяют, что мод загружается на выделенном сервере, реестры заполнены,
 * а данные игрока работают. Шаблон — каменная площадка 5×5
 * ({@code data/moon_dark/structure/gametest/platform_5x5.nbt}).
 */
@GameTestHolder(MoonDark.MOD_ID)
@PrefixGameTestTemplate(false)
public class MoonDarkGameTests {

    private static final String PLATFORM = "gametest/platform_5x5";
    private static final BlockPos CENTER = new BlockPos(2, 1, 2);

    @GameTest(template = PLATFORM)
    public static void shadowWarriorSpawns(GameTestHelper helper) {
        helper.spawn(ModEntities.SHADOW_WARRIOR.get(), CENTER);
        helper.succeedWhenEntityPresent(ModEntities.SHADOW_WARRIOR.get(), CENTER);
    }

    @GameTest(template = PLATFORM)
    public static void shadowMageSpawns(GameTestHelper helper) {
        helper.spawn(ModEntities.SHADOW_MAGE.get(), CENTER);
        helper.succeedWhenEntityPresent(ModEntities.SHADOW_MAGE.get(), CENTER);
    }

    @GameTest(template = PLATFORM)
    public static void warriorTypesResolveEntityTypes(GameTestHelper helper) {
        helper.assertTrue(WarriorType.byName("WARRIOR").getEntityType() == ModEntities.SHADOW_WARRIOR.get(),
                "WARRIOR должен указывать на shadow_warrior");
        helper.assertTrue(WarriorType.byName("MAGE").getEntityType() == ModEntities.SHADOW_MAGE.get(),
                "MAGE должен указывать на shadow_mage");
        helper.assertTrue(WarriorType.byName("UNKNOWN") == WarriorType.WARRIOR,
                "Неизвестный тип должен падать в WARRIOR");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void monarchXpRaisesLevel(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        MonarchStats stats = player.getData(ModAttachments.MONARCH_STATS);
        helper.assertTrue(stats.getLevel() == 1, "Новый игрок начинает с уровня 1");

        stats.addXp(100);
        helper.assertTrue(stats.getLevel() >= 2, "100 XP на быстрой ступени дают хотя бы 2 уровень");
        helper.succeed();
    }

    /** Порог повышения (этап 4.4): без Печати уровень не растёт выше 49, опыт сверх шкалы не копится. */
    @GameTest(template = PLATFORM)
    public static void promotionGateAt49(GameTestHelper helper) {
        com.moonDark.player.MonarchStats stats = new com.moonDark.player.MonarchStats();
        stats.setLevel(48);
        stats.addXp(50_000_000);
        helper.assertTrue(stats.getLevel() == 49, "Опыт поднимает только до 49, а не " + stats.getLevel());
        helper.assertTrue(stats.promotionReady(), "На 49 со всей шкалой — нужна печать");
        int total = stats.getTotalXp();
        helper.assertFalse(stats.addXp(1000), "Сверх шкалы уровень не растёт");
        helper.assertTrue(stats.getTotalXp() == total, "Опыт сверх шкалы не начисляется (В14)");
        helper.assertTrue(stats.promote() && stats.getLevel() == 50 && stats.getXp() == 0, "Печать: 49 → 50");
        helper.assertFalse(stats.promote(), "Второй раз печать не нужна");
        stats.addXp(50_000_000);
        helper.assertTrue(stats.getLevel() > 50, "После 50 опыт снова поднимает уровень");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void monarchCurveFollowsPlan(GameTestHelper helper) {
        long to10 = com.moonDark.player.MonarchLeveling.totalXpFor(10);
        long to100 = com.moonDark.player.MonarchLeveling.totalXpFor(100);
        helper.assertTrue(to10 > 800 && to10 < 2500, "До 10 уровня быстро (~200 зомби): " + to10);
        helper.assertTrue(to100 > 120_000 && to100 < 200_000, "До 100 уровня ~150 тыс. опыта (~100 часов): " + to100);
        for (int l = 10; l < 99; l++) {
            helper.assertTrue(com.moonDark.player.MonarchLeveling.xpToNext(l + 1) >= com.moonDark.player.MonarchLeveling.xpToNext(l),
                    "Цена уровня не убывает после быстрой ступени: " + l);
        }
        double c1 = com.moonDark.player.MonarchLeveling.hackChance(1);
        double c50 = com.moonDark.player.MonarchLeveling.hackChance(50);
        double c100 = com.moonDark.player.MonarchLeveling.hackChance(100);
        helper.assertTrue(c1 > 0.0019 && c1 < 0.0025, "Шанс взлома на старте ~0,2%: " + c1);
        helper.assertTrue(Math.abs(c50 - 0.244) < 0.01, "На 50% уровня ~24%: " + c50);
        helper.assertTrue(Math.abs(c100 - 0.97) < 1e-9, "На максимуме 97%: " + c100);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void oldMonarchSaveKeepsLevel(GameTestHelper helper) {
        net.minecraft.nbt.CompoundTag old = new net.minecraft.nbt.CompoundTag();
        old.putInt("MonarchLevel", 12);
        old.putInt("MonarchXp", 40000);
        old.putInt("MonarchTotalXp", 40000);
        MonarchStats stats = new MonarchStats();
        stats.load(old);
        helper.assertTrue(stats.getLevel() == 12, "Уровень старого сохранения сохраняется");
        helper.assertTrue(stats.getXp() == 0, "Прогресс внутри уровня обнуляется под новую кривую");
        net.minecraft.nbt.CompoundTag zero = new net.minecraft.nbt.CompoundTag();
        zero.putInt("MonarchLevel", 0);
        stats.load(zero);
        helper.assertTrue(stats.getLevel() == 1, "Уровень 0 старых сохранений становится 1");
        helper.succeed();
    }

    // ==================== КЛАССЫ ====================
    // Тесты одной партии идут параллельно, поэтому каждый работает со своим классом
    // и освобождает его до конца метода.

    @GameTest(template = PLATFORM)
    public static void classAssignAndResetClearsProgress(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.assertTrue(PlayerClasses.get(player).isNone(), "Новый игрок без класса");

        helper.assertTrue(PlayerClasses.assign(player, server(helper), PlayerClass.TINKER) == PlayerClasses.AssignResult.OK,
                "Свободный класс выдаётся");
        helper.assertTrue(PlayerClasses.get(player) == PlayerClass.TINKER, "Класс записан");
        helper.assertTrue(PlayerClasses.assign(player, server(helper), PlayerClass.TINKER) == PlayerClasses.AssignResult.ALREADY_HAS,
                "Повторная выдача того же класса ничего не меняет");

        MonarchManager.get(player).addXp(1000);
        PlayerClasses.reset(player, server(helper));
        helper.assertTrue(PlayerClasses.get(player).isNone(), "После сброса класса нет");
        helper.assertTrue(MonarchManager.get(player).getLevel() == 1, "После сброса уровень снова 1");
        helper.assertTrue(PlayerClasses.holderOf(server(helper), PlayerClass.TINKER).isEmpty(),
                "Класс освобождён в мире");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void classIsUniquePerWorld(GameTestHelper helper) {
        Player first = helper.makeMockPlayer(GameType.SURVIVAL);
        Player second = helper.makeMockPlayer(GameType.SURVIVAL);

        helper.assertTrue(PlayerClasses.assign(first, server(helper), PlayerClass.PAINTER) == PlayerClasses.AssignResult.OK,
                "Первый игрок получает класс");
        helper.assertTrue(PlayerClasses.assign(second, server(helper), PlayerClass.PAINTER) == PlayerClasses.AssignResult.TAKEN,
                "Занятый класс второму не выдаётся");
        helper.assertTrue(PlayerClasses.get(second).isNone(), "Второй игрок остаётся без класса");

        PlayerClasses.reset(first, server(helper));
        helper.assertTrue(PlayerClasses.assign(second, server(helper), PlayerClass.PAINTER) == PlayerClasses.AssignResult.OK,
                "Освобождённый класс можно взять");
        PlayerClasses.reset(second, server(helper));
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void legacyMonarchProgressGrantsMonarch(GameTestHelper helper) {
        Player veteran = helper.makeMockPlayer(GameType.SURVIVAL);
        MonarchManager.get(veteran).addXp(500);

        PlayerClasses.migrateLegacy(veteran, server(helper));
        helper.assertTrue(PlayerClasses.isMonarch(veteran), "Прокачанный игрок из старого сохранения — Монарх");
        helper.assertTrue(MonarchManager.get(veteran).getTotalXp() > 0, "Миграция не сбрасывает прогресс");

        Player newcomer = helper.makeMockPlayer(GameType.SURVIVAL);
        PlayerClasses.migrateLegacy(newcomer, server(helper));
        helper.assertTrue(PlayerClasses.get(newcomer).isNone(), "Новичок без прогресса класс не получает");

        PlayerClasses.reset(veteran, server(helper));
        helper.succeed();
    }

    private static MinecraftServer server(GameTestHelper helper) {
        return helper.getLevel().getServer();
    }

    // ==================== ДАНЖ 40-ГО ДНЯ ====================

    @GameTest(template = PLATFORM)
    public static void stashTakesAndRestoresEverything(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getInventory().add(new ItemStack(Items.DIAMOND, 5));
        player.getInventory().armor.set(3, new ItemStack(Items.IRON_HELMET));
        player.getInventory().offhand.set(0, new ItemStack(Items.SHIELD));
        player.experienceLevel = 12;

        CompoundTag stash = InventoryStash.takeAll(player);
        helper.assertTrue(player.getInventory().isEmpty(), "После входа инвентарь пуст");
        helper.assertTrue(player.experienceLevel == 0, "После входа опыта нет");

        // Предмет, подобранный во сне, при выходе пропадает
        player.getInventory().add(new ItemStack(Items.STICK));
        InventoryStash.restore(player, stash);

        helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 5, "Алмазы вернулись");
        helper.assertTrue(player.getInventory().armor.get(3).is(Items.IRON_HELMET), "Шлем вернулся на голову");
        helper.assertTrue(player.getInventory().offhand.get(0).is(Items.SHIELD), "Щит вернулся во вторую руку");
        helper.assertTrue(player.getInventory().countItem(Items.STICK) == 0, "Вещи из сна не выносятся");
        helper.assertTrue(player.experienceLevel == 12, "Опыт вернулся");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void failedDreamRollsBackDays(GameTestHelper helper) {
        DreamData dream = new DreamData();
        dream.setDayCount(22);
        dream.setDustActive(true);
        helper.assertTrue(dream.isDreamReady(20), "С пылью на 22-й день сон готов");

        dream.setDreamTriggered(true);
        dream.failAndRollback(10);
        helper.assertTrue(dream.getDayCount() == 12, "Счётчик откатился на 10 дней");
        helper.assertTrue(!dream.isDustActive() && !dream.isDreamTriggered(), "Пыль сгорела, вход снова открыт");
        helper.assertTrue(!dream.isDreamReady(20), "До 20-го дня войти нельзя");

        DreamData noDust = new DreamData();
        noDust.setDayCount(50);
        helper.assertTrue(!noDust.isDreamReady(20), "Без пыли сон не открывает Чистилище");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void dungeonSessionSurvivesSerialization(GameTestHelper helper) {
        DungeonSession session = new DungeonSession();
        CompoundTag stash = new CompoundTag();
        stash.putInt("XpLevel", 7);
        session.start(new BlockPos(2048, 99, 0), net.minecraft.world.level.Level.OVERWORLD,
                new Vec3(10.5, 64, -3.5), 90F, GameType.SURVIVAL, stash);
        session.extinguishOne();
        session.setTrial(DungeonTrial.ALTAR);

        DungeonSession copy = DungeonSession.deserialize(session.serialize());
        helper.assertTrue(copy.isActive(), "Сессия активна");
        helper.assertTrue(copy.getFuel() == 2, "Погасший факел сохранился");
        helper.assertTrue(copy.getTrial() == DungeonTrial.ALTAR, "Испытание сохранилось");
        helper.assertTrue(copy.getOrigin().equals(new BlockPos(2048, 99, 0)), "Экземпляр сохранился");
        helper.assertTrue(copy.getReturnPos().equals(new Vec3(10.5, 64, -3.5)), "Точка возврата сохранилась");
        helper.assertTrue(copy.getStash().getInt("XpLevel") == 7, "Вещи сохранились");
        helper.succeed();
    }

    // ==================== «РАСЧЁТ» ====================

    @GameTest(template = PLATFORM)
    public static void arenaQueenSpawns(GameTestHelper helper) {
        helper.spawn(ModEntities.ARENA_QUEEN.get(), CENTER);
        helper.succeedWhenEntityPresent(ModEntities.ARENA_QUEEN.get(), CENTER);
    }

    @GameTest(template = PLATFORM)
    public static void calculationRoundsFollowGameMap(GameTestHelper helper) {
        helper.assertTrue(CalculationRounds.count() == 6, "Около шести раундов");
        helper.assertTrue(CalculationRounds.isTraining(1), "Первый раунд учебный");
        for (ChessPieceType type : CalculationRounds.added(1)) {
            helper.assertTrue(type == ChessPieceType.PAWN, "Учебный раунд — только пешки");
        }
        boolean queenSeen = false;
        for (int round = 1; round <= CalculationRounds.count(); round++) {
            helper.assertTrue(CalculationRounds.totalBy(round) > CalculationRounds.totalBy(round - 1),
                    "Фигуры копятся: в раунде " + round + " их больше");
            for (ChessPieceType type : CalculationRounds.added(round)) {
                if (type == ChessPieceType.QUEEN) queenSeen = true;
            }
        }
        helper.assertTrue(queenSeen, "Ферзь участвует в испытании");
        helper.assertTrue(CalculationRounds.totalBy(100) <= CalculationRounds.MAX_PIECES, "Фигур не больше предела");
        helper.succeed();
    }

    // ==================== «ТЕНЬ» И «ЭХО» ====================

    @GameTest(template = PLATFORM)
    public static void trialsGoInGameMapOrder(GameTestHelper helper) {
        helper.assertTrue(DungeonTrial.CALCULATION.next() == DungeonTrial.SHADOW, "После «Расчёта» — «Тень»");
        helper.assertTrue(DungeonTrial.SHADOW.next() == DungeonTrial.ECHO, "После «Тени» — «Эхо»");
        helper.assertTrue(DungeonTrial.ECHO.next() == DungeonTrial.ALTAR, "После «Эха» — Алтарь");
        helper.assertTrue(DungeonTrial.SHADOW.hasHall() && DungeonTrial.ECHO.hasHall(), "У «Тени» и «Эха» свои залы");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void movementRecordingFollowsTrail(GameTestHelper helper) {
        MovementRecording rec = new MovementRecording();
        rec.add(0, 0, 0, 0);
        rec.add(3, 0, 0, 90);
        rec.add(3, 0, 4, 180);
        helper.assertTrue(Math.abs(rec.length() - 7) < 1e-9, "Длина следа 3 + 4");
        Vec3 mid = rec.positionAtDistance(5);
        helper.assertTrue(mid.distanceTo(new Vec3(3, 0, 2)) < 1e-9, "Через 5 блоков тень на втором отрезке: " + mid);
        helper.assertTrue(rec.positionAtDistance(100).equals(new Vec3(3, 0, 4)), "Тень не обгоняет конец следа");
        helper.assertTrue(rec.position(1).equals(new Vec3(3, 0, 0)), "Эхо по времени: тик 1");
        helper.assertTrue(rec.position(99).equals(new Vec3(3, 0, 4)), "После записи эхо стоит в последней точке");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void shadowCutsLoops(GameTestHelper helper) {
        // Игрок пробежал квадрат 10×10 и вернулся к началу: тень у начала срезает всю петлю
        MovementRecording rec = new MovementRecording();
        double[][] corners = {{0, 0}, {10, 0}, {10, 10}, {0, 10}, {0, 0.3}};
        for (int c = 0; c + 1 < corners.length; c++) {
            for (int k = 0; k < 20; k++) {
                double t = k / 20.0;
                rec.add(corners[c][0] + (corners[c + 1][0] - corners[c][0]) * t, 0,
                        corners[c][1] + (corners[c + 1][1] - corners[c][1]) * t, 0);
            }
        }
        rec.add(0, 0, 0.3, 0);
        double jump = rec.shortcut(new Vec3(0, 0, 0), 0, 6, 1.2);
        helper.assertTrue(jump > 35, "Тень у начала петли прыгает к её концу: " + jump);
        helper.assertTrue(rec.shortcut(new Vec3(10, 0, 0), 10, 6, 1.2) < 0, "Без пересечения следа срезать нечего");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void hallPlansAreSolvable(GameTestHelper helper) {
        // «Тень»: три руны и выход достижимы, закрытая по таймеру дверь путь не отрезает,
        // а дверь выхода действительно его закрывает
        AsciiHall shadow = GeneratedHalls.SHADOW;
        HallLayout sl = shadow.parse();
        helper.assertTrue(sl.markers(HallMarkers.RUNE).size() == 3, "В «Тени» три руны");
        helper.assertTrue(!sl.markers(HallMarkers.TRAINING_END).isEmpty(), "Есть обучающий участок");
        helper.assertTrue(!sl.markers(HallMarkers.EXIT_DOOR).isEmpty(), "Есть дверь выхода");
        Set<BlockPos> open = reach(shadow, sl.spawn(), kind -> true);
        for (BlockPos rune : sl.markers(HallMarkers.RUNE)) {
            helper.assertTrue(touches(open, rune), "Руна достижима: " + rune);
        }
        helper.assertTrue(open.contains(exit(sl)), "Выход достижим");
        Set<BlockPos> timedClosed = reach(shadow, sl.spawn(), kind -> !kind.startsWith(HallMarkers.TIMED_DOOR));
        for (BlockPos rune : sl.markers(HallMarkers.RUNE)) {
            helper.assertTrue(touches(timedClosed, rune), "Руна достижима и после закрытия двери: " + rune);
        }
        helper.assertTrue(!reach(shadow, sl.spawn(), kind -> !kind.equals(HallMarkers.EXIT_DOOR)).contains(exit(sl)),
                "Без рун к выходу не пройти");

        // «Эхо»: выход есть, но без открытых дверей недостижим; у каждой двери есть чем её открыть
        AsciiHall echo = GeneratedHalls.ECHO;
        HallLayout el = echo.parse();
        helper.assertTrue(reach(echo, el.spawn(), kind -> true).contains(exit(el)), "Выход «Эха» достижим");
        helper.assertTrue(!reach(echo, el.spawn(), kind -> !kind.startsWith(HallMarkers.DOOR)).contains(exit(el)),
                "Без открытых дверей выход «Эха» закрыт");
        for (String id : el.linkIds(HallMarkers.DOOR)) {
            boolean opener = !el.markers(HallMarkers.PLATE + id).isEmpty()
                    || !el.markers(HallMarkers.SACRIFICE + id).isEmpty()
                    || !el.markers(HallMarkers.TORCH_GATE + id).isEmpty();
            helper.assertTrue(opener, "У двери " + id + " есть плита, жертва или алтарь");
        }
        helper.assertTrue(!el.linkIds(HallMarkers.SACRIFICE).isEmpty(), "В «Эхе» есть плита жертвы");
        helper.assertTrue(!el.linkIds(HallMarkers.TORCH_GATE).isEmpty(), "В «Эхе» есть финальный выбор");
        helper.assertTrue(el.markers(HallMarkers.RECORD).size() >= 3, "Круги записи у каждой задачи");
        helper.succeed();
    }

    /** Арена и зал Алтаря: доска целая, к мечу можно дойти пешком, факелы горят и гаснут. */
    @GameTest(template = PLATFORM)
    public static void purgatoryIsBuilt(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO).offset(3000, 0, 3000).atY(99);
        com.moonDark.dungeon.hall.PurgatoryArena.build(level, origin);
        for (int x = 7; x < 47; x++) {
            for (int z = 1; z < 41; z++) {
                helper.assertTrue(level.getBlockState(origin.offset(x, 0, z)).isCollisionShapeFullBlock(level, origin.offset(x, 0, z)), "Дыра в доске " + x + ", " + z);
                helper.assertTrue(level.getBlockState(origin.offset(x, 1, z)).getCollisionShape(level, origin.offset(x, 1, z)).isEmpty(), "Помеха на доске " + x + ", " + z);
            }
        }
        com.moonDark.dungeon.hall.PurgatoryArena.setTorches(level, origin, 2);
        long lit = 0, all = 0;
        for (BlockPos p : BlockPos.betweenClosed(origin.offset(-2, 0, 0), origin.offset(50, 12, 42))) {
            var s = level.getBlockState(p);
            if (!(s.getBlock() instanceof com.moonDark.block.DungeonTorchBlock)) continue;
            all++;
            if (s.getValue(com.moonDark.block.DungeonTorchBlock.LIT)) lit++;
        }
        helper.assertTrue(all == 6 && lit == 4, "Факелов " + all + ", горит " + lit);

        HallLayout altar = TrialHalls.build(level, DungeonTrial.ALTAR, origin);
        BlockPos goal = altar.markers(HallMarkers.ALTAR).getFirst(), at = altar.spawn();
        while (at.getX() < goal.getX() - 1) {
            BlockPos next = at.east();
            // Ступень не выше полублока: ищем пол на этой высоте или на блок выше
            if (!level.getBlockState(next).getCollisionShape(level, next).isEmpty() && level.getBlockState(next).isCollisionShapeFullBlock(level, next)) next = next.above();
            helper.assertTrue(level.getBlockState(next.above()).getCollisionShape(level, next.above()).isEmpty(), "Путь к алтарю перекрыт у " + next.subtract(origin));
            at = next;
        }
        helper.assertTrue(Math.abs(at.getY() - goal.getY()) <= 1, "К алтарю ведут ступени");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void hallStyleTogglesDoorsAndPlates(GameTestHelper helper) {
        AsciiHall tiny = new AsciiHall("test/tiny", 0, Map.of('a', HallMarkers.PLATE + "a", 'A', HallMarkers.DOOR + "a"),
                HallStyle.PURGATORY, "SaA");
        BlockPos origin = helper.absolutePos(new BlockPos(1, 2, 2));
        HallLayout hall = tiny.place(helper.getLevel(), origin);
        BlockPos door = hall.markers(HallMarkers.DOOR + "a").get(0);
        BlockPos plate = hall.markers(HallMarkers.PLATE + "a").get(0);
        helper.assertTrue(helper.getLevel().getBlockState(door).is(Blocks.PURPLE_STAINED_GLASS), "Дверь после постройки закрыта");
        helper.assertTrue(helper.getLevel().getBlockState(plate.below()).is(Blocks.CHISELED_POLISHED_BLACKSTONE), "Плита на месте");
        hall.setDoor(helper.getLevel(), HallMarkers.DOOR + "a", true);
        helper.assertTrue(helper.getLevel().getBlockState(door).isAir(), "Открытая дверь пропускает");
        helper.assertTrue(TrialHalls.hallFor(helper.getLevel(), DungeonTrial.SHADOW) == GeneratedHalls.SHADOW,
                "Без структуры автора ставится временный зал");
        helper.succeed();
    }

    /** Клетки плана, достижимые от точки появления; дверь проходима, если {@code doorOpen} её пропускает. */
    private static Set<BlockPos> reach(AsciiHall hall, BlockPos spawn, Predicate<String> doorOpen) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        BlockPos start = new BlockPos(spawn.getX(), 0, spawn.getZ());
        seen.add(start);
        queue.add(start);
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            for (int[] d : dirs) {
                int x = p.getX() + d[0];
                int z = p.getZ() + d[1];
                if (!hall.walkable(x, z)) continue;
                String kind = hall.markerOf(hall.at(x, z));
                boolean isDoor = kind != null
                        && (kind.startsWith(HallMarkers.DOOR) || kind.startsWith(HallMarkers.TIMED_DOOR));
                if (isDoor && !doorOpen.test(kind)) continue;
                BlockPos n = new BlockPos(x, 0, z);
                if (seen.add(n)) queue.add(n);
            }
        }
        return seen;
    }

    private static boolean touches(Set<BlockPos> cells, BlockPos target) {
        for (BlockPos c : cells) {
            if (Math.abs(c.getX() - target.getX()) + Math.abs(c.getZ() - target.getZ()) <= 1) return true;
        }
        return false;
    }

    private static BlockPos exit(HallLayout layout) {
        BlockPos e = layout.markers(HallMarkers.EXIT).get(0);
        return new BlockPos(e.getX(), 0, e.getZ());
    }

    // ==================== МЕЧ ====================

    @GameTest(template = PLATFORM)
    public static void moonSwordBreaksBoatWithDrop(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack sword = new ItemStack(com.moonDark.item.Items.MOONDARK_SWORD.get());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, sword);
        // Тестовый игрок не тикает, поэтому урон меча применяем сами, как это сделал бы тик
        sword.forEachModifier(net.minecraft.world.entity.EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            var instance = player.getAttribute(attribute);
            if (instance != null) instance.addOrUpdateTransientModifier(modifier);
        });
        net.minecraft.world.entity.vehicle.Boat boat = helper.spawn(net.minecraft.world.entity.EntityType.BOAT, CENTER);
        for (int i = 0; i < 10 && boat.isAlive(); i++) player.attack(boat);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(!boat.isAlive(), "Лодка сломана");
            helper.assertItemEntityPresent(Items.OAK_BOAT, CENTER, 3.0);
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void classDistributionModes(GameTestHelper helper) {
        var mode = com.moonDark.config.MoonDarkConfig.CLASS_DISTRIBUTION;
        var limit = com.moonDark.config.MoonDarkConfig.CLASS_LIMITS.get(PlayerClass.CONTRACTOR);
        var oldMode = mode.get();
        int oldLimit = limit.get();
        Player a = helper.makeMockPlayer(GameType.SURVIVAL);
        Player b = helper.makeMockPlayer(GameType.SURVIVAL);
        Player c = helper.makeMockPlayer(GameType.SURVIVAL);
        try {
            mode.set(com.moonDark.playerclass.ClassDistribution.LIMITED);
            limit.set(2);
            helper.assertTrue(PlayerClasses.assign(a, server(helper), PlayerClass.CONTRACTOR) == PlayerClasses.AssignResult.OK, "Первый");
            helper.assertTrue(PlayerClasses.assign(b, server(helper), PlayerClass.CONTRACTOR) == PlayerClasses.AssignResult.OK, "Второй в лимите 2");
            helper.assertTrue(PlayerClasses.assign(c, server(helper), PlayerClass.CONTRACTOR) == PlayerClasses.AssignResult.TAKEN, "Третий сверх лимита");
            mode.set(com.moonDark.playerclass.ClassDistribution.UNLIMITED);
            helper.assertTrue(PlayerClasses.assign(c, server(helper), PlayerClass.CONTRACTOR) == PlayerClasses.AssignResult.OK, "Без лимита — можно");
        } finally {
            PlayerClasses.reset(a, server(helper));
            PlayerClasses.reset(b, server(helper));
            PlayerClasses.reset(c, server(helper));
            mode.set(oldMode);
            limit.set(oldLimit);
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void armyLimitsComeFromConfigAndTree(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        MonarchManager.setLevel(player, 1);
        for (int level : new int[]{1, 100}) {
            MonarchManager.setLevel(player, level);
            var limits = com.moonDark.stats.ArmyManager.getArmy(player);
            helper.assertTrue(limits.getMaxCollectionSize() == 5 && limits.getMaxBossCollectionSize() == 1,
                    "Уровень " + level + " без дерева — 5 мест и 1 для босса");
        }
        var base = com.moonDark.config.MoonDarkConfig.ARMY_LIMIT_BASE;
        var bosses = com.moonDark.config.MoonDarkConfig.ARMY_BOSS_LIMIT_BASE;
        try {
            base.set(12);
            bosses.set(3);
            var limits = com.moonDark.stats.ArmyManager.getArmy(player);
            helper.assertTrue(limits.getMaxCollectionSize() == 12 && limits.getMaxBossCollectionSize() == 3, "Старт равен значениям конфига");
        } finally {
            base.set(5);
            bosses.set(1);
        }
        helper.assertTrue(com.moonDark.stats.ArmyManager.getArmy(player).getMaxEliteOnField() == 0, "На поле без лимита");

        net.minecraft.nbt.CompoundTag old = new net.minecraft.nbt.CompoundTag();
        old.putInt("MaxCollectionSize", 40);
        com.moonDark.stats.ShadowArmy army = new com.moonDark.stats.ShadowArmy(old);
        army.setLevelCollectionLimit(5);
        helper.assertTrue(army.getMaxCollectionSize() == 15, "Старые доп. слоты (40 − 30) сохраняются бонусом");

        float b1 = com.moonDark.item.MoonDark.MoonDarkSword.monarchBonus(1);
        float b10 = com.moonDark.item.MoonDark.MoonDarkSword.monarchBonus(10);
        helper.assertTrue(Math.abs(b1 - 5.5F) < 1e-4 && Math.abs(b10 - 28F) < 1e-4, "Бонус меча 3 + 2,5×уровень: " + b1 + ", " + b10);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void skillsFollowMonarchProgress(GameTestHelper helper) {
        var stats = new MonarchStats();
        stats.learn(WarriorSkill.RAIN);
        stats.resetTree();
        CompoundTag tag = new CompoundTag();
        stats.save(tag);
        var copy = new MonarchStats();
        copy.load(tag);
        helper.assertTrue(copy.knows(WarriorSkill.RAIN) && !copy.knows(WarriorSkill.VOLLEY),
                "Сохраняются только изученные навыки, отдельно от дерева игрока");
        copy.reset();
        helper.assertTrue(!copy.knows(WarriorSkill.RAIN), "Смена класса сбрасывает исследования");
        copy.load(tag);
        tag.remove("WarriorSkills");
        copy.load(tag);
        helper.assertTrue(!copy.knows(WarriorSkill.RAIN), "В старом сохранении исследования пусты");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void mageStartsWithOneSkull(GameTestHelper helper) {
        var mage = helper.spawn(ModEntities.SHADOW_MAGE.get(), CENTER);
        var victim = helper.spawn(net.minecraft.world.entity.EntityType.HUSK, CENTER.east());
        mage.performRangedAttack(victim, 1);
        for (int i = 0; i < com.moonDark.entity.shadowType.ShadowMageEntity.CAST_TICK; i++) mage.tick(); // череп летит в конце замаха
        var shots = helper.getLevel().getEntitiesOfClass(com.moonDark.entity.projectile.ShadowSkullProjectile.class,
                mage.getBoundingBox().inflate(3), shot -> shot.getOwner() == mage);
        helper.assertTrue(shots.size() == 1 && !mage.isAueAttacking(), "Маг без исследований стреляет одним черепом");
        shots.forEach(net.minecraft.world.entity.Entity::discard);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void warriorRolesFollowGameMap(GameTestHelper helper) {
        var level = helper.getLevel();
        java.util.function.Function<net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.LivingEntity>,
                com.moonDark.entity.ShadowRole> role = type -> com.moonDark.utils.ShadowRoles.determine(type.create(level));
        helper.assertTrue(role.apply(net.minecraft.world.entity.EntityType.WITCH) == com.moonDark.entity.ShadowRole.HEALER, "Ведьма — целитель (тег)");
        helper.assertTrue(role.apply(net.minecraft.world.entity.EntityType.EVOKER) == com.moonDark.entity.ShadowRole.HEALER, "Эвокер — целитель (тег)");
        helper.assertTrue(role.apply(net.minecraft.world.entity.EntityType.SKELETON) == com.moonDark.entity.ShadowRole.MAGE, "Скелет - маг по JSON");
        helper.assertTrue(role.apply(net.minecraft.world.entity.EntityType.IRON_GOLEM) == com.moonDark.entity.ShadowRole.TANK, "Железный голем — танк по JSON");
        helper.assertTrue(role.apply(net.minecraft.world.entity.EntityType.RAVAGER) == com.moonDark.entity.ShadowRole.TANK, "Разоритель — танк по JSON");
        helper.assertTrue(role.apply(net.minecraft.world.entity.EntityType.ZOMBIE) == com.moonDark.entity.ShadowRole.SWORDSMAN, "Зомби — мечник");
        helper.assertTrue(role.apply(net.minecraft.world.entity.EntityType.VILLAGER) == com.moonDark.entity.ShadowRole.CRAFTSMAN, "Житель — ремесленник по JSON");
        helper.assertTrue(role.apply(net.minecraft.world.entity.EntityType.POLAR_BEAR) == com.moonDark.entity.ShadowRole.UNASSIGNED, "Здоровье и размер роль не назначают");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void assignedTemplatesSurviveCollection(GameTestHelper helper) {
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        for (var type : java.util.List.of(net.minecraft.world.entity.EntityType.ZOMBIE, net.minecraft.world.entity.EntityType.SKELETON,
                net.minecraft.world.entity.EntityType.WITCH, net.minecraft.world.entity.EntityType.IRON_GOLEM, net.minecraft.world.entity.EntityType.VILLAGER)) {
            var source = type.create(helper.getLevel());
            source.setPos(helper.absolutePos(CENTER).getCenter());
            var warrior = com.moonDark.army.ShadowConversion.convert(source, owner);
            var expected = source instanceof net.minecraft.world.entity.monster.Skeleton ? ModEntities.SHADOW_MAGE.get()
                    : source instanceof net.minecraft.world.entity.monster.Witch ? ModEntities.SHADOW_HEALER.get()
                    : source instanceof net.minecraft.world.entity.animal.IronGolem ? ModEntities.SHADOW_TANK.get()
                    : source instanceof net.minecraft.world.entity.npc.Villager ? ModEntities.SHADOW_ARTISAN.get() : ModEntities.SHADOW_WARRIOR.get();
            helper.assertTrue(warrior.getType() == expected, "Подготовленный воин из JSON");
            var record = new com.moonDark.stats.ShadowRecord(warrior, "assigned");
            warrior.discard();
            var copy = new com.moonDark.stats.ShadowRecord(record.save());
            helper.assertTrue(net.minecraft.world.entity.EntityType.getKey(source.getType()).toString().equals(copy.getSourceType())
                    && copy.getSourceNbt() == null, "Запись хранит происхождение, не подменяя шаблон оригиналом");
            var elite = com.moonDark.army.ShadowConversion.createElite(copy, helper.getLevel(), owner);
            helper.assertTrue(elite.getType() == expected && com.moonDark.army.Warriors.role(elite) == record.getRole(),
                    "Тип и класс сохраняются при повторном призыве");
            helper.assertTrue(owner.getUUID().equals(com.moonDark.army.Warriors.owner(elite)), "Владелец сохранён");
            elite.discard();
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void templateRemembersBossOrigin(GameTestHelper helper) {
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        var warrior = ModEntities.SHADOW_WARRIOR.get().create(helper.getLevel());
        warrior.setOwner(owner);
        warrior.setOrigin("moon_dark:komandor_avtomat", true);
        var record = new com.moonDark.stats.ShadowRecord(warrior, "boss");
        var copy = new com.moonDark.stats.ShadowRecord(record.save());
        var elite = com.moonDark.army.ShadowConversion.createElite(copy, helper.getLevel(), owner);
        helper.assertTrue(copy.isBoss() && com.moonDark.player.MonarchLeveling.isBoss(elite),
                "Босс в виде шаблона сохраняет отдельный лимит и время восстановления");
        helper.assertTrue(elite instanceof com.moonDark.entity.ShadowEntity shadow
                && "moon_dark:komandor_avtomat".equals(shadow.sourceId()), "Тип босса сохранён");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void amuletSplitsLethalBlow(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setHealth(player.getMaxHealth()); // 20
        var army = com.moonDark.stats.ArmyManager.getArmy(player);
        var strong = helper.spawn(ModEntities.SHADOW_WARRIOR.get(), CENTER);
        var weak = helper.spawn(ModEntities.SHADOW_WARRIOR.get(), CENTER.east());
        for (var w : java.util.List.of(strong, weak)) {
            w.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
            w.setOwner(player);
            w.setRecordId(w == strong ? "strong" : "weak");
            army.getEliteWarriors().add(w);
        }
        strong.setHealth(50);
        weak.setHealth(20);

        // Удар 100 при 20 здоровья: игрок платит 25% (5), крепкий воин принимает 50 и гибнет,
        // слабый — 20 и гибнет, остаток 25 возвращается игроку: итого 30
        float toPlayer = com.moonDark.player.MonarchDefense.absorbWithAmulet(player, 100);
        helper.assertTrue(Math.abs(toPlayer - 30) < 1e-3, "Игроку остаётся 5 + 25: " + toPlayer);
        helper.assertTrue(!strong.isAlive() && !weak.isAlive(), "Оба воина приняли удар и погибли");

        // Удар 30: игрок 5, воин принимает 25 из своих 100 — игрок получает только плату
        var fresh = helper.spawn(ModEntities.SHADOW_WARRIOR.get(), CENTER.west());
        fresh.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
        fresh.setHealth(100);
        fresh.setOwner(player);
        fresh.setRecordId("fresh");
        army.getEliteWarriors().clear();
        army.getEliteWarriors().add(fresh);
        float paid = com.moonDark.player.MonarchDefense.absorbWithAmulet(player, 30);
        helper.assertTrue(Math.abs(paid - 5) < 1e-3 && Math.abs(fresh.getHealth() - 75) < 1e-3,
                "Игрок платит 5, воин теряет 25: " + paid + ", " + fresh.getHealth());

        player.setHealth(5);
        helper.assertTrue(com.moonDark.player.MonarchDefense.absorbWithAmulet(player, 30) < 0,
                "При здоровье ≤ 25% оплатить нельзя");
        army.getEliteWarriors().clear();
        helper.assertTrue(Math.abs(com.moonDark.player.MonarchDefense.auraLimit(100) - 10) < 1e-9, "Пробуждённая аура без узлов — 10 на любом уровне");
        helper.succeed();
    }

    // ==================== ВЗЛОМ (этап 3а) ====================

    @GameTest(template = PLATFORM)
    public static void hackKeepsOriginalMob(GameTestHelper helper) {
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        var skeleton = helper.spawn(net.minecraft.world.entity.EntityType.STRAY, CENTER);
        skeleton.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));

        var warrior = com.moonDark.army.ShadowConversion.convert(skeleton, owner);
        helper.assertTrue(warrior.getType() == net.minecraft.world.entity.EntityType.STRAY,
                "Скелет остаётся скелетом (родные анимации и стрельба): " + warrior.getType());
        helper.assertTrue(warrior.getMainHandItem().is(Items.BOW), "Снаряжение оригинала сохраняется");
        helper.assertTrue(owner.getUUID().equals(com.moonDark.army.Warriors.owner(warrior)), "Воин верен владельцу");
        helper.assertTrue(com.moonDark.hackvisual.ShadowMark.isMarked(warrior), "Воин теневой на вид (вариант А)");
        helper.assertTrue(com.moonDark.army.Warriors.role(warrior) == com.moonDark.entity.ShadowRole.UNASSIGNED, "Лук не назначает класс");
        helper.assertTrue(warrior.isPersistenceRequired(), "Воин не деспаунится");
        helper.assertTrue(com.moonDark.army.Warriors.isAlly(warrior, owner), "Владелец — свой");

        // Запись коллекции хранит тип и облик, призыв возрождает того же скелета с луком
        var record = new com.moonDark.stats.ShadowRecord(warrior, "skeleton_test");
        helper.assertTrue("minecraft:stray".equals(record.getSourceType()), "Запись помнит тип: " + record.getSourceType());
        var copy = com.moonDark.stats.ShadowRecord.class.cast(new com.moonDark.stats.ShadowRecord(record.save()));
        var elite = com.moonDark.army.ShadowConversion.createElite(copy, helper.getLevel(), owner);
        helper.assertTrue(elite.getType() == net.minecraft.world.entity.EntityType.STRAY && elite.getMainHandItem().is(Items.BOW),
                "Коллекционный воин — тот же скелет с луком");
        helper.assertTrue("skeleton_test".equals(com.moonDark.army.Warriors.recordId(elite)), "Коллекционный воин знает свою запись");
        warrior.discard();
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void hackedZombieIsNotHostileToOwner(GameTestHelper helper) {
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        var zombie = helper.spawn(net.minecraft.world.entity.EntityType.ZOMBIE, CENTER);
        var warrior = com.moonDark.army.ShadowConversion.convert(zombie, owner);
        warrior.setTarget(owner);
        helper.assertTrue(warrior.getTarget() != owner, "Воин не может выбрать целью владельца");
        var enemy = helper.spawn(net.minecraft.world.entity.EntityType.HUSK, CENTER.east());
        warrior.setTarget(enemy);
        helper.assertTrue(warrior.getTarget() == enemy, "Враждебный моб — допустимая цель");
        warrior.discard();
        helper.succeed();
    }
}
