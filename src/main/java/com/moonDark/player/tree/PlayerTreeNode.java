package com.moonDark.player.tree;

import org.jetbrains.annotations.Nullable;

/**
 * Узлы дерева развития игрока (правки 3, п. 4.1–4.2): три ветви по три узла.
 * Узел открывается, когда в предыдущий узел ветви вложено {@link #parentRank()} очков.
 * Всего очков на все узлы — 95, у Монарха 100 уровня их 99: к концу игры дерево почти полное,
 * а до того игрок выбирает, что качать. Числа — TODO(balance).
 */
public enum PlayerTreeNode {
    // Натиск: урон в ближнем бою
    STRENGTH("strength", Branch.ASSAULT, 0, 20, 0.02, null, 0, "minecraft:iron_sword"),
    FEROCITY("ferocity", Branch.ASSAULT, 1, 10, 0.02, STRENGTH, 5, "minecraft:golden_sword"),
    LIFESTEAL("lifesteal", Branch.ASSAULT, 2, 5, 0.02, FEROCITY, 3, "minecraft:ghast_tear"),
    // Оборона: живучесть
    VITALITY("vitality", Branch.FORTITUDE, 0, 20, 1.0, null, 0, "minecraft:golden_apple"),
    TOUGHNESS("toughness", Branch.FORTITUDE, 1, 10, 0.5, VITALITY, 5, "minecraft:iron_chestplate"),
    STEADFAST("steadfast", Branch.FORTITUDE, 2, 5, 0.1, TOUGHNESS, 3, "minecraft:shield"),
    // Тень: подвижность, армия, аура
    SWIFTNESS("swiftness", Branch.SHADOW, 0, 10, 0.02, null, 0, "minecraft:feather"),
    QUICK_RETURN("quick_return", Branch.SHADOW, 1, 5, 0.08, SWIFTNESS, 3, "minecraft:clock"),
    DEEP_AURA("deep_aura", Branch.SHADOW, 2, 10, 1.0, QUICK_RETURN, 2, "minecraft:amethyst_shard");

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
    private final PlayerTreeNode parent;
    private final int parentRank;
    private final String icon;

    PlayerTreeNode(String id, Branch branch, int tier, int maxRank, double perRank, @Nullable PlayerTreeNode parent,
                   int parentRank, String icon) {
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

    public int tier() {
        return tier;
    }

    public int maxRank() {
        return maxRank;
    }

    public double perRank() {
        return perRank;
    }

    @Nullable
    public PlayerTreeNode parent() {
        return parent;
    }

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
    public static PlayerTreeNode byId(String id) {
        for (PlayerTreeNode node : values()) if (node.id.equals(id)) return node;
        return null;
    }
}
