package com.moonDark.rift.castellan;

import com.moonDark.rift.RiftMob;
import com.moonDark.rift.RiftTheme;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Поршневой таран — тяжёлый (геймкарта: разгоняется по прямой и пробивает строй, удар по земле
 * даёт крестовую волну; врезавшись в стену, оглушается). Разгон — короткая подготовка, потом бег
 * по зафиксированному направлению: всех на пути сбивает. Удар в стену — оглушение, в это время
 * получает больше урона. Вплотную — удар по земле с волной крестом по четырём сторонам света.
 */
public class PorshnevoyTaran extends RiftMob {

    /** Разгон: подготовка, длительность бега, скорость; оглушение; волна. TODO(balance) */
    static final int WINDUP = 16, RUSH = 30, STUN = 70, CHARGE_COOLDOWN = 90, SLAM_COOLDOWN = 110, SLAM_HIT = 11;
    static final double RUSH_SPEED = 0.85, CHARGE_MIN = 5, CHARGE_MAX = 18, WAVE_LENGTH = 8;
    static final float RUSH_DAMAGE = 9, WAVE_DAMAGE = 6, STUNNED_DAMAGE = 1.5F;

    private int stunned;

    public PorshnevoyTaran(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 12;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 60)
                .add(Attributes.ATTACK_DAMAGE, 6)
                .add(Attributes.ATTACK_KNOCKBACK, 1.5)
                .add(Attributes.MOVEMENT_SPEED, 0.2)
                .add(Attributes.ARMOR, 10)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 32)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    /** Голова утоплена в корпус: широкий поворот вывел бы её сквозь плиты. */
    @Override
    public float maxHeadTurn() {
        return 14;
    }

    @Override
    public RiftTheme theme() {
        return RiftTheme.CASTELLAN;
    }

    @Override
    public String modelName() {
        return "porshnevoy_taran";
    }

    @Override
    protected List<String> actions() {
        return List.of("attack", "slam");
    }

    @Override
    protected void addCombatGoals() {
        this.goalSelector.addGoal(1, new RamGoal(this));
        this.goalSelector.addGoal(3, new WindupAttackGoal(this, 1.0, 4, 30, 0.4, true));
    }

    public boolean stunned() {
        return stunned > 0;
    }

    /**
     * Отсчёт оглушения — здесь, а не в серверном ИИ: пока таран оглушён, он «неподвижен»
     * ({@link #isImmobile}), и игра не зовёт его ИИ вовсе.
     */
    @Override
    public void aiStep() {
        if (!level().isClientSide && stunned > 0) {
            getNavigation().stop();
            if (--stunned == 0) setConstructPose(POSE_NONE);
            if (level() instanceof ServerLevel server && stunned % 10 == 0) {
                server.sendParticles(ParticleTypes.CRIT, getX(), getY() + getBbHeight() + 0.3, getZ(), 4, 0.3, 0.1, 0.3, 0);
            }
        }
        super.aiStep();
    }

    @Override
    public boolean isImmobile() {
        return super.isImmobile() || stunned > 0;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return super.hurt(source, stunned > 0 ? scaleDamage(source, amount, STUNNED_DAMAGE) : amount);
    }

    void stun() {
        stunned = STUN;
        setConstructPose(POSE_STUNNED);
        setDeltaMovement(getDeltaMovement().multiply(-0.3, 1, -0.3));
        playSound(SoundEvents.ANVIL_LAND, 1.2F, 0.6F);
        if (level() instanceof ServerLevel server) {
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.QUARTZ_BRICKS.defaultBlockState()),
                    getX(), getY() + 1, getZ(), 30, 0.8, 0.6, 0.8, 0.2);
        }
    }

    /** Удар по земле: волна крестом по четырём сторонам света. */
    void slamWave() {
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 1.4F);
        Set<UUID> hit = new HashSet<>();
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int i = 1; i <= WAVE_LENGTH; i++) {
                Vec3 at = position().add(d.getStepX() * i, 0, d.getStepZ() * i);
                BlockPos foot = BlockPos.containing(at);
                if (!level().getBlockState(foot).getCollisionShape(level(), foot).isEmpty()) break; // стена гасит волну
                if (level() instanceof ServerLevel server) {
                    server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level().getBlockState(foot.below())),
                            at.x, at.y + 0.1, at.z, 6, 0.4, 0.1, 0.4, 0.1);
                    server.sendParticles(circuitColor(), at.x, at.y + 0.2, at.z, 2, 0.3, 0.05, 0.3, 0);
                }
                for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new AABB(foot).inflate(0.6, 0.5, 0.6),
                        e -> canHit(e) && e.onGround())) {
                    if (!hit.add(e.getUUID())) continue;
                    e.hurt(damageSources().mobAttack(this), WAVE_DAMAGE);
                    e.setDeltaMovement(e.getDeltaMovement().add(0, 0.6, 0));
                    e.hurtMarked = true;
                }
            }
        }
    }

    static class RamGoal extends Goal {
        private final PorshnevoyTaran mob;
        private int windup = -1, rush = -1, slam = -1;
        /** Когда снова можно разгон и удар по земле (игровое время): canUse зовётся не каждый тик. */
        private long chargeAt, slamAt;
        @Nullable
        private Vec3 dir;
        private final Set<UUID> struck = new HashSet<>();

        RamGoal(PorshnevoyTaran mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        private boolean busy() {
            return windup >= 0 || rush >= 0 || slam >= 0;
        }

        @Override
        public boolean canUse() {
            long now = mob.level().getGameTime();
            LivingEntity t = mob.getTarget();
            if (t == null || !t.isAlive() || mob.stunned()) return false;
            double d = mob.distanceTo(t);
            boolean charge = now >= chargeAt && d >= CHARGE_MIN && d <= CHARGE_MAX && mob.getSensing().hasLineOfSight(t)
                    && Math.abs(t.getY() - mob.getY()) < 2;
            boolean slamNow = now >= slamAt && d < 4;
            return charge || slamNow;
        }

        @Override
        public boolean canContinueToUse() {
            return busy() && !mob.stunned();
        }

        @Override
        public void start() {
            LivingEntity t = mob.getTarget();
            mob.getNavigation().stop();
            if (t != null && mob.distanceTo(t) < 4) {
                slam = SLAM_HIT;
                slamAt = mob.level().getGameTime() + SLAM_COOLDOWN;
                mob.triggerAnim("action", "slam");
            } else {
                windup = WINDUP;
                mob.setConstructPose(POSE_CHARGE);
                mob.playSound(SoundEvents.PISTON_EXTEND, 1.0F, 0.6F);
            }
        }

        @Override
        public void stop() {
            windup = rush = slam = -1;
            dir = null;
            struck.clear();
            if (!mob.stunned()) mob.setConstructPose(POSE_NONE);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity t = mob.getTarget();
            if (slam >= 0) {
                if (--slam < 0) mob.slamWave();
                return;
            }
            if (windup >= 0) {
                mob.getNavigation().stop();
                if (t != null) mob.getLookControl().setLookAt(t, 30, 30);
                if (--windup < 0) {
                    Vec3 to = t == null ? Vec3.directionFromRotation(0, mob.getYRot()) : t.position().subtract(mob.position());
                    dir = new Vec3(to.x, 0, to.z).normalize();
                    mob.setYRot((float) Math.toDegrees(Math.atan2(-dir.x, dir.z)));
                    mob.yBodyRot = mob.yHeadRot = mob.getYRot();
                    rush = RUSH;
                    chargeAt = mob.level().getGameTime() + CHARGE_COOLDOWN;
                    mob.playSound(SoundEvents.RAVAGER_ROAR, 0.6F, 1.6F);
                }
                return;
            }
            if (rush >= 0 && dir != null) {
                mob.setDeltaMovement(dir.x * RUSH_SPEED, mob.getDeltaMovement().y, dir.z * RUSH_SPEED);
                mob.setYRot((float) Math.toDegrees(Math.atan2(-dir.x, dir.z)));
                mob.yBodyRot = mob.yHeadRot = mob.getYRot();
                AABB front = mob.getBoundingBox().move(dir.scale(0.6)).inflate(0.3, 0, 0.3);
                for (LivingEntity e : mob.level().getEntitiesOfClass(LivingEntity.class, front, mob::canHit)) {
                    if (!struck.add(e.getUUID())) continue;
                    e.hurt(mob.damageSources().mobAttack(mob), RUSH_DAMAGE);
                    e.knockback(1.6, -dir.x, -dir.z);
                    e.setDeltaMovement(e.getDeltaMovement().add(0, 0.35, 0));
                    e.hurtMarked = true;
                    mob.playSound(SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, 1.0F, 0.8F);
                }
                if (mob.horizontalCollision && rush < RUSH - 2) {
                    rush = -1;
                    mob.stun();
                    return;
                }
                if (--rush < 0) mob.setConstructPose(POSE_NONE);
            }
        }
    }
}
