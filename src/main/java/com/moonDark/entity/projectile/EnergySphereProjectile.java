package com.moonDark.entity.projectile;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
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
import net.minecraftforge.event.ForgeEventFactory;

public class EnergySphereProjectile extends Projectile {

    private float damage = 10.0F;
    private float explosionRadius = 3.0F;
    private LivingEntity owner;
    private Vec3 targetPosition;

    public EnergySphereProjectile(EntityType<? extends Projectile> type, Level level) {
        super(type, level);
    }

    public EnergySphereProjectile(Level level, LivingEntity owner, Vec3 targetPos, float damage, float explosionRadius) {
        super(EntityType.SNOWBALL, level); // Временно используем снежок
        this.owner = owner;
        this.targetPosition = targetPos;
        this.damage = damage;
        this.explosionRadius = explosionRadius;

        // Позиция запуска
        this.setPos(owner.getX(), owner.getEyeY(), owner.getZ());

        // Направление полёта
        Vec3 direction = targetPos.subtract(this.position()).normalize();
        this.setDeltaMovement(direction.scale(1.5));
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);

        if (this.level().isClientSide) {
            return;
        }

        // Взрыв
        this.level().explode(
                this,
                this.getX(), this.getY(), this.getZ(),
                explosionRadius,
                Level.ExplosionInteraction.TNT
        );

        // Урон
        if (result.getType() == HitResult.Type.ENTITY) {
            EntityHitResult entityHit = (EntityHitResult) result;
            Entity target = entityHit.getEntity();

            if (target instanceof LivingEntity living) {
                living.hurt(this.damageSources().explosion(this, this.owner), damage);
            }
        }

        // Партиклы
        for (int i = 0; i < 30; i++) {
            this.level().addParticle(
                    ParticleTypes.END_ROD,
                    this.getX(), this.getY(), this.getZ(),
                    (this.random.nextDouble() - 0.5) * 2,
                    (this.random.nextDouble() - 0.5) * 2,
                    (this.random.nextDouble() - 0.5) * 2
            );
        }

        this.discard();
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        // Урон уже обработан в onHit
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        // При попадании в блок - взрыв
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder p_333664_) {

    }

    @Override
    public void tick() {
        super.tick();

        if (this.level().isClientSide) {
            return;
        }

        // Проверка на столкновение
        HitResult hitResult = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hitResult.getType() != HitResult.Type.MISS) {
            this.onHit(hitResult);
            return;
        }

        // Обновляем позицию
        Vec3 delta = this.getDeltaMovement();
        this.setPos(
                this.getX() + delta.x,
                this.getY() + delta.y,
                this.getZ() + delta.z
        );

        // Партиклы при полёте
        if (this.tickCount % 3 == 0) {
            this.level().addParticle(
                    ParticleTypes.ELECTRIC_SPARK,
                    this.getX(), this.getY(), this.getZ(),
                    (this.random.nextDouble() - 0.5) * 0.1,
                    (this.random.nextDouble() - 0.5) * 0.1,
                    (this.random.nextDouble() - 0.5) * 0.1
            );
        }

        // Проверка на выход за пределы мира
        if (this.getY() < -64 || this.getY() > 256) {
            this.discard();
        }
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return target != this.owner && target.isAlive();
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }
}