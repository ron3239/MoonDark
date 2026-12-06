package com.moonDark.utils;

import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import net.minecraft.world.entity.player.Player;

/**
 * Калькулятор опыта для системы Монарха.
 * <p>
 * Содержит логику расчёта XP за:
 * <ul>
 *   <li>Нанесённый урон по врагам</li>
 *   <li>Убийство мобов</li>
 *   <li>Прохождение рейда</li>
 * </ul>
 * <p>
 * Также содержит систему рангов и бонусов.
 */
public class XPCalculator {

    // ============================================================
    //  НАСТРОЙКИ XP ЗА УРОН
    // ============================================================

    /**
     * Максимальная XP за один удар
     */
    private static final int MAX_XP_PER_HIT = 500;

    /**
     * Множитель бонуса за убийство (x2)
     */
    private static final int KILL_BONUS_MULTIPLIER = 2;

    /**
     * Множитель бонуса за босса (x1.5)
     */
    private static final float BOSS_BONUS_MULTIPLIER = 1.5F;

    // ============================================================
    //  НАСТРОЙКИ XP ЗА РЕЙД
    // ============================================================

    /**
     * XP за одного моба
     */
    private static final int XP_PER_MOB = 10;

    /**
     * Бонус за босс-волну
     */
    private static final int BOSS_BONUS_XP = 150;

    /**
     * Бонус за выживание (игрок не умирал)
     */
    private static final int SURVIVAL_BONUS_XP = 50;

    /**
     * Бонус за скорость (быстрое прохождение)
     */
    private static final int SPEED_BONUS_XP = 30;

    /**
     * Минимальная XP за рейд
     */
    private static final int MIN_XP = 50;

    /**
     * Максимальная XP за рейд
     */
    private static final int MAX_XP = 5000;

    // ============================================================
    //  МНОЖИТЕЛИ УРОВНЯ
    // ============================================================

    /**
     * Уровни 0-4: новички (x3.0)
     */
    private static final double MULTIPLIER_VERY_LOW = 3.0;

    /**
     * Уровни 5-14: начинающие (x2.0)
     */
    private static final double MULTIPLIER_LOW = 2.0;

    /**
     * Уровни 15-29: средние (x1.5)
     */
    private static final double MULTIPLIER_MEDIUM = 1.5;

    /**
     * Уровни 30-49: опытные (x1.2)
     */
    private static final double MULTIPLIER_HIGH = 1.2;

    /**
     * Уровни 50-69: ветераны (x1.0)
     */
    private static final double MULTIPLIER_VERY_HIGH = 1.0;

    /**
     * Уровни 70-84: элита (x0.8)
     */
    private static final double MULTIPLIER_ELITE = 0.8;

    /**
     * Уровни 85-100: легенды (x0.5)
     */
    private static final double MULTIPLIER_LEGENDARY = 0.5;

    // ============================================================
    //  ТРЕБОВАНИЯ XP ДЛЯ РАНГОВ
    // ============================================================

    /**
     * XP, необходимые для достижения каждого ранга.
     * <p>
     * Индекс массива = номер ранга.
     */
    private static final int[] XP_REQUIREMENTS = {
            0,        // 0:  Рекрут
            100,      // 1:  Капрал
            10000,    // 2:  Сержант
            30000,    // 3:  Лейтенант
            70000,    // 4:  Капитан
            150000,   // 5:  Майор
            300000,   // 6:  Полковник
            600000,   // 7:  Генерал
            1200000,  // 8:  Маршал
            2500000,  // 9:  Легенда
            50000000  // 10: Абсолют
    };

    // ============================================================
    //  РАСЧЁТ XP ЗА УРОН
    // ============================================================

    /**
     * Расчёт XP за нанесённый урон.
     * <p>
     * Используется логарифмическая шкала: чем больше урон, тем медленнее растёт XP.
     *
     * @param damage нанесённый урон
     * @param isKill было ли это убийство
     * @param isBoss был ли это босс
     * @return количество XP (ограничено MAX_XP_PER_HIT)
     */
    public static int calculateXP(int damage, boolean isKill, boolean isBoss) {
        // Базовая XP от урона (логарифмическая)
        double baseXP = Math.log10(Math.max(damage, 1)) * 30;

        // Бонус за убийство (x2)
        if (isKill) {
            baseXP *= KILL_BONUS_MULTIPLIER;
        }

        // Бонус за босса (x1.5)
        if (isBoss) {
            baseXP *= BOSS_BONUS_MULTIPLIER;
        }

        return Math.min((int) baseXP, MAX_XP_PER_HIT);
    }

