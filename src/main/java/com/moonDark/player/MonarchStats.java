package com.moonDark.player;

import com.moonDark.army.WarriorSkill;
import com.moonDark.player.tree.PlayerTree;
import com.moonDark.player.tree.PlayerTreeNode;

import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;

/**
 * Прогресс Монарха (игрока).
 * <p>
 * Хранится в PersistentData игрока, как и ShadowArmy.
 * Содержит уровень, опыт и расчёт бонусов.
 */
public class MonarchStats {

    /** Версия кривой опыта в сохранении: 2 — уровни с 1 и опыт внутри уровня. */
    private static final int CURVE_VERSION = 2;

    private int level = MonarchLeveling.MIN_LEVEL;
    /** Опыт, набранный на текущем уровне. */
    private int xp = 0;
    private int totalXp = 0;
    private boolean dirty = false;
    /** Дерево развития: узлы, изученные за очки. */
    private final Set<PlayerTreeNode> tree = new LinkedHashSet<>();
    /** Узлы, открытые без очков: «Аура» (предметом) и то, что было у старых сохранений. */
    private final Set<PlayerTreeNode> granted = new LinkedHashSet<>();
    /** Суммы прибавок по изученным узлам; null — пересчитать. */
    private double[] treeSums;

    // ============================================================
    //  ГЕТТЕРЫ
    // ============================================================

    public int getLevel() {return level;}
    /** Опыт на текущем уровне. */
    public int getXp() {return xp;}
    public int getTotalXp() {return totalXp;}
    public int getMaxLevel() {return MonarchLeveling.MAX_LEVEL;}

    /** Сколько опыта осталось до следующего уровня, или -1 на максимуме. */
    public int getXpForNextLevel() {
        if (level >= MonarchLeveling.MAX_LEVEL) return -1;
        return MonarchLeveling.xpToNext(level) - xp;
    }

    public float getProgress() {
        if (level >= MonarchLeveling.MAX_LEVEL) return 1.0f;
        return (float) xp / Math.max(1, MonarchLeveling.xpToNext(level));
    }

    public boolean isDirty() { return dirty; }
    public void markClean() { dirty = false; }

    // ============================================================
    //  БОНУСЫ
    // ============================================================

    /**
     * Прибавка уровня Монарха к силе воинов (правки 8): 0,5% за уровень, +50% на 100 уровне.
     * Было 2% за уровень и множилось на ранг и роль — голем-танк выходил на 512 здоровья.
     */
    public static final double LEVEL_WARRIOR_BONUS = 0.005;

    /** Версия устройства дерева: 3 — узлы без рангов и «Аура» в центре (старые вложения переносит {@link #migrateTree}). */
    private static final int TREE_VERSION = 3;

    /** Бонус урона воинов: уровень + «Клинок воинов» дерева. Складывается с рангом, не множится. */
    public double getDamageBonus() {
        return level * LEVEL_WARRIOR_BONUS + PlayerTree.sum(this, PlayerTreeNode.Effect.WARRIOR_DAMAGE);
    }

    /** Бонус здоровья воинов: уровень + «Плоть воинов» дерева. Складывается с рангом, не множится. */
    public double getHealthBonus() {
        return level * LEVEL_WARRIOR_BONUS + PlayerTree.sum(this, PlayerTreeNode.Effect.WARRIOR_HEALTH);
    }

    /** Мест в коллекции: на старте из конфига (5), остальное — «Места в армии» дерева (до 30). Уровень мест не даёт. */
    public int getArmyLimit() {
        return MonarchLeveling.baseArmyLimit() + (int) Math.round(PlayerTree.sum(this, PlayerTreeNode.Effect.ARMY_LIMIT));
    }

    private double treeValue(PlayerTreeNode.Effect effect) {
        return PlayerTree.sum(this, effect);
    }

    /** Мест для боссов: на старте из конфига (1), остальное — «Места в армии» дерева (до 6). */
    public int getBossLimit() {
        return MonarchLeveling.baseBossLimit() + (int) Math.round(PlayerTree.sum(this, PlayerTreeNode.Effect.BOSS_LIMIT));
    }

    /** Шанс взлома на текущем уровне, 0…1. */
    public double getHackChance() {
        // «Чутьё взлома»: шанс уровня × (1 + прибавка), не выше 100%
        return Math.min(1.0, MonarchLeveling.hackChance(level) * (1 + treeValue(PlayerTreeNode.Effect.HACK)));
    }

