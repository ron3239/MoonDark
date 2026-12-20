package com.moonDark.entity;

import com.moonDark.entity.ai.OwnerHurtByTargetGoalCustom;
import com.moonDark.entity.ai.OwnerHurtTargetGoalCustom;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import com.moonDark.stats.ShadowRecord;
import com.moonDark.utils.StatsCalculator;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.instance.SingletonAnimatableInstanceCache;
import software.bernie.geckolib.animation.*;

import javax.annotation.Nullable;
import java.util.UUID;

public class ShadowEntity extends Monster implements GeoEntity {

    protected UUID ownerUUID;
    protected String recordId;
    /** Текущий приказ армии и точка удержания (не сохраняются: после загрузки — следовать). */
    protected com.moonDark.army.ArmyOrder order = com.moonDark.army.ArmyOrder.FOLLOW;
    @Nullable
    protected net.minecraft.core.BlockPos holdPos;
    private boolean armyGoalAdded;

    /** Класс воина: определяется исходным мобом при взломе. */
    protected ShadowRole role = ShadowRole.SWORDSMAN;
    private String sourceId = "";
    private boolean bossOrigin;

    public void setOrigin(String sourceId, boolean boss) {
        this.sourceId = sourceId;
        this.bossOrigin = boss;
    }

    public String sourceId() { return sourceId; }
    public boolean bossOrigin() { return bossOrigin; }
    protected AnimatableInstanceCache cache = new SingletonAnimatableInstanceCache(this);
    protected double lastDamageDealt = 0;

    protected double baseDamage = 0;
    protected double baseHealth = 0;

    protected boolean isRangedAttacking = false;

    protected static final RawAnimation IDLE_ANIM = RawAnimation.begin().then("idle", Animation.LoopType.LOOP);
    protected static final RawAnimation WALK_ANIM = RawAnimation.begin().then("walk", Animation.LoopType.LOOP);

    public ShadowEntity(EntityType<? extends ShadowEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        AnimationController<ShadowEntity> controller = new AnimationController<>(this, "controller", 0, this::predicate);
        controllers.add(controller);
    }

