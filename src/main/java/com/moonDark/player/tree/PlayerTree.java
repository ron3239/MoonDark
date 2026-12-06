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
 * Дерево развития игрока (правки 3, п. 4.1–4.3): каждый полученный уровень — одно очко,
 * игрок вкладывает очки в узлы, вложения хранятся в {@link MonarchStats} и переживают смерть.
 * <p>
 * Уровни пока есть только у Монарха (В10: уровень игрока — уровень его класса), поэтому дерево
 * работает у Монарха. Прибавки не повторяют рост Монарха по уровню (броня, здоровье, регенерация,
 * аура): это отдельный выбор игрока поверх него. Прибавки — временные модификаторы атрибутов,
 * пересчитываются раз в секунду и сразу после вложения, поэтому после смерти не теряются
 * и не накапливаются.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID)
public final class PlayerTree {

    public enum State { LOCKED, AVAILABLE, NO_POINTS, MAXED }

    private static final ResourceLocation DAMAGE_ID = id("tree_strength");
    private static final ResourceLocation ATTACK_SPEED_ID = id("tree_ferocity");
    private static final ResourceLocation HEALTH_ID = id("tree_vitality");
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

    /** Очков за уровни: по одному за каждый полученный уровень (на 1 уровне — 0). */
    public static int totalPoints(int level) {
        return Math.max(0, level - 1);
    }

    public static int totalPoints(MonarchStats stats) {
        return totalPoints(stats.getLevel());
    }

    public static int freePoints(MonarchStats stats) {
        return Math.max(0, totalPoints(stats) - stats.getTreeSpent());
    }

    public static boolean unlocked(MonarchStats stats, PlayerTreeNode node) {
        return node.parent() == null || stats.getTreeRank(node.parent()) >= node.parentRank();
    }

    public static State state(MonarchStats stats, PlayerTreeNode node) {
        if (stats.getTreeRank(node) >= node.maxRank()) return State.MAXED;
        if (!unlocked(stats, node)) return State.LOCKED;
        return freePoints(stats) > 0 ? State.AVAILABLE : State.NO_POINTS;
    }

    public static double value(MonarchStats stats, PlayerTreeNode node) {
        return stats.getTreeRank(node) * node.perRank();
    }

    /**
     * Вложить очко (сервер). @return вложено ли
     */
    public static boolean invest(ServerPlayer player, PlayerTreeNode node) {
        if (!PlayerClasses.isMonarch(player)) return false;
        MonarchStats stats = MonarchManager.get(player);
        if (state(stats, node) != State.AVAILABLE) return false;
        stats.setTreeRank(node, stats.getTreeRank(node) + 1);
        apply(player);
        return true;
    }

    public static void reset(ServerPlayer player) {
        MonarchManager.get(player).resetTree();
        apply(player);
    }

    // ===== Эффекты =====

    /** Множитель перезарядки воинов коллекции («Зов тени»). */
    public static double cooldownMultiplier(Player owner) {
        return Math.max(0.25, 1 - value(stats(owner), PlayerTreeNode.QUICK_RETURN));
    }

    /** Прибавка к пределу ауры Монарха («Глубокая аура»). */
    public static double auraBonus(Player player) {
        return value(stats(player), PlayerTreeNode.DEEP_AURA);
    }

    /** Модификаторы атрибутов по вложениям; у игрока без уровней (не Монарх) — сняты. */
    public static void apply(Player player) {
        MonarchStats stats = MonarchManager.get(player);
        boolean active = PlayerClasses.isMonarch(player);
        set(player, Attributes.ATTACK_DAMAGE, DAMAGE_ID, active ? value(stats, PlayerTreeNode.STRENGTH) : 0,
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(player, Attributes.ATTACK_SPEED, ATTACK_SPEED_ID, active ? value(stats, PlayerTreeNode.FEROCITY) : 0,
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(player, Attributes.MAX_HEALTH, HEALTH_ID, active ? value(stats, PlayerTreeNode.VITALITY) : 0,
                AttributeModifier.Operation.ADD_VALUE);
        set(player, Attributes.ARMOR_TOUGHNESS, TOUGHNESS_ID, active ? value(stats, PlayerTreeNode.TOUGHNESS) : 0,
                AttributeModifier.Operation.ADD_VALUE);
        set(player, Attributes.KNOCKBACK_RESISTANCE, KNOCKBACK_ID, active ? value(stats, PlayerTreeNode.STEADFAST) : 0,
                AttributeModifier.Operation.ADD_VALUE);
        set(player, Attributes.MOVEMENT_SPEED, SPEED_ID, active ? value(stats, PlayerTreeNode.SWIFTNESS) : 0,
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(player, Attributes.MAX_ABSORPTION, AURA_ID, active ? value(stats, PlayerTreeNode.DEEP_AURA) : 0,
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
        double bonus = value(MonarchManager.get(player), PlayerTreeNode.EXECUTION);
        if (bonus > 0) event.setAmount((float) (event.getAmount() * (1 + bonus)));
    }

    /** Порог «Казни»: доля здоровья цели. */
    public static final double EXECUTE_THRESHOLD = 0.35;

    /** «Вампиризм»: удар в ближнем бою лечит игрока на долю нанесённого урона. */
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post event) {
        if (!(event.getSource().getEntity() instanceof Player player) || event.getSource().getDirectEntity() != player) return;
        if (player.level().isClientSide || event.getNewDamage() <= 0 || !PlayerClasses.isMonarch(player)) return;
        double share = value(MonarchManager.get(player), PlayerTreeNode.LIFESTEAL);
        if (share > 0 && player.isAlive()) player.heal((float) (event.getNewDamage() * share));
    }
}
