package com.moonDark.gametest;

import com.moonDark.MoonDark;
import com.moonDark.attachment.ModAttachments;
import com.moonDark.attachment.DreamData;
import com.moonDark.dungeon.DungeonSession;
import com.moonDark.dungeon.DungeonTrial;
import com.moonDark.dungeon.InventoryStash;
import com.moonDark.dungeon.chess.CalculationRounds;
import com.moonDark.dungeon.chess.ChessPieceType;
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
        helper.assertTrue(stats.getLevel() == 0, "Новый игрок начинает с уровня 0");

        stats.addXp(100);
        helper.assertTrue(stats.getLevel() >= 1, "100 XP должны дать хотя бы 1 уровень");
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
        helper.assertTrue(MonarchManager.get(player).getLevel() == 0, "После сброса уровень обнулён");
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
        helper.assertTrue(MonarchManager.get(veteran).getLevel() > 0, "Миграция не сбрасывает прогресс");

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
        dream.setDayCount(42);
        dream.setDustActive(true);
        helper.assertTrue(dream.isDreamReady(40), "С пылью на 42-й день сон готов");

        dream.setDreamTriggered(true);
        dream.failAndRollback(10);
        helper.assertTrue(dream.getDayCount() == 32, "Счётчик откатился на 10 дней");
        helper.assertTrue(!dream.isDustActive() && !dream.isDreamTriggered(), "Пыль сгорела, вход снова открыт");
        helper.assertTrue(!dream.isDreamReady(40), "До 40-го дня войти нельзя");

        DreamData noDust = new DreamData();
        noDust.setDayCount(50);
        helper.assertTrue(!noDust.isDreamReady(40), "Без пыли сон не открывает Чистилище");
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
        for (ChessPieceType type : CalculationRounds.pieces(1)) {
            helper.assertTrue(type == ChessPieceType.PAWN, "Учебный раунд — только пешки");
        }
        boolean queenSeen = false;
        for (int round = 1; round <= CalculationRounds.count(); round++) {
            for (ChessPieceType type : CalculationRounds.pieces(round)) {
                if (type == ChessPieceType.QUEEN) queenSeen = true;
            }
        }
        helper.assertTrue(queenSeen, "Ферзь участвует в испытании");
        helper.assertTrue(CalculationRounds.pieces(7).length > 0, "После последнего раунда состав повторяется");
        helper.succeed();
    }
}
