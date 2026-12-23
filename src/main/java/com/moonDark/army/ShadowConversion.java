package com.moonDark.army;

import com.moonDark.MoonDark;
import com.moonDark.attachment.ModAttachments;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.entity.ShadowEntityFactory;
import com.moonDark.entity.ShadowRole;
import com.moonDark.hackvisual.ShadowMark;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import com.moonDark.stats.ShadowRecord;
import com.moonDark.utils.ShadowRoles;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.Set;

/**
 * Превращение убитого моба в воина армии (этап 3а, геймкарта, раздел 7).
 * <p>
 * Моб возрождается <b>своим же типом</b> из снимка NBT: модель, анимации, снаряжение и родные
 * атаки сохраняются (скелет стреляет, ведьма бросает зелья, крипер взрывается). Связь
 * {@link ShadowBond} делает его воином владельца, метка {@link ShadowMark} — теневым на вид
 * (вариант А). ИИ перенастраивается: цели — враги владельца и враждебные мобы, свои не трогает.
 * <p>
 * Если сохранить оригинал нельзя (не {@link Mob}, тип в теге {@code moon_dark:shadow_template_only},
 * мод с типом удалён), используется резервный шаблон. Явное назначение имеет приоритет.
 */
public final class ShadowConversion {

    /** Мобы, которые превращаются только в шаблон MoonDark. */
    public static final TagKey<EntityType<?>> TEMPLATE_ONLY = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "shadow_template_only"));

    /** Поля NBT, которые не переносятся: состояние смерти, положение, связи, память мозга. */
    private static final Set<String> VOLATILE = Set.of(
            "UUID", "Health", "DeathTime", "HurtTime", "HurtByTimestamp", "Fire", "Motion", "Pos", "Rotation",
            "FallDistance", "OnGround", "Air", "PortalCooldown", "Leash", "Passengers", "Brain",
            "AbsorptionAmount", "active_effects", "ActiveEffects", "Tags", "NeoForgeData", "neoforge:attachments");

    /**
     * Снимки облика в момент смерти: ванилла при смерти выбрасывает снаряжение и очищает слоты
     * раньше, чем меч успевает взломать моба (скелет остался бы без лука).
     */
    private static final java.util.Map<Entity, CompoundTag> DEATH_SNAPSHOTS = new java.util.WeakHashMap<>();

    private ShadowConversion() {
    }

    /** Запомнить облик моба, убитого Монархом с мечом (до выпадения лута). */
    public static void rememberAtDeath(Mob mob) {
        if (canKeepOriginal(mob)) DEATH_SNAPSHOTS.put(mob, snapshot(mob));
    }

    public static boolean canKeepOriginal(LivingEntity entity) {
        return entity instanceof Mob && !(entity instanceof ShadowEntity) && !entity.getType().is(TEMPLATE_ONLY)
                && com.moonDark.entity.ShadowAssignments.template(entity.getType()) == null;
    }

    /** Снимок облика и снаряжения моба для возрождения. */
    public static CompoundTag snapshot(Mob mob) {
        CompoundTag tag = mob.saveWithoutId(new CompoundTag());
        VOLATILE.forEach(tag::remove);
        return tag;
    }

    /**
     * Взломанный моб становится временным воином владельца.
     *
     * @return новый воин в мире (оригинал удаляет вызывающий)
     */
    public static Mob convert(LivingEntity original, Player owner) {
        ShadowRole role = ShadowRoles.determine(original);
        Mob warrior = null;
        if (canKeepOriginal(original)) {
            CompoundTag snap = DEATH_SNAPSHOTS.remove(original);
            warrior = create(original.getType(), snap != null ? snap : snapshot((Mob) original), original.level(), owner, null, role);
        }
        if (warrior == null) {
            ShadowEntity template = ShadowEntityFactory.createTemporaryFromMob(original, owner);
            template.setOwner(owner);
            template.setRole(role);
            // Облик шаблонный, но вещи моба остаются при воине, как и у сохранившего облик
            for (EquipmentSlot slot : WarriorEquipment.SLOTS) {
                template.setItemSlot(slot, original.getItemBySlot(slot).copy());
                template.setDropChance(slot, 0);
            }
            warrior = template;
        }
        warrior.moveTo(original.getX(), original.getY(), original.getZ(), original.getYRot(), 0);
        if (warrior instanceof ShadowEntity template) {
            com.moonDark.utils.StatsCalculator.applyStats(template);
        } else {
            applyStats(warrior, owner, null);
        }
        original.level().addFreshEntity(warrior);
        return warrior;
    }

    /**
     * Создать воина-оригинал (ещё не в мире).
     *
     * @return воин или null, если тип недоступен или NBT не загружается
     */
    @Nullable
    public static Mob create(EntityType<?> type, CompoundTag snapshot, Level level, Player owner,
                             @Nullable String recordId, ShadowRole role) {
        Entity entity = type.create(level);
        if (!(entity instanceof Mob mob)) return null;
        try {
            mob.load(snapshot.copy());
        } catch (RuntimeException e) {
            MoonDark.LOGGER.warn("Взлом: {} не загружается из снимка, будет шаблон", BuiltInRegistries.ENTITY_TYPE.getKey(type), e);
            return null;
        }
        mob.setUUID(java.util.UUID.randomUUID());
        mob.setPersistenceRequired();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            mob.setDropChance(slot, 0); // снаряжение воина не выпадает
        }
        // Подобранное с земли не попало бы в запись и пропало: снаряжение меняется только через окно воина
        mob.setCanPickUpLoot(false);
        ShadowBond bond = mob.getData(ModAttachments.SHADOW_BOND);
        bond.owner = owner.getUUID();
        bond.recordId = recordId;
        bond.role = role;
        mob.setData(ShadowMark.MARK, true);
        mob.setHealth(mob.getMaxHealth());
        return mob;
    }

    /** Коллекционный воин: оригинал из записи или шаблон для старых записей (ещё не в мире). */
    public static Mob createElite(ShadowRecord record, Level level, Player owner) {
        Optional<EntityType<?>> type = record.getSourceType() == null ? Optional.empty()
                : EntityType.byString(record.getSourceType());
        if (type.isPresent() && record.getSourceNbt() != null) {
            Mob mob = create(type.get(), record.getSourceNbt(), level, owner, record.getId(), record.getRole());
            if (mob != null) {
                applyStats(mob, owner, record);
                com.moonDark.army.WarriorEquipment.applyTo(mob, record);
                return mob;
            }
        }
        ShadowEntity template = ShadowEntityFactory.createEliteFromRecord(record, level, owner);
        if (template != null) com.moonDark.army.WarriorEquipment.applyTo(template, record);
        return template;
    }

    /**
     * Характеристики воина-оригинала: здоровье и урон моба × бонус Монарха × класс;
     * у коллекционного — по записи (с прокачкой воина).
     */
    private static final net.minecraft.resources.ResourceLocation FORGE_ARMOR =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("moon_dark", "forge_armor");

    public static void applyStats(Mob mob, Player owner, @Nullable ShadowRecord record) {
        MonarchStats stats = MonarchManager.get(owner);
        ShadowRole role = Warriors.role(mob);
        double health;
        double damage;
        if (record != null) {
            health = com.moonDark.utils.StatsCalculator.calculateHealthForRecord(record, owner);
            damage = com.moonDark.utils.StatsCalculator.calculateDamageForRecord(record, owner);
        } else {
            // От исходных значений моба: повторное применение (повышение ранга) не умножает бонус ещё раз
            ShadowBond bond = Warriors.bond(mob);
            if (bond == null) bond = new ShadowBond(); // не воин: считаем от текущих значений
            AttributeInstance maxHealthAttr = mob.getAttribute(Attributes.MAX_HEALTH);
            AttributeInstance attackAttr = mob.getAttribute(Attributes.ATTACK_DAMAGE);
            if (bond.baseHealth < 0) bond.baseHealth = maxHealthAttr == null ? mob.getMaxHealth() : maxHealthAttr.getBaseValue();
            if (bond.baseDamage < 0) bond.baseDamage = attackAttr == null ? 0 : attackAttr.getBaseValue();
            health = bond.baseHealth * (1 + stats.getHealthBonus()) * role.healthMultiplier();
            damage = bond.baseDamage * (1 + stats.getDamageBonus()) * role.damageMultiplier();
        }
        AttributeInstance maxHealth = mob.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth != null && health > 0) maxHealth.setBaseValue(health);
        AttributeInstance attack = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attack != null && damage > 0) attack.setBaseValue(damage);
        if (record != null) {
            clearLegacyTreeModifiers(mob);
            // Кузня владений: прибавка брони воинам коллекции
            AttributeInstance armor = mob.getAttribute(Attributes.ARMOR);
            double forge = com.moonDark.domain.DomainLogic.forgeArmor(owner);
            if (armor != null) {
                armor.removeModifier(FORGE_ARMOR);
                if (forge > 0) armor.addPermanentModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                        FORGE_ARMOR, forge, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
            }
        }
        mob.setHealth(mob.getMaxHealth());
    }

    /**
     * Перенастроить ИИ взломанного моба: цели — враги владельца и враждебные мобы,
     * движение — по приказу армии. Родные цели атаки (ближний бой, лук, зелья) остаются.
     * Вызывается при каждом появлении в мире: после загрузки цели строятся заново.
     */
    public static void bindAi(Mob mob) {
        mob.targetSelector.removeAllGoals(goal -> true);
        mob.goalSelector.removeAllGoals(goal -> goal instanceof ArmyOrderGoal);
        boolean fights = WarriorRoles.fights(Warriors.role(mob));
        if (fights) {
            mob.targetSelector.addGoal(1, new OwnerDefenseTargetGoal(mob));
            mob.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(mob, LivingEntity.class, 10, true, false,
                    target -> target instanceof Enemy && !(target instanceof Player) && !Warriors.isAlly(mob, target)
                            && Warriors.mayEngage(mob, target)));
        }
        mob.goalSelector.addGoal(1, new ArmyOrderGoal(mob));
        WarriorRoles.bind(mob); // танк, целитель, ремесленник
        if (!fights || Warriors.isAlly(mob, mob.getTarget()) || mob.getTarget() instanceof Player) mob.setTarget(null);
    }

    /** Сервер: можно ли создавать воинов в этом мире (для тестов и проверок). */
    public static boolean isServer(Level level) {
        return level instanceof ServerLevel;
    }

    /** Модификаторы прежнего дерева развития воинов (декабрь 2026, убрано: дерево у игрока) — снять с сохранённых воинов. */
    public static void clearLegacyTreeModifiers(Mob mob) {
        for (String id : new String[]{"tree_plating", "tree_steadfast", "tree_swiftness"}) {
            net.minecraft.resources.ResourceLocation rl = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("moon_dark", id);
            for (var attribute : java.util.List.of(Attributes.ARMOR, Attributes.KNOCKBACK_RESISTANCE, Attributes.MOVEMENT_SPEED)) {
                AttributeInstance instance = mob.getAttribute(attribute);
                if (instance != null) instance.removeModifier(rl);
            }
        }
    }
}
