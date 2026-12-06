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
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.instance.SingletonAnimatableInstanceCache;
import software.bernie.geckolib.animation.*;

public class ArenaPawnEntity extends ArenaFigureEntity implements GeoEntity {

    /** Событие сущности: сервер сообщает клиенту о приземлении (эффекты удара). */
    private static final byte EVENT_LANDED = 60;

    private static final EntityDataAccessor<Boolean> IS_DISAPPEARING =
            SynchedEntityData.defineId(ArenaPawnEntity.class, EntityDataSerializers.BOOLEAN);

    private static final RawAnimation IDLE_ANIM = RawAnimation.begin()
            .then("idle", Animation.LoopType.LOOP);
    private static final RawAnimation DISAPPEAR_ANIM = RawAnimation.begin()
            .then("disappear", Animation.LoopType.PLAY_ONCE);

    private final AnimatableInstanceCache cache = new SingletonAnimatableInstanceCache(this);

    private BlockPos targetPos = BlockPos.ZERO;
    private int waitTicks = 0;
    private int maxWaitTicks = 100; // время выбора клетки, задаёт арена
    private boolean hasLanded = false;
    private double damage = 10.0;
    private boolean damageDealt = false;
    private int disappearTimer = 0;
    private boolean isInitialized = false;
    private int fallTicks = 0; // ← ДОБАВЬ ЭТО

