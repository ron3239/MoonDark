package com.moonDark.entity.shadowType;

import com.moonDark.entity.ModEntities;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.stats.ShadowRecord;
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
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;

/**
 * Теневой воин ближнего боя.
 * <p>
 * Может быть:
 * <ul>
 *   <li>Элитным — создан из записи ShadowRecord</li>
 *   <li>Временным — создан из живого моба</li>
 * </ul>
 */
public class ShadowWarriorEntity extends ShadowEntity {

    public ShadowWarriorEntity(EntityType<? extends ShadowEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    // ============================================================
    //  ФАБРИКИ СОЗДАНИЯ
    // ============================================================

    /** Воин коллекции. */
    public static ShadowWarriorEntity createFromRecord(ShadowRecord record, Level level, Player owner) {
        ShadowWarriorEntity warrior = new ShadowWarriorEntity(ModEntities.SHADOW_WARRIOR.get(), level);
        warrior.initFromRecord(record, owner);
        return warrior;
    }

    /** Временный воин из взломанного моба. */
    public static ShadowWarriorEntity createFrom(LivingEntity original, Player owner) {
        ShadowWarriorEntity warrior = new ShadowWarriorEntity(ModEntities.SHADOW_WARRIOR.get(), original.level());
        warrior.initFromMob(original, "entity.moon_dark.temporary_warrior");
        return warrior;
    }

    // ============================================================
    //  ЦЕЛИ
    // ============================================================

    @Override
    protected void registerGoals() {
        // Цели для атаки
        this.targetSelector.addGoal(1, new com.moonDark.entity.ai.OwnerHurtByTargetGoalCustom(this));
        this.targetSelector.addGoal(2, new com.moonDark.entity.ai.OwnerHurtTargetGoalCustom(this));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Monster.class, 10, true, true,
                (target) -> !(target instanceof ShadowEntity)));
        this.targetSelector.addGoal(4, new HurtByTargetGoal(this).setAlertOthers());

        // Поведение
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2, true));
        this.goalSelector.addGoal(3, new FloatGoal(this));
        this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8.0f));
        this.goalSelector.addGoal(5, new RandomLookAroundGoal(this));
    }

    // ============================================================
    //  АНИМАЦИИ
    // ============================================================

    @Override
    protected <E extends ShadowEntity> PlayState predicate(final AnimationState<E> event) {
        if (event.isMoving()) {
            event.getController().setAnimation(WALK_ANIM);
            return PlayState.CONTINUE;
        }
        event.getController().setAnimation(IDLE_ANIM);
        return PlayState.CONTINUE;
    }

    // ============================================================
    //  ХАРАКТЕРИСТИКИ
    // ============================================================

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 20)
                .add(Attributes.ATTACK_DAMAGE, 3)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }
}