    /** Множитель опыта Монарха («Опыт охотника»). */
    public double getXpMultiplier() {
        return 1 + treeValue(PlayerTreeNode.Effect.XP);
    }

    // ============================================================
    //  РАБОТА С XP
    // ============================================================

    /**
     * Добавить опыт.
     *
     * @return true, если уровень повысился
     */
    public boolean addXp(int amount) {
        if (amount <= 0) return false;
        if (promotionReady()) return false; // В14: сверх полной шкалы 49 уровня опыт не начисляется
        this.dirty = true;
        if (level >= MonarchLeveling.MAX_LEVEL) {
            this.totalXp += amount;
            return false;
        }
        this.xp += amount;
        boolean leveledUp = false;
        while (level < MonarchLeveling.MAX_LEVEL && xp >= MonarchLeveling.xpToNext(level)) {
            if (level == MonarchLeveling.PROMOTION_LEVEL) {
                // Порог: дальше — только Печатью Повышения, шкала остаётся полной
                int over = xp - MonarchLeveling.xpToNext(level);
                amount -= over;
                xp = MonarchLeveling.xpToNext(level);
                break;
            }
            xp -= MonarchLeveling.xpToNext(level);
            level++;
            leveledUp = true;
        }
        this.totalXp += amount;
        if (level >= MonarchLeveling.MAX_LEVEL) xp = 0;
        return leveledUp;
    }

    /** 49 уровень и полная шкала: дальше — только Печатью Повышения. */
    public boolean promotionReady() {
        return level == MonarchLeveling.PROMOTION_LEVEL && xp >= MonarchLeveling.xpToNext(level);
    }

    /** Повышение Печатью: 49 → 50. */
    public boolean promote() {
        if (!promotionReady()) return false;
        level = MonarchLeveling.PROMOTION_LEVEL + 1;
        xp = 0;
        dirty = true;
        return true;
    }

    /** Установить уровень (для команд): опыт внутри уровня обнуляется. */
    public void setLevel(int level) {
        this.level = Math.max(MonarchLeveling.MIN_LEVEL, Math.min(level, MonarchLeveling.MAX_LEVEL));
        this.xp = 0;
        // Уровень понижен ниже вложенного: очки возвращаются, дерево сбрасывается
        if (getTreeSpent() > PlayerTree.totalPoints(this.level)) resetTree();
        if (getTreeSpent() > PlayerTree.totalPoints(this.level)) forgetNodes();
        this.dirty = true;
    }

    /** Сбросить прогресс. */
    private final EnumSet<WarriorSkill> skills = EnumSet.noneOf(WarriorSkill.class);

    public boolean knows(WarriorSkill skill) {
        return skills.contains(skill);
    }

    public void learn(WarriorSkill skill) {
        if (skills.add(skill)) dirty = true;
    }

    public void reset() {
        skills.clear();
        this.level = MonarchLeveling.MIN_LEVEL;
        this.xp = 0;
        this.totalXp = 0;
        forgetNodes();
        granted.clear();
        this.dirty = true;
    }

    // ============================================================
    //  ДЕРЕВО РАЗВИТИЯ
    // ============================================================

    /** Изучен ли узел (за очки или открыт даром). */
    public boolean hasNode(PlayerTreeNode node) {
        return tree.contains(node) || granted.contains(node);
    }

    /** Записать узел изученным за очки. Условия проверяет {@link PlayerTree#learn}. */
    public void learnNode(PlayerTreeNode node) {
        if (granted.contains(node) || !tree.add(node)) return;
        treeSums = null;
        dirty = true;
    }

    /** Открыть узел без очков. */
    public void grantNode(PlayerTreeNode node) {
        tree.remove(node);
        granted.add(node);
        treeSums = null;
        dirty = true;
    }

    /** Потрачено очков. */
    public int getTreeSpent() {
        int sum = 0;
        for (PlayerTreeNode node : tree) sum += node.cost();
        return sum;
    }

    /** Изученных узлов, без центра. */
    public int getTreeCount() {
        return tree.size() + granted.size() - (granted.contains(PlayerTreeNode.AURA) ? 1 : 0);
    }

    /** Сумма прибавки по изученным узлам. */
    public double treeSum(PlayerTreeNode.Effect effect) {
        if (treeSums == null) {
            double[] sums = new double[PlayerTreeNode.Effect.values().length];
            for (Set<PlayerTreeNode> set : java.util.List.of(tree, granted))
                for (PlayerTreeNode node : set) node.effects().forEach((e, v) -> sums[e.ordinal()] += v);
            treeSums = sums;
        }
        return treeSums[effect.ordinal()];
    }