    public ArenaPawnEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = false;
        this.setNoGravity(true);
        this.isInitialized = true;
    }

    public ArenaPawnEntity(Level level, BlockPos spawnPos, BlockPos target, double damage) {
        super(ModEntities.ARENA_PAWN.get(), level);
        this.targetPos = target;
        this.damage = damage;
        this.setPos(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5);
        this.setNoGravity(true);
        this.isInitialized = true;
    }

    /** Сколько тиков пешка висит над клеткой перед падением (время выбора клетки). */
    public void setWaitTicks(int ticks) {
        this.maxWaitTicks = ticks;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(IS_DISAPPEARING, false);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public void tick() {
        super.tick();

        if (!isInitialized) return;

        // Падение считает только сервер. Раньше клиент ронял пешку сам, а потом позиция с сервера
        // возвращала её вверх — пешка падала дважды (правки 2, п. 2). Клиент лишь догоняет позицию.
        if (this.level().isClientSide) {
            clientLerpTick();
            if (hasLanded) return;
            if (this.getY() < this.yo - 0.05) {
                this.level().addParticle(ParticleTypes.DRAGON_BREATH, this.getX(), this.getY(), this.getZ(), 0, 0, 0);
            } else if (tickCount % 10 == 0) {
                this.level().addParticle(ParticleTypes.DRAGON_BREATH,
                        this.getX() + (this.random.nextDouble() - 0.5) * 1.5, this.getY() + this.random.nextDouble() * 1.5,
                        this.getZ() + (this.random.nextDouble() - 0.5) * 1.5,
                        (this.random.nextDouble() - 0.5) * 0.1, -0.05, (this.random.nextDouble() - 0.5) * 0.1);
            }
            return;
        }

        boolean isDisappearing = this.entityData.get(IS_DISAPPEARING);

        // ===== 1. ИСЧЕЗНОВЕНИЕ =====
        if (isDisappearing) {
            disappearTimer++;
            if (disappearTimer > 10) {
                this.discard();
            }
            return;
        }

        // ===== 2. ПОСЛЕ ПРИЗЕМЛЕНИЯ (СТОИМ ДО КОНЦА ВОЛНЫ) =====
        if (hasLanded) {
            return;
        }

        // ===== 3. ФАЗА ОЖИДАНИЯ (ИГРОК ВЫБИРАЕТ КЛЕТКУ — 5 СЕКУНД) =====
        if (waitTicks < maxWaitTicks) {
            waitTicks++;
            this.setDeltaMovement(Vec3.ZERO); // Удерживаем в воздухе мёртво

            // Частицы предупреждения под пешкой
            if (this.level().isClientSide && waitTicks % 10 == 0) {
                this.level().addParticle(
                        ParticleTypes.DRAGON_BREATH,
                        this.getX() + (this.random.nextDouble() - 0.5) * 1.5,
                        this.getY() + this.random.nextDouble() * 1.5,
                        this.getZ() + (this.random.nextDouble() - 0.5) * 1.5,
                        (this.random.nextDouble() - 0.5) * 0.1,
                        -0.05,
                        (this.random.nextDouble() - 0.5) * 0.1
                );
            }
            return; // Не даем коду ниже выполняться, пока идет таймер
        }

        // ===== 4. ФАЗА АКТИВНОГО ПАДЕНИЯ (ВРЕМЯ ВЫБОРА ИСТЕКЛО) =====
        // Вручную ускоряем пешку вниз, так как базовый Entity не имеет встроенного веса
        double fallSpeed = -0.75; // Скорость падения блоков в тик
        this.setDeltaMovement(0, fallSpeed, 0);

        // Применяем движение к позиции сущности
        this.move(net.minecraft.world.entity.MoverType.SELF, this.getDeltaMovement());

        // Шлейф частиц при падении
        if (this.level().isClientSide) {
            this.level().addParticle(ParticleTypes.DRAGON_BREATH, this.getX(), this.getY(), this.getZ(), 0, 0, 0);
        }

        // Проверяем приземление (onGround() сработает благодаря методу move())
        if (this.onGround()) {
            land();
        }
    }


    private void land() {
        this.hasLanded = true;
        this.fallTicks = 0;
        this.setDeltaMovement(Vec3.ZERO);
        this.level().broadcastEntityEvent(this, EVENT_LANDED);

        //Урон
        if (!damageDealt && !level().isClientSide) {
            damageDealt = true;
            dealAoeDamage();
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_LANDED) {
            hasLanded = true;
            landEffects();
            return;
        }
        super.handleEntityEvent(id);
    }

    /** Клиент: удар о землю. */
    private void landEffects() {
            for (int i = 0; i < 50; i++) {
                double angle = this.random.nextDouble() * Math.PI * 2;
                double radius = this.random.nextDouble() * 3.0;
                this.level().addParticle(
                        ParticleTypes.EXPLOSION,
                        this.getX() + Math.cos(angle) * radius,
                        this.getY() + this.random.nextDouble() * 2,
                        this.getZ() + Math.sin(angle) * radius,
                        Math.cos(angle) * 0.5,
                        this.random.nextDouble() * 0.5,
                        Math.sin(angle) * 0.5
                );
            }
            for (int i = 0; i < 30; i++) {
                this.level().addParticle(
                        ParticleTypes.DRAGON_BREATH,
                        this.getX() + (this.random.nextDouble() - 0.5) * 4,
                        this.getY() + this.random.nextDouble() * 3,
                        this.getZ() + (this.random.nextDouble() - 0.5) * 4,
                        (this.random.nextDouble() - 0.5) * 1.0,
                        this.random.nextDouble() * 0.5,
                        (this.random.nextDouble() - 0.5) * 1.0
                );
            }
    }

    private void dealAoeDamage() {
        double radius = 2.5;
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
        this.waitTicks = tag.getInt("WaitTicks");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("TargetX", targetPos.getX());
        tag.putInt("TargetY", targetPos.getY());
        tag.putInt("TargetZ", targetPos.getZ());
        tag.putDouble("Damage", damage);
        tag.putBoolean("HasLanded", hasLanded);
        tag.putBoolean("DamageDealt", damageDealt);
        tag.putInt("WaitTicks", waitTicks);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        AnimationController<ArenaPawnEntity> controller = new AnimationController<>(this, "movement", 2, event -> {
            boolean isDisappearing = this.entityData.get(IS_DISAPPEARING);
            if (isDisappearing) {
                event.getController().setAnimation(DISAPPEAR_ANIM);
            } else {
                event.getController().setAnimation(IDLE_ANIM);
            }
            return PlayState.CONTINUE;
        });
        controllers.add(controller);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}