    protected <E extends ShadowEntity> PlayState predicate(final AnimationState<E> event) {
        if (event.isMoving()) {
            event.getController().setAnimation(WALK_ANIM);
            return PlayState.CONTINUE;
        }
        event.getController().setAnimation(IDLE_ANIM);
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public void tick() {
        super.tick();
        // Подклассы регистрируют цели сами; цель приказа армии общая для всех — добавляем здесь
        if (!level().isClientSide && !armyGoalAdded) {
            armyGoalAdded = true;
            this.goalSelector.addGoal(1, new com.moonDark.army.ArmyOrderGoal(this));
        }
        // Цель приказа «атаковать» побеждена — снова следовать
        if (!level().isClientSide && order == com.moonDark.army.ArmyOrder.ATTACK
                && (getTarget() == null || !getTarget().isAlive())) {
            setOrder(com.moonDark.army.ArmyOrder.FOLLOW);
        }
        // Временный воин (не из коллекции) живёт, пока владелец рядом: исчезает, если владелец
        // вышел из игры или ушёл в другое измерение (вопрос В29)
        if (!level().isClientSide && recordId == null && ownerUUID != null && tickCount % 20 == 0
                && level().getPlayerByUUID(ownerUUID) == null) {
            discard();
        }
    }

    @Nullable
    public Player getOwner() {
        if (ownerUUID == null) return null;
        return level().getPlayerByUUID(ownerUUID);
    }

    public void setOwner(Player player) {
        this.ownerUUID = player.getUUID();
    }

    public UUID getOwnerUUID() {
        return ownerUUID;
    }

    public com.moonDark.army.ArmyOrder getOrder() {
        return order;
    }

    /** Отдать приказ; удержание запоминает текущую точку. */
    public void setOrder(com.moonDark.army.ArmyOrder order) {
        this.order = order;
        this.holdPos = order == com.moonDark.army.ArmyOrder.HOLD ? blockPosition() : null;
        if (order == com.moonDark.army.ArmyOrder.HOLD || order == com.moonDark.army.ArmyOrder.GATHER) {
            getNavigation().stop();
        }
        if (order == com.moonDark.army.ArmyOrder.GATHER) setTarget(null);
    }

    @Nullable
    public net.minecraft.core.BlockPos getHoldPos() {
        return holdPos;
    }

    public void setHoldPos(@Nullable net.minecraft.core.BlockPos pos) {
        this.holdPos = pos;
    }

    public ShadowRole getRole() {
        return role;
    }

    public void setRole(ShadowRole role) {
        this.role = role;
    }

    public void addXPToRecord(int damage, boolean isKill, boolean isBoss) {
        if (recordId == null || level().isClientSide) return;
        Player owner = getOwner();
        if (owner == null) return;

        ShadowArmy army = ArmyManager.getArmy(owner);
        ShadowRecord record = army.getFromCollection(recordId);

        if (record != null) {
            int oldRank = record.getCurrentRank();
            record.addDamage(damage, isKill, isBoss);
            army.markDirty(); // опыт виден в коллекции

            int newRank = record.getCurrentRank();
            if (newRank > oldRank) {
                owner.sendSystemMessage(Component.literal(
                        "§5⚔ Теневой воин §d" + record.getName() +
                                " §5повышен до ранга §d" + record.getRankName() + "§5! ⚔"
                ));
                updateStatsFromRecord(record);
            }
        }
    }

    public void updateStatsFromRecord(ShadowRecord record) {
        StatsCalculator.applyStats(this);
        String rankPrefix = "§7[" + record.getRankName() + "§7] ";
        this.setCustomName(Component.literal(rankPrefix).append(record.displayName()));
        spawnRankUpParticles();
    }

    protected void spawnXPParticles() {
        if (level().isClientSide) return;
        for (int i = 0; i < 8; i++) {
            level().addParticle(ParticleTypes.HAPPY_VILLAGER,
                    getX() + (random.nextDouble() - 0.5) * 1.5,
                    getY() + random.nextDouble() * 1.5,
                    getZ() + (random.nextDouble() - 0.5) * 1.5,
                    0, 0.1, 0);
        }
    }

    protected void spawnRankUpParticles() {
        if (level().isClientSide) return;
        for (int i = 0; i < 30; i++) {
            level().addParticle(ParticleTypes.DRAGON_BREATH,
                    getX() + (random.nextDouble() - 0.5) * 2,
                    getY() + 1 + random.nextDouble() * 2,
                    getZ() + (random.nextDouble() - 0.5) * 2,
                    (random.nextDouble() - 0.5) * 0.5,
                    random.nextDouble() * 0.3,
                    (random.nextDouble() - 0.5) * 0.5);
        }
    }

    public boolean isBossEntity(LivingEntity target) {
        if (target == null) return false;
        String type = target.getType().toString().toLowerCase();
        return type.contains("warden") || type.contains("wither") ||
                type.contains("ender_dragon") || type.contains("elder_guardian");
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide && ownerUUID != null) {
            Player owner = level().getPlayerByUUID(ownerUUID);
            if (owner != null) {
                ShadowArmy army = ArmyManager.getArmy(owner);
                army.onWarriorDeath(this, owner);
            }
        }
        super.die(source);
    }

    // ========== NBT ==========
    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);

        if (ownerUUID != null) {
            tag.putUUID("OwnerUUID", ownerUUID);
        }
        tag.putString("ShadowRole", role.id());
        if (!sourceId.isEmpty()) tag.putString("ShadowOrigin", sourceId);
        tag.putBoolean("BossOrigin", bossOrigin);
        if (recordId != null) {
            tag.putString("RecordId", recordId);
        }
        tag.putDouble("BaseDamage", baseDamage);
        tag.putDouble("BaseHealth", baseHealth);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);

        if (tag.hasUUID("OwnerUUID")) {
            this.ownerUUID = tag.getUUID("OwnerUUID");
        }
        if (tag.contains("ShadowRole")) {
            this.role = ShadowRole.byId(tag.getString("ShadowRole"));
        }
        if (tag.contains("RecordId")) {
            this.recordId = tag.getString("RecordId");
        }
        this.baseDamage = tag.getDouble("BaseDamage");
        setOrigin(tag.getString("ShadowOrigin"), tag.getBoolean("BossOrigin"));
        this.baseHealth = tag.getDouble("BaseHealth");
    }

    public void setRecordId(String id) {
        this.recordId = id;
    }

    public String getRecordId() {
        return recordId;
    }

    public double getBaseDamage() {
        return baseDamage;
    }

    public double getBaseHealth() {
        return baseHealth;
    }
}
