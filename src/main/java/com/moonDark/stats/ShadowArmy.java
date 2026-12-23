package com.moonDark.stats;

import com.moonDark.MoonDark;
import com.moonDark.config.MoonDarkConfig;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.entity.ShadowEntityFactory;
import com.moonDark.entity.WarriorType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.stream.Collectors;

import static com.moonDark.utils.GetLookingAtWarrior.getLookingAtWarrior;


/**
 * Управление армией теневых воинов.
 * <p>
 * ТРИ списка:
 * - collection: воины "в кармане" (данные)
 * - eliteWarriors: призванные элитные воины (из коллекции)
 * - temporaryWarriors: временные воины (боевые призывы)
 */
public class ShadowArmy {

    // ==================== ПОЛЯ ====================

    /**
     * Коллекция сохранённых воинов (в кармане) - ID -> ShadowRecord
     */
    private Map<String, ShadowRecord> collection = new HashMap<>();

    /**
     * Элитные воины на поле (призванные из коллекции)
     */
    private List<Mob> eliteWarriors = new ArrayList<>();

    /**
     * Временные воины на поле (боевые призывы)
     */
    private List<Mob> temporaryWarriors = new ArrayList<>();

    /**
     * Лимит коллекции от уровня Монарха (В27: 5 + уровень/4); выставляет {@link ArmyManager}.
     * Не сохраняется: считается заново при каждом обращении к армии.
     */
    private int levelCollectionLimit = 5;
    /** Лимит боссов (элиты) в коллекции от уровня — отдельный от обычных воинов. */
    private int levelBossLimit = 1;

    /** Дополнительные слоты коллекции (награды, команды); сохраняются. */
    private int bonusCollectionSlots = 0;



    private boolean dirty = false;

    // ==================== DIRTY FLAG ====================

    public boolean isDirty() { return dirty; }
    public void markDirty() { dirty = true; }
    public void markClean() { dirty = false; }

    // ==================== КОНСТРУКТОРЫ ====================

    public ShadowArmy() {
        this.collection = new HashMap<>();
        this.eliteWarriors = new ArrayList<>();
        this.temporaryWarriors = new ArrayList<>();
    }

    public ShadowArmy(CompoundTag tag) {
        this();
        this.load(tag);
    }

    // ==================== КОЛЛЕКЦИЯ (в кармане) ====================

    /**
     * Сохраняет моба в коллекцию.
     */
    public boolean saveToCollection(LivingEntity original) {
        if (isCollectionFullFor(original)) {
            return false;
        }

        String id = generateId(original);
        if (collection.containsKey(id)) {
            return false;
        }

        ShadowRecord record = new ShadowRecord(original, id);
        collection.put(id, record);
        dirty = true;
        return true;
    }

    /**
     * Захватывает теневого воина, на которого смотрит игрок, в коллекцию.
     *
     * @param player игрок
     * @return true если захват успешен
     */
    public boolean captureLookingWarrior(Player player) {
        Mob warrior = getLookingAtWarrior(player);

        if (warrior == null) {
            player.sendSystemMessage(Component.literal("§cВы не смотрите на теневого воина!"));
            return false;
        }

        if (!player.getUUID().equals(com.moonDark.army.Warriors.owner(warrior))) {
            player.sendSystemMessage(Component.literal("§cЭто не ваш теневой воин!"));
            return false;
        }

        // уже есть в коллекции?
        if (com.moonDark.army.Warriors.recordId(warrior) != null) {//Если recordId такой уже есть
            player.sendSystemMessage(Component.literal("§cЭтот воин уже из коллекции! Нельзя клонировать."));
            return false;
        }

        if (isCollectionFullFor(warrior)) {
            boolean boss = com.moonDark.player.MonarchLeveling.isBoss(warrior);
            player.sendSystemMessage(Component.translatable(boss ? "message.moon_dark.collection.full_boss"
                    : "message.moon_dark.collection.full", boss ? getMaxBossCollectionSize() : getMaxCollectionSize()));
            return false;
        }

        // Сохраняем в коллекцию
        String id = generateId(warrior);
        ShadowRecord record = new ShadowRecord(warrior, id);
        collection.put(id, record);

        temporaryWarriors.remove(warrior);
        warrior.discard();
        dirty = true;

        player.sendSystemMessage(
                Component.literal("§5§l⛓️ §fТеневой воин §d" + warrior.getName().getString() + " §fсохранён в коллекцию!")
        );

        return true;
    }

