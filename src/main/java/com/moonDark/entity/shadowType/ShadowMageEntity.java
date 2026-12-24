package com.moonDark.entity.shadowType;

import com.moonDark.entity.ModEntities;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.entity.projectile.ShadowSkullProjectile;
import com.moonDark.stats.ShadowRecord;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import com.moonDark.army.SkillCombat;
import com.moonDark.army.WarriorSkill;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.instance.SingletonAnimatableInstanceCache;
import software.bernie.geckolib.animation.*;

/**
 * Теневой маг — дальний боец.
 * <p>
 * Две способности: обычная атака — череп (с «Залпом» — три), и «Ливень Пустоты» по области, который
 * изучается в Скриптории и начинается, когда рядом с целью двое и больше врагов. От врага вплотную
 * маг отходит. Анимации: idle, walk, attack_fire (череп), atack_aue и atack_aue_spin (ливень),
 * big_attack (сфера группового залпа), hurt, death.
 */
public class ShadowMageEntity extends ShadowEntity implements RangedAttackMob {

    // ============================================================
    //  СИНХРОНИЗИРОВАННЫЕ ДАННЫЕ
    // ============================================================

    private static final EntityDataAccessor<Boolean> IS_ATTACKING =
            SynchedEntityData.defineId(ShadowMageEntity.class, EntityDataSerializers.BOOLEAN);

    private static final EntityDataAccessor<Boolean> IS_AUE_ATTACKING =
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
    private int aueTicks = 0;
    private Vec3 aueCenter = null;

    // ============================================================
    //  АНИМАЦИИ
    // ============================================================