    /**
     * Сброс возвращает очки всех узлов, кроме «Владений»: иначе Замок и склад игрока стали бы недоступны.
     * «Аура» и открытое даром остаются.
     */
    public void resetTree() {
        boolean domain = tree.contains(PlayerTreeNode.DOMAIN);
        forgetNodes();
        if (domain) tree.add(PlayerTreeNode.DOMAIN);
    }

    private void forgetNodes() {
        tree.clear();
        treeSums = null;
        dirty = true;
    }

    /** Прибавка узлов дерева до правок 4 → чем она стала. Порядок — как шло старое дерево. */
    private static final Map<String, PlayerTreeNode.Effect> OLD_NODES = Map.ofEntries(
            Map.entry("heart", PlayerTreeNode.Effect.MAX_HEALTH), Map.entry("vitality", PlayerTreeNode.Effect.MAX_HEALTH),
            Map.entry("vitality_ii", PlayerTreeNode.Effect.MAX_HEALTH), Map.entry("strength", PlayerTreeNode.Effect.MELEE_DAMAGE),
            Map.entry("strength_ii", PlayerTreeNode.Effect.MELEE_DAMAGE), Map.entry("monarch_blade", PlayerTreeNode.Effect.MELEE_DAMAGE),
            Map.entry("ferocity", PlayerTreeNode.Effect.ATTACK_SPEED), Map.entry("execution", PlayerTreeNode.Effect.EXECUTION),
            Map.entry("lifesteal", PlayerTreeNode.Effect.LIFESTEAL), Map.entry("harvest", PlayerTreeNode.Effect.XP),
            Map.entry("instinct", PlayerTreeNode.Effect.HACK), Map.entry("instinct_ii", PlayerTreeNode.Effect.HACK),
            Map.entry("legion_size", PlayerTreeNode.Effect.ARMY_LIMIT), Map.entry("legion_size_ii", PlayerTreeNode.Effect.ARMY_LIMIT),
            Map.entry("legion_lord", PlayerTreeNode.Effect.ARMY_LIMIT), Map.entry("shadow_flesh", PlayerTreeNode.Effect.WARRIOR_HEALTH),
            Map.entry("shadow_flesh_ii", PlayerTreeNode.Effect.WARRIOR_HEALTH), Map.entry("shadow_blade", PlayerTreeNode.Effect.WARRIOR_DAMAGE),
            Map.entry("shadow_blade_ii", PlayerTreeNode.Effect.WARRIOR_DAMAGE), Map.entry("void_crown", PlayerTreeNode.Effect.WARRIOR_HEALTH),
            Map.entry("swiftness", PlayerTreeNode.Effect.MOVE_SPEED), Map.entry("quick_return", PlayerTreeNode.Effect.COOLDOWN),
            Map.entry("toughness", PlayerTreeNode.Effect.ARMOR), Map.entry("bastion", PlayerTreeNode.Effect.ARMOR),
            Map.entry("steadfast", PlayerTreeNode.Effect.KNOCKBACK), Map.entry("deep_aura", PlayerTreeNode.Effect.AURA));
    /** С какого уровня владения открывались раньше сами. */
    private static final int OLD_DOMAIN_LEVEL = 10;
    /** Цена ранга старых узлов, где она была не 1. */
    private static final Map<String, Integer> OLD_COST = Map.of("execution", 2, "lifesteal", 2, "legion_size_ii", 2, "steadfast", 2,
            "monarch_blade", 3, "legion_lord", 3, "bastion", 3, "void_crown", 3);

