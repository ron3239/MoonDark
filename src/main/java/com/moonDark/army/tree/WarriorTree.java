package com.moonDark.army.tree;

import com.moonDark.MoonDark;
import com.moonDark.player.MonarchManager;
import com.moonDark.stats.ShadowRecord;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/**
 * Правила дерева развития: очки, доступность узлов и итоговые прибавки.
 * <p>
 * Очки: каждый уровень Монарха даёт каждому воину коллекции одно очко развития
 * (TODO(balance): {@link #POINTS_PER_LEVEL}). Игрок распределяет их отдельно для каждого воина;
 * вложенное хранится в записи воина ({@link ShadowRecord}).
 */
public final class WarriorTree {

    public static final int POINTS_PER_LEVEL = 1;
    /** Добивание: цель слабее этой доли здоровья. */
    public static final double EXECUTE_THRESHOLD = 0.35;

    private static final ResourceLocation ARMOR_ID = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "tree_plating");
    private static final ResourceLocation KNOCKBACK_ID = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "tree_steadfast");
    private static final ResourceLocation SPEED_ID = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "tree_swiftness");

    private WarriorTree() {
    }

    /** Всего очков у каждого воина владельца (сервер или клиент — по стороне игрока). */
    public static int totalPoints(Player owner) {
        int level = owner.level().isClientSide ? MonarchManager.getClientStats(owner).getLevel() : MonarchManager.get(owner).getLevel();
        return Math.max(0, level) * POINTS_PER_LEVEL;
    }

    public static int freePoints(ShadowRecord record, Player owner) {
        return Math.max(0, totalPoints(owner) - record.getTreeSpent());
    }

    public enum State {
        /** Родитель не прокачан до нужного числа очков. */
        LOCKED,
        /** Можно вложить очко. */
        AVAILABLE,
        /** Открыт, но очков нет. */
        NO_POINTS,
        /** Вложено максимальное число очков. */
        MAXED
    }

    public static State state(ShadowRecord record, TreeNode node, int freePoints) {
        int rank = record.getTreeRank(node);
        if (rank >= node.maxRank()) return State.MAXED;
        if (!unlocked(record, node)) return State.LOCKED;
        return freePoints > 0 ? State.AVAILABLE : State.NO_POINTS;
    }

    public static boolean unlocked(ShadowRecord record, TreeNode node) {
        return node.parent() == null || record.getTreeRank(node.parent()) >= node.parentRank();
    }

    /** Прибавка узла сейчас (rank × perRank). */
    public static double value(ShadowRecord record, TreeNode node) {
        return record.getTreeRank(node) * node.perRank();
    }

    public static double damageBonus(ShadowRecord record) {
        return value(record, TreeNode.STRENGTH);
    }

    public static double healthBonus(ShadowRecord record) {
        return value(record, TreeNode.VITALITY);
    }

    /** Доля нанесённого урона, которая лечит воина. */
    public static double lifesteal(ShadowRecord record) {
        return value(record, TreeNode.LIFESTEAL);
    }

    /** Прибавка к урону по цели слабее {@link #EXECUTE_THRESHOLD}. */
    public static double executeBonus(ShadowRecord record) {
        return value(record, TreeNode.EXECUTE);
    }

    /** Множитель перезарядки после гибели (не меньше 0,25). */
    public static double cooldownMultiplier(ShadowRecord record) {
        return Math.max(0.25, 1.0 - value(record, TreeNode.QUICK_RETURN));
    }

    public static double xpMultiplier(ShadowRecord record) {
        return 1.0 + value(record, TreeNode.TEMPERING);
    }

    /**
     * Броня, стойкость к отбрасыванию и скорость — модификаторы атрибутов. Постоянные, чтобы
     * пережить выгрузку чанка; при каждом применении заменяются (повторно не складываются).
     */
    public static void applyAttributes(LivingEntity warrior, ShadowRecord record) {
        modifier(warrior, Attributes.ARMOR, ARMOR_ID, value(record, TreeNode.PLATING), AttributeModifier.Operation.ADD_VALUE);
        modifier(warrior, Attributes.KNOCKBACK_RESISTANCE, KNOCKBACK_ID, value(record, TreeNode.STEADFAST), AttributeModifier.Operation.ADD_VALUE);
        modifier(warrior, Attributes.MOVEMENT_SPEED, SPEED_ID, value(record, TreeNode.SWIFTNESS), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    }

    private static void modifier(LivingEntity warrior, Holder<Attribute> attribute, ResourceLocation id, double amount,
                                 AttributeModifier.Operation operation) {
        AttributeInstance instance = warrior.getAttribute(attribute);
        if (instance == null) return;
        instance.removeModifier(id);
        if (amount != 0) instance.addPermanentModifier(new AttributeModifier(id, amount, operation));
    }
}
