package com.moonDark.rift.askadar;

import com.moonDark.rift.MoveGoal;
import com.moonDark.rift.RiftMob;
import com.moonDark.rift.RiftTheme;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Дракон-страж — тяжёлый Аскадара (геймкарта): бескрылый, огромное здоровье, медленный, дышит огнём конусом,
 * хвостом сбивает с ног тех, кто зашёл сбоку и сзади.
 */
public class DrakonStrazh extends RiftMob {

    static final double BREATH_RANGE = 7, TAIL_RANGE = 3.8;
    /** Половина угла конуса — косинус 30°. */
    private static final double CONE = 0.866;

    public DrakonStrazh(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 20;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 90)
                .add(Attributes.ATTACK_DAMAGE, 9)
                .add(Attributes.MOVEMENT_SPEED, 0.2)
                .add(Attributes.ARMOR, 10)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.STEP_HEIGHT, 1.0)
                .add(Attributes.FOLLOW_RANGE, 28);
    }

    @Override
    public RiftTheme theme() {
        return RiftTheme.ASKADAR;
    }

    @Override
    public String modelName() {
        return "drakon_strazh";
    }

    @Override
    public float maxHeadTurn() {
        return 35;
    }

    @Override
    public boolean hasReactionAnimations() {
        return true;
    }

    @Override
    protected List<String> actions() {
        return List.of("attack", "breath", "tail");
    }

    /** Цель сбоку или сзади. */
    private boolean behind(LivingEntity t) {
        return facing(t) < 0.2;
    }

    private double facing(LivingEntity t) {
        Vec3 to = t.position().subtract(position()).multiply(1, 0, 1);
        return to.lengthSqr() < 1e-4 ? 1 : Vec3.directionFromRotation(0, yBodyRot).dot(to.normalize());
    }

    @Override
    protected void addCombatGoals() {
        this.goalSelector.addGoal(2, new MoveGoal(this, 1.0, 0.4, 12)
                .move("tail", 22, 60, t -> inReach(t, 1.8) && (behind(t) || getRandom().nextInt(4) == 0), this::tail)
                .move("breath", 52, 130, t -> distanceTo(t) < BREATH_RANGE && facing(t) > 0.5, this::breath)
                .move("attack", 20, 16, t -> inReach(t, 0.8), (t, tick) -> {
                    if (tick < 8 && t != null) getLookControl().setLookAt(t, 20, 20);
                    if (tick == 10 && t != null && inReach(t, 1.6)) doHurtTarget(t);
                }));
    }

    private void tail(LivingEntity target, int tick) {
        if (tick != 12) return;
        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, 0.5F);
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(TAIL_RANGE - 1, 0.5, TAIL_RANGE - 1), this::canHit)) {
            e.hurt(damageSources().mobAttack(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.7F);
            Vec3 away = e.position().subtract(position()).multiply(1, 0, 1).normalize();
            e.setDeltaMovement(e.getDeltaMovement().add(away.x * 1.1, 0.45, away.z * 1.1));
            e.hurtMarked = true;
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2));
        }
    }

    private void breath(LivingEntity target, int tick) {
        if (tick < 16) {
            if (target != null) getLookControl().setLookAt(target, 15, 15);
            if (tick == 2) playSound(SoundEvents.RAVAGER_ROAR, 1.0F, 0.7F);
            return;
        }
        if (tick > 46) return;
        // Поворачивается за целью медленно: из конуса можно выйти
        if (target != null) getLookControl().setLookAt(target, 3, 10);
        Vec3 look = Vec3.directionFromRotation(0, yHeadRot);
        Vec3 mouth = position().add(look.scale(2.2)).add(0, 1.5, 0);
        if (tick % 3 == 0 && level() instanceof ServerLevel server) {
            for (int i = 1; i <= 3; i++) {
                Vec3 at = mouth.add(look.scale(i * 1.6));
                server.sendParticles(owner() ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME, at.x, at.y - 0.2 * i, at.z, 3 + i * 2, 0.22 * i, 0.18 * i, 0.22 * i, 0.02);
            }
            if (tick % 9 == 0) playSound(SoundEvents.BLAZE_SHOOT, 0.8F, 0.6F);
        }
        if (tick % 8 != 0) return;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(BREATH_RANGE), this::canHit)) {
            Vec3 to = e.position().subtract(position()).multiply(1, 0, 1);
            if (to.length() > BREATH_RANGE + 1 || look.dot(to.normalize()) < CONE || !hasLineOfSight(e)) continue;
            e.invulnerableTime = 0;
            e.hurt(damageSources().mobAttack(this), 3);
            e.igniteForSeconds(3);
        }
    }

    private boolean owner() {
        return com.moonDark.army.Warriors.owner(this) != null;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public float getVoicePitch() {
        return 0.8F;
    }
}