    private String generateId(LivingEntity entity) {
        String type = entity.getType().getDescriptionId().toString().replace(":", ".");
        int number = collection.size() + 1;
        String baseId = type + "_" + number;

        while (collection.containsKey(baseId)) {
            number++;
            baseId = type + "_" + number;
        }

        return baseId;
    }

    public ShadowRecord getFromCollection(String id) {
        return collection.get(id);
    }

    public Collection<ShadowRecord> getAllRecords() {
        return collection.values();
    }

    public List<ShadowRecord> getRecordsAsList() {
        return new ArrayList<>(collection.values());
    }

    public boolean deleteRecord(String id) {
        boolean removed = collection.remove(id) != null;
        if (removed) dirty = true;
        return removed;
    }

    public void toggleFavorite(String id) {
        ShadowRecord record = collection.get(id);
        if (record != null) {
            record.toggleFavorite();
            dirty = true;
        }
    }

    public void clearCollection() {
        collection.clear();
        dirty = true;
    }

    // ==================== ЭЛИТНЫЕ ВОИНЫ (из коллекции) ====================

    /**
     * Призывает элитного воина из коллекции на поле.
     */
    public boolean summonEliteAtPlayerId(String id, Player player, Vec3 position) {
        recallStrays(player);
        ShadowRecord record = collection.get(id);

        if (record == null) return false;


        if (!record.isReady()) return false;
        // Работающие во владениях не призываются (правки 7)
        if (record.isWorking()) return false;

        if (isFieldFull()) return false;


        if (isEliteAlreadySummoned(id)) return false; // итог сообщает summonAllEliteAtPlayer

        Mob warrior = com.moonDark.army.ShadowConversion.createElite(record, player.level(), player);
        warrior.setPos(position.x, position.y, position.z);
        player.level().addFreshEntity(warrior);

        addEliteWarrior(warrior);
        record.onSummon();
        com.moonDark.effects.MoonEffects.summon(warrior);

        MoonDark.LOGGER.debug("DEBUG: УСПЕХ! Воин " + id + " призван");
        return true;
    }

    /**
     * Призывает всех элитных воинов из коллекции на позицию игрока.
     *
     * @param player игрок
     * @return
     */
    public boolean summonAllEliteAtPlayer(Player player) {
        recallStrays(player);
        List<String> ids = new ArrayList<>(collection.keySet());
        if (ids.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.moon_dark.summon.empty"), true);
            return false;
        }

        // Дуга за спиной игрока
        double rad = Math.toRadians(player.getYRot());
        double forwardX = -Math.sin(rad), forwardZ = Math.cos(rad);
        double rightX = Math.cos(rad), rightZ = Math.sin(rad);
        double backX = player.getX() - forwardX * 2.5;
        double backZ = player.getZ() - forwardZ * 2.5;
        double baseY = player.getY() + 0.2;

        int summoned = 0, onField = 0, cooling = 0, working = 0, minCooldown = Integer.MAX_VALUE;
        boolean full = false;
        int index = 0;
        for (String id : ids) {
            ShadowRecord record = collection.get(id);
            if (record.isWorking()) {
                working++;
            } else if (isEliteAlreadySummoned(id)) {
                onField++;
            } else if (!record.isReady()) {
                cooling++;
                minCooldown = Math.min(minCooldown, record.getCooldownTicks());
            } else if (isFieldFull()) {
                full = true;
            } else {
                double offset = (index++ - (ids.size() - 1) / 2.0) * 1.2;
                if (summonEliteAtPlayerId(id, player, new Vec3(backX + rightX * offset, baseY, backZ + rightZ * offset))) summoned++;
            }
        }

        // Одно сообщение на нажатие, а не по строке на каждого воина
        Component message;
        if (summoned > 0) {
            message = Component.translatable("message.moon_dark.summon.done", summoned);
        } else if (working == ids.size()) {
            message = Component.translatable("message.moon_dark.summon.all_working");
        } else if (onField + working == ids.size()) {
            message = Component.translatable("message.moon_dark.summon.all_on_field");
        } else if (full) {
            message = Component.translatable("message.moon_dark.summon.field_full");
        } else if (cooling > 0) {
            message = Component.translatable("message.moon_dark.summon.cooldown", (minCooldown + 19) / 20);
        } else {
            message = Component.translatable("message.moon_dark.summon.none");
        }
        player.displayClientMessage(message, true);
        return summoned > 0;
    }

