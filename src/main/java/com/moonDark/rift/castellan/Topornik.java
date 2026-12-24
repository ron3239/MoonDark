package com.moonDark.rift.castellan;

import com.moonDark.rift.RiftMob;
import com.moonDark.rift.RiftTheme;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Топорник — рядовой с топором (геймкарта: медленнее, широкий замах по дуге, ломает щиты; группы
 * по 3–6). Замах долгий — от него можно отойти; удар задевает всех перед ним в дуге.
 */
public class Topornik extends RiftMob {

    /** Дальность и ширина дуги удара. TODO(balance) */
    static final double ARC_RANGE = 3.4;
    static final double ARC_COS = Math.cos(Math.toRadians(70)); // ±70° — дуга 140°

    public Topornik(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 7;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 28)
                .add(Attributes.ATTACK_DAMAGE, 7)
                .add(Attributes.ATTACK_KNOCKBACK, 0.6)
                .add(Attributes.MOVEMENT_SPEED, 0.22)
                .add(Attributes.ARMOR, 6)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.3)
                .add(Attributes.FOLLOW_RANGE, 32);
    }

    @Override
    public RiftTheme theme() {
        return RiftTheme.CASTELLAN;
    }

    @Override
    public String modelName() {
        return "topornik";
    }

    @Override
    protected List<String> actions() {
        return List.of("attack");
    }

    @Override
    protected void addCombatGoals() {
        // Замах 0,55 с (анимация бьёт на 0,6 с)
        this.goalSelector.addGoal(2, new WindupAttackGoal(this, 1.0, 11, 34, 0.8, true));
    }

    /** Топор ломает щит, как у игрока. */
    @Override
    public boolean canDisableShield() {
        return true;
    }

    @Override
    protected void strike(LivingEntity target) {
        Vec3 look = Vec3.directionFromRotation(0, getYRot());
        doHurtTarget(target);
        for (LivingEntity other : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(ARC_RANGE, 0.5, ARC_RANGE),
                e -> e != target && canHit(e))) {
            Vec3 to = other.position().subtract(position()).multiply(1, 0, 1);
            double dist = to.length();
            if (dist > ARC_RANGE + other.getBbWidth() / 2 || dist < 1e-3) continue;
            if (look.dot(to.scale(1 / dist)) < ARC_COS) continue;
            doHurtTarget(other);
        }
        if (level() instanceof ServerLevel server) {
            Vec3 c = position().add(look.scale(1.6)).add(0, 1.0, 0);
            server.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 3, 0.8, 0.1, 0.8, 0);
        }
        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.7F);
    }

    @Override
    protected void whiff() {
        playSound(SoundEvents.PLAYER_ATTACK_NODAMAGE, 1.0F, 0.6F);
    }
}
