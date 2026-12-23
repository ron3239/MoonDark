package com.moonDark.domain;

import com.moonDark.MoonDark;
import com.moonDark.army.WarriorSkill;
import com.moonDark.entity.ShadowAssignments;
import com.moonDark.entity.ShadowRole;
import com.moonDark.item.ShadowGear;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Хозяйство владений без мира и игрока: заказы, цены, изучение, назначения классов. */
@GameTestHolder(MoonDark.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DomainGameTests {

    private static final String PLATFORM = "gametest/platform_5x5";

    private DomainGameTests() {
    }

    private static DomainManager.Plot plot(Building b, ShadowRole worker) {
        DomainManager.Plot plot = new DomainManager.Plot(0);
        b.level = 1;
        plot.buildings.put(b.id, b);
        b.workers.add(new Building.Worker("w", worker));
        return plot;
    }

    private static Building building(BuildingType type) {
        return new Building(1, type, 0, 0, 0);
    }

    private static int run(GameTestHelper helper, DomainManager.Plot plot, Building b, int max) {
        int n = 0;
        while (n < max && !b.transmuteTarget.isEmpty()) {
            DomainLogic.produce(helper.getLevel().getServer(), plot, b);
            n++;
        }
        return n;
    }

    @GameTest(template = PLATFORM)
    public static void forgeOrderIsMadeExactly(GameTestHelper helper) {
        Building b = building(BuildingType.FORGE);
        DomainManager.Plot plot = plot(b, ShadowRole.SWORDSMAN);
        ForgeRecipes.Recipe sword = ForgeRecipes.all().stream().filter(r -> r.grade() == ShadowGear.Grade.DUSK && r.piece() == ShadowGear.Piece.SWORD).findFirst().orElseThrow();
        sword.cost().forEach((r, n) -> plot.storage.add(r, n * 3L, 100000));
        Production.order(plot, b, sword.id(), 2);
        helper.assertTrue(Production.problem(plot, b, 0, false) == null, "Кузня с ресурсами не простаивает");
        run(helper, plot, b, 100000);
        helper.assertTrue(plot.storage.goods(sword.item()) == 2, "Скованы два меча: " + plot.storage.goods(sword.item()));
        sword.cost().forEach((r, n) -> helper.assertTrue(plot.storage.get(r) == n, "Осталось на один меч: " + r + " " + plot.storage.get(r)));
        // Не хватает ресурсов: здание называет причину, а не молчит
        plot.storage.take(sword.cost());
        Production.order(plot, b, sword.id(), 1);
        DomainLogic.produce(helper.getLevel().getServer(), plot, b);
        helper.assertTrue(Production.problem(plot, b, 0, false) != null, "Причина простоя названа");
        // Остановка на полпути возвращает взятое
        plot.storage.refund(sword.cost());
        DomainLogic.produce(helper.getLevel().getServer(), plot, b);
        helper.assertTrue(!plot.storage.has(sword.cost()), "Ресурсы взяты в начале ковки");
        Production.stop(plot, b);
        helper.assertTrue(plot.storage.has(sword.cost()), "Остановка вернула ресурсы");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void transmuterFillsResources(GameTestHelper helper) {
        Building b = building(BuildingType.TRANSMUTER);
        DomainManager.Plot plot = plot(b, ShadowRole.CRAFTSMAN);
        int rate = Transmutation.rate("minecraft:iron_ingot", false);
        helper.assertTrue(rate > 0, "Железо превращается");
        plot.storage.add(DomainResource.DARK_MATTER, rate * 3L + 1, 100000);
        Production.order(plot, b, "minecraft:iron_ingot", 3);
        run(helper, plot, b, 100000);
        helper.assertTrue(plot.storage.get(DomainResource.IRON) == 3, "Железо легло в ресурс: " + plot.storage.get(DomainResource.IRON));
        helper.assertTrue(plot.storage.goods(Items.IRON_INGOT) == 0, "Отдельной строки нет");
        helper.assertTrue(plot.storage.get(DomainResource.DARK_MATTER) == 1, "Списана точная цена: " + plot.storage.get(DomainResource.DARK_MATTER));
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void transmutationPricesAreSane(GameTestHelper helper) {
        int iron = Transmutation.rate("minecraft:iron_ingot", false), diamond = Transmutation.rate("minecraft:diamond", false);
        int netherite = Transmutation.rate("minecraft:netherite_scrap", false);
        helper.assertTrue(iron < diamond && diamond < netherite, "Чем лучше материал, тем дороже: " + iron + ", " + diamond + ", " + netherite);
        for (Item item : Transmutation.targets(false)) {
            helper.assertTrue(Transmutation.rate(BuiltInRegistries.ITEM.getKey(item).toString(), false) > 0, "Цена есть у " + item);
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void researchTakesTimeAndWorkers(GameTestHelper helper) {
        int[] seconds = new int[2];
        for (int i = 0; i < 2; i++) {
            Building b = building(BuildingType.SCRIPTORIUM);
            DomainManager.Plot plot = plot(b, ShadowRole.SWORDSMAN);
            if (i == 1) b.workers.add(new Building.Worker("w2", ShadowRole.SWORDSMAN));
            b.transmuteTarget = WarriorSkill.RAIN.id;
            b.paid = WarriorSkill.RAIN.pearls;
            seconds[i] = run(helper, plot, b, 1000000);
            helper.assertTrue(plot.researched.contains(WarriorSkill.RAIN.id), "Навык изучен");
            helper.assertTrue(plot.storage.get(DomainResource.VOID_PEARL) == 0, "Жемчужины потрачены");
        }
        helper.assertTrue(seconds[0] > 60 && seconds[1] < seconds[0], "Вдвоём быстрее: " + seconds[0] + " и " + seconds[1]);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void classesComeOnlyFromAssignments(GameTestHelper helper) {
        helper.assertTrue(ShadowAssignments.role(EntityType.ZOMBIE) == ShadowRole.SWORDSMAN, "Зомби — мечник");
        helper.assertTrue(ShadowAssignments.role(EntityType.SKELETON) == ShadowRole.MAGE, "Скелет — маг");
        for (EntityType<?> none : new EntityType<?>[]{EntityType.HUSK, EntityType.PILLAGER, EntityType.WITHER_SKELETON}) {
            ShadowRole role = ShadowAssignments.role(none);
            helper.assertTrue(role == null || role == ShadowRole.UNASSIGNED, "Без записи класса нет: " + none);
        }
        helper.succeed();
    }
}
