package com.moonDark.stats;

import com.moonDark.entity.WarriorType;
import com.moonDark.utils.XPCalculator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;

import static com.moonDark.utils.WarriorTypeDetector.determineWarriorType;

/**
 * Запись о сохранённом теневом воине.
 * Хранит все данные о мобе: характеристики, состояние, статистику.
 */
public class ShadowRecord {

    // === ИДЕНТИФИКАЦИЯ ===
    private String id;              // Уникальный ID (например, "zombie_1", "skeleton_elite")
    private String name;            // Имя моба для отображения в GUI (можно переименовать)
    private WarriorType warriorType;    // Оригинальный тип моба (например, "minecraft:zombie")

    // === ХАРАКТЕРИСТИКИ ===
    private double maxHealth;       // Максимальное здоровье
    private double attackDamage;    // Урон атаки
    private double movementSpeed;   // Скорость передвижения
    private double armor;           // Броня
    private double knockbackResistance; // Сопротивление отбрасыванию

    // === СОСТОЯНИЕ ===
    private boolean isFavorite;     // Избранный воин (отмечается звездочкой)
    private boolean isCommander;    // Командир отряда (один на армию)
    private int cooldownTicks;      // Оставшиеся тики перезарядки (0 = готов)
    private boolean isOnCooldown;   // На перезарядке ли

    // === СТАТИСТИКА ===
    private int summonCount;        // Сколько раз был призван
    private int killsCount;         // Сколько убил врагов
    private int damageDealt;        // Сколько всего урона нанёс
    private long firstSummonTime;   // Время первого призыва
    private long lastSummonTime;    // Время последнего призыва

    // === ВИЗУАЛЬНЫЕ НАСТРОЙКИ ===
    private String customTexture;   // Кастомная текстура (опционально)
    private int glowColor;          // Цвет свечения (RGB)

    private int currentXP = 0;        // текущий опыт
    private int currentRank = 0;      // текущий ранг (0-10)

    // --- КОНСТРУКТОРЫ ---



    /**
     * Конструктор для нового сохранения из живого моба.
     * @param original оригинальный моб
     * @param id уникальный ID
     */
    public ShadowRecord(LivingEntity original, String id) {
        this.id = id;
        this.name = original.getName().getString();
        this.warriorType = determineWarriorType(original);


        // Характеристики
        this.maxHealth = original.getMaxHealth();
        this.attackDamage = original.getAttributeValue(Attributes.ATTACK_DAMAGE);
        this.movementSpeed = original.getAttributeValue(Attributes.MOVEMENT_SPEED);
        this.armor = original.getAttributeValue(Attributes.ARMOR);
        this.knockbackResistance = original.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);

        // Состояние
        this.isFavorite = false;
        this.isCommander = false;
        this.cooldownTicks = 0;
        this.isOnCooldown = false;

        // Статистика
        this.summonCount = 0;
        this.killsCount = 0;
        this.damageDealt = 0;
        this.firstSummonTime = System.currentTimeMillis();
        this.lastSummonTime = 0;

        // Визуал
        this.customTexture = null;
        this.glowColor = 0x9B30FF; // Фиолетовый по умолчанию

