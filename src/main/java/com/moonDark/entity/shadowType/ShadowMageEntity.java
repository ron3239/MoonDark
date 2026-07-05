package com.moonDark.entity.shadowType;

import com.moonDark.entity.ModEntities;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.entity.projectile.ShadowSkullProjectile;
import com.moonDark.stats.ShadowRecord;
import com.moonDark.utils.StatsCalculator;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.instance.SingletonAnimatableInstanceCache;
import software.bernie.geckolib.animation.*;

/**
 * Теневой маг — дальний боец.
 * <p>
 * Атакует огненными шарами. Поддерживает анимации:
 * <ul>
 *   <li>idle — ожидание</li>
 *   <li>walk — ходьба</li>
 *   <li>attack_fire — атака огненным шаром</li>
 *   <li>big_attack — специальная анимация для энергетической сферы</li>
 * </ul>
 */
public class ShadowMageEntity extends ShadowEntity implements RangedAttackMob {

    // ============================================================
    //  КОНСТАНТЫ
    // ============================================================

    private static final double RANGED_DAMAGE = 8.0;

    // ============================================================
    //  СИНХРОНИЗИРОВАННЫЕ ДАННЫЕ
    // ============================================================

    private static final EntityDataAccessor<Boolean> IS_ATTACKING =
            SynchedEntityData.defineId(ShadowMageEntity.class, EntityDataSerializers.BOOLEAN);

    private static final EntityDataAccessor<Boolean> IS_CHARGING =
            SynchedEntityData.defineId(ShadowMageEntity.class, EntityDataSerializers.BOOLEAN);

    private static final EntityDataAccessor<String> CURRENT_ANIMATION =
            SynchedEntityData.defineId(ShadowMageEntity.class, EntityDataSerializers.STRING);

    // ============================================================
    //  ПОЛЯ
    // ============================================================

    private final AnimatableInstanceCache cache = new SingletonAnimatableInstanceCache(this);

    private int attackTimer = 0;
    private Vec3 locatorPosition = null;

    // ============================================================
    //  АНИМАЦИИ
    // ============================================================

    private static final RawAnimation IDLE_ANIM = RawAnimation.begin().then("idle", Animation.LoopType.LOOP);
    private static final RawAnimation WALK_ANIM = RawAnimation.begin().then("walk", Animation.LoopType.LOOP);
    private static final RawAnimation ATTACK_ANIM = RawAnimation.begin().then("attack_fire", Animation.LoopType.HOLD_ON_LAST_FRAME);
    private static final RawAnimation BIG_ATTACK_ANIM = RawAnimation.begin().then("big_attack", Animation.LoopType.HOLD_ON_LAST_FRAME);

    // ============================================================
    //  КОНСТРУКТОРЫ
    // ============================================================