    // ============================================================
    //  РАСЧЁТ XP ЗА РЕЙД
    // ============================================================

    /**
     * Основной метод расчёта XP за рейд.
     * <p>
     * Учитывается:
     * <ul>
     *   <li>Количество мобов в рейде</li>
     *   <li>Бонус за босс-волну</li>
     *   <li>Бонус за выживание</li>
     *   <li>Бонус за скорость</li>
     *   <li>Уровень игрока (множитель)</li>
     * </ul>
     *
     * @param player        игрок
     * @param currentWave   текущая волна
     * @param totalWaves    всего волн
     * @param baseMobs      базовое количество мобов в первой волне
     * @param mobsPerWave   дополнительных мобов за каждую волну
     * @param bossWaveBonus бонус мобов на босс-волне
     * @param isRaidWon     победа в рейде
     * @return количество XP (ограничено MIN_XP и MAX_XP)
     */
    public static int calculateRaidXp(Player player, int currentWave, int totalWaves,
                                      int baseMobs, int mobsPerWave, int bossWaveBonus,
                                      boolean isRaidWon) {
        // Если рейд проигран или игрок null — XP не даём
        if (!isRaidWon || player == null) {
            return 0;
        }

        // Получаем уровень игрока
        MonarchStats stats = MonarchManager.get(player);
        int playerLevel = stats.getLevel();

        // ===== 1. Расчёт общего количества мобов =====
        int totalMobs = 0;
        for (int wave = 1; wave <= currentWave; wave++) {
            int mobs = baseMobs + wave * mobsPerWave;
            if (wave == totalWaves) {
                mobs += bossWaveBonus;
            }
            totalMobs += mobs;
        }

        // ===== 2. Базовая XP =====
        int baseXp = totalMobs * XP_PER_MOB;

        // ===== 3. Бонусы =====
        int survivalBonus = SURVIVAL_BONUS_XP;
        int speedBonus = SPEED_BONUS_XP;
        int bossBonus = (currentWave == totalWaves) ? BOSS_BONUS_XP : 0;

        // ===== 4. Множитель уровня =====
        double levelMultiplier = getLevelMultiplier(playerLevel);

        // ===== 5. Итоговый расчёт =====
        int totalXp = (int) ((baseXp + survivalBonus + speedBonus + bossBonus) * levelMultiplier);

        // ===== 6. Ограничение =====
        totalXp = Math.max(totalXp, MIN_XP);
        totalXp = Math.min(totalXp, MAX_XP);

        return totalXp;
    }

    // ============================================================
    //  ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ============================================================

    /**
     * Получение множителя XP в зависимости от уровня игрока.
     * <p>
     * Чем выше уровень, тем меньше множитель — чтобы высокоуровневые игроки
     * не прокачивались слишком быстро.
     *
     * @param playerLevel уровень игрока
     * @return множитель (от 3.0 до 0.5)
     */
    public static double getLevelMultiplier(int playerLevel) {
        if (playerLevel < 5) {
            return MULTIPLIER_VERY_LOW;      // 3.0
        } else if (playerLevel < 15) {
            return MULTIPLIER_LOW;           // 2.0
        } else if (playerLevel < 30) {
            return MULTIPLIER_MEDIUM;        // 1.5
        } else if (playerLevel < 50) {
            return MULTIPLIER_HIGH;          // 1.2
        } else if (playerLevel < 70) {
            return MULTIPLIER_VERY_HIGH;     // 1.0
        } else if (playerLevel < 85) {
            return MULTIPLIER_ELITE;         // 0.8
        } else {
            return MULTIPLIER_LEGENDARY;     // 0.5
        }
    }

    // ============================================================
    //  СИСТЕМА РАНГОВ
    // ============================================================

    /**
     * Получение ранга по количеству XP.
     *
     * @param xp текущее количество XP
     * @return номер ранга (0-10)
     */
    public static int getRankFromXP(int xp) {
        for (int i = XP_REQUIREMENTS.length - 1; i >= 0; i--) {
            if (xp >= XP_REQUIREMENTS[i]) {
                return i;
            }
        }
        return 0;
    }