    /**
     * Призывает элитного воина из коллекции на указанную позицию.
     *
     * @param recordId ID записи в коллекции
     * @param owner владелец
     * @param position точная позиция спавна
     * @return true если успешно
     */
    public boolean summonEliteAtPosition(String recordId, Player owner, Vec3 position) {
        ShadowRecord record = collection.get(recordId);
        if (record == null) {
            MoonDark.LOGGER.debug("summonEliteAtPosition: Record not found: " + recordId);
            return false;
        }
        if (record.isWorking()) return false; // работает во владениях

        // Проверка лимита
        if (isFieldFull()) {
            owner.sendSystemMessage(Component.literal("§cДостигнут лимит элитных воинов!"));
            return false;
        }

        // Проверка: уже призван?
        for (Mob existing : eliteWarriors) {
            if (recordId.equals(com.moonDark.army.Warriors.recordId(existing))) {
                MoonDark.LOGGER.debug("summonEliteAtPosition: Already summoned: " + recordId);
                return false;
            }
        }

        // ===== ПРОВЕРКА МИРА =====
        Level level = owner.level();
        if (level == null) {
            MoonDark.LOGGER.debug("summonEliteAtPosition: Level is null!");
            return false;
        }

        // ===== ПРОВЕРКА ПОЗИЦИИ =====
        if (position == null) {
            MoonDark.LOGGER.debug("summonEliteAtPosition: Position is null!");
            return false;
        }

        MoonDark.LOGGER.debug("summonEliteAtPosition: Creating warrior at " + position);

        // Создаём воина
        Mob warrior = com.moonDark.army.ShadowConversion.createElite(record, level, owner);

        if (warrior == null) {
            MoonDark.LOGGER.debug("summonEliteAtPosition: Failed to create warrior");
            return false;
        }

        // ===== ПРОВЕРЯЕМ, НЕТ ЛИ УЖЕ ТАКОЙ СУЩНОСТИ =====
        // Генерируем новый UUID, чтобы избежать конфликтов
        warrior.setUUID(UUID.randomUUID());

        // Устанавливаем позицию
        warrior.setPos(position.x, position.y, position.z);

        // ===== ПРИНУДИТЕЛЬНОЕ ДОБАВЛЕНИЕ =====
        // Пытаемся добавить в мир
        boolean spawned = level.addFreshEntity(warrior);

        if (!spawned) {
            MoonDark.LOGGER.debug("summonEliteAtPosition: addFreshEntity failed, trying force spawn...");
        }

        if (spawned) {
            addEliteWarrior(warrior);
            record.onSummon();
            com.moonDark.effects.MoonEffects.summon(warrior);
            MoonDark.LOGGER.debug("summonEliteAtPosition: ✅ Successfully spawned " + record.getName() + " at " + position);
            return true;
        }

        MoonDark.LOGGER.debug("summonEliteAtPosition: ❌ Failed to spawn entity");
        return false;
    }

    /**
     * Воины коллекции, оставшиеся в другом измерении, возвращаются в коллекцию без перезарядки;
     * уничтоженные (не просто выгруженные с чанком) убираются из списка поля.
     * Иначе воин, оставшийся в обычном мире, числился «на поле» и не призывался в разломе (правки 5).
     *
     * @return сколько воинов вернулось
     */
    public int recallStrays(Player player) {
        int count = 0;
        for (java.util.Iterator<Mob> it = eliteWarriors.iterator(); it.hasNext(); ) {
            Mob warrior = it.next();
            boolean destroyed = warrior.isRemoved() && warrior.getRemovalReason() != null
                    && warrior.getRemovalReason().shouldDestroy();
            if (destroyed) {
                it.remove();
            } else if (warrior.level() != player.level()) {
                if (!warrior.isRemoved()) warrior.discard();
                it.remove();
                count++;
            }
        }
        if (count > 0) dirty = true;
        return count;
    }

