package com.moonDark.utils;

import com.moonDark.entity.ShadowEntity;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowRecord;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/**
 * Класс для расчёта всех характеристик воина.
 * <p>
 * Содержит логику расчёта итогового урона и здоровья с учётом:
 * <ul>
 *   <li>Базовых характеристик воина</li>
 *   <li>Бонусов от ранга воина (из ShadowRecord)</li>
 *   <li>Бонусов от уровня Монарха (игрока)</li>
 * </ul>
 */
public class StatsCalculator {

    /**
     * Рассчитать итоговый урон воина.
     *
     * @param warrior воин
     * @return итоговый урон с учётом всех бонусов
     */
    public static double calculateDamage(ShadowEntity warrior) {
        Player owner = getOwner(warrior);
        if (owner == null) return 0;

        double monarchBonus = getMonarchDamageBonus(owner);
        ShadowRecord record = getRecord(warrior, owner);

        if (record != null) {
            double baseDamage = record.getAttackDamage();
            double warriorBonus = record.getBonusDamage();
            return baseDamage * (1 + warriorBonus) * (1 + monarchBonus)
                    * (1 + com.moonDark.army.tree.WarriorTree.damageBonus(record));
        } else {
            double base = warrior.getBaseDamage() > 0 ? warrior.getBaseDamage() : warrior.getAttributeValue(Attributes.ATTACK_DAMAGE);
            return base * (1 + monarchBonus);
        }
    }

    public static double calculateHealth(ShadowEntity warrior) {
        Player owner = getOwner(warrior);
        if (owner == null) return 0;

        double monarchBonus = getMonarchHealthBonus(owner);
        ShadowRecord record = getRecord(warrior, owner);

        if (record != null) {
            double baseHealth = record.getMaxHealth();
            double warriorBonus = record.getBonusHealth();
            return baseHealth * (1 + warriorBonus) * (1 + monarchBonus)
                    * (1 + com.moonDark.army.tree.WarriorTree.healthBonus(record));
        } else {
            double base = warrior.getBaseHealth() > 0 ? warrior.getBaseHealth() : warrior.getMaxHealth();
            return base * (1 + monarchBonus);
        }
    }

    /**
     * Рассчитать всё сразу и применить к воину.
     * <p>
     * Обновляет атрибуты воина и восстанавливает здоровье пропорционально.
     *
     * @param warrior воин
     */
    public static void applyStats(ShadowEntity warrior) {
        Player owner = getOwner(warrior);
        if (owner == null) return;

        // Класс воина меняет характеристики: танк крепче, целитель и ремесленник слабее в бою
        double finalDamage = calculateDamage(warrior) * warrior.getRole().damageMultiplier();
        double finalHealth = calculateHealth(warrior) * warrior.getRole().healthMultiplier();
        double oldMaxHealth = warrior.getMaxHealth();

        warrior.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(finalDamage);
        warrior.getAttribute(Attributes.MAX_HEALTH).setBaseValue(finalHealth);
        ShadowRecord record = getRecord(warrior, owner);
        if (record != null) com.moonDark.army.tree.WarriorTree.applyAttributes(warrior, record);

        // Восстанавливаем здоровье пропорционально
        if (oldMaxHealth > 0 && warrior.getHealth() > 0) {
            double healthPercent = warrior.getHealth() / oldMaxHealth;
            warrior.setHealth((float) (finalHealth * healthPercent));
        } else {
            warrior.setHealth((float) finalHealth);
        }
    }

    /**
     * Рассчитать урон для записи (без воина, для GUI).
     *
     * @param record запись воина
     * @param owner  владелец
     * @return итоговый урон с учётом всех бонусов
     */
    public static double calculateDamageForRecord(ShadowRecord record, Player owner) {
        double baseDamage = record.getAttackDamage();
        double warriorBonus = record.getBonusDamage();
        double monarchBonus = getMonarchDamageBonus(owner);
        return baseDamage * (1 + warriorBonus) * (1 + monarchBonus) * record.getRole().damageMultiplier()
                * (1 + com.moonDark.army.tree.WarriorTree.damageBonus(record));
    }

    /**
     * Рассчитать здоровье для записи (без воина, для GUI).
     *
     * @param record запись воина
     * @param owner  владелец
     * @return итоговое здоровье с учётом всех бонусов
     */
    public static double calculateHealthForRecord(ShadowRecord record, Player owner) {
        double baseHealth = record.getMaxHealth();
        double warriorBonus = record.getBonusHealth();
        double monarchBonus = getMonarchHealthBonus(owner);
        return baseHealth * (1 + warriorBonus) * (1 + monarchBonus) * record.getRole().healthMultiplier()
                * (1 + com.moonDark.army.tree.WarriorTree.healthBonus(record));
    }

    /**
     * Рассчитать итоговый бонус (для отображения в GUI).
     *
     * @param record запись воина
     * @param owner  владелец
     * @return общий бонус в виде множителя
     */
    public static double getTotalBonus(ShadowRecord record, Player owner) {
        return (1 + record.getBonusDamage()) * (1 + getMonarchDamageBonus(owner)) - 1;
    }

    // ============================================================
    //  ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ============================================================

    /**
     * Получение владельца воина.
     *
     * @param warrior воин
     * @return игрок-владелец, или null если не найден
     */
    private static Player getOwner(ShadowEntity warrior) {
        if (warrior.getOwnerUUID() == null) return null;
        return warrior.level().getPlayerByUUID(warrior.getOwnerUUID());
    }

    /**
     * Получение записи воина из коллекции.
     *
     * @param warrior воин
     * @param owner   владелец
     * @return запись ShadowRecord, или null если воин временный
     */
    private static ShadowRecord getRecord(ShadowEntity warrior, Player owner) {
        return ArmyManager.getArmy(owner).getFromCollection(warrior.getRecordId());
    }

    /**
     * Получение бонуса к урону от Монарха.
     *
     * @param owner владелец
     * @return бонус в виде множителя
     */
    private static double getMonarchDamageBonus(Player owner) {
        MonarchStats monarch = monarch(owner);
        return monarch.getDamageBonus();
    }

    /**
     * Получение бонуса к здоровью от Монарха.
     *
     * @param owner владелец
     * @return бонус в виде множителя
     */
    private static double getMonarchHealthBonus(Player owner) {
        MonarchStats monarch = monarch(owner);
        return monarch.getHealthBonus();
    }

    /**
     * Характеристики Монарха: на сервере — сами данные, на клиенте — присланная копия.
     * Окна коллекции считают на клиенте; раньше там бралась пустая копия (уровень 1),
     * и урон и здоровье в окне не совпадали с призванным воином.
     */
    private static MonarchStats monarch(Player owner) {
        return owner.level().isClientSide ? MonarchManager.getClientStats(owner) : MonarchManager.get(owner);
    }
}
