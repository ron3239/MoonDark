package com.moonDark.player;

import com.moonDark.army.WarriorSkill;
import java.util.EnumSet;

import net.minecraft.nbt.CompoundTag;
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
    /** Дерево развития игрока: очков в каждом узле. */
    private final java.util.EnumMap<com.moonDark.player.tree.PlayerTreeNode, Integer> tree =
            new java.util.EnumMap<>(com.moonDark.player.tree.PlayerTreeNode.class);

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

    /** Версия устройства дерева: при смене старые вложения сбрасываются (очки возвращаются). */
    private static final int TREE_VERSION = 2;

    /** Бонус урона воинов: уровень + «Теневой клинок» дерева. Складывается с рангом, не множится. */
    public double getDamageBonus() {
        return level * LEVEL_WARRIOR_BONUS + com.moonDark.player.tree.PlayerTree.sum(this, com.moonDark.player.tree.PlayerTreeNode.Effect.WARRIOR_DAMAGE);
    }

    /** Бонус здоровья воинов: уровень + «Теневая плоть» дерева. Складывается с рангом, не множится. */
    public double getHealthBonus() {
        return level * LEVEL_WARRIOR_BONUS + com.moonDark.player.tree.PlayerTree.sum(this, com.moonDark.player.tree.PlayerTreeNode.Effect.WARRIOR_HEALTH);
    }

    /** Лимит коллекции (вопрос В27): 5 + уровень/4, 30 на 100 уровне; + «Расширение легиона». */
    public int getArmyLimit() {
        return 5 + level / 4 + (int) Math.round(com.moonDark.player.tree.PlayerTree.sum(this, com.moonDark.player.tree.PlayerTreeNode.Effect.ARMY_LIMIT));
    }

    private double treeValue(com.moonDark.player.tree.PlayerTreeNode.Effect effect) {
        return com.moonDark.player.tree.PlayerTree.sum(this, effect);
    }

    /** Лимит боссов в коллекции: свой, растёт медленнее обычного (правки 2, п. 13). */
    public int getBossLimit() {
        return MonarchLeveling.bossLimit(level);
    }

    /** Шанс взлома на текущем уровне, 0…1. */
    public double getHackChance() {
        // «Чутьё тени»: шанс уровня × (1 + прибавка), не выше 100%
        return Math.min(1.0, MonarchLeveling.hackChance(level) * (1 + treeValue(com.moonDark.player.tree.PlayerTreeNode.Effect.HACK)));
    }

    /** Множитель опыта Монарха («Жатва»). */
    public double getXpMultiplier() {
        return 1 + treeValue(com.moonDark.player.tree.PlayerTreeNode.Effect.XP);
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
        if (getTreeSpent() > com.moonDark.player.tree.PlayerTree.totalPoints(this.level)) tree.clear();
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
        tree.clear();
        this.dirty = true;
    }

    // ============================================================
    //  ДЕРЕВО РАЗВИТИЯ
    // ============================================================

    public int getTreeRank(com.moonDark.player.tree.PlayerTreeNode node) {
        return tree.getOrDefault(node, 0);
    }

    public void setTreeRank(com.moonDark.player.tree.PlayerTreeNode node, int rank) {
        if (rank <= 0) tree.remove(node);
        else tree.put(node, Math.min(rank, node.maxRank()));
        dirty = true;
    }

    public int getTreeSpent() {
        int sum = 0;
        for (var e : tree.entrySet()) sum += e.getValue() * e.getKey().cost(); // правки 8: у рангов своя цена
        return sum;
    }

    public void resetTree() {
        tree.clear();
        dirty = true;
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
        CompoundTag treeTag = new CompoundTag();
        tree.forEach((node, rank) -> treeTag.putInt(node.id(), rank));
        tag.put("Tree", treeTag);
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
        CompoundTag treeTag = tag.getCompound("Tree");
        // Дерево правок 8 устроено иначе (цены рангов, родители): старые вложения возвращаются очками
        if (tag.getInt("TreeVersion") < TREE_VERSION) treeTag = new CompoundTag();
        for (com.moonDark.player.tree.PlayerTreeNode node : com.moonDark.player.tree.PlayerTreeNode.values()) {
            int rank = Math.min(node.maxRank(), treeTag.getInt(node.id()));
            if (rank > 0) tree.put(node, rank);
        }
    }

    @Override
    public String toString() {
        return String.format("MonarchStats{level=%d, xp=%d, totalXp=%d}", level, xp, totalXp);
    }
}
