package com.moonDark.player.tree;

import com.moonDark.MoonDark;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import com.moonDark.playerclass.PlayerClasses;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Дерево развития игрока: каждый полученный уровень — одно очко, игрок изучает на них узлы
 * ({@link PlayerTreeNode}; один узел — одно изучение), изученное хранится в {@link MonarchStats} и переживают смерть.
 * <p>
 * Уровни пока есть только у Монарха (В10: уровень игрока — уровень его класса), поэтому дерево
 * работает у Монарха. Прибавки не повторяют рост Монарха по уровню (броня, здоровье, регенерация,
 * аура): это отдельный выбор игрока поверх него. Прибавки — временные модификаторы атрибутов,
 * пересчитываются раз в секунду и сразу после вложения, поэтому после смерти не теряются
 * и не накапливаются.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID)
public final class PlayerTree {

    /**
     * LOCKED — не изучены родители или узел ещё скрыт ({@link #visible}), LEVEL — мал уровень,
     * NO_POINTS — не хватает очков, AVAILABLE — можно изучить, LEARNED — изучен.
     */
    public enum State { LOCKED, LEVEL, NO_POINTS, AVAILABLE, LEARNED }

    private static final ResourceLocation DAMAGE_ID = id("tree_strength");
    private static final ResourceLocation ATTACK_SPEED_ID = id("tree_ferocity");
    private static final ResourceLocation HEALTH_ID = id("tree_vitality");
    private static final ResourceLocation ARMOR_ID = id("tree_armor");
    private static final ResourceLocation TOUGHNESS_ID = id("tree_toughness");
    private static final ResourceLocation KNOCKBACK_ID = id("tree_steadfast");
    private static final ResourceLocation SPEED_ID = id("tree_swiftness");
    private static final ResourceLocation AURA_ID = id("tree_deep_aura");

