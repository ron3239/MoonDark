package com.moonDark.player.tree;

import com.mojang.authlib.GameProfile;
import com.moonDark.MoonDark;
import com.moonDark.ability.slash.SlashEntity;
import com.moonDark.ability.slash.Slashes;
import com.moonDark.entity.ShadowRole;
import com.moonDark.player.MonarchDefense;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import com.moonDark.playerclass.PlayerClass;
import com.moonDark.playerclass.PlayerClasses;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Проверки дерева развития (правки 4) и способности «Разрезы». */
@GameTestHolder(MoonDark.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TreeGameTests {

    private static final String PLATFORM = "gametest/platform_5x5";

    private static PlayerTreeNode node(String id) {
        PlayerTreeNode n = PlayerTreeNode.byId(id);
        if (n == null) throw new IllegalStateException("Нет узла " + id);
        return n;
    }

    /** Изучить всё, что открыто, пока хватает очков. */
    private static void learnAll(MonarchStats stats) {
        boolean progress = true;
        while (progress) {
            progress = false;
            for (PlayerTreeNode n : PlayerTreeNode.values()) {
                if (PlayerTree.state(stats, n) != PlayerTree.State.AVAILABLE) continue;
                stats.learnNode(n);
                progress = true;
            }
        }
    }

    /** Ветви открыты сразу, узлы ауры — только вместе с ней; цепочка идёт по порядку; узлу нужны все родители и уровень. */
    @GameTest(template = PLATFORM)
    public static void treeStartsFromAura(GameTestHelper helper) {
        MonarchStats stats = new MonarchStats();
        stats.setLevel(100);
        for (PlayerTreeNode n : PlayerTreeNode.values()) {
            boolean bound = n == PlayerTreeNode.AURA || n.needsAura();
            helper.assertTrue(PlayerTree.visible(stats, n) != bound, "До пробуждения Ауры узел " + n + (bound ? " скрыт" : " виден"));
            PlayerTree.State want = !bound && n.parents().isEmpty() ? PlayerTree.State.AVAILABLE : PlayerTree.State.LOCKED;
            helper.assertTrue(PlayerTree.state(stats, n) == want, "До пробуждения Ауры: " + n + " = " + PlayerTree.state(stats, n));
        }
        MonarchStats plain = new MonarchStats();
        plain.setLevel(100);
        learnAll(plain);
        for (PlayerTreeNode n : PlayerTreeNode.values()) {
            helper.assertTrue(plain.hasNode(n) == PlayerTree.visible(plain, n), "Без Ауры изучается всё, что видно: " + n);
        }
        stats.grantNode(PlayerTreeNode.AURA);
        helper.assertTrue(stats.getTreeSpent() == 0, "Аура очков не стоит");
        helper.assertTrue(PlayerTree.state(stats, node("health_1")) == PlayerTree.State.AVAILABLE, "Первый узел ветви открыт");
        helper.assertTrue(PlayerTree.state(stats, node("health_2")) == PlayerTree.State.LOCKED, "Второй — только после первого");
        stats.learnNode(node("health_1"));
        helper.assertTrue(PlayerTree.state(stats, node("health_1")) == PlayerTree.State.LEARNED, "Один узел — одно изучение");
        helper.assertTrue(PlayerTree.state(stats, node("health_2")) == PlayerTree.State.AVAILABLE, "Второй открылся");
        // Перемычке нужны оба родителя
        PlayerTreeNode banner = node("banner");
        helper.assertTrue(banner.parents().size() == 2, "У перемычки два родителя");
        stats.learnNode(banner.parents().get(0));
        helper.assertTrue(PlayerTree.state(stats, banner) == PlayerTree.State.LOCKED, "Одного родителя мало");
        stats.learnNode(banner.parents().get(1));
        helper.assertTrue(PlayerTree.state(stats, banner) == PlayerTree.State.AVAILABLE, "Оба родителя — открыта");
        // Уровень
        MonarchStats low = new MonarchStats();
        low.setLevel(PlayerTreeNode.DOMAIN.level() - 1);
        helper.assertTrue(PlayerTree.state(low, PlayerTreeNode.DOMAIN) == PlayerTree.State.LEVEL, "Владения раньше уровня закрыты");
        low.setLevel(PlayerTreeNode.DOMAIN.level());
        helper.assertTrue(PlayerTree.state(low, PlayerTreeNode.DOMAIN) == PlayerTree.State.AVAILABLE, "На своём уровне — открыты без Ауры");
        helper.succeed();
    }

    /** На 100 уровне очков ровно на всё дерево; узлы не лежат друг на друге. */
    @GameTest(template = PLATFORM)
    public static void fullTreeAtLevel100(GameTestHelper helper) {
        MonarchStats stats = new MonarchStats();
        stats.setLevel(100);
        double hack = stats.getHackChance();
        helper.assertTrue(PlayerTreeNode.fullCost() == PlayerTree.totalPoints(100), "Цена дерева " + PlayerTreeNode.fullCost()
                + " = очкам на 100 уровне " + PlayerTree.totalPoints(100));
        stats.grantNode(PlayerTreeNode.AURA);
        learnAll(stats);
        for (PlayerTreeNode n : PlayerTreeNode.values()) helper.assertTrue(stats.hasNode(n), "Узел изучен: " + n);
        helper.assertTrue(PlayerTree.freePoints(stats) == 0, "Очков не осталось: " + PlayerTree.freePoints(stats));
        helper.assertTrue(Math.abs(stats.treeSum(PlayerTreeNode.Effect.MAX_HEALTH) - 2.5) < 1e-9, "10 узлов здоровья по 0,25");
        helper.assertTrue(stats.getArmyLimit() == 30 && stats.getBossLimit() == 6,
                "Коллекция с полным деревом — 30 и 6: " + stats.getArmyLimit() + " и " + stats.getBossLimit());
        helper.assertTrue(stats.getHackChance() <= 1 && stats.getHackChance() >= hack, "Шанс взлома не выше 100%: " + stats.getHackChance());
        double golem = 100 * (1 + stats.getHealthBonus()) * ShadowRole.TANK.healthMultiplier();
        helper.assertTrue(golem <= 300, "Голем-танк не сильнее 300 ❤: " + golem);
        List<PlayerTreeNode> all = PlayerTreeNode.values();
        for (int i = 0; i < all.size(); i++) {
            for (int j = i + 1; j < all.size(); j++) {
                double d = Math.hypot(all.get(i).x() - all.get(j).x(), all.get(i).y() - all.get(j).y());
                helper.assertTrue(d >= 18, "Узлы " + all.get(i) + " и " + all.get(j) + " слишком близко: " + d);
            }
        }
        // Сохранение и загрузка
        CompoundTag tag = new CompoundTag();
        stats.save(tag);
        MonarchStats loaded = new MonarchStats();
        loaded.load(tag);
        helper.assertTrue(loaded.getTreeSpent() == stats.getTreeSpent() && loaded.getTreeCount() == all.size() - 1, "Дерево переживает сохранение");
        // Сброс: Аура и Владения остаются
        loaded.resetTree();
        helper.assertTrue(loaded.hasNode(PlayerTreeNode.AURA) && loaded.hasNode(PlayerTreeNode.DOMAIN) && loaded.getTreeCount() == 1,
                "После сброса остаются Аура и Владения: " + loaded.getTreeCount());
        loaded.setLevel(1);
        helper.assertTrue(loaded.getTreeSpent() == 0, "Уровень понижен — потраченного нет");
        helper.succeed();
    }

    /** Дерево с рангами из старого сохранения: способности остаются, вложенное переходит в узлы той же прибавки. */
    @GameTest(template = PLATFORM)
    public static void oldTreeMigrates(GameTestHelper helper) {
        CompoundTag tag = new CompoundTag();
        new MonarchStats().save(tag);
        tag.remove("TreeNodes");
        tag.remove("TreeGranted");
        tag.putInt("MonarchLevel", 20);
        tag.putInt("TreeVersion", 2);
        CompoundTag old = new CompoundTag();
        old.putInt("heart", 1);
        old.putInt("strength", 5);
        old.putInt("ferocity", 4);
        old.putInt("vitality", 5);
        tag.put("Tree", old);
        MonarchStats stats = new MonarchStats();
        stats.load(tag);
        for (PlayerTreeNode n : List.of(PlayerTreeNode.AURA, PlayerTreeNode.CASTLING, PlayerTreeNode.AMULET, PlayerTreeNode.DOMAIN)) {
            helper.assertTrue(stats.hasNode(n), "Открытое уровнем не отнято: " + n);
        }
        helper.assertTrue(stats.hasNode(node("damage_5")) && !stats.hasNode(node("damage_6")), "5 рангов силы → 5 узлов урона");
        helper.assertTrue(stats.hasNode(node("attack_speed_4")), "4 ранга свирепости → 4 узла скорости атаки");
        helper.assertTrue(stats.hasNode(node("health_6")) && !stats.hasNode(node("health_7")), "6 очков здоровья → 6 узлов");
        helper.assertTrue(stats.getTreeSpent() == 15 && PlayerTree.freePoints(stats) == PlayerTree.totalPoints(20) - 15, "Очки не потеряны: " + stats.getTreeSpent());
        // Новый Монарх первого уровня ауру пробуждает сам
        CompoundTag fresh = new CompoundTag();
        fresh.putInt("MonarchLevel", 1);
        fresh.putInt("CurveVersion", 2);
        MonarchStats young = new MonarchStats();
        young.load(fresh);
        helper.assertFalse(young.hasNode(PlayerTreeNode.AURA), "На 1 уровне аура спит");
        helper.succeed();
    }

    private static ServerPlayer monarch(GameTestHelper helper, int level) {
        // FakePlayer: настоящий тестовый игрок не принимает пакеты мода
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "tree-test"));
        player.setPos(helper.absoluteVec(new Vec3(1.5, 3, 1.5)));
        PlayerClasses.assign(player, PlayerClass.MONARCH);
        MonarchManager.get(player).reset();
        MonarchManager.setLevel(player, level);
        return player;
    }

    private static void leave(ServerPlayer player) {
        PlayerClasses.assign(player, PlayerClass.NONE);
    }

    /** Ядро ауры пробуждает центр один раз; аура — 10 единиц, узлы запаса прибавляют. */
    @GameTest(template = PLATFORM, batch = "tree_player")
    public static void auraCoreAwakens(GameTestHelper helper) {
        ServerPlayer player = monarch(helper, 30);
        try {
            helper.assertTrue(MonarchDefense.auraLimit(player) == 0, "До пробуждения ауры нет");
            helper.assertTrue(PlayerTree.learn(player, node("damage_1")), "Ветви открыты и без ауры");
            helper.assertFalse(PlayerTree.learn(player, node("aura_capacity_1")), "Узлы ауры до пробуждения закрыты");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(com.moonDark.item.Items.AURA_CORE.get()));
            player.getMainHandItem().use(player.level(), player, InteractionHand.MAIN_HAND);
            helper.assertTrue(player.getMainHandItem().isEmpty(), "Ядро израсходовано");
            helper.assertTrue(MonarchDefense.auraLimit(player) == 10, "Аура — 10: " + MonarchDefense.auraLimit(player));
            helper.assertTrue(PlayerTree.learn(player, node("move_speed_1")) && PlayerTree.learn(player, node("move_speed_2"))
                    && PlayerTree.learn(player, node("aura_capacity_1")), "Ветвь «Тень» изучается");
            helper.assertFalse(PlayerTree.learn(player, node("aura_capacity_1")), "Второй раз узел не купить");
            helper.assertTrue(MonarchDefense.auraLimit(player) == 11, "Запас ауры прибавлен: " + MonarchDefense.auraLimit(player));
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(com.moonDark.item.Items.AURA_CORE.get()));
            player.getMainHandItem().use(player.level(), player, InteractionHand.MAIN_HAND);
            helper.assertFalse(player.getMainHandItem().isEmpty(), "Второе ядро не тратится");
        } finally {
            leave(player);
        }
        helper.succeed();
    }

    /** Разрез проходит сквозь первого моба, бьёт каждого один раз и не достаёт дальше двух блоков. */
    @GameTest(template = PLATFORM, batch = "tree_slash", timeoutTicks = 60)
    public static void slashPiercesAndStops(GameTestHelper helper) {
        ServerPlayer player = monarch(helper, 30);
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 3, 1.5));
        player.moveTo(at.x, at.y, at.z, 0, 0);
        PlayerTree.grant(player, PlayerTreeNode.SLASHES);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(com.moonDark.item.Items.MOONDARK_SWORD.get()));
        helper.assertTrue(Slashes.ready(player), "«Чёрная Луна» рассекает");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        helper.assertTrue(Slashes.ready(player), "Обычный меч рассекает");
        player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(12);
        List<Husk> husks = new ArrayList<>();
        for (double d : new double[]{1.0, 1.9, 3.0}) {
            Husk husk = EntityType.HUSK.create(helper.getLevel());
            husk.setNoAi(true);
            husk.setNoGravity(true);
            husk.getAttribute(Attributes.ARMOR).setBaseValue(0);
            husk.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
            husk.moveTo(at.x, at.y, at.z + d, 0, 0);
            helper.getLevel().addFreshEntity(husk);
            husks.add(husk);
        }
        float expected = SlashEntity.damage(player);
        SlashEntity.spawn(player, SlashEntity.Variant.CLAWS);
        helper.runAfterDelay(15, () -> {
            try {
                for (int i = 0; i < 2; i++) {
                    float lost = husks.get(i).getMaxHealth() - husks.get(i).getHealth();
                    helper.assertTrue(Math.abs(lost - expected) < 0.01, "Моб " + i + " получил один удар " + expected + ": " + lost);
                }
                helper.assertTrue(husks.get(2).getHealth() == husks.get(2).getMaxHealth(), "Дальше двух блоков разрез не достаёт: " + husks.get(2).getHealth() + ", " + husks.get(2).getLastDamageSource()
                        + (husks.get(2).getLastDamageSource() == null ? "" : " от " + husks.get(2).getLastDamageSource().getEntity()));
                helper.assertTrue(helper.getLevel().getEntitiesOfClass(SlashEntity.class, player.getBoundingBox().inflate(8)).isEmpty(), "Разрез погас");
            } finally {
                husks.forEach(net.minecraft.world.entity.Entity::discard);
                leave(player);
            }
            helper.succeed();
        });
    }
}