    /**
     * Владелец сменил измерение: живые воины коллекции, бывшие с ним на поле, переходят следом
     * (встают за спиной, здоровье сохраняется, без перезарядки). Выгруженные с чанками остаются
     * в коллекции — их призывают обычным образом.
     *
     * @return сколько воинов перешло
     */
    public int followOwner(Player player) {
        java.util.Map<String, Float> follow = new java.util.LinkedHashMap<>();
        for (Mob warrior : eliteWarriors) {
            String id = com.moonDark.army.Warriors.recordId(warrior);
            if (id != null && !warrior.isRemoved() && warrior.isAlive() && warrior.level() != player.level()) {
                follow.put(id, warrior.getHealth());
            }
        }
        recallStrays(player);
        double rad = Math.toRadians(player.getYRot());
        double backX = player.getX() + Math.sin(rad) * 2.0, backZ = player.getZ() - Math.cos(rad) * 2.0;
        int index = 0, moved = 0;
        for (var entry : follow.entrySet()) {
            ShadowRecord record = collection.get(entry.getKey());
            if (record == null || isEliteAlreadySummoned(entry.getKey())) continue;
            Mob warrior = com.moonDark.army.ShadowConversion.createElite(record, player.level(), player);
            double offset = (index++ - (follow.size() - 1) / 2.0) * 1.2;
            warrior.setPos(backX + Math.cos(rad) * offset, player.getY() + 0.1, backZ + Math.sin(rad) * offset);
            warrior.setHealth(Math.min(entry.getValue(), warrior.getMaxHealth()));
            player.level().addFreshEntity(warrior);
            addEliteWarrior(warrior);
            com.moonDark.effects.MoonEffects.summon(warrior);
            moved++;
        }
        if (moved > 0) dirty = true;
        return moved;
    }

    /** Этот воин уже числится на поле (другой объект той же записи). */
    public boolean hasOtherOnField(Mob warrior, String recordId) {
        for (Mob other : eliteWarriors) {
            if (other != warrior && !other.isRemoved() && recordId.equals(com.moonDark.army.Warriors.recordId(other))) return true;
        }
        return false;
    }

    /**
     * Возвращает элитного воина в коллекцию (спрятать).
     */
    public void returnEliteToCollection(Mob warrior) {
        if (eliteWarriors.remove(warrior)) {
            com.moonDark.effects.MoonEffects.recall(warrior);
            warrior.discard();
        }
    }

    /**
     * Возвращает всех элитных воинов в коллекцию.
     */
    public void returnAllEliteToCollection() {
        for (Mob warrior : eliteWarriors) {
            com.moonDark.effects.MoonEffects.recall(warrior);
            warrior.discard();
        }
        eliteWarriors.clear();
    }

    // ==================== ВРЕМЕННЫЕ ВОИНЫ (боевые призывы) ====================

    /**
     * Добавляет временного воина на поле (при убийстве моба).
     */
    public boolean addTemporaryWarrior(Mob entity) {
        this.temporaryWarriors.add(entity);
        return true;
    }


    /**
     * Возвращает всех временных воинов (для GUI).
     */
    public List<Mob> getTemporaryWarriors() {
        return temporaryWarriors;
    }

    /**
     * Возвращает всех коллекционных воинов (для GUI).
     */
    public List<Mob> getEliteWarriors() {
        return eliteWarriors;
    }

    /**
     * Удаляет всех временных воинов с поля.
     */
    public void clearAllTemporary() {
        for (Mob warrior : temporaryWarriors) {
            warrior.discard();
        }
        temporaryWarriors.clear();
    }

    /**
     * Удаляет всех  воинов с поля.
     */
    public void clearAllArmy() {
        temporaryWarriors.clear();
        eliteWarriors.clear();
    }

    /**
     * Добавляет элитного воина в поле.
     */
    public void addEliteWarrior(Mob entity) {
        if (!eliteWarriors.contains(entity)) this.eliteWarriors.add(entity);
    }


    // ==================== ОБРАБОТКА СМЕРТИ ====================

    /**
     * Перезарядка записи: из конфига, у боссов своя. Раньше число хранилось в данных игрока (30 с)
     * и правка значения по умолчанию не доходила до старых сохранений.
     */
    public static int cooldownTicks(ShadowRecord record, @org.jetbrains.annotations.Nullable Player owner) {
        int base = record.isBoss() ? MoonDarkConfig.ARMY_BOSS_COOLDOWN_TICKS.get() : MoonDarkConfig.ARMY_COOLDOWN_TICKS.get();
        // «Зов тени» в дереве развития игрока сокращает перезарядку
        // «Зов тени» и Алтарь Возврата владений (с магом) складываются, но не ниже четверти
        if (owner == null) return base;
        double multiplier = Math.max(0.25, com.moonDark.player.tree.PlayerTree.cooldownMultiplier(owner)
                - com.moonDark.domain.DomainLogic.altarReduction(owner));
        return (int) Math.round(base * multiplier);
    }