        this.currentXP = 0;
        this.currentRank = 0;




    }

    /**
     * Конструктор для загрузки из NBT.
     * @param tag тег с данными
     */
    public ShadowRecord(CompoundTag tag) {
        this.id = tag.getString("Id");
        this.name = tag.getString("Name");
        String typeName = tag.getString("warriorType");
        this.warriorType = WarriorType.valueOf(typeName);

        this.maxHealth = tag.getDouble("MaxHealth");
        this.attackDamage = tag.getDouble("AttackDamage");
        this.movementSpeed = tag.getDouble("MovementSpeed");
        this.armor = tag.getDouble("Armor");
        this.knockbackResistance = tag.getDouble("KnockbackResistance");

        this.isFavorite = tag.getBoolean("IsFavorite");
        this.isCommander = tag.getBoolean("IsCommander");
        this.cooldownTicks = tag.getInt("CooldownTicks");
        this.isOnCooldown = tag.getBoolean("IsOnCooldown");

        this.summonCount = tag.getInt("SummonCount");
        this.killsCount = tag.getInt("KillsCount");
        this.damageDealt = tag.getInt("DamageDealt");
        this.firstSummonTime = tag.getLong("FirstSummonTime");
        this.lastSummonTime = tag.getLong("LastSummonTime");

        this.currentXP = tag.getInt("CurrentXP");
        this.currentRank = tag.getInt("CurrentRank");

        if (tag.contains("CustomTexture")) {
            this.customTexture = tag.getString("CustomTexture");
        }
        this.glowColor = tag.getInt("GlowColor");

        System.out.println("DEBUG: Создан ShadowRecord для " + name + ", тип = " + warriorType);
    }



    // --- СОХРАНЕНИЕ ---

    /**
     * Сохраняет запись в NBT.
     * @return CompoundTag с данными
     */
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();

        tag.putString("Id", id);
        tag.putString("Name", name);
        tag.putString("warriorType", warriorType.name());

        tag.putDouble("MaxHealth", maxHealth);
        tag.putDouble("AttackDamage", attackDamage);
        tag.putDouble("MovementSpeed", movementSpeed);
        tag.putDouble("Armor", armor);
        tag.putDouble("KnockbackResistance", knockbackResistance);

        tag.putBoolean("IsFavorite", isFavorite);
        tag.putBoolean("IsCommander", isCommander);
        tag.putInt("CooldownTicks", cooldownTicks);
        tag.putBoolean("IsOnCooldown", isOnCooldown);

        tag.putInt("SummonCount", summonCount);
        tag.putInt("KillsCount", killsCount);
        tag.putInt("DamageDealt", damageDealt);
        tag.putLong("FirstSummonTime", firstSummonTime);
        tag.putLong("LastSummonTime", lastSummonTime);

        tag.putInt("CurrentXP", currentXP);
        tag.putInt("CurrentRank", currentRank);

        if (customTexture != null) {
            tag.putString("CustomTexture", customTexture);
        }
        tag.putInt("GlowColor", glowColor);

        return tag;
    }

    // --- УПРАВЛЕНИЕ СОСТОЯНИЕМ ---

    /**
     * Обновляет перезарядку (вызывается каждый тик).
     */
    public void tickCooldown() {
        if (isOnCooldown && cooldownTicks > 0) {
            cooldownTicks--;
            if (cooldownTicks <= 0) {
                isOnCooldown = false;
            }
        }
    }

    /**
     * Ставит воина на перезарядку.
     * @param ticks количество тиков (20 тиков = 1 секунда)
     */
    public void startCooldown(int ticks) {
        this.cooldownTicks = ticks;
        this.isOnCooldown = true;
    }

    /**
     * Снимает перезарядку (делает воина готовым к призыву).
     */
    public void clearCooldown() {
        this.cooldownTicks = 0;
        this.isOnCooldown = false;
    }

    /**
     * Вызывается при призыве воина.
     */
    public void onSummon() {
        this.summonCount++;
        this.lastSummonTime = System.currentTimeMillis();
    }

    /**
     * Вызывается когда воин убил врага.
     * @param damage нанесённый урон (опционально)
     */
    public void onKill(double damage) {
        this.killsCount++;
        this.damageDealt += damage;
    }

    // --- ПЕРЕКЛЮЧАТЕЛИ ---

    /**
     * Переключает статус "избранного".
     */
    public void toggleFavorite() {
        this.isFavorite = !isFavorite;
    }

    /**
     * Устанавливает статус командира.
     * @param commander true если командир
     */
    public void setCommander(boolean commander) {
        this.isCommander = commander;
    }

    /**
     * Переименовывает воина.
     * @param newName новое имя
     */
    public void rename(String newName) {
        this.name = newName;
    }


    /**
     * Добавляет урон и рассчитывает опыт
     * @param damage нанесённый урон
     * @param isKill было ли это убийство
     * @param isBoss был ли это босс
     */
    public void addDamage(int damage, boolean isKill, boolean isBoss) {
        this.damageDealt += damage;  // вместо totalDamage
        if (isKill) this.killsCount++; // вместо totalKills

        int oldRank = currentRank;
        int xp = XPCalculator.calculateXP(damage, isKill, isBoss);
        this.currentXP += xp;

        int newRank = XPCalculator.getRankFromXP(currentXP);
        if (newRank > oldRank) {
            currentRank = newRank;
            // Уведомление о повышении ранга
            System.out.println("Воин " + name + " повышен до " + XPCalculator.getRankName(newRank));
        }
    }
    // --- ГЕТТЕРЫ ---

    public String getId() { return id; }
    public String getName() { return name; }

    public double getMaxHealth() { return maxHealth; }
    public double getAttackDamage() { return attackDamage; }
    public double getMovementSpeed() { return movementSpeed; }
    public double getArmor() { return armor; }
    public double getKnockbackResistance() { return knockbackResistance; }

    public boolean isFavorite() { return isFavorite; }
    public boolean isCommander() { return isCommander; }
    public boolean isOnCooldown() { return isOnCooldown; }
    public int getCooldownTicks() { return cooldownTicks; }
    public int getCooldownSeconds() { return cooldownTicks / 20; }
    public boolean isReady() { return !isOnCooldown; }

    public int getSummonCount() { return summonCount; }
    public int getKillsCount() { return killsCount; }
    public long getFirstSummonTime() { return firstSummonTime; }
    public long getLastSummonTime() { return lastSummonTime; }

    public String getCustomTexture() { return customTexture; }
    public int getGlowColor() { return glowColor; }
    public int getTotalKills() { return killsCount; }
    public double getTotalDamage() { return damageDealt; }
    public int getCurrentRank() {return currentRank;}
    public WarriorType getWarriorType() { return warriorType; }

    /**
     * Возвращает текущий опыт
     */
    public int getCurrentXP() {
        return currentXP;
    }

    /**
     * Возвращает опыт, необходимый для следующего ранга
     */
    public int getXPForNextRank() {
        return XPCalculator.getXPForNextRank(currentRank);
    }

    /**
     * Возвращает сколько опыта осталось до следующего ранга
     */
    public int getXPToNextRank() {
        return XPCalculator.getXPToNextRank(currentXP, currentRank);
    }

    /**
     * Возвращает прогресс до следующего ранга (0.0 - 1.0)
     */
    public float getRankProgress() {
        return XPCalculator.getRankProgress(currentXP, currentRank);
    }

    /**
     * Возвращает название текущего ранга
     */
    public String getRankName() {
        return XPCalculator.getRankName(currentRank);
    }

    /**
     * Возвращает бонус к урону от ранга (0.0 - 0.5)
     */
    public double getBonusDamage() {
        return XPCalculator.getDamageBonus(currentRank);
    }

    /**
     * Возвращает бонус к здоровью от ранга (0.0 - 0.5)
     */
    public double getBonusHealth() {
        return XPCalculator.getHealthBonus(currentRank);
    }


    /**
     * Возвращает итоговое здоровье с учётом бонуса
     */
    public double getTotalHealth() {
        return maxHealth * (1 + getBonusHealth());
    }


    // --- СЕТТЕРЫ ---

    public void setCustomTexture(String texture) { this.customTexture = texture; }
    public void setGlowColor(int color) { this.glowColor = color; }
    public void setWarriorType(WarriorType type) { this.warriorType = type; }

    // --- ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ ---

    /**
     * Возвращает строку с краткой информацией для GUI.
     * @return строка с данными
     */
    public String getInfoString() {
        return String.format("%s ❤%.0f ⚔%.1f %s",
                name, maxHealth, attackDamage,
                isFavorite ? "★" : ""
        );
    }

    /**
     * Возвращает цветовую характеристику воина (по силе).
     * @return цвет в формате §
     */
    public String getRankColor() {
        if (attackDamage >= 20) return "§4";  // Легендарный
        if (attackDamage >= 15) return "§6";  // Эпический
        if (attackDamage >= 10) return "§b";  // Редкий
        if (attackDamage >= 5)  return "§a";  // Обычный
        return "§7";                           // Слабый
    }


    /**
     * Возвращает уровень воина (на основе убийств).
     * @return уровень 1-100
     */
    public int getLevel() {
        return Math.min(100, killsCount / 10 + 1);
    }


    @Override
    public String toString() {
        return String.format("ShadowRecord{id='%s', name='%s', health=%.0f, damage=%.1f, kills=%d}",
                id, name, maxHealth, attackDamage, killsCount);
    }


