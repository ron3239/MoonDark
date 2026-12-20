package com.moonDark.entity.shadowType;

import com.moonDark.entity.ModEntities;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.stats.ShadowRecord;
import com.moonDark.utils.StatsCalculator;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;

/**
 * Теневой воин ближнего боя.
 * <p>
 * Может быть:
 * <ul>
 *   <li>Элитным — создан из записи ShadowRecord</li>
 *   <li>Временным — создан из живого моба</li>
 * </ul>
 */
public class ShadowWarriorEntity extends ShadowEntity {

    public ShadowWarriorEntity(EntityType<? extends ShadowEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    // ============================================================
    //  ФАБРИКИ СОЗДАНИЯ
    // ============================================================

    /**
     * Создание элитного воина из записи.
     *
     * @param record запись воина
     * @param level  мир
     * @param owner  владелец
     * @return элитный воин
     */
    public static ShadowWarriorEntity createFromRecord(ShadowRecord record, Level level, Player owner) {
        ShadowWarriorEntity warrior = new ShadowWarriorEntity(ModEntities.SHADOW_WARRIOR.get(), level);

        warrior.setRecordId(record.getId());
        warrior.setOwner(owner);
        warrior.setPos(owner.getX(), owner.getY() + 1, owner.getZ());

        warrior.baseDamage = record.getAttackDamage();
        warrior.baseHealth = record.getMaxHealth();

        warrior.getAttribute(Attributes.MAX_HEALTH).setBaseValue(warrior.baseHealth);
        warrior.setHealth((float) warrior.baseHealth);
        warrior.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(warrior.baseDamage);
        warrior.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(record.getMovementSpeed());

        StatsCalculator.applyStats(warrior);

        String rankPrefix = "§7[" + record.getRankName() + "§7] ";
        warrior.setCustomName(Component.literal(rankPrefix).append(record.displayName()));
        warrior.setCustomNameVisible(true);

        return warrior;
    }

    /**
     * Создание временного воина из живого моба.
     *
     * @param original оригинальный моб
     * @param owner    владелец
     * @return временный воин
     */
    public static ShadowWarriorEntity createFrom(LivingEntity original, Player owner) {
        ShadowWarriorEntity warrior = new ShadowWarriorEntity(ModEntities.SHADOW_WARRIOR.get(), original.level());

        //warrior.setOwner(owner);
        warrior.setPos(original.getX(), original.getY(), original.getZ());

        float maxHealth = original.getMaxHealth();
        double attackDamage = original.getAttribute(Attributes.ATTACK_DAMAGE) == null
                ? warrior.getAttributeValue(Attributes.ATTACK_DAMAGE) : original.getAttributeValue(Attributes.ATTACK_DAMAGE);
        double speed = original.getAttribute(Attributes.MOVEMENT_SPEED) == null
                ? warrior.getAttributeValue(Attributes.MOVEMENT_SPEED) : original.getAttributeValue(Attributes.MOVEMENT_SPEED);

        warrior.baseDamage = attackDamage;
        warrior.baseHealth = maxHealth;

        warrior.getAttribute(Attributes.MAX_HEALTH).setBaseValue(maxHealth);
        warrior.setHealth(maxHealth);
        warrior.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(attackDamage);
        warrior.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(speed);

        warrior.setCustomName(Component.literal("§7⚔ Временный воин"));
        warrior.setCustomNameVisible(true);

        return warrior;
    }

    // ============================================================
    //  ЦЕЛИ
    // ============================================================

    @Override
    protected void registerGoals() {
        // Цели для атаки
        this.targetSelector.addGoal(1, new com.moonDark.entity.ai.OwnerHurtByTargetGoalCustom(this));
        this.targetSelector.addGoal(2, new com.moonDark.entity.ai.OwnerHurtTargetGoalCustom(this));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Monster.class, 10, true, true,
                (target) -> !(target instanceof ShadowEntity)));
        this.targetSelector.addGoal(4, new HurtByTargetGoal(this).setAlertOthers());

        // Поведение
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2, true));
        this.goalSelector.addGoal(3, new FloatGoal(this));
        this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8.0f));
        this.goalSelector.addGoal(5, new RandomLookAroundGoal(this));
    }

    // ============================================================
    //  АТАКА
    // ============================================================

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hurt = super.doHurtTarget(target);

        if (hurt && target instanceof LivingEntity livingTarget) {
            double damage = this.getAttributeValue(Attributes.ATTACK_DAMAGE);
            lastDamageDealt = damage;
            boolean wasKill = !livingTarget.isAlive();

            addXPToRecord((int) damage, wasKill, false);
        }
        return hurt;
    }

    // ============================================================
    //  АНИМАЦИИ
    // ============================================================

    @Override
    protected <E extends ShadowEntity> PlayState predicate(final AnimationState<E> event) {
        if (event.isMoving()) {
            event.getController().setAnimation(WALK_ANIM);
            return PlayState.CONTINUE;
        }
        event.getController().setAnimation(IDLE_ANIM);
        return PlayState.CONTINUE;
    }

    // ============================================================
    //  ХАРАКТЕРИСТИКИ
    // ============================================================

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 10000)
                .add(Attributes.ATTACK_DAMAGE, 10000)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }
}