    public ShadowMageEntity(EntityType<? extends ShadowEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.ATTACK_DAMAGE, 8.0)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.FOLLOW_RANGE, 25.0);
    }

    // ============================================================
    //  СИНХРОНИЗАЦИЯ
    // ============================================================

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(IS_ATTACKING, false);
        builder.define(IS_CHARGING, false);
        builder.define(CURRENT_ANIMATION, "idle");
    }

    // ============================================================
    //  ГЕТТЕРЫ / СЕТТЕРЫ
    // ============================================================

    public boolean isAttacking() {
        return this.entityData.get(IS_ATTACKING);
    }

    public void setAttacking(boolean attacking) {
        this.entityData.set(IS_ATTACKING, attacking);
    }

    public void setLocatorPosition(Vec3 pos) {
        this.locatorPosition = pos;
    }

    public Vec3 getLocatorPosition() {
        return locatorPosition;
    }

    // ============================================================
    //  ДЛЯ ЭНЕРГЕТИЧЕСКОЙ СФЕРЫ
    // ============================================================

    public void setIsCharging(boolean charging) {
        this.entityData.set(IS_CHARGING, charging);
        if (!charging) {
            this.entityData.set(CURRENT_ANIMATION, "idle");
        }
    }

    public boolean isCharging() {
        return this.entityData.get(IS_CHARGING);
    }

    public void triggerAnimation(String animName) {
        this.entityData.set(CURRENT_ANIMATION, animName);
    }

    public String getCurrentAnimation() {
        return this.entityData.get(CURRENT_ANIMATION);
    }

    // ============================================================
    //  ФАБРИКИ СОЗДАНИЯ
    // ============================================================

    /**
     * Создание элитного мага из записи.
     *
     * @param record запись
     * @param level  мир
     * @param owner  владелец
     * @return элитный маг
     */
    public static ShadowMageEntity createFromRecord(ShadowRecord record, Level level, Player owner) {
        ShadowMageEntity mage = new ShadowMageEntity(ModEntities.SHADOW_MAGE.get(), level);
        mage.setRecordId(record.getId());
        mage.setPos(owner.getX(), owner.getY() + 1, owner.getZ());
        mage.setOwner(owner);
        mage.getAttribute(Attributes.MAX_HEALTH).setBaseValue(record.getMaxHealth());
        mage.setHealth((float) record.getMaxHealth());
        mage.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(record.getAttackDamage());
        mage.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(record.getMovementSpeed());

        StatsCalculator.applyStats(mage);

        String cleanName = record.getName().replace(" vs16", "").replace("vs16", "");
        String rankPrefix = "§b[" + record.getRankName() + "§b] ";
        mage.setCustomName(Component.literal(rankPrefix + cleanName));
        mage.setCustomNameVisible(true);

        return mage;
    }

    /**
     * Создание временного мага из моба.
     *
     * @param original оригинальный моб
     * @param owner    владелец
     * @return временный маг
     */
    public static ShadowMageEntity createFromMob(LivingEntity original, Player owner) {
        ShadowMageEntity mage = new ShadowMageEntity(ModEntities.SHADOW_MAGE.get(), original.level());
        mage.setPos(original.getX(), original.getY(), original.getZ());

        double maxHealth = original.getMaxHealth();
        double attackDamage = original.getAttributeValue(Attributes.ATTACK_DAMAGE);
        double speed = original.getAttributeValue(Attributes.MOVEMENT_SPEED);

        mage.getAttribute(Attributes.MAX_HEALTH).setBaseValue(maxHealth);
        mage.setHealth((float) maxHealth);
        mage.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(attackDamage);
        mage.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(speed);

        mage.setCustomName(Component.literal("§b⚡ Временный маг"));
        mage.setCustomNameVisible(true);

        return mage;
    }

    // ============================================================
    //  ЦЕЛИ
    // ============================================================

    @Override
    protected void registerGoals() {
        // Основные цели
        this.goalSelector.addGoal(1, new RangedAttackGoal(this, 1.0, 40, 25.0f));
        this.goalSelector.addGoal(2, new FloatGoal(this));
        this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 8.0f));
        this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));

        // Цели для атаки
        this.targetSelector.addGoal(1, new com.moonDark.entity.ai.OwnerHurtByTargetGoalCustom(this));
        this.targetSelector.addGoal(2, new com.moonDark.entity.ai.OwnerHurtTargetGoalCustom(this));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(
                this, Monster.class, 10, true, false,
                (target) -> !(target instanceof ShadowEntity)
        ));
        this.targetSelector.addGoal(4, new HurtByTargetGoal(this).setAlertOthers());
    }

    // ============================================================
    //  АТАКА
    // ============================================================

    @Override
    public void performRangedAttack(LivingEntity target, float velocity) {
        if (this.level().isClientSide) return;


        //todo когда создается маг его attack atribute не высчитывается от уровня монарха. Если монарх 100 то маг появляется с 2 а должен с 8
        double damage = this.getAttributeValue(Attributes.ATTACK_DAMAGE)*4;

        this.setAttacking(true);
        this.attackTimer = 0;

        // Создаем череп вместо огненного шара
        ShadowSkullProjectile skull = new ShadowSkullProjectile(
                this.level(),
                this,
                target,
                damage
        );

        // Позиция запуска
        Vec3 spawnPos = this.locatorPosition;
        if (spawnPos == null) {
            Vec3 lookVec = this.getLookAngle();
            spawnPos = this.getEyePosition().add(
                    lookVec.x * 1.2,
                    lookVec.y * 0.2,
                    lookVec.z * 1.2
            );
        }

        skull.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        this.level().addFreshEntity(skull);

        // Звук атаки
        this.playSound(SoundEvents.WITHER_SHOOT, 1.0f, 0.8f);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        return false;
    }

    // ============================================================
    //  ТИК
    // ============================================================

    @Override
    public void tick() {
        super.tick();

        // Сбрасываем флаг атаки через 25 тиков
        if (isAttacking()) {
            attackTimer++;
            if (attackTimer >= 25) {
                this.setAttacking(false);
                attackTimer = 0;
            }
        }
    }

    // ============================================================
    //  АНИМАЦИИ
    // ============================================================

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // Основной контроллер (движение)
        AnimationController<ShadowMageEntity> movementController = new AnimationController<>(this, "movement", 0, event -> {
            // Если атакует — приоритет атаки
            if (isAttacking()) {
                return PlayState.CONTINUE;
            }

            // Если заряжается для сферы — играем big_attack
            if (isCharging()) {
                String anim = getCurrentAnimation();
                if (anim.equals("big_attack")) {
                    event.getController().setAnimation(BIG_ATTACK_ANIM);
                    return PlayState.CONTINUE;
                }
            }

            // Движение или idle
            if (event.isMoving()) {
                event.getController().setAnimation(WALK_ANIM);
                return PlayState.CONTINUE;
            }

            event.getController().setAnimation(IDLE_ANIM);
            return PlayState.CONTINUE;
        });

        // Контроллер атаки
        AnimationController<ShadowMageEntity> attackController = new AnimationController<>(this, "attack", 0, event -> {
            if (isAttacking()) {
                event.getController().setAnimation(ATTACK_ANIM);
                return PlayState.CONTINUE;
            }
            return PlayState.STOP;
        });

        controllers.add(movementController);
        controllers.add(attackController);
    }

    // ============================================================
    //  GECKOLIB
    // ============================================================

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}