//// ========== СЕТЕВОЙ КОДЕК ==========
//
//
//public ShadowRecord() {}
//    /**
//     * StreamCodec для передачи ShadowRecord по сети.
//     */
//    public static final StreamCodec<RegistryFriendlyByteBuf, ShadowRecord> STREAM_CODEC =
//            StreamCodec.of(ShadowRecord::encode, ShadowRecord::decode);
//
//    /**
//     * Сериализация (упаковка) записи в байтовый буфер.
//     */
//    public static void encode(RegistryFriendlyByteBuf buf, ShadowRecord record) {
//        buf.writeUtf(record.id);
//        buf.writeUtf(record.name);
//        buf.writeUtf(record.originalType);
//        buf.writeDouble(record.maxHealth);
//        buf.writeDouble(record.attackDamage);
//        buf.writeDouble(record.movementSpeed);
//        buf.writeDouble(record.armor);
//        buf.writeDouble(record.knockbackResistance);
//        buf.writeBoolean(record.isFavorite);
//        buf.writeBoolean(record.isCommander);
//        buf.writeInt(record.cooldownTicks);
//        buf.writeBoolean(record.isOnCooldown);
//        buf.writeInt(record.summonCount);
//        buf.writeInt(record.killsCount);
//        buf.writeInt(record.damageDealt);
//        buf.writeLong(record.firstSummonTime);
//        buf.writeLong(record.lastSummonTime);
//        buf.writeBoolean(record.customTexture != null);
//        if (record.customTexture != null) {
//            buf.writeUtf(record.customTexture);
//        }
//        buf.writeInt(record.glowColor);
//    }
//
//    /**
//     * Десериализация (распаковка) записи из байтового буфера.
//     */
//    public static ShadowRecord decode(RegistryFriendlyByteBuf buf) {
//        ShadowRecord record = new ShadowRecord(); // Теперь этот конструктор существует!
//        record.id = buf.readUtf();
//        record.name = buf.readUtf();
//        record.originalType = buf.readUtf();
//        record.maxHealth = buf.readDouble();
//        record.attackDamage = buf.readDouble();
//        record.movementSpeed = buf.readDouble();
//        record.armor = buf.readDouble();
//        record.knockbackResistance = buf.readDouble();
//        record.isFavorite = buf.readBoolean();
//        record.isCommander = buf.readBoolean();
//        record.cooldownTicks = buf.readInt();
//        record.isOnCooldown = buf.readBoolean();
//        record.summonCount = buf.readInt();
//        record.killsCount = buf.readInt();
//        record.damageDealt = buf.readInt();
//        record.firstSummonTime = buf.readLong();
//        record.lastSummonTime = buf.readLong();
//        if (buf.readBoolean()) {
//            record.customTexture = buf.readUtf();
//        }
//        record.glowColor = buf.readInt();
//        return record;
//    }
}