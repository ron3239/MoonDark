package com.moonDark.entity.projectile;

import com.moonDark.entity.ShadowEntity;
import com.moonDark.entity.shadowType.ShadowMageEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.instance.SingletonAnimatableInstanceCache;
import software.bernie.geckolib.animation.*;

import static com.moonDark.entity.ModEntities.SHADOW_SKULL;

public class ShadowSkullProjectile extends Projectile implements GeoEntity {

    private static final RawAnimation FLY_ANIM = RawAnimation.begin()
            .then("loop", Animation.LoopType.LOOP);

    private final AnimatableInstanceCache cache = new SingletonAnimatableInstanceCache(this);

    private double damage = 8.0;
    private ShadowMageEntity mageOwner = null;
    private LivingEntity target;
    private float speed = 1.5f;
    private int lifeTicks = 0;
    private final int maxLifeTicks = 100;

    public ShadowSkullProjectile(EntityType<? extends Projectile> type, Level level) {
        super(type, level);
    }

    public ShadowSkullProjectile(Level level, ShadowMageEntity shooter, LivingEntity target, double damage) {
        super(SHADOW_SKULL.get(), level);
        this.damage = damage;
        this.target = target;
        this.mageOwner = shooter;
        this.setOwner(shooter);

        this.setPos(shooter.getX(), shooter.getY() + 1.5, shooter.getZ());
        Vec3 toTarget = target.position().subtract(this.position()).normalize();
        this.setDeltaMovement(toTarget.scale(speed));

        // Начальный поворот
        float yaw = (float) (Math.atan2(toTarget.x, toTarget.z) * (180.0 / Math.PI));
        float pitch = (float) (Math.atan2(toTarget.y, Math.sqrt(toTarget.x * toTarget.x + toTarget.z * toTarget.z)) * (180.0 / Math.PI));
        this.setYRot(yaw);
        this.setXRot(-pitch);
        this.yRotO = yaw;
        this.xRotO = -pitch;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    public void tick() {
        super.tick();
        this.lifeTicks++;

        if (this.lifeTicks > maxLifeTicks) {
            this.discard();
            return;
        }

        // Поворот в направлении движения
        Vec3 motion = this.getDeltaMovement();
        if (motion.lengthSqr() > 0.001) {
            float yaw = (float) (Math.atan2(motion.x, motion.z) * (180.0 / Math.PI));
            float pitch = (float) (Math.atan2(motion.y, Math.sqrt(motion.x * motion.x + motion.z * motion.z)) * (180.0 / Math.PI));
            this.yRotO = this.getYRot();
            this.xRotO = this.getXRot();
            this.setYRot(yaw);
            this.setXRot(-pitch);
        }

        // Частицы
        if (this.level().isClientSide) {
            for (int i = 0; i < 3; i++) {
                this.level().addParticle(ParticleTypes.DRAGON_BREATH,
                        this.getX() + (this.random.nextDouble() - 0.5) * 0.5,
                        this.getY() + (this.random.nextDouble() - 0.5) * 0.5,
                        this.getZ() + (this.random.nextDouble() - 0.5) * 0.5, 0, 0, 0);
            }
        }

        // Столкновения
        HitResult hitResult = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hitResult.getType() != HitResult.Type.MISS) {
            this.onHit(hitResult);
            return;
        }

        // Движение
        this.setPos(this.getX() + motion.x, this.getY() + motion.y, this.getZ() + motion.z);
        this.setDeltaMovement(motion.scale(0.99));
    }

    @Override
    protected void onHit(HitResult result) {
        if (result.getType() == HitResult.Type.ENTITY) {
            onHitEntity((EntityHitResult) result);
        } else if (result.getType() == HitResult.Type.BLOCK) {
            onHitBlock((BlockHitResult) result);
        }
        this.discard();
    }

    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        Entity owner = this.getOwner();

        if (owner != null && (target == owner || (target instanceof ShadowEntity && owner instanceof ShadowEntity))) {
            return;
        }

        if (owner != null && target instanceof LivingEntity livingTarget) {
            livingTarget.hurt(this.damageSources().indirectMagic(this, owner), (float) damage);
            if (this.mageOwner != null && !level().isClientSide) {
                this.mageOwner.addXPToRecord((int) damage, !livingTarget.isAlive(), this.mageOwner.isBossEntity(livingTarget));
            }
            this.createHitEffects();
        }
    }

    protected void onHitBlock(BlockHitResult result) {
        this.createHitEffects();
    }

    private void createHitEffects() {
        if (this.level().isClientSide) {
            for (int i = 0; i < 10; i++) {
                this.level().addParticle(ParticleTypes.SMOKE, this.getX(), this.getY(), this.getZ(),
                        (this.random.nextDouble() - 0.5) * 0.5, (this.random.nextDouble() - 0.5) * 0.5, (this.random.nextDouble() - 0.5) * 0.5);
            }
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "loop", 0, event -> {
            event.getController().setAnimation(FLY_ANIM);
            return PlayState.CONTINUE;
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    public void setDamage(double damage) {
        this.damage = damage;
    }
}