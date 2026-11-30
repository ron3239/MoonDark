package com.moonDark.gametest;

import com.moonDark.MoonDark;
import com.moonDark.attachment.ModAttachments;
import com.moonDark.entity.ModEntities;
import com.moonDark.entity.WarriorType;
import com.moonDark.player.MonarchStats;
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
}
