package com.moonDark.army.tree;

import org.jetbrains.annotations.Nullable;

/**
 * Узлы дерева развития теневого воина. Три ветви по три узла, каждый следующий открывается,
 * когда в предыдущий вложено нужное число очков.
 * <p>
 * Не дублирует работающие системы: ранги и Монарх уже дают урон и здоровье автоматически —
 * здесь это выбор игрока поверх них; лечение союзников есть у целителя, поэтому самолечения
 * (регенерации) в дереве нет. Числа — TODO(balance).
 */
public enum TreeNode {
    // Натиск
    STRENGTH("strength", Branch.ASSAULT, 0, 20, 0.03, null, 0, "minecraft:iron_sword"),
    LIFESTEAL("lifesteal", Branch.ASSAULT, 1, 5, 0.03, STRENGTH, 5, "minecraft:ghast_tear"),
    EXECUTE("execute", Branch.ASSAULT, 2, 5, 0.08, LIFESTEAL, 2, "minecraft:netherite_axe"),
    // Стойкость
    VITALITY("vitality", Branch.FORTITUDE, 0, 20, 0.04, null, 0, "minecraft:golden_apple"),
    PLATING("plating", Branch.FORTITUDE, 1, 10, 1.0, VITALITY, 5, "minecraft:iron_chestplate"),
    STEADFAST("steadfast", Branch.FORTITUDE, 2, 5, 0.1, PLATING, 3, "minecraft:shield"),
    // Тень
    SWIFTNESS("swiftness", Branch.SHADOW, 0, 5, 0.04, null, 0, "minecraft:feather"),
    QUICK_RETURN("quick_return", Branch.SHADOW, 1, 5, 0.1, SWIFTNESS, 2, "minecraft:clock"),
    TEMPERING("tempering", Branch.SHADOW, 2, 5, 0.15, QUICK_RETURN, 2, "minecraft:experience_bottle");

    public enum Branch {
        ASSAULT, FORTITUDE, SHADOW;

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private final String id;
    private final Branch branch;
    private final int tier;
    private final int maxRank;
    private final double perRank;
    @Nullable
    private final TreeNode parent;
    private final int parentRank;
    private final String icon;

    TreeNode(String id, Branch branch, int tier, int maxRank, double perRank, @Nullable TreeNode parent, int parentRank, String icon) {
        this.id = id;
        this.branch = branch;
        this.tier = tier;
        this.maxRank = maxRank;
        this.perRank = perRank;
        this.parent = parent;
        this.parentRank = parentRank;
        this.icon = icon;
    }

    public String id() {
        return id;
    }

    public Branch branch() {
        return branch;
    }

    /** Ряд в ветви: 0 — корень. */
    public int tier() {
        return tier;
    }

    public int maxRank() {
        return maxRank;
    }

    /** Прибавка за одно очко (доля или единицы — см. описание узла). */
    public double perRank() {
        return perRank;
    }

    @Nullable
    public TreeNode parent() {
        return parent;
    }

    /** Сколько очков нужно в родителе, чтобы узел открылся. */
    public int parentRank() {
        return parentRank;
    }

    public String icon() {
        return icon;
    }

    public String translationKey() {
        return "tree.moon_dark." + id;
    }

    @Nullable
    public static TreeNode byId(String id) {
        for (TreeNode node : values()) {
            if (node.id.equals(id)) return node;
        }
        return null;
    }
}