    private static final RawAnimation IDLE_ANIM = RawAnimation.begin().then("idle", Animation.LoopType.LOOP);
    private static final RawAnimation WALK_ANIM = RawAnimation.begin().then("walk", Animation.LoopType.LOOP);
    private static final RawAnimation ATTACK_ANIM = RawAnimation.begin().then("attack_fire", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ATTACK_AUE_ANIM = RawAnimation.begin().then("atack_aue", Animation.LoopType.HOLD_ON_LAST_FRAME);
    private static final RawAnimation ATTACK_AUE_SPIN_ANIM = RawAnimation.begin().then("atack_aue_spin", Animation.LoopType.LOOP);
    private static final RawAnimation BIG_ATTACK_ANIM = RawAnimation.begin().then("big_attack", Animation.LoopType.PLAY_ONCE);

    // ============================================================
    //  КОНСТРУКТОРЫ
    // ============================================================

    public ShadowMageEntity(EntityType<? extends ShadowEntity> type, Level level) {
        super(type, level);
        setRole(com.moonDark.entity.ShadowRole.MAGE);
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
        builder.define(IS_AUE_ATTACKING, false);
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

    public boolean isAueAttacking() {
        return this.entityData.get(IS_AUE_ATTACKING);
    }

    public void setAueAttacking(boolean attacking) {
        this.entityData.set(IS_AUE_ATTACKING, attacking);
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

    /** Маг коллекции. */
    public static ShadowMageEntity createFromRecord(ShadowRecord record, Level level, Player owner) {
        ShadowMageEntity mage = new ShadowMageEntity(ModEntities.SHADOW_MAGE.get(), level);
        mage.initFromRecord(record, owner);
        return mage;
    }

    /** Временный маг из взломанного моба. */
    public static ShadowMageEntity createFromMob(LivingEntity original, Player owner) {
        ShadowMageEntity mage = new ShadowMageEntity(ModEntities.SHADOW_MAGE.get(), original.level());
        mage.initFromMob(original, "entity.moon_dark.temporary_mage");
        return mage;
    }

    // ============================================================
    //  ЦЕЛИ
    // ============================================================

    @Override
    protected void registerGoals() {
        // От врага вплотную маг отходит: своего ближнего удара у него нет
        this.goalSelector.addGoal(0, new net.minecraft.world.entity.ai.goal.AvoidEntityGoal<>(this, LivingEntity.class, 4.5F, 1.1, 1.35,
                e -> e == getTarget() && !isAueAttacking()));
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

    private long rainReadyAt;

    @Override
    public void performRangedAttack(LivingEntity target, float velocity) {
        if (!(level() instanceof ServerLevel server) || isAueAttacking() || isCharging()
                || !SkillCombat.enemy(this, target)) return;
        var center = target.position().add(0, 1.5, 0);
        if (server.getGameTime() >= rainReadyAt && WarriorSkill.RAIN.active(this)
                && rainTargets(center).size() >= 2) {
            setAueAttacking(true);
            aueTicks = 0;
            aueCenter = center;
            rainReadyAt = server.getGameTime() + 300;
            playSound(SoundEvents.WITHER_SHOOT, 1, .8F);
            return;
        }
        setAttacking(true);
        attackTimer = 0;
        castTarget = target;
    }

    /** Тик броска: рука выпрямлена ({@code attack_fire}). */
    public static final int CAST_TICK = 6;
    @javax.annotation.Nullable
    private LivingEntity castTarget;

    private void cast(ServerLevel server) {
        LivingEntity target = castTarget;
        castTarget = null;
        if (target == null || !SkillCombat.enemy(this, target)) return;
        int spread = WarriorSkill.VOLLEY.active(this) ? 1 : 0;
        for (int i = -spread; i <= spread; i++) {
            var skull = new ShadowSkullProjectile(server, this, target, getAttributeValue(Attributes.ATTACK_DAMAGE));
            skull.setDeltaMovement(skull.getDeltaMovement().yRot((float) Math.toRadians(12 * i)));
            server.addFreshEntity(skull);
        }
        playSound(SoundEvents.WITHER_SHOOT, .6F, 1.3F);
    }

    private java.util.List<LivingEntity> rainTargets(Vec3 center) {
        return level().getEntitiesOfClass(LivingEntity.class, AABB.ofSize(center, 10, 8, 10),
                e -> SkillCombat.enemy(this, e) && e.position().subtract(center).horizontalDistanceSqr() <= 25
                        && hasLineOfSight(e));
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        return false;
    }

    // ============================================================
    //  ТИК
    // ============================================================

    @Override
    public void travel(Vec3 travelVector) {
        if (isAueAttacking()) {
            return;
        }
        super.travel(travelVector);
    }

    @Override
    public void tick() {
        super.tick();
        if (!isAueAttacking()) aueTicks = 0;
        else aueTicks++;
        if (!(level() instanceof ServerLevel server)) return;
        if (isAttacking()) {
            if (++attackTimer == CAST_TICK) cast(server);
            if (attackTimer >= 16) setAttacking(false);
        }
        if (!isAueAttacking() || aueCenter == null) return;
        if (aueTicks >= 25 && aueTicks < 125) {
            server.sendParticles(ParticleTypes.DRAGON_BREATH, aueCenter.x, aueCenter.y + 2, aueCenter.z,
                    12, 2, .15, 2, .02);
            server.sendParticles(ParticleTypes.FALLING_OBSIDIAN_TEAR, aueCenter.x, aueCenter.y + 2, aueCenter.z,
                    18, 2, .1, 2, 0);
            if ((aueTicks - 25) % 10 == 0) {
                for (LivingEntity victim : rainTargets(aueCenter)) {
                    victim.hurt(damageSources().indirectMagic(this, this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE));
                }
            }
        }
        if (aueTicks >= 125) {
            setAueAttacking(false);
            aueCenter = null;
        }
    }

    // ============================================================
    //  АНИМАЦИИ
    // ============================================================

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        AnimationController<ShadowMageEntity> movementController = new AnimationController<>(this, "movement", 4, event -> {
            if (isDeadOrDying()) return event.setAndContinue(DEATH_ANIM);
            if (isAueAttacking()) {
                return PlayState.CONTINUE;
            }

            if (isCharging()) {
                String anim = getCurrentAnimation();
                if (anim.equals("big_attack")) {
                    event.getController().setAnimation(BIG_ATTACK_ANIM);
                    return PlayState.CONTINUE;
                }
            }

            if (event.isMoving()) {
                event.getController().setAnimation(WALK_ANIM);
                return PlayState.CONTINUE;
            }

            event.getController().setAnimation(IDLE_ANIM);
            return PlayState.CONTINUE;
        });

        AnimationController<ShadowMageEntity> attackController = new AnimationController<>(this, "attack", 2, event -> {
            if (isAueAttacking()) {
                if (aueTicks < 25) {
                    event.getController().setAnimation(ATTACK_AUE_ANIM);
                } else {
                    event.getController().setAnimation(ATTACK_AUE_SPIN_ANIM);
                }
                return PlayState.CONTINUE;
            }
            if (isAttacking()) {
                event.getController().setAnimation(ATTACK_ANIM);
                return PlayState.CONTINUE;
            }
            return PlayState.STOP;
        });

        controllers.add(movementController);
        controllers.add(attackController);
        addReactions(controllers);
    }

    // ============================================================
    //  GECKOLIB
    // ============================================================

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
