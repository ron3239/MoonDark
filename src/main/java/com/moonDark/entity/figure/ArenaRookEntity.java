package com.moonDark.entity.figure;

import com.moonDark.dungeon.chess.ChessArenaController;
import com.moonDark.entity.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.instance.SingletonAnimatableInstanceCache;
import software.bernie.geckolib.animation.*;

public class ArenaRookEntity extends Entity implements GeoEntity {

    // ===== СИНХРОНИЗИРУЕМЫЕ ДАННЫЕ =====
    private static final EntityDataAccessor<Boolean> IS_MOVING =
            SynchedEntityData.defineId(ArenaRookEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> IS_DISAPPEARING =
            SynchedEntityData.defineId(ArenaRookEntity.class, EntityDataSerializers.BOOLEAN);

    private final AnimatableInstanceCache cache = new SingletonAnimatableInstanceCache(this);

    // ===== ПАРАМЕТРЫ =====
    private BlockPos targetPos = BlockPos.ZERO;
    private BlockPos startPos = BlockPos.ZERO;
    private int moveTicks = 0;
    private final int maxMoveTicks = 20;
    private boolean hasLanded = false;
    private double damage = 15.0;
    private boolean damageDealt = false;
    private int disappearTimer = 0;
    private boolean isInitialized = false;
    private float targetYaw = 0f;

    public ArenaRookEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = false;
        this.setNoGravity(false);
        this.isInitialized = true;
    }

    public ArenaRookEntity(Level level, BlockPos spawnPos, BlockPos target, double damage) {
        super(ModEntities.ARENA_ROOK.get(), level);
        this.targetPos = target;
        this.startPos = spawnPos;
        this.damage = damage;
        this.setPos(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5);
        this.isInitialized = true;
        calculateDirection();
    }

    private void calculateDirection() {
        int dx = targetPos.getX() - startPos.getX();
        int dz = targetPos.getZ() - startPos.getZ();

        if (Math.abs(dx) > Math.abs(dz)) {
            targetYaw = dx > 0 ? -90f : 90f;
        } else {
            targetYaw = dz > 0 ? 0f : 180f;
        }

        this.setYRot(targetYaw);
        this.setYBodyRot(targetYaw);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(IS_MOVING, false);
        builder.define(IS_DISAPPEARING, false);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(2.0, 4.0, 2.0);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (!isInitialized) return;

        boolean isDisappearing = this.entityData.get(IS_DISAPPEARING);
        boolean isMoving = this.entityData.get(IS_MOVING);

        if (isDisappearing) {
            disappearTimer++;
            if (disappearTimer > 10) {
                this.discard();
            }
            return;
        }

        if (isMoving) {
            moveTicks++;
            float progress = (float) moveTicks / maxMoveTicks;
            if (progress > 1.0f) progress = 1.0f;

            float easedProgress = progress * progress * (3 - 2 * progress);

            double x = startPos.getX() + 0.5 + (targetPos.getX() - startPos.getX()) * easedProgress;
            double z = startPos.getZ() + 0.5 + (targetPos.getZ() - startPos.getZ()) * easedProgress;

            double y = startPos.getY() + Math.sin(progress * Math.PI) * 0.5;

            this.setPos(x, y, z);

            if (this.level().isClientSide && moveTicks % 2 == 0) {
                for (int i = 0; i < 3; i++) {
                    this.level().addParticle(
                            ParticleTypes.DRAGON_BREATH,
                            this.getX() + (this.random.nextDouble() - 0.5) * 1.0,
                            this.getY() + this.random.nextDouble() * 1.0,
                            this.getZ() + (this.random.nextDouble() - 0.5) * 1.0,
                            (this.random.nextDouble() - 0.5) * 0.1,
                            -0.05,
                            (this.random.nextDouble() - 0.5) * 0.1
                    );
                }
            }

            if (moveTicks >= maxMoveTicks) {
                land();
            }
        }
    }

    private void killPlayerIfInRange(double radius) {
        var entities = this.level().getEntitiesOfClass(
                ServerPlayer.class,
                this.getBoundingBox().inflate(radius)
        );
        for (ServerPlayer player : entities) {
            double distance = this.distanceTo(player);
            if (distance <= radius) {
                ChessArenaController.getInstance().killPlayer(player);
                break;
            }
        }
    }