    /**
     * Владелец погиб: все воины уходят с поля. Воины коллекции — на перезарядку,
     * временные исчезают навсегда.
     *
     * @return сколько воинов ушло
     */
    public int onOwnerDeath(Player owner) {
        int gone = 0;
        for (Mob warrior : new ArrayList<>(eliteWarriors)) {
            String recordId = com.moonDark.army.Warriors.recordId(warrior);
            ShadowRecord record = recordId == null ? null : collection.get(recordId);
            if (record != null) record.startCooldown(cooldownTicks(record, owner));
            if (warrior.isAlive()) vanish(warrior);
            gone++;
        }
        for (Mob warrior : new ArrayList<>(temporaryWarriors)) {
            if (warrior.isAlive()) vanish(warrior);
            gone++;
        }
        eliteWarriors.clear();
        temporaryWarriors.clear();
        dirty = true;
        return gone;
    }

    /** Воин рассыпается тенью и исчезает (не смерть: без трупа и опыта). */
    private static void vanish(Mob warrior) {
        if (warrior.level() instanceof net.minecraft.server.level.ServerLevel level) {
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, warrior.getX(), warrior.getY() + warrior.getBbHeight() / 2,
                    warrior.getZ(), 20, warrior.getBbWidth() / 2, warrior.getBbHeight() / 3, warrior.getBbWidth() / 2, 0.02);
        }
        warrior.discard();
    }

    /**
     * Вызывается при смерти любого воина на поле.
     */
    public void onWarriorDeath(Mob warrior, @org.jetbrains.annotations.Nullable Player owner) {
        // Проверяем элитных
        if (eliteWarriors.remove(warrior)) {
            String recordId = com.moonDark.army.Warriors.recordId(warrior);
            if (recordId != null) {
                ShadowRecord record = collection.get(recordId);
                if (record != null) {
                    // «Быстрый возврат» из дерева развития сокращает перезарядку
                    record.startCooldown(cooldownTicks(record, owner));
                    dirty = true; // клиент должен увидеть КД в коллекции
                }
            }
        }

        // Проверяем временных
        temporaryWarriors.remove(warrior);

    }


    /**
     * Обновление состояния (каждый тик).
     */
    public void tick() {
        // Обновляем перезарядку в коллекции
        for (ShadowRecord record : collection.values()) {
            boolean wasOnCooldown = record.isOnCooldown();
            record.tickCooldown();
            if (wasOnCooldown && !record.isOnCooldown()) dirty = true; // воин снова готов
        }

        // Проверка на случай, если воин умер без вызова die() (редко)
        eliteWarriors.removeIf(warrior -> !warrior.isAlive());
        temporaryWarriors.removeIf(warrior -> !warrior.isAlive());
    }

    // ==================== УПРАВЛЕНИЕ АРМИЕЙ ====================

    /**
     * Включить Ai воины начинают бить всех
     */
    public void enableTargeting() {
        for (Mob w : eliteWarriors) {
            if (w.isAlive()) w.targetSelector.enableControlFlag(Goal.Flag.TARGET);
        }
        for (Mob w : temporaryWarriors) {
            if (w.isAlive()) w.targetSelector.enableControlFlag(Goal.Flag.TARGET);
        }
    }


    /**
     * Приказ ВСЕМ воинам атаковать цель.
     */
    public void orderAllToAttack(LivingEntity target) {
        enableTargeting();
        for (Mob w : eliteWarriors) {
            if (w.isAlive()) w.setTarget(target);
        }
        for (Mob w : temporaryWarriors) {
            if (w.isAlive()) w.setTarget(target);
        }
    }

    /**
     * Приказ ВСЕМ воинам атаковать цель.
     */
    public void attackAll(Player player) {
        for (Mob w : eliteWarriors) {
            if (w.isAlive()) {
                w.targetSelector.enableControlFlag(Goal.Flag.TARGET);
            }
        }
        for (Mob w : temporaryWarriors) {
            if (w.isAlive()) {
                w.targetSelector.enableControlFlag(Goal.Flag.TARGET);
            }
        }
    }

    /**
     * Приказ ВСЕМ воинам остановиться.
     */
    public void orderAllToStop() {
        for (Mob w : eliteWarriors) {
            if (w.isAlive()) {
                w.setTarget(null);
                w.getNavigation().stop();
            }
        }
        for (Mob w : temporaryWarriors) {
            if (w.isAlive()) {
                w.setTarget(null);
                w.getNavigation().stop();
            }
        }
    }

    /**
     * Приказ ВСЕМ воинам следовать за игроком.
     */
    public void orderAllToFollow(Player player) {
        for (Mob w : eliteWarriors) {
            if (w.isAlive()) {
                w.getNavigation().moveTo(player, 1.0);
            }
        }
        for (Mob w : temporaryWarriors) {
            if (w.isAlive()) {
                w.getNavigation().moveTo(player, 1.0);
            }
        }
    }

    /**
     * Приказ ВСЕМ воинам идти к игроку.
     */
    public static void executeSummon(Player player) {
        ShadowArmy army = ArmyManager.getArmy(player);

        // Отдаём приказ всем временным воинам
        for (Mob warrior : army.getTemporaryWarriors()) {
            if (warrior.isAlive()) {
                warrior.targetSelector.disableControlFlag(Goal.Flag.TARGET);
                warrior.getNavigation().moveTo(player, 1.5);  // идти к игроку
                warrior.setTarget(null);                      // прекратить атаку
            }
        }

//         Отдаём приказ всем элитным воинам (если есть)
        for (Mob warrior : army.getEliteWarriors()) {
            if (warrior.isAlive()) {
                warrior.getNavigation().moveTo(player, 1.5);
                warrior.setTarget(null);
            }
        }

    }


    /**
     * Убить всех воинов на поле.
     */
    public void killAll() {
        for (Mob w : eliteWarriors) {
            if (w.isAlive()) w.discard();
        }
        for (Mob w : temporaryWarriors) {
            if (w.isAlive()) w.discard();
        }
        eliteWarriors.clear();
        temporaryWarriors.clear();
    }

    // ==================== ГЕТТЕРЫ ====================

    public int getCollectionSize() {
        return collection.size();
    }

    public int getMaxCollectionSize() {
        return levelCollectionLimit + bonusCollectionSlots;
    }

    /** Лимит коллекции от уровня (вызывает {@link ArmyManager}). */
    public void setLevelCollectionLimit(int limit) {
        this.levelCollectionLimit = Math.max(0, limit);
    }

    /** Лимит воинов на поле из конфига; 0 — без лимита (геймкарта: «не ограничено»). */
    private static int fieldLimit() {
        try {
            return com.moonDark.config.MoonDarkConfig.ARMY_FIELD_LIMIT.get();
        } catch (IllegalStateException notLoaded) {
            return 0;
        }
    }

    public boolean isFieldFull() {
        int limit = fieldLimit();
        return limit > 0 && eliteWarriors.size() >= limit;
    }



    public int getEliteCount() {
        return eliteWarriors.size();
    }

    /** Лимит воинов на поле, или 0 — без лимита. */
    public int getMaxEliteOnField() {
        return fieldLimit();
    }

    public int getTemporaryCount() {
        return temporaryWarriors.size();
    }

    public int getTotalActiveCount() {
        return eliteWarriors.size() + temporaryWarriors.size();
    }

    public int getReadyCount() {
        return (int) collection.values().stream().filter(ShadowRecord::isReady).count();
    }

    /** Заняты ли слоты обычных воинов (боссы считаются отдельно). */
    public boolean isCollectionFull() {
        return getNormalCount() >= getMaxCollectionSize();
    }

    /** Заняты ли слоты того вида, к которому относится моб: босс — элита, остальные — воины. */
    public boolean isCollectionFullFor(LivingEntity entity) {
        return com.moonDark.player.MonarchLeveling.isBoss(entity)
                ? getBossCount() >= getMaxBossCollectionSize()
                : isCollectionFull();
    }

    public int getBossCount() {
        return (int) collection.values().stream().filter(ShadowRecord::isBoss).count();
    }

    public int getNormalCount() {
        return collection.size() - getBossCount();
    }

    public int getMaxBossCollectionSize() {
        return levelBossLimit;
    }

    public void setLevelBossLimit(int limit) {
        this.levelBossLimit = Math.max(0, limit);
    }

    public boolean isEliteSlotAvailable() {
        return !isFieldFull();
    }

    public List<Mob> getAllActiveWarriors() {
        List<Mob> all = new ArrayList<>();
        all.addAll(eliteWarriors);
        all.addAll(temporaryWarriors);
        return all;
    }

    public double getTotalActiveDamage() {
        double total = 0;
        for (Mob w : eliteWarriors) {
            if (w.isAlive() && w.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE)) total += w.getAttributeValue(Attributes.ATTACK_DAMAGE);
        }
        for (Mob w : temporaryWarriors) {
            if (w.isAlive() && w.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE)) total += w.getAttributeValue(Attributes.ATTACK_DAMAGE);
        }
        return total;
    }

    /**
     * Возвращает список записей коллекции, отфильтрованных по типу воина (с возможностью фильтрации по готовности).
     *
     * @param type тип воина (WarriorType)
     * @param onlyReady только готовых к призыву
     * @return список ShadowRecord
     */
    public List<ShadowRecord> getRecordsByType(WarriorType type, boolean onlyReady) {
        if (type == null) return new ArrayList<>();
        return collection.values().stream()
                .filter(record -> record.getWarriorType() != null && record.getWarriorType() == type)
                .filter(record -> !onlyReady || record.isReady())
                .collect(Collectors.toList());
    }

    // ==================== СОРТИРОВКА ДЛЯ GUI ====================

    public List<ShadowRecord> getRecordsSortedByDamage() {
        return collection.values().stream()
                .sorted((a, b) -> Double.compare(b.getAttackDamage(), a.getAttackDamage()))
                .collect(Collectors.toList());
    }

    public List<ShadowRecord> getRecordsSortedByHealth() {
        return collection.values().stream()
                .sorted((a, b) -> Double.compare(b.getMaxHealth(), a.getMaxHealth()))
                .collect(Collectors.toList());
    }

    public List<ShadowRecord> getRecordsSortedByKills() {
        return collection.values().stream()
                .sorted((a, b) -> Integer.compare(b.getKillsCount(), a.getKillsCount()))
                .collect(Collectors.toList());
    }

    // ==================== СОХРАНЕНИЕ ====================

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();

        tag.putInt("BonusCollectionSlots", bonusCollectionSlots);

        ListTag collectionList = new ListTag();
        for (ShadowRecord record : collection.values()) {
            collectionList.add(record.save());
        }
        tag.put("Collection", collectionList);

        return tag;
    }

    public void load(CompoundTag tag) {
        // Если в NBT нет значения, оставляем текущее значение поля
        if (tag.contains("BonusCollectionSlots")) {
            this.bonusCollectionSlots = tag.getInt("BonusCollectionSlots");
        } else if (tag.contains("MaxCollectionSize")) {
            // Старый формат: фиксированный лимит 30; всё сверх него было добавлено бонусом
            this.bonusCollectionSlots = Math.max(0, tag.getInt("MaxCollectionSize") - 30);
        }

        this.collection.clear();

        ListTag collectionList = tag.getList("Collection", 10);
        for (int i = 0; i < collectionList.size(); i++) {
            ShadowRecord record = new ShadowRecord(collectionList.getCompound(i));
            collection.put(record.getId(), record);
        }

        this.eliteWarriors.clear();
        this.temporaryWarriors.clear();
        this.dirty = false;
    }

    // ==================== УТИЛИТЫ ====================

    /**
     * Проверяет, не призван ли уже этот воин на поле.
     */
    private boolean isEliteAlreadySummoned(String id) {
        for (Mob w : eliteWarriors) {
            if (id.equals(com.moonDark.army.Warriors.recordId(w))) {
                return true;
            }
        }
        return false;
    }

    public void increaseMaxCollectionSize(int additional) {
        this.bonusCollectionSlots += additional;
        dirty = true;
    }


    @Override
    public String toString() {
        return String.format("ShadowArmy{collection=%d/%d, elite=%d, temporary=%d, ready=%d}",
                getCollectionSize(), getMaxCollectionSize(),
                eliteWarriors.size(), temporaryWarriors.size(),
                getReadyCount());
    }
}