package com.moonDark.entity.reaperKnight;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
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
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.instance.SingletonAnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

/**
 * Рыцарь-жнец — автономный моб ближнего боя.
 * <p>
 * Имеет случайный выбор комбо-атак с соответствующими анимациями:
 * attack_slash, attack_cross, attack_spin, attack_overhead, а также charge и roar.
 */
public class ReaperKnightEntity extends Monster implements GeoEntity {

    // ============================================================
    //  СИНХРОНИЗИРОВАННЫЕ ДАННЫЕ
    // ============================================================

    private static final EntityDataAccessor<Boolean> IS_ATTACKING =
            SynchedEntityData.defineId(ReaperKnightEntity.class, EntityDataSerializers.BOOLEAN);

    private static final EntityDataAccessor<Integer> ATTACK_TYPE =
            SynchedEntityData.defineId(ReaperKnightEntity.class, EntityDataSerializers.INT);

    private static final EntityDataAccessor<Boolean> IS_CHARGING =
            SynchedEntityData.defineId(ReaperKnightEntity.class, EntityDataSerializers.BOOLEAN);

    private static final EntityDataAccessor<Boolean> IS_ROARING =
            SynchedEntityData.defineId(ReaperKnightEntity.class, EntityDataSerializers.BOOLEAN);

    // ============================================================
    //  ПОЛЯ
    // ============================================================

    private final AnimatableInstanceCache cache = new SingletonAnimatableInstanceCache(this);
    private int attackTimer = 0;
    private int actionTimer = 0;

    // ============================================================
    //  АНИМАЦИИ
    // ============================================================

    private static final RawAnimation IDLE_ANIM = RawAnimation.begin().then("animation.reaper_knight.idle", Animation.LoopType.LOOP);
    private static final RawAnimation WALK_ANIM = RawAnimation.begin().then("animation.reaper_knight.walk", Animation.LoopType.LOOP);
    private static final RawAnimation CHARGE_ANIM = RawAnimation.begin().then("animation.reaper_knight.charge", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation SLASH_ANIM = RawAnimation.begin().then("animation.reaper_knight.attack_slash", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation CROSS_ANIM = RawAnimation.begin().then("animation.reaper_knight.attack_cross", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation SPIN_ANIM = RawAnimation.begin().then("animation.reaper_knight.attack_spin", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation OVERHEAD_ANIM = RawAnimation.begin().then("animation.reaper_knight.attack_overhead", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ROAR_ANIM = RawAnimation.begin().then("animation.reaper_knight.roar", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation DEATH_ANIM = RawAnimation.begin().then("animation.reaper_knight.death", Animation.LoopType.PLAY_ONCE);

    // ============================================================
    //  КОНСТРУКТОР
    // ============================================================

    public ReaperKnightEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 50.0)
                .add(Attributes.ATTACK_DAMAGE, 9.0)
                .add(Attributes.MOVEMENT_SPEED, 0.30)
                .add(Attributes.FOLLOW_RANGE, 20.0);
    }

    // ============================================================
    //  СИНХРОНИЗАЦИЯ
    // ============================================================

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(IS_ATTACKING, false);
        builder.define(ATTACK_TYPE, 0);
        builder.define(IS_CHARGING, false);
        builder.define(IS_ROARING, false);
    }

    // ============================================================
    //  ГЕТТЕРЫ / СЕТТЕРЫ
    // ============================================================

    public boolean isAttacking() {
        return this.entityData.get(IS_ATTACKING);
    }

    public int getAttackType() {
        return this.entityData.get(ATTACK_TYPE);
    }

    public boolean isCharging() {
        return this.entityData.get(IS_CHARGING);
    }

    public boolean isRoaring() {
        return this.entityData.get(IS_ROARING);
    }

    // ============================================================
    //  ЦЕЛИ
    // ============================================================

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.2, true));
        this.goalSelector.addGoal(2, new FloatGoal(this));
        this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 8.0f));
        this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this).setAlertOthers());
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, true,
                (target) -> target instanceof Monster && !(target instanceof ReaperKnightEntity)));
    }

    // ============================================================
    //  АТАКА
    // ============================================================

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hurt = super.doHurtTarget(target);

        if (hurt) {
            int type = this.random.nextInt(4);
            this.entityData.set(IS_ATTACKING, true);
            this.entityData.set(ATTACK_TYPE, type);
            this.attackTimer = 20;
        }
        return hurt;
    }

    // ============================================================
    //  ТИК
    // ============================================================

    @Override
    public void tick() {
        super.tick();

        if (this.level().isClientSide) return;

        if (this.isAttacking()) {
            attackTimer--;
            if (attackTimer <= 0) {
                this.entityData.set(IS_ATTACKING, false);
                this.entityData.set(ATTACK_TYPE, 0);
            }
        }

        if (this.isCharging() || this.isRoaring()) {
            actionTimer++;
            if (actionTimer >= 30) {
                this.entityData.set(IS_CHARGING, false);
                this.entityData.set(IS_ROARING, false);
                actionTimer = 0;
            }
        }
    }

    // ============================================================
    //  ЗВУКИ / ЧАСТИЦЫ
    // ============================================================

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.SKELETON_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource damageSourceIn) {
        return SoundEvents.SKELETON_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.SKELETON_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState blockIn) {
        this.playSound(SoundEvents.SKELETON_STEP, 0.15f, 1.0f);
    }

    // ============================================================
    //  GECKOLIB
    // ============================================================

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        AnimationController<ReaperKnightEntity> movementController = new AnimationController<>(this, "movement", 0, event -> {
            if (this.isDeadOrDying()) {
                event.getController().setAnimation(DEATH_ANIM);
                return PlayState.CONTINUE;
            }
            if (this.isAttacking() || this.isCharging() || this.isRoaring()) {
                return PlayState.STOP;
            }
            if (event.isMoving()) {
                event.getController().setAnimation(WALK_ANIM);
                return PlayState.CONTINUE;
            }
            event.getController().setAnimation(IDLE_ANIM);
            return PlayState.CONTINUE;
        });

        AnimationController<ReaperKnightEntity> attackController = new AnimationController<>(this, "attack", 2, event -> {
            if (this.isRoaring()) {
                event.getController().setAnimation(ROAR_ANIM);
                return PlayState.CONTINUE;
            }
            if (this.isCharging()) {
                event.getController().setAnimation(CHARGE_ANIM);
                return PlayState.CONTINUE;
            }
            if (this.isAttacking()) {
                switch (this.getAttackType()) {
                    case 1 -> event.getController().setAnimation(CROSS_ANIM);
                    case 2 -> event.getController().setAnimation(SPIN_ANIM);
                    case 3 -> event.getController().setAnimation(OVERHEAD_ANIM);
                    default -> event.getController().setAnimation(SLASH_ANIM);
                }
                return PlayState.CONTINUE;
            }
            return PlayState.STOP;
        });

        controllers.add(movementController);
        controllers.add(attackController);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