    /**
     * Дерево до правок 4: ранги превращаются в узлы той же прибавки, пока хватает вложенных в неё очков и
     * открыты родители; остальное возвращается свободными очками. Что было открыто уровнем (аура, рокировка,
     * амулет, владения), остаётся открытым — прогресс не отнимается.
     */
    private void migrateTree(CompoundTag old, int version) {
        if (level > MonarchLeveling.MIN_LEVEL || !old.isEmpty()) grantNode(PlayerTreeNode.AURA);
        if (level >= PlayerTreeNode.CASTLING.level()) grantNode(PlayerTreeNode.CASTLING);
        if (level >= PlayerTreeNode.AMULET.level()) grantNode(PlayerTreeNode.AMULET);
        if (level >= OLD_DOMAIN_LEVEL) grantNode(PlayerTreeNode.DOMAIN);
        if (version < 2) return; // дерево до правок 8 уже возвращало очки
        int[] budget = new int[PlayerTreeNode.Effect.values().length];
        OLD_NODES.forEach((id, effect) -> budget[effect.ordinal()] += old.getInt(id) * OLD_COST.getOrDefault(id, 1));
        boolean progress = true;
        while (progress) {
            progress = false;
            for (PlayerTreeNode node : PlayerTreeNode.values()) {
                if (node.ability() || PlayerTree.state(this, node) != PlayerTree.State.AVAILABLE) continue;
                for (PlayerTreeNode.Effect effect : node.effects().keySet()) {
                    if (budget[effect.ordinal()] < node.cost()) continue;
                    budget[effect.ordinal()] -= node.cost();
                    learnNode(node);
                    progress = true;
                    break;
                }
            }
        }
    }

    // ============================================================
    //  НАЗВАНИЕ РАНГА
    // ============================================================

    public String getLevelName() {
        if (level >= 100) return "§5§lБожественный Монарх";
        if (level >= 90) return "§5§lАбсолютный Монарх";
        if (level >= 80) return "§6§lЛегендарный Монарх";
        if (level >= 70) return "§6§lВеликий Монарх";
        if (level >= 60) return "§e§lМогучий Монарх";
        if (level >= 50) return "§a§lУважаемый Монарх";
        if (level >= 40) return "§b§lОпытный Монарх";
        if (level >= 30) return "§3§lМолодой Монарх";
        if (level >= 20) return "§9§lВосходящий Монарх";
        if (level >= 10) return "§7§lНачинающий Монарх";
        return "§8Оруженосец";
    }

    // ============================================================
    //  NBT
    // ============================================================

    public void save(CompoundTag tag) {
        CompoundTag learned = new CompoundTag();
        skills.forEach(skill -> learned.putBoolean(skill.id, true));
        tag.put("WarriorSkills", learned);
        tag.putInt("MonarchLevel", level);
        tag.putInt("MonarchXp", xp);
        tag.putInt("MonarchTotalXp", totalXp);
        tag.putInt("CurveVersion", CURVE_VERSION);
        tag.put("TreeNodes", ids(tree));
        tag.put("TreeGranted", ids(granted));
        tag.putInt("TreeVersion", TREE_VERSION);
    }

    public void load(CompoundTag tag) {
        skills.clear();
        CompoundTag learned = tag.getCompound("WarriorSkills");
        for (WarriorSkill skill : WarriorSkill.values()) {
            if (learned.getBoolean(skill.id)) skills.add(skill);
        }
        this.totalXp = tag.getInt("MonarchTotalXp");
        if (tag.getInt("CurveVersion") >= CURVE_VERSION) {
            this.level = Math.max(MonarchLeveling.MIN_LEVEL, tag.getInt("MonarchLevel"));
            this.xp = tag.getInt("MonarchXp");
        } else {
            // Старое сохранение: уровни с 0 и накопительный опыт. Уровень сохраняется,
            // прогресс внутри уровня обнуляется (новая кривая другая)
            this.level = Math.max(MonarchLeveling.MIN_LEVEL, Math.min(tag.getInt("MonarchLevel"), MonarchLeveling.MAX_LEVEL));
            this.xp = 0;
            this.dirty = true;
        }
        tree.clear();
        granted.clear();
        treeSums = null;
        int treeVersion = tag.getInt("TreeVersion");
        if (treeVersion >= TREE_VERSION) {
            readIds(tag, "TreeNodes", tree);
            readIds(tag, "TreeGranted", granted);
        } else {
            migrateTree(tag.getCompound("Tree"), treeVersion);
        }
    }

    private static ListTag ids(Set<PlayerTreeNode> nodes) {
        ListTag list = new ListTag();
        for (PlayerTreeNode node : nodes) list.add(StringTag.valueOf(node.id()));
        return list;
    }

    /** Узлы, которых больше нет, пропускаются: их очки снова свободны. */
    private static void readIds(CompoundTag tag, String key, Set<PlayerTreeNode> out) {
        for (Tag id : tag.getList(key, Tag.TAG_STRING)) {
            PlayerTreeNode node = PlayerTreeNode.byId(id.getAsString());
            if (node != null) out.add(node);
        }
    }

    @Override
    public String toString() {
        return String.format("MonarchStats{level=%d, xp=%d, totalXp=%d}", level, xp, totalXp);
    }
}