    private PlayerTree() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, path);
    }

    /** Данные с деревом: на сервере — настоящие, на клиенте — синхронизированная копия. */
    public static MonarchStats stats(Player player) {
        return player.level().isClientSide ? MonarchManager.getClientStats(player) : MonarchManager.get(player);
    }

    /**
     * Очков к уровню (правки 8): по одному за каждый полученный уровень и ещё одно за каждые
     * 10 уровней. На 100 уровне — 109, ровно столько стоит всё дерево ({@link PlayerTreeNode#fullCost()}).
     */
    public static int totalPoints(int level) {
        return Math.max(0, level - 1) + Math.max(0, level) / 10;
    }

    public static int totalPoints(MonarchStats stats) {
        return totalPoints(stats.getLevel());
    }

    public static int freePoints(MonarchStats stats) {
        return Math.max(0, totalPoints(stats) - stats.getTreeSpent());
    }

    /** Есть ли узел в дереве: «Аура» и всё, что от неё зависит, появляются вместе с ней. */
    public static boolean visible(MonarchStats stats, PlayerTreeNode node) {
        return node != PlayerTreeNode.AURA && !node.needsAura() || stats.hasNode(PlayerTreeNode.AURA);
    }

    /** Открыт, когда изучены все родители. */
    public static boolean unlocked(MonarchStats stats, PlayerTreeNode node) {
        for (PlayerTreeNode parent : node.parents()) if (!stats.hasNode(parent)) return false;
        return true;
    }

    public static State state(MonarchStats stats, PlayerTreeNode node) {
        if (stats.hasNode(node)) return State.LEARNED;
        if (!visible(stats, node) || !unlocked(stats, node)) return State.LOCKED;
        if (stats.getLevel() < node.level()) return State.LEVEL;
        return freePoints(stats) >= node.cost() ? State.AVAILABLE : State.NO_POINTS;
    }

    /** Сумма прибавки по всем изученным узлам. */
    public static double sum(MonarchStats stats, PlayerTreeNode.Effect effect) {
        return stats.treeSum(effect);
    }

    /** Изучен ли узел-способность: работает только у Монарха. */
    public static boolean has(Player player, PlayerTreeNode node) {
        return PlayerClasses.isMonarch(player) && stats(player).hasNode(node);
    }

    /** Изучить узел за очки (сервер). @return изучен ли */
    public static boolean learn(ServerPlayer player, PlayerTreeNode node) {
        if (!PlayerClasses.isMonarch(player)) return false;
        MonarchStats stats = MonarchManager.get(player);
        if (state(stats, node) != State.AVAILABLE) return false;
        stats.learnNode(node);
        apply(player);
        if (node.ability()) com.moonDark.effects.MoonEffects.abilityLearned(player);
        return true;
    }

    /** Открыть узел без очков и условий: «Аура» — предметом, перенос старых сохранений, команды и проверки. */
    public static void grant(ServerPlayer player, PlayerTreeNode... nodes) {
        MonarchStats stats = MonarchManager.get(player);
        for (PlayerTreeNode node : nodes) stats.grantNode(node);
        apply(player);
        MonarchManager.syncToClient(player);
        stats.markClean();
    }

    public static void reset(ServerPlayer player) {
        MonarchManager.get(player).resetTree();
        apply(player);
    }

    // ===== Эффекты =====

    /** Множитель перезарядки воинов коллекции («Зов тени»). */
    public static double cooldownMultiplier(Player owner) {
        return Math.max(0.25, 1 - sum(stats(owner), PlayerTreeNode.Effect.COOLDOWN));
    }

    /** Прибавка к пределу ауры Монарха («Запас ауры», «Плотная аура»). */
    public static double auraBonus(Player player) {
        return sum(stats(player), PlayerTreeNode.Effect.AURA);
    }

    /** Модификаторы атрибутов по вложениям; у игрока без уровней (не Монарх) — сняты. */
    public static void apply(Player player) {
        MonarchStats stats = MonarchManager.get(player);
        boolean active = PlayerClasses.isMonarch(player);
        set(player, Attributes.ATTACK_DAMAGE, DAMAGE_ID, active ? sum(stats, PlayerTreeNode.Effect.MELEE_DAMAGE) : 0,
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(player, Attributes.ATTACK_SPEED, ATTACK_SPEED_ID, active ? sum(stats, PlayerTreeNode.Effect.ATTACK_SPEED) : 0,
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(player, Attributes.MAX_HEALTH, HEALTH_ID, active ? sum(stats, PlayerTreeNode.Effect.MAX_HEALTH) : 0,
                AttributeModifier.Operation.ADD_VALUE);
        set(player, Attributes.ARMOR, ARMOR_ID, active ? sum(stats, PlayerTreeNode.Effect.ARMOR) : 0,
                AttributeModifier.Operation.ADD_VALUE);
        set(player, Attributes.ARMOR_TOUGHNESS, TOUGHNESS_ID, active ? sum(stats, PlayerTreeNode.Effect.TOUGHNESS) : 0,
                AttributeModifier.Operation.ADD_VALUE);
        set(player, Attributes.KNOCKBACK_RESISTANCE, KNOCKBACK_ID, active ? sum(stats, PlayerTreeNode.Effect.KNOCKBACK) : 0,
                AttributeModifier.Operation.ADD_VALUE);
        set(player, Attributes.MOVEMENT_SPEED, SPEED_ID, active ? sum(stats, PlayerTreeNode.Effect.MOVE_SPEED) : 0,
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(player, Attributes.MAX_ABSORPTION, AURA_ID, active ? sum(stats, PlayerTreeNode.Effect.AURA) : 0,
                AttributeModifier.Operation.ADD_VALUE);
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
    }

    private static void set(Player player, Holder<Attribute> attribute, ResourceLocation id, double amount,
                            AttributeModifier.Operation operation) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        AttributeModifier current = instance.getModifier(id);
        if (amount <= 0) {
            if (current != null) instance.removeModifier(id);
            return;
        }
        if (current == null || current.amount() != amount) {
            instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, operation));
        }
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (!player.level().isClientSide && player.tickCount % 20 == 5) apply(player);
    }

    /** «Казнь»: удар игрока по цели, у которой меньше 35% здоровья, сильнее. */
    @SubscribeEvent
    public static void onIncoming(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof Player player) || player.level().isClientSide) return;
        if (!PlayerClasses.isMonarch(player)) return;
        net.minecraft.world.entity.LivingEntity target = event.getEntity();
        if (target.getHealth() > target.getMaxHealth() * EXECUTE_THRESHOLD) return;
        double bonus = sum(MonarchManager.get(player), PlayerTreeNode.Effect.EXECUTION);
        if (bonus > 0) event.setAmount((float) (event.getAmount() * (1 + bonus)));
    }

    /** Порог «Казни»: доля здоровья цели. */
    public static final double EXECUTE_THRESHOLD = 0.35;

    /** «Вампиризм»: удар в ближнем бою лечит игрока на долю нанесённого урона. */
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post event) {
        if (!(event.getSource().getEntity() instanceof Player player) || event.getSource().getDirectEntity() != player) return;
        if (player.level().isClientSide || event.getNewDamage() <= 0 || !PlayerClasses.isMonarch(player)) return;
        double share = sum(MonarchManager.get(player), PlayerTreeNode.Effect.LIFESTEAL);
        if (share > 0 && player.isAlive()) player.heal((float) (event.getNewDamage() * share));
    }
}