    /**
     * Получение XP, необходимой для следующего ранга.
     *
     * @param currentRank текущий ранг
     * @return XP до следующего ранга, или -1 если достигнут максимум
     */
    public static int getXPForNextRank(int currentRank) {
        if (currentRank >= XP_REQUIREMENTS.length - 1) {
            return -1;
        }
        return XP_REQUIREMENTS[currentRank + 1];
    }

    /**
     * Получение XP, необходимой до следующего ранга.
     *
     * @param currentXP   текущее XP
     * @param currentRank текущий ранг
     * @return XP до следующего ранга (или 0 если максимум)
     */
    public static int getXPToNextRank(int currentXP, int currentRank) {
        int nextRankXP = getXPForNextRank(currentRank);
        if (nextRankXP == -1) {
            return 0;
        }
        return nextRankXP - currentXP;
    }

    /**
     * Получение прогресса до следующего ранга (0.0 - 1.0).
     *
     * @param currentXP   текущее XP
     * @param currentRank текущий ранг
     * @return прогресс от 0.0 до 1.0
     */
    public static float getRankProgress(int currentXP, int currentRank) {
        int currentRankXP = XP_REQUIREMENTS[currentRank];
        int nextRankXP = getXPForNextRank(currentRank);

        if (nextRankXP == -1) {
            return 1.0f;
        }

        return (float) (currentXP - currentRankXP) / (nextRankXP - currentRankXP);
    }

    // ============================================================
    //  НАЗВАНИЯ РАНГОВ И БОНУСЫ
    // ============================================================

    /**
     * Получение цветного названия ранга.
     *
     * @param rank номер ранга (0-10)
     * @return цветное название с Minecraft кодами
     */
    /**
     * Название ранга на языке игрока: цвет ранга + перевод {@code rank.moon_dark.warrior.N}.
     * {@link #getRankName} остаётся для имён над головой, которые ставит сервер.
     */
    public static net.minecraft.network.chat.Component rankComponent(int rank) {
        String name = getRankName(rank);
        int split = name.lastIndexOf('§') + 2; // цвет и жирность из getRankName
        return net.minecraft.network.chat.Component.literal(name.substring(0, split))
                .append(net.minecraft.network.chat.Component.translatable("rank.moon_dark.warrior." + Math.max(0, Math.min(10, rank))));
    }

    public static String getRankName(int rank) {
        return switch (rank) {
            case 10 -> "§5§lАбсолют";
            case 9 -> "§6§lЛегенда";
            case 8 -> "§5§lМаршал";
            case 7 -> "§4§lГенерал";
            case 6 -> "§2§lПолковник";
            case 5 -> "§1§lМайор";
            case 4 -> "§3§lКапитан";
            case 3 -> "§b§lЛейтенант";
            case 2 -> "§a§lСержант";
            case 1 -> "§7§lКапрал";
            default -> "§8Рекрут";
        };
    }

    /**
     * Получение бонуса к урону от ранга.
     *
     * @param rank номер ранга
     * @return бонус в виде множителя (5% за ранг, максимум 50%)
     */
    public static double getDamageBonus(int rank) {
        return rank * 0.05;
    }

    /**
     * Получение бонуса к здоровью от ранга.
     *
     * @param rank номер ранга
     * @return бонус в виде множителя (5% за ранг, максимум 50%)
     */
    public static double getHealthBonus(int rank) {
        return rank * 0.05;
    }

    /**
     * Получить бонус к урону от уровня Монарха для меча
     */
    public static float getBonusSword(Player player) {
        MonarchStats stats = MonarchManager.get(player);
        if (stats == null) return 0;
        int level = stats.getLevel();

        // 0.5 за уровень (например: уровень 10 → +5 урона)
        return (float) (level * 2.5);
    }

    // ============================================================
    //  ОТЛАДКА
    // ============================================================

    /**
     * Получение описания множителя для отладки.
     *
     * @param playerLevel уровень игрока
     * @return текстовое описание
     */
    public static String getMultiplierDescription(int playerLevel) {
        if (playerLevel < 5) return "Новичок (x3.0)";
        if (playerLevel < 15) return "Начинающий (x2.0)";
        if (playerLevel < 30) return "Средний (x1.5)";
        if (playerLevel < 50) return "Опытный (x1.2)";
        if (playerLevel < 70) return "Ветеран (x1.0)";
        if (playerLevel < 85) return "Элита (x0.8)";
        return "Легенда (x0.5)";
    }
}