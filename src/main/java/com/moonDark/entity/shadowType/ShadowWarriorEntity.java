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
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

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
        this.goalSelector.addGoal(2, new com.moonDark.entity.ai.ShadowStrikeGoal(this, 1.2, 0.9, 7, 20, "attack", "attack2"));
        this.goalSelector.addGoal(3, new FloatGoal(this));
        this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8.0f));
        this.goalSelector.addGoal(5, new RandomLookAroundGoal(this));
    }

    // ============================================================
    //  АНИМАЦИИ
    // ============================================================

    @Override
    protected java.util.List<String> actions() {
        return java.util.List.of("attack", "attack2");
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
