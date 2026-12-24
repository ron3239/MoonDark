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
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.instance.SingletonAnimatableInstanceCache;
import software.bernie.geckolib.animation.*;

import java.util.ArrayList;
import java.util.List;

public class ArenaRookEntity extends ArenaFigureEntity implements GeoEntity {

    private static final EntityDataAccessor<Boolean> IS_MOVING =
            SynchedEntityData.defineId(ArenaRookEntity.class, EntityDataSerializers.BOOLEAN);

    private final AnimatableInstanceCache cache = new SingletonAnimatableInstanceCache(this);

    private int moveTicks = 0;
    private final int maxMoveTicks = 10;
    private double damage = 15.0;
    private boolean isInitialized = false;

    private List<BlockPos> movePath = new ArrayList<>();
    private int currentPathIndex = 0;
    private boolean isMovingPath = false;

    public ArenaRookEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = false;
        this.setNoGravity(false);
        this.isInitialized = true;
    }

    public ArenaRookEntity(Level level, BlockPos spawnPos, BlockPos target, double damage) {
        this(ModEntities.ARENA_ROOK.get(), level, spawnPos, damage);
    }

    /** Для фигур, которые двигаются как ладья по путям клеток (ферзь). */
    protected ArenaRookEntity(EntityType<?> type, Level level, BlockPos spawnPos, double damage) {
        super(type, level);
        this.damage = damage;
        this.setPos(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5);
        this.isInitialized = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(IS_MOVING, false);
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
        // Путь считает сервер; клиент плавно догоняет позицию и рисует шлейф, пока фигура идёт
        if (level().isClientSide) {
            clientLerpTick();
            if (this.entityData.get(IS_MOVING) && tickCount % 2 == 0) {
                for (int i = 0; i < 3; i++) {
                    this.level().addParticle(ParticleTypes.DRAGON_BREATH,
                            this.getX() + (this.random.nextDouble() - 0.5), this.getY() + this.random.nextDouble(),
                            this.getZ() + (this.random.nextDouble() - 0.5),
                            (this.random.nextDouble() - 0.5) * 0.1, -0.05, (this.random.nextDouble() - 0.5) * 0.1);
                }
            }
            return;
        }

        if (isMovingPath && !movePath.isEmpty()) {
            moveTicks++;
            float progress = (float) moveTicks / maxMoveTicks;

            if (progress >= 1.0f) {
                currentPathIndex++;
                moveTicks = 0;

                if (currentPathIndex >= movePath.size()) {
                    isMovingPath = false;
                    this.entityData.set(IS_MOVING, false);
                    BlockPos last = movePath.get(movePath.size() - 1);
                    this.setPos(last.getX() + 0.5, last.getY(), last.getZ() + 0.5);

                    this.playSound(SoundEvents.GENERIC_EXPLODE.value(), 0.8f, 0.6f);

                    if (!level().isClientSide) {
                        killPlayerIfInRange(2.5);
                    }

                    movePath.clear();
                    return;
                }

                return;
            }

            BlockPos from;
            if (currentPathIndex == 0) {
                from = new BlockPos((int)Math.floor(this.getX() - 0.5), (int)Math.floor(this.getY()), (int)Math.floor(this.getZ() - 0.5));
            } else {
                from = movePath.get(currentPathIndex - 1);
            }
            BlockPos to = movePath.get(currentPathIndex);

            float easedProgress = progress * progress * (3 - 2 * progress);

            double x = from.getX() + 0.5 + (to.getX() - from.getX()) * easedProgress;
            double z = from.getZ() + 0.5 + (to.getZ() - from.getZ()) * easedProgress;
            double y = from.getY() + Math.sin(progress * Math.PI) * 0.5;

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

            if (!level().isClientSide && moveTicks % 5 == 0) {
                killPlayerIfInRange(2.5);
            }
        }
    }

    /** Скользит ли фигура сейчас (для анимаций). */
    protected boolean isGliding() {
        return this.entityData.get(IS_MOVING);
    }

    private void killPlayerIfInRange(double radius) {
        if (level().isClientSide) return;
        var entities = this.level().getEntitiesOfClass(
                ServerPlayer.class,
                this.getBoundingBox().inflate(radius)
        );
        for (ServerPlayer player : entities) {
            if (!player.isAlive()) continue;
            double distance = this.distanceTo(player);
            if (distance <= radius) {
                ChessArenaController.getInstance().handlePlayerDeath(player);
                break;
            }
        }
    }

    public void startMovePath(BlockPos start, List<BlockPos> path) {
        this.movePath = new ArrayList<>(path);
        this.currentPathIndex = 0;
        this.isMovingPath = true;
        this.moveTicks = 0;
        this.entityData.set(IS_MOVING, true);
        this.setPos(start.getX() + 0.5, start.getY(), start.getZ() + 0.5);
    }

    // ============================================================
    //  NBT
    // ============================================================

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.damage = tag.getDouble("Damage");
        this.moveTicks = tag.getInt("MoveTicks");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putDouble("Damage", damage);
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