    public void startMove(BlockPos from, BlockPos to) {
        this.startPos = from;
        this.targetPos = to;
        this.moveTicks = 0;
        this.hasLanded = false;
        this.damageDealt = false;
        this.entityData.set(IS_MOVING, true);
        calculateDirection();
        this.setPos(from.getX() + 0.5, from.getY(), from.getZ() + 0.5);
    }

    private void land() {
        this.hasLanded = true;
        this.entityData.set(IS_MOVING, false);
        this.setPos(targetPos.getX() + 0.5, targetPos.getY(), targetPos.getZ() + 0.5);
        this.moveTicks = 0;

        if (this.level().isClientSide) {
            for (int i = 0; i < 30; i++) {
                double angle = this.random.nextDouble() * Math.PI * 2;
                double radius = this.random.nextDouble() * 2.5;

                this.level().addParticle(
                        ParticleTypes.EXPLOSION,
                        this.getX() + Math.cos(angle) * radius,
                        this.getY() + this.random.nextDouble() * 2,
                        this.getZ() + Math.sin(angle) * radius,
                        Math.cos(angle) * 0.3,
                        this.random.nextDouble() * 0.3,
                        Math.sin(angle) * 0.3
                );
            }

            for (int i = 0; i < 20; i++) {
                this.level().addParticle(
                        ParticleTypes.DRAGON_BREATH,
                        this.getX() + (this.random.nextDouble() - 0.5) * 3,
                        this.getY() + this.random.nextDouble() * 2,
                        this.getZ() + (this.random.nextDouble() - 0.5) * 3,
                        (this.random.nextDouble() - 0.5) * 0.5,
                        0.2,
                        (this.random.nextDouble() - 0.5) * 0.5
                );
            }
        }

        //this.playSound(SoundEvents.GENERIC_EXPLODE, 1.5f, 0.8f);

        if (!damageDealt && !level().isClientSide) {
            damageDealt = true;
            // ===== УБИВАЕМ ИГРОКА =====
            killPlayerIfInRange(2.5);
        }
    }

    private void dealAoeDamage() {
        double radius = 2.5;
        var entities = this.level().getEntitiesOfClass(
                LivingEntity.class,
                this.getBoundingBox().inflate(radius)
        );

        for (LivingEntity entity : entities) {

            double distance = this.distanceTo(entity);
            if (distance <= radius) {
                float multiplier = 1.0f - (float)(distance / radius) * 0.5f;
                entity.hurt(this.damageSources().magic(), (float)(this.damage * multiplier));
            }
        }
    }

    private void startDisappear() {
        this.entityData.set(IS_DISAPPEARING, true);
        this.disappearTimer = 0;

        if (this.level().isClientSide) {
            for (int i = 0; i < 30; i++) {
                this.level().addParticle(
                        ParticleTypes.SMOKE,
                        this.getX() + (this.random.nextDouble() - 0.5) * 2,
                        this.getY() + this.random.nextDouble() * 2,
                        this.getZ() + (this.random.nextDouble() - 0.5) * 2,
                        (this.random.nextDouble() - 0.5) * 0.2,
                        0.1,
                        (this.random.nextDouble() - 0.5) * 0.2
                );
            }
        }

        this.playSound(SoundEvents.GENERIC_EXTINGUISH_FIRE, 1.0f, 1.5f);
    }

    // ============================================================
    //  NBT
    // ============================================================

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.targetPos = new BlockPos(
                tag.getInt("TargetX"),
                tag.getInt("TargetY"),
                tag.getInt("TargetZ")
        );
        this.damage = tag.getDouble("Damage");
        this.hasLanded = tag.getBoolean("HasLanded");
        this.damageDealt = tag.getBoolean("DamageDealt");
        this.moveTicks = tag.getInt("MoveTicks");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("TargetX", targetPos.getX());
        tag.putInt("TargetY", targetPos.getY());
        tag.putInt("TargetZ", targetPos.getZ());
        tag.putDouble("Damage", damage);
        tag.putBoolean("HasLanded", hasLanded);
        tag.putBoolean("DamageDealt", damageDealt);
        tag.putInt("MoveTicks", moveTicks);
    }

    // ============================================================
    //  GECKOLIB
    // ============================================================

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // Нет анимаций - пустой контроллер
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}