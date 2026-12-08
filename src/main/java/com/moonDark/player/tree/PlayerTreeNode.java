package com.moonDark.player.tree;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Узлы дерева развития Монарха (правки 8: настоящее дерево с ветвями и развилками).
 * <p>
 * Дерево растёт слева направо от «Сердца тени»: столбец — глубина, строка — место по вертикали.
 * Три ствола — Натиск и Охота сверху, Тень и Легион посередине, Оборона снизу. Узел открывается,
 * когда <b>все</b> его родители вложены до конца; у ключевых узлов родителей два-три — нужно
 * вкладываться в несколько направлений. Некоторые прибавки встречаются дважды: «Сила II»,
 * «Ширь легиона II» и т. п. дальше по другим ветвям.
 * <p>
 * Цена ранга — 1, 2 или 3 очка. Полная стоимость дерева равна очкам на 100 уровне
 * ({@link PlayerTree#totalPoints(int)}: по очку за уровень и ещё очко за каждые 10 уровней) —
 * к 100 уровню Монарх может собрать всё (проверяется игровым тестом).
 */
public enum PlayerTreeNode {
    // ===== Корень =====
    HEART("heart", Branch.SHADOW, Effect.MAX_HEALTH, 1, 2.0, 1, 0, 3, "minecraft:heart_of_the_sea"),

    // ===== Натиск и Охота (верхний ствол) =====
    STRENGTH("strength", Branch.ASSAULT, Effect.MELEE_DAMAGE, 5, 0.03, 1, 1, 1, "minecraft:iron_sword", "heart"),
    FEROCITY("ferocity", Branch.ASSAULT, Effect.ATTACK_SPEED, 4, 0.05, 1, 2, 0, "minecraft:golden_sword", "strength"),
    HARVEST("harvest", Branch.HUNT, Effect.XP, 5, 0.08, 1, 2, 2, "minecraft:experience_bottle", "strength"),
    STRENGTH_II("strength_ii", Branch.ASSAULT, Effect.MELEE_DAMAGE, 5, 0.03, 1, 3, 0, "minecraft:diamond_sword", "ferocity"),
    INSTINCT("instinct", Branch.HUNT, Effect.HACK, 4, 0.0625, 1, 3, 2, "minecraft:echo_shard", "harvest"),
    EXECUTION("execution", Branch.HUNT, Effect.EXECUTION, 3, 0.10, 2, 4, 1, "minecraft:netherite_axe", "strength_ii", "instinct"),
    LIFESTEAL("lifesteal", Branch.ASSAULT, Effect.LIFESTEAL, 3, 0.03, 2, 5, 0, "minecraft:ghast_tear", "execution"),
    INSTINCT_II("instinct_ii", Branch.HUNT, Effect.HACK, 4, 0.0625, 1, 5, 2, "minecraft:sculk_catalyst", "execution"),
    MONARCH_BLADE("monarch_blade", Branch.ASSAULT, Effect.MELEE_DAMAGE, 1, 0.10, 3, 6, 1, "minecraft:netherite_sword", "lifesteal", "instinct_ii"),

    // ===== Тень и Легион (средний ствол) =====
    LEGION_SIZE("legion_size", Branch.LEGION, Effect.ARMY_LIMIT, 2, 1.0, 1, 1, 3, "minecraft:ender_chest", "heart"),
    SHADOW_FLESH("shadow_flesh", Branch.LEGION, Effect.WARRIOR_HEALTH, 4, 0.025, 1, 2, 3, "minecraft:bone", "legion_size"),
    SHADOW_BLADE("shadow_blade", Branch.LEGION, Effect.WARRIOR_DAMAGE, 5, 0.02, 1, 3, 3, "minecraft:stone_sword", "shadow_flesh"),
    LEGION_SIZE_II("legion_size_ii", Branch.LEGION, Effect.ARMY_LIMIT, 2, 1.0, 2, 4, 3, "minecraft:shulker_box", "shadow_blade"),
    SHADOW_FLESH_II("shadow_flesh_ii", Branch.LEGION, Effect.WARRIOR_HEALTH, 5, 0.02, 1, 5, 3, "minecraft:bone_block", "legion_size_ii"),
    SHADOW_BLADE_II("shadow_blade_ii", Branch.LEGION, Effect.WARRIOR_DAMAGE, 5, 0.02, 1, 5, 4, "minecraft:netherite_scrap", "legion_size_ii"),
    LEGION_LORD("legion_lord", Branch.LEGION, Effect.ARMY_LIMIT, 1, 1.0, 3, 6, 3, "minecraft:wither_skeleton_skull", "shadow_flesh_ii", "shadow_blade_ii"),

    // ===== Оборона (нижний ствол) =====
    VITALITY("vitality", Branch.FORTITUDE, Effect.MAX_HEALTH, 5, 2.0, 1, 1, 5, "minecraft:golden_apple", "heart"),
    SWIFTNESS("swiftness", Branch.SHADOW, Effect.MOVE_SPEED, 4, 0.05, 1, 2, 4, "minecraft:feather", "vitality"),
    TOUGHNESS("toughness", Branch.FORTITUDE, Effect.TOUGHNESS, 4, 1.0, 1, 2, 6, "minecraft:iron_chestplate", "vitality"),
    QUICK_RETURN("quick_return", Branch.SHADOW, Effect.COOLDOWN, 4, 0.10, 1, 3, 4, "minecraft:clock", "swiftness"),
    VITALITY_II("vitality_ii", Branch.FORTITUDE, Effect.MAX_HEALTH, 4, 2.0, 1, 3, 6, "minecraft:enchanted_golden_apple", "toughness"),
    DEEP_AURA("deep_aura", Branch.SHADOW, Effect.AURA, 5, 2.0, 1, 4, 5, "minecraft:amethyst_shard", "quick_return", "vitality_ii"),
    STEADFAST("steadfast", Branch.FORTITUDE, Effect.KNOCKBACK, 3, 0.15, 2, 5, 6, "minecraft:shield", "deep_aura"),
    BASTION("bastion", Branch.FORTITUDE, Effect.TOUGHNESS, 1, 2.0, 3, 6, 5, "minecraft:netherite_chestplate", "steadfast", "deep_aura"),

    // ===== Вершина: нужны все три ключевых узла =====
    VOID_CROWN("void_crown", Branch.CROWN, Effect.WARRIOR_HEALTH, 1, 0.05, 3, 7, 3, "minecraft:dragon_head",
            "monarch_blade", "legion_lord", "bastion") {
        @Override
        public Effect secondEffect() {
            return Effect.WARRIOR_DAMAGE;
        }
    };

    /** Ствол — цвет и подпись в окне. */
    public enum Branch {
        ASSAULT(0xFFE07050), HUNT(0xFF70C090), LEGION(0xFFB080FF), SHADOW(0xFF80A0E0), FORTITUDE(0xFFE0B050), CROWN(0xFFFFE070);

        private final int color;

        Branch(int color) {
            this.color = color;
        }

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public int color() {
            return color;
        }
    }

    /** Что даёт ранг. Одна прибавка может быть у нескольких узлов — они складываются. */
    public enum Effect {
        MELEE_DAMAGE(true), ATTACK_SPEED(true), LIFESTEAL(true), MAX_HEALTH(false), TOUGHNESS(false),
        KNOCKBACK(false), MOVE_SPEED(true), COOLDOWN(true), AURA(false), XP(true), EXECUTION(true), HACK(true),
        WARRIOR_HEALTH(true), WARRIOR_DAMAGE(true), ARMY_LIMIT(false);

        private final boolean percent;

        Effect(boolean percent) {
            this.percent = percent;
        }

        public boolean percent() {
            return percent;
        }

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private final String id;
    private final Branch branch;
    private final Effect effect;
    private final int maxRank;
    private final double perRank;
    private final int cost;
    private final int col;
    private final int row;
    private final String icon;
    private final String[] parentIds;
    private List<PlayerTreeNode> parents;

    PlayerTreeNode(String id, Branch branch, Effect effect, int maxRank, double perRank, int cost, int col, int row,
                   String icon, String... parentIds) {
        this.id = id;
        this.branch = branch;
        this.effect = effect;
        this.maxRank = maxRank;
        this.perRank = perRank;
        this.cost = cost;
        this.col = col;
        this.row = row;
        this.icon = icon;
        this.parentIds = parentIds;
    }

    public String id() {
        return id;
    }

    public Branch branch() {
        return branch;
    }

    public Effect effect() {
        return effect;
    }

    /** Вторая прибавка того же размера (только у вершины); null — нет. */
    @Nullable
    public Effect secondEffect() {
        return null;
    }

    public int maxRank() {
        return maxRank;
    }

    public double perRank() {
        return perRank;
    }

    /** Очков за один ранг. */
    public int cost() {
        return cost;
    }

    /** Столбец (глубина) в окне. */
    public int col() {
        return col;
    }

    /** Строка в окне. */
    public int row() {
        return row;
    }

    public String icon() {
        return icon;
    }

    /** Узлы, которые нужно вложить до конца, чтобы открыть этот. */
    public List<PlayerTreeNode> parents() {
        if (parents == null) {
            List<PlayerTreeNode> out = new ArrayList<>();
            for (String pid : parentIds) out.add(byId(pid));
            parents = List.copyOf(out);
        }
        return parents;
    }

    public String translationKey() {
        return "tree.moon_dark." + id;
    }

    /** Полная стоимость дерева в очках. */
    public static int fullCost() {
        int sum = 0;
        for (PlayerTreeNode n : values()) sum += n.maxRank * n.cost;
        return sum;
    }

    @Nullable
    public static PlayerTreeNode byId(String id) {
        for (PlayerTreeNode node : values()) if (node.id.equals(id)) return node;
        return null;
    }
}
