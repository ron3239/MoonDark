package com.moonDark.stats;

import com.moonDark.MoonDark;
import com.moonDark.entity.WarriorType;
import com.moonDark.utils.XPCalculator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;


/**
 * Запись о сохранённом теневом воине.
 * Хранит все данные о мобе: характеристики, состояние, статистику.
 */
public class ShadowRecord {

    // === ИДЕНТИФИКАЦИЯ ===
    private String id;              // Уникальный ID (например, "zombie_1", "skeleton_elite")
    private String name;            // Имя моба для отображения в GUI (можно переименовать)
    /** Имя не задано игроком: показывается название типа моба на языке клиента (правки 7). */
    private boolean autoName;
    private WarriorType warriorType;    // Шаблон воина (мечник или маг)
    private com.moonDark.entity.ShadowRole role = com.moonDark.entity.ShadowRole.SWORDSMAN; // Класс воина
    /** Тип исходного моба ("minecraft:skeleton") и снимок его облика; null — шаблон MoonDark. */
    @javax.annotation.Nullable
    private String sourceType;
    /** Босс — занимает слот элиты, а не обычного воина (правки 2, п. 13). */
    private boolean boss;
    @javax.annotation.Nullable
    private CompoundTag sourceNbt;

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
    private boolean isWorking;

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

    /**
     * Снаряжение воина (слот → предмет в NBT). Хранится отдельно от облика ({@link #sourceNbt}):
     * иначе каждый призыв создавал бы моба с исходным снаряжением заново, а снятое игроком
     * оружие размножалось бы.
     */
    private CompoundTag equipment = new CompoundTag();

    // --- КОНСТРУКТОРЫ ---



    /**
     * Конструктор для нового сохранения из живого моба.
     * @param original оригинальный моб
     * @param id уникальный ID
     */
    public ShadowRecord(LivingEntity original, String id) {
        this.id = id;
        this.name = original.getName().getString();
        this.autoName = !original.hasCustomName();
        // Запоминаем реально созданный шаблон. Изменение датапака не меняет коллекцию.
        this.warriorType = com.moonDark.utils.WarriorTypeDetector.determineWarriorType(original);
        this.role = com.moonDark.utils.ShadowRoles.determine(original);
        this.boss = com.moonDark.player.MonarchLeveling.isBoss(original);
        if (original instanceof net.minecraft.world.entity.Mob mob && !(original instanceof com.moonDark.entity.ShadowEntity)) {
            this.sourceType = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(original.getType()).toString();
            this.sourceNbt = com.moonDark.army.ShadowConversion.snapshot(mob);
            moveEquipmentOutOfSnapshot();
        }


        // Характеристики
        this.maxHealth = original.getMaxHealth();
        // У ведьмы, крипера, жителя нет атрибута урона — берём ванильное значение по умолчанию
        // Базовые значения без снаряжения: оружие и броня хранятся отдельно и добавят своё сами
        this.attackDamage = baseAttribute(original, Attributes.ATTACK_DAMAGE, 2.0);
        this.movementSpeed = attribute(original, Attributes.MOVEMENT_SPEED, 0.25);
        this.armor = baseAttribute(original, Attributes.ARMOR, 0);
        this.knockbackResistance = attribute(original, Attributes.KNOCKBACK_RESISTANCE, 0);
        // Воин уже усилен бонусами Монарха и класса: в запись — исходные значения моба,
        // иначе бонусы применились бы к ним ещё раз (крипер 20 ❤ показывался как 60 базы)
        com.moonDark.army.ShadowBond bond = com.moonDark.army.Warriors.bond(original);
        if (bond != null && bond.baseHealth() >= 0) this.maxHealth = bond.baseHealth();
        if (bond != null && bond.baseDamage() > 0) this.attackDamage = bond.baseDamage();
        if (original instanceof com.moonDark.entity.ShadowEntity template) {
            if (!template.sourceId().isEmpty()) this.sourceType = template.sourceId();
            if (template.getBaseHealth() > 0) this.maxHealth = template.getBaseHealth();
            if (template.getBaseDamage() > 0) this.attackDamage = template.getBaseDamage();
            for (var slot : com.moonDark.army.WarriorEquipment.SLOTS) {
                com.moonDark.army.WarriorEquipment.set(this, slot, template.getItemBySlot(slot), template.registryAccess());
            }
        }

        // Состояние
        this.isFavorite = false;
        this.isCommander = false;
        this.cooldownTicks = 0;
        this.isOnCooldown = false;
        this.isWorking = false;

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
        this.autoName = tag.getBoolean("AutoName");
        String typeName = tag.getString("warriorType");
        this.warriorType = WarriorType.byName(typeName);
        if (tag.contains("SourceType")) this.sourceType = tag.getString("SourceType");
        if (tag.contains("SourceNbt")) this.sourceNbt = tag.getCompound("SourceNbt");
        if (!tag.contains("AutoName") && sourceType != null) {
            // Записи до правок 7: имя совпадает с названием типа — значит, его не задавали
            this.autoName = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(
                            net.minecraft.resources.ResourceLocation.tryParse(sourceType))
                    .map(t -> t.getDescription().getString().equals(name)).orElse(false);
        }
        if (tag.contains("Equipment")) this.equipment = tag.getCompound("Equipment");
        else moveEquipmentOutOfSnapshot(); // записи до появления снаряжения
        // Старые записи без роли: маг остаётся магом, остальные — мечники
        this.boss = tag.getBoolean("Boss");
        this.role = tag.contains("ShadowRole") ? com.moonDark.entity.ShadowRole.byId(tag.getString("ShadowRole"))
                : warriorType == WarriorType.MAGE ? com.moonDark.entity.ShadowRole.MAGE : com.moonDark.entity.ShadowRole.SWORDSMAN;

        this.maxHealth = tag.getDouble("MaxHealth");
        this.attackDamage = tag.getDouble("AttackDamage");
        this.movementSpeed = tag.getDouble("MovementSpeed");
        this.armor = tag.getDouble("Armor");
        this.knockbackResistance = tag.getDouble("KnockbackResistance");

        this.isFavorite = tag.getBoolean("IsFavorite");
        this.isCommander = tag.getBoolean("IsCommander");
        this.cooldownTicks = tag.getInt("CooldownTicks");
        this.isOnCooldown = tag.getBoolean("IsOnCooldown");
        this.isWorking = tag.getBoolean("IsWorking");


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

        MoonDark.LOGGER.debug("DEBUG: Создан ShadowRecord для " + name + ", тип = " + warriorType);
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
        tag.putBoolean("AutoName", autoName);
        tag.putString("warriorType", warriorType.getName());
        tag.putString("ShadowRole", role.id());
        tag.putBoolean("Boss", boss);
        if (sourceType != null) tag.putString("SourceType", sourceType);
        if (sourceNbt != null) tag.put("SourceNbt", sourceNbt);
        tag.put("Equipment", equipment);

        tag.putDouble("MaxHealth", maxHealth);
        tag.putDouble("AttackDamage", attackDamage);
        tag.putDouble("MovementSpeed", movementSpeed);
        tag.putDouble("Armor", armor);
        tag.putDouble("KnockbackResistance", knockbackResistance);

        tag.putBoolean("IsFavorite", isFavorite);
        tag.putBoolean("IsCommander", isCommander);
        tag.putInt("CooldownTicks", cooldownTicks);
        tag.putBoolean("IsOnCooldown", isOnCooldown);
        tag.putBoolean("IsWorking",isWorking);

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
        this.autoName = false;
    }

