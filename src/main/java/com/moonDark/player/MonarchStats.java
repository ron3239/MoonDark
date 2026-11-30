package com.moonDark.player;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/**
 * Прогресс Монарха (игрока).
 * <p>
 * Хранится в PersistentData игрока, как и ShadowArmy.
 * Содержит уровень, опыт и расчёт бонусов.
 */
public class MonarchStats {

    private int level = 0;
    private int xp = 0;
    private int totalXp = 0;
    private boolean dirty = false;

    private static final int MAX_LEVEL = 100;

    // XP требования для уровней (кубическая кривая)
    private static final int[] XP_REQUIREMENTS = new int[MAX_LEVEL + 1];

    static {
        XP_REQUIREMENTS[0] = 0;
        for (int i = 1; i <= MAX_LEVEL; i++) {
            XP_REQUIREMENTS[i] = (int) (100 * Math.pow(i, 2.2));
        }
    }

    // ============================================================
    //  ГЕТТЕРЫ
    // ============================================================

    public int getLevel() {return level;}

    public int getXp() {return xp;}

    public int getTotalXp() {return totalXp;}

    public int getMaxLevel() {return MAX_LEVEL;}

    public int getXpForNextLevel() {
        if (level >= MAX_LEVEL) return -1;
        return XP_REQUIREMENTS[level + 1] - xp;
    }

    public float getProgress() {
        if (level >= MAX_LEVEL) return 1.0f;
        int currentReq = XP_REQUIREMENTS[level];
        int nextReq = XP_REQUIREMENTS[level + 1];
        return (float) (xp - currentReq) / (nextReq - currentReq);
    }

    public boolean isDirty() { return dirty; }
    public void markClean() { dirty = false; }

    // ============================================================
    //  БОНУСЫ
    // ============================================================

    public double getDamageBonus() {
        return level * 0.02;  // 2% за уровень, макс +200%
    }

    public double getHealthBonus() {
        return level * 0.02;  // 2% за уровень, макс +200%
    }

    public int getArmyLimit() {
        return 3 + (level / 10);  // +1 каждые 10 уровней, макс 13
    }

    public double getDoubleXpChance() {
        return level * 0.002;  // 0.2% за уровень, макс 20%
    }

    // ============================================================
    //  РАБОТА С XP
    // ============================================================

    /**
     * Добавить опыт.
     *
     * @param amount количество опыта
     * @return true если уровень повысился
     */
    public boolean addXp(int amount) {
        // Шанс двойного опыта
        if (Math.random() < getDoubleXpChance()) {
            amount *= 2;
        }

        this.xp += amount;
        this.totalXp += amount;
        dirty = true;

        int newLevel = getLevelFromXp(xp);
        boolean leveledUp = false;

        while (newLevel > level) {
            level++;
            leveledUp = true;
        }

        return leveledUp;
    }

    /**
     * Получить уровень по XP.
     *
     * @param xp количество опыта
     * @return уровень
     */
    private int getLevelFromXp(int xp) {
        for (int i = MAX_LEVEL; i >= 0; i--) {
            if (xp >= XP_REQUIREMENTS[i]) {
                return i;
            }
        }
        return 0;
    }

    /**
     * Установить уровень (для команд).
     *
     * @param level уровень
     */
    public void setLevel(int level) {
        this.level = Math.min(level, MAX_LEVEL);
        this.xp = XP_REQUIREMENTS[this.level];
        this.dirty = true;
    }

    /**
     * Сбросить прогресс.
     */
    public void reset() {
        this.level = 0;
        this.xp = 0;
        this.totalXp = 0;
        this.dirty = true;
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
        tag.putInt("MonarchLevel", level);
        tag.putInt("MonarchXp", xp);
        tag.putInt("MonarchTotalXp", totalXp);
    }

    public void load(CompoundTag tag) {
        this.level = tag.getInt("MonarchLevel");
        this.xp = tag.getInt("MonarchXp");
        this.totalXp = tag.getInt("MonarchTotalXp");
    }

    @Override
    public String toString() {
        return String.format("MonarchStats{level=%d, xp=%d, totalXp=%d}", level, xp, totalXp);
    }
}