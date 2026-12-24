package com.moonDark.rift.castellan;

import com.moonDark.rift.RiftMob;
import com.moonDark.rift.RiftTheme;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;

/**
 * Снайпер Цитадели — дальний бой (геймкарта: заряжает энергоарбалет и бьёт по прямой линии,
 * линия заранее светится синим). Встаёт на колено и целится; линия сначала следит за целью, за
 * {@link #LOCK_BEFORE} тиков до выстрела замирает — с неё можно уйти. Выстрел задевает всех на
 * линии до первой стены. Подошли вплотную — отходит.
 */
public class Snayper extends RiftMob {

    /** Зарядка, когда линия замирает, дальность, перезарядка, дистанции. TODO(balance) */
    static final int CHARGE = 40, LOCK_BEFORE = 12, COOLDOWN = 50;
    static final double RANGE = 32, KEEP_MIN = 6, KEEP_MAX = 20;

    public Snayper(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 7;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 16)
                .add(Attributes.ATTACK_DAMAGE, 9)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.ARMOR, 2)
                .add(Attributes.FOLLOW_RANGE, 40);
    }

    @Override
    public RiftTheme theme() {
        return RiftTheme.CASTELLAN;
    }

    @Override
    public String modelName() {
        return "snayper";
    }

    @Override
    protected List<String> actions() {
        return List.of("shoot", "attack");
    }

    @Override
    protected void addCombatGoals() {
        this.goalSelector.addGoal(2, new SniperGoal(this));
    }

    /** Точка вылета луча: у арбалета на уровне глаз. */
    Vec3 muzzle() {
        return getEyePosition().add(Vec3.directionFromRotation(0, getYRot()).scale(0.6)).subtract(0, 0.2, 0);
    }

    /** Конец линии: до первой стены, не дальше {@link #RANGE}. */
    Vec3 lineEnd(Vec3 from, Vec3 dir) {
        Vec3 to = from.add(dir.scale(RANGE));
        var hit = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == HitResult.Type.MISS ? to : hit.getLocation();
    }

    void fire(Vec3 from, Vec3 dir) {
        Vec3 end = lineEnd(from, dir);
        float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE);
        AABB area = new AABB(from, end).inflate(1);
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, area, this::canHit)) {
            if (e.getBoundingBox().inflate(0.3).clip(from, end).isPresent()) e.hurt(damageSources().mobAttack(this), damage);
        }
        if (level() instanceof ServerLevel server) {
            line(server, circuitColor(), from, end, 0.25);
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, end.x, end.y, end.z, 12, 0.2, 0.2, 0.2, 0.2);
        }
        playSound(SoundEvents.CROSSBOW_SHOOT, 1.0F, 1.6F);
        playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 2.0F);
        triggerAnim("action", "shoot");
    }

    static class SniperGoal extends Goal {
        private final Snayper mob;
        private int charge = -1, cooldown = 20, repath, melee;
        @Nullable
        private Vec3 lockedDir;

        SniperGoal(Snayper mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = mob.getTarget();
            return t != null && t.isAlive() && mob.canAttack(t);
        }

        @Override
        public void stop() {
            charge = -1;
            lockedDir = null;
            mob.setConstructPose(POSE_NONE);
            mob.getNavigation().stop();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity target = mob.getTarget();
            if (target == null) return;
            if (cooldown > 0) cooldown--;
            if (melee > 0) melee--;
            double dist = mob.distanceTo(target);
            boolean sees = mob.getSensing().hasLineOfSight(target);
            if (charge >= 0) {
                tickCharge(target);
                return;
            }
            mob.getLookControl().setLookAt(target, 30, 30);
            // Вплотную: удар прикладом и отход
            if (dist < KEEP_MIN) {
                if (mob.inReach(target, 0.3) && melee <= 0) {
                    melee = 20;
                    mob.triggerAnim("action", "attack");
                    mob.doHurtTarget(target);
                }
                if (--repath <= 0) {
                    repath = 10;
                    Vec3 away = DefaultRandomPos.getPosAway(mob, 10, 4, target.position());
                    if (away != null) mob.getNavigation().moveTo(away.x, away.y, away.z, 1.2);
                }
                return;
            }
            if (!sees || dist > KEEP_MAX) {
                if (--repath <= 0) {
                    repath = 10;
                    mob.getNavigation().moveTo(target, 1.0);
                }
                return;
            }
            mob.getNavigation().stop();
            if (cooldown <= 0) {
                charge = CHARGE;
                lockedDir = null;
                mob.setConstructPose(POSE_AIM);
                mob.playSound(SoundEvents.BEACON_POWER_SELECT, 0.8F, 1.8F);
            }
        }

        private void tickCharge(LivingEntity target) {
            mob.getNavigation().stop();
            Vec3 from = mob.muzzle();
            Vec3 dir;
            if (lockedDir == null) {
                mob.getLookControl().setLookAt(target, 30, 30);
                dir = target.getBoundingBox().getCenter().subtract(from).normalize();
                if (charge <= LOCK_BEFORE) {
                    lockedDir = dir;
                    mob.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.0F, 2.0F);
                }
            } else {
                dir = lockedDir;
            }
            if (charge % 2 == 0 && mob.level() instanceof ServerLevel server) {
                line(server, mob.circuitColor(), from, mob.lineEnd(from, dir), lockedDir == null ? 1.2 : 0.6);
            }
            if (--charge <= 0) {
                mob.fire(from, dir);
                charge = -1;
                lockedDir = null;
                cooldown = COOLDOWN;
                mob.setConstructPose(POSE_NONE);
            }
        }
    }
}
