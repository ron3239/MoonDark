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

import java.util.ArrayList;
import java.util.List;

public class ArenaKnightEntity extends Entity implements GeoEntity {

    // ===== СИНХРОНИЗИРУЕМЫЕ ДАННЫЕ =====
    private static final EntityDataAccessor<Boolean> IS_MOVING =
            SynchedEntityData.defineId(ArenaKnightEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> IS_DISAPPEARING =
            SynchedEntityData.defineId(ArenaKnightEntity.class, EntityDataSerializers.BOOLEAN);

    // ===== АНИМАЦИИ =====
    private static final RawAnimation MOVE_ANIM = RawAnimation.begin()
            .then("move", Animation.LoopType.PLAY_ONCE);

    private final AnimatableInstanceCache cache = new SingletonAnimatableInstanceCache(this);

    // ===== ПАРАМЕТРЫ =====
    private BlockPos targetPos = BlockPos.ZERO;
    private BlockPos startPos = BlockPos.ZERO;
    private int moveTicks = 0;
    private final int maxMoveTicks = 20;
    private boolean hasLanded = false;
    private double damage = 10.0;
    private boolean damageDealt = false;
    private boolean isInitialized = false;
    private float targetYaw = 0f;

    private List<BlockPos> movePath = new ArrayList<>();
    private int currentPathIndex = 0;
    private boolean isMovingPath = false;


    public ArenaKnightEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = false;
        this.setNoGravity(false);
        this.isInitialized = true;
    }

    public ArenaKnightEntity(Level level, BlockPos spawnPos, BlockPos target, double damage) {
        super(ModEntities.ARENA_KNIGHT.get(), level);
        this.targetPos = target;
        this.startPos = spawnPos;
        this.damage = damage;
        this.setPos(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5);
        this.isInitialized = true;
        calculateDirection();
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
        return super.getBoundingBoxForCulling().inflate(2.0, 3.0, 2.0);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }


    // ===== В TICK() =====
    @Override
    public void tick() {
        super.tick();

        if (isMovingPath && !movePath.isEmpty()) {
            moveTicks++;
            float progress = (float) moveTicks / maxMoveTicks;

            if (progress >= 1.0f) {
                // Переходим к следующей клетке
                currentPathIndex++;
                moveTicks = 0;

                if (currentPathIndex >= movePath.size()) {
                    // Полностью завершили весь путь буквы "Г"
                    isMovingPath = false;
                    this.setNoGravity(false);
                    BlockPos last = movePath.get(movePath.size() - 1);
                    this.setPos(last.getX() + 0.5, last.getY(), last.getZ() + 0.5);

                    // ===== УБИВАЕМ ИГРОКА В КОНЦЕ ПУТИ =====
                    if (!level().isClientSide) {
                        killPlayerIfInRange(2.0);
                    }

                    movePath.clear();
                    return;
                }

                // ВАЖНО: Прерываем текущий тик здесь!
                // Новый отрезок пути начнет плавно считаться уже со следующего тика.
                return;
            }

            // Определяем точку "ОТКУДА" прыгаем на текущем отрезке
            BlockPos from;
            if (currentPathIndex == 0) {
                from = this.startPos;
            } else {
                from = movePath.get(currentPathIndex - 1);
            }

            // Определяем точку "КУДА" летим
            BlockPos to = movePath.get(currentPathIndex);

            // Плавное сглаживание движения (Smoothstep)
            float easedProgress = progress * progress * (3 - 2 * progress);

            double x = from.getX() + 0.5 + (to.getX() - from.getX()) * easedProgress;
            double z = from.getZ() + 0.5 + (to.getZ() - from.getZ()) * easedProgress;

            // Парабола высоты прыжка
            double jumpHeight = Math.sin(progress * Math.PI) * 2.5;
            double y = from.getY() + (to.getY() - from.getY()) * progress + jumpHeight;

            this.setPos(x, y, z);

            // ===== ПРОВЕРКА ИГРОКА НА КАЖДОЙ КЛЕТКЕ ПУТИ =====
            // Проверяем каждые 5 тиков, чтобы не нагружать сервер
            if (!level().isClientSide && moveTicks % 5 == 0) {
                killPlayerIfInRange(2.0);
            }
        }
    }

    public void startMovePath(BlockPos start, List<BlockPos> path) {
        this.startPos = start;
        this.movePath = new ArrayList<>(path);
        this.currentPathIndex = 0;
        this.isMovingPath = true;
        this.moveTicks = 0;
        this.setPos(start.getX() + 0.5, start.getY(), start.getZ() + 0.5);
        this.setNoGravity(true);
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
        AnimationController<ArenaKnightEntity> controller = new AnimationController<>(this, "movement", 2, event -> {
            boolean isMoving = this.entityData.get(IS_MOVING);
            boolean isDisappearing = this.entityData.get(IS_DISAPPEARING);

            if (isDisappearing) {
                // Нет анимации исчезновения (просто удаляем)
                return PlayState.STOP;
            } else if (isMoving && !hasLanded) {
                event.getController().setAnimation(MOVE_ANIM);
                return PlayState.CONTINUE;
            }
            // В остальных случаях - без анимации (модель стоит)
            return PlayState.STOP;
        });

        controllers.add(controller);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}