    /**
     * Имя для показа: заданное игроком (или именем моба) — как есть, иначе название типа моба,
     * которое клиент переводит на свой язык. Сохранённое {@link #getName()} — английское с сервера.
     */
    public net.minecraft.network.chat.Component displayName() {
        if (autoName && sourceType != null) {
            var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(
                    net.minecraft.resources.ResourceLocation.tryParse(sourceType));
            if (type.isPresent()) return type.get().getDescription();
        }
        return net.minecraft.network.chat.Component.literal(name);
    }


    /**
     * Добавляет урон и рассчитывает опыт
     * @param damage нанесённый урон
     * @param isKill было ли это убийство
     * @param isBoss был ли это босс
     */
    public void addDamage(int damage, boolean isKill, boolean isBoss) {
        addDamage(damage, isKill, isBoss, 1.0);
    }

    /** @param xpMultiplier множитель опыта (Скрипторий владений) */
    public void addDamage(int damage, boolean isKill, boolean isBoss, double xpMultiplier) {
        this.damageDealt += damage;  // вместо totalDamage
        if (isKill) this.killsCount++; // вместо totalKills
        addXp((int) Math.round(XPCalculator.calculateXP(damage, isKill, isBoss) * xpMultiplier));
    }

    /** Опыт Казармы владений: воин тренируется, пока отдыхает в коллекции. */
    public void addTrainingXp(int xp) {
        addXp(xp);
    }

    private void addXp(int xp) {
        int oldRank = currentRank;
        this.currentXP += xp;

        int newRank = XPCalculator.getRankFromXP(currentXP);
        if (newRank > oldRank) {
            currentRank = newRank;
            // Уведомление о повышении ранга
            MoonDark.LOGGER.debug("Воин " + name + " повышен до " + XPCalculator.getRankName(newRank));
        }
    }
    // --- СНАРЯЖЕНИЕ ---

    /** Предмет слота в NBT (пустой тег — слот пуст). Ключ — {@code EquipmentSlot.getName()}. */
    public CompoundTag getEquipmentTag(String slot) {
        return equipment.getCompound(slot);
    }

    public void setEquipmentTag(String slot, CompoundTag item) {
        if (item == null || item.isEmpty()) equipment.remove(slot);
        else equipment.put(slot, item);
    }

    public boolean hasEquipment() {
        return !equipment.isEmpty();
    }

    /** Снаряжение из снимка моба переезжает в запись; в облике его больше нет. */
    private void moveEquipmentOutOfSnapshot() {
        if (sourceNbt == null) return;
        String[] armor = {"feet", "legs", "chest", "head"};
        String[] hands = {"mainhand", "offhand"};
        moveList("ArmorItems", armor);
        moveList("HandItems", hands);
    }

    private void moveList(String key, String[] slots) {
        net.minecraft.nbt.ListTag list = sourceNbt.getList(key, net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size() && i < slots.length; i++) {
            CompoundTag item = list.getCompound(i);
            if (!item.isEmpty()) equipment.put(slots[i], item.copy());
        }
        sourceNbt.remove(key);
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
    public boolean isWorking() { return isWorking; }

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
    public com.moonDark.entity.ShadowRole getRole() { return role; }
    @javax.annotation.Nullable
    public String getSourceType() { return sourceType; }

    public boolean isBoss() { return boss; }
    @javax.annotation.Nullable
    public CompoundTag getSourceNbt() { return sourceNbt; }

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
    public void setWorking(boolean working) { this.isWorking = working; }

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


    private static double baseAttribute(LivingEntity entity,
                                        net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                                        double fallback) {
        return entity.getAttributes().hasAttribute(attribute) ? entity.getAttributeBaseValue(attribute) : fallback;
    }

    private static double attribute(LivingEntity entity,
                                    net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                                    double fallback) {
        return entity.getAttributes().hasAttribute(attribute) ? entity.getAttributeValue(attribute) : fallback;
    }
}
