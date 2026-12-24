package com.moonDark.rift.askadar;

import com.moonDark.rift.MoveGoal;
import com.moonDark.rift.RiftMob;
import com.moonDark.rift.RiftTheme;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Дрейк-охотник — рядовой Аскадара (геймкарта): стаи по 3–5, быстрый, кусает и прыгает на цель, поодиночке
 * слабый. Укус — на 5-м тике, прыжок — после приседа, урон при касании в полёте.
 */
public class DrakeOhotnik extends RiftMob {

    private static final int CROUCH = 7, LEAP = 22;
    private boolean pounced;

    public DrakeOhotnik(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 5;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 16)
                .add(Attributes.ATTACK_DAMAGE, 4)
                .add(Attributes.MOVEMENT_SPEED, 0.34)
                .add(Attributes.FOLLOW_RANGE, 32)
                .add(Attributes.SAFE_FALL_DISTANCE, 8);
    }

    @Override
    public RiftTheme theme() {
        return RiftTheme.ASKADAR;
    }

    @Override
    public String modelName() {
        return "drake_ohotnik";
    }

    @Override
    public boolean hasReactionAnimations() {
        return true;
    }

    @Override
    protected List<String> actions() {
        return List.of("attack", "leap");
    }

    @Override
    protected void addCombatGoals() {
        this.goalSelector.addGoal(2, new MoveGoal(this, 1.1, 0.1, 6)
                .move("leap", LEAP, 70, t -> onGround() && distanceTo(t) > 3 && distanceTo(t) < 8, this::leap)
                .move("attack", 11, 6, t -> inReach(t, 0.3), (t, tick) -> {
                    if (t == null) return;
                    getLookControl().setLookAt(t, 40, 40);
                    if (tick == 5 && inReach(t, 1.0)) doHurtTarget(t);
                }));
    }

    private void leap(LivingEntity target, int tick) {
        if (tick < CROUCH) {
            if (target != null) getLookControl().setLookAt(target, 60, 60);
            pounced = false;
        } else if (tick == CROUCH && target != null) {
            Vec3 to = target.position().subtract(position());
            Vec3 dir = new Vec3(to.x, 0, to.z);
            double d = Math.max(0.1, dir.length());
            setDeltaMovement(dir.scale(Math.min(1.1, 0.25 + d * 0.13) / d).add(0, 0.42 + climb(to.y), 0));
            hasImpulse = true;
            playSound(SoundEvents.FOX_AGGRO, 0.8F, 0.8F);
        } else if (!pounced) {
            for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.35), this::canHit)) {
                doHurtTarget(e);
                pounced = true;
                break;
            }
        }
    }

    /** Прыжок вверх по уступу: немного выше, но не в потолок. */
    private static double climb(double dy) {
        return Math.max(0, Math.min(0.3, dy * 0.12));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.FOX_SCREECH;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENDER_DRAGON_HURT;
    }

    @Override
    protected float getSoundVolume() {
        return 0.35F;
    }

    @Override
    public float getVoicePitch() {
        return 1.7F;
    }
}
