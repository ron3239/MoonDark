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

    protected double baseDamage = 0;
    protected double baseHealth = 0;

    protected boolean isRangedAttacking = false;

    protected static final RawAnimation IDLE_ANIM = RawAnimation.begin().then("idle", Animation.LoopType.LOOP);
    protected static final RawAnimation DEATH_ANIM = RawAnimation.begin().thenPlayAndHold("death");
    protected static final RawAnimation WALK_ANIM = RawAnimation.begin().then("walk", Animation.LoopType.LOOP);

    public ShadowEntity(EntityType<? extends ShadowEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<ShadowEntity>(this, "controller", 4, state ->
                isDeadOrDying() ? state.setAndContinue(DEATH_ANIM) : predicate(state)));
        addReactions(controllers);
    }

    /** Вздрагивание от удара и разовые действия: запускаются с сервера и не мешают шагу. */
    protected void addReactions(AnimatableManager.ControllerRegistrar controllers) {
        AnimationController<ShadowEntity> hurt = new AnimationController<>(this, "hurt", 0, state -> PlayState.STOP);
        hurt.triggerableAnim("hurt", RawAnimation.begin().thenPlay("hurt"));
        controllers.add(hurt);
        AnimationController<ShadowEntity> action = new AnimationController<>(this, "action", 2, state -> PlayState.STOP);
        for (String name : actions()) action.triggerableAnim(name, RawAnimation.begin().thenPlay(name));
        controllers.add(action);
    }

    /** Разовые анимации модели, кроме «hurt» и «death». */
    protected java.util.List<String> actions() {
        return java.util.List.of();
    }

    /** Сыграть разовую анимацию; если у модели её нет — ничего. */
    public void play(String name) {
        if (!level().isClientSide && actions().contains(name)) triggerAnim("action", name);
    }

    /** Удар в конце замаха ({@link com.moonDark.entity.ai.ShadowStrikeGoal}). */
    public void strike(LivingEntity target) {
        doHurtTarget(target);
    }

    @Override
    protected void actuallyHurt(DamageSource source, float amount) {
        super.actuallyHurt(source, amount);
        if (!level().isClientSide && isAlive()) triggerAnim("hurt", "hurt");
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
            com.moonDark.army.WarriorRoles.bind(this);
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

    // ===== Создание =====

    /** Воин коллекции: владелец, характеристики и имя из записи. Одинаково для всех готовых воинов. */
    protected void initFromRecord(ShadowRecord record, Player owner) {
        setRecordId(record.getId());
        setOwner(owner);
        setPos(owner.getX(), owner.getY() + 1, owner.getZ());
        initStats(record.getMaxHealth(), record.getAttackDamage(), record.getMovementSpeed());
        StatsCalculator.applyStats(this);
        setCustomName(Component.literal("§7[" + record.getRankName() + "§7] ").append(record.displayName()));
        setCustomNameVisible(true);
    }

    /** Временный воин: место и характеристики взломанного моба. Чего у моба нет — берётся своё. */
    protected void initFromMob(LivingEntity original, String nameKey) {
        setPos(original.getX(), original.getY(), original.getZ());
        initStats(original.getMaxHealth(), attributeOr(original, Attributes.ATTACK_DAMAGE), attributeOr(original, Attributes.MOVEMENT_SPEED));
        setCustomName(Component.translatable(nameKey));
        setCustomNameVisible(true);
    }

    private double attributeOr(LivingEntity original, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute) {
        return original.getAttribute(attribute) == null ? getAttributeValue(attribute) : original.getAttributeValue(attribute);
    }

    private void initStats(double health, double damage, double speed) {
        baseHealth = health;
        baseDamage = damage;
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(damage);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(speed);
        setHealth((float) health);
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
