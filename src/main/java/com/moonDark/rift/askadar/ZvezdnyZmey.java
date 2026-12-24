package com.moonDark.rift.askadar;

import com.moonDark.rift.RiftMob;
import com.moonDark.rift.RiftTheme;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/**
 * Звёздный змей — воздушный моб Аскадара (геймкарта): кружит S-образной дугой, пикирует с разгона, оставляя
 * звёздный след; после пике секунду висит низко и открыт — тогда получает больше урона.
 */
public class ZvezdnyZmey extends RiftMob {

    /** Урон по раскрытому змею. TODO(balance) */
    private static final float OPEN_DAMAGE = 1.6F;

    public ZvezdnyZmey(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 10;
        this.moveControl = new FlyingMoveControl(this, 20, true);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 30)
                .add(Attributes.ATTACK_DAMAGE, 7)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FLYING_SPEED, 0.6)
                .add(Attributes.FOLLOW_RANGE, 36);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation nav = new FlyingPathNavigation(this, level);
        nav.setCanFloat(true);
        return nav;
    }

    @Override
    public RiftTheme theme() {
        return RiftTheme.ASKADAR;
    }

    @Override
    public String modelName() {
        return "zvezdny_zmey";
    }

    @Override
    public boolean hasReactionAnimations() {
        return true;
    }

    @Override
    protected List<String> actions() {
        return List.of("attack");
    }

    @Override
    protected void addCombatGoals() {
        this.goalSelector.addGoal(2, new DiveGoal(this));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return super.hurt(source, constructPose() == POSE_STUNNED ? scaleDamage(source, amount, OPEN_DAMAGE) : amount);
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.AMETHYST_BLOCK_CHIME;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PHANTOM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PHANTOM_DEATH;
    }

    /** Круг над целью → замах → пике в запомненную точку → секунда передышки. */
    static class DiveGoal extends Goal {
        private static final int CIRCLE = 70, AIM = 14, DIVE = 24, OPEN = 20;
        private final ZvezdnyZmey mob;
        private int stage, t;
        private float angle;
        private boolean clockwise;
        private Vec3 to = Vec3.ZERO;
        private boolean struck;

        DiveGoal(ZvezdnyZmey mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = mob.getTarget();
            return target != null && target.isAlive() && mob.canAttack(target);
        }

        @Override
        public void start() {
            next(0);
            angle = mob.getRandom().nextFloat() * Mth.TWO_PI;
            clockwise = mob.getRandom().nextBoolean();
        }

        @Override
        public void stop() {
            mob.setConstructPose(POSE_NONE);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        private void next(int s) {
            stage = s;
            t = 0;
            mob.setConstructPose(switch (s) {
                case 1 -> POSE_AIM;
                case 2 -> POSE_CHARGE;
                case 3 -> POSE_STUNNED;
                default -> POSE_NONE;
            });
        }

        private void fly(Vec3 want, double speed, double turn) {
            mob.setDeltaMovement(mob.getDeltaMovement().lerp(want.normalize().scale(speed), turn));
            Vec3 v = mob.getDeltaMovement();
            if (v.horizontalDistanceSqr() > 1e-4) {
                mob.setYRot(Mth.approachDegrees(mob.getYRot(), (float) Math.toDegrees(Math.atan2(-v.x, v.z)), 14));
                mob.yBodyRot = mob.getYRot();
            }
        }

        @Override
        public void tick() {
            LivingEntity target = mob.getTarget();
            if (target == null) return;
            t++;
            mob.getNavigation().stop();
            switch (stage) {
                case 0 -> {
                    // Дуга вокруг цели с волной по высоте и радиусу — S-образный полёт
                    angle += (clockwise ? 1 : -1) * 0.055F;
                    double r = 6 + 1.6 * Mth.sin(t * 0.13F);
                    Vec3 at = target.position().add(Mth.cos(angle) * r, 3.6 + 1.1 * Mth.sin(t * 0.17F), Mth.sin(angle) * r);
                    Vec3 way = at.subtract(mob.position());
                    fly(way, Math.min(0.42, 0.1 + way.length() * 0.12), 0.18);
                    mob.getLookControl().setLookAt(target, 20, 20);
                    if (mob.horizontalCollision) clockwise = !clockwise;
                    if (t > CIRCLE + mob.getId() % 5 * 12 && mob.getSensing().hasLineOfSight(target)) next(1);
                }
                case 1 -> {
                    mob.setDeltaMovement(mob.getDeltaMovement().scale(0.75).add(0, 0.02, 0));
                    mob.lookAt(target, 30, 30);
                    mob.yBodyRot = mob.getYRot();
                    if (t == 2) mob.playSound(SoundEvents.PHANTOM_SWOOP, 1.2F, 1.4F);
                    if (t == AIM - 4) to = target.position().add(0, target.getBbHeight() * 0.4, 0);
                    if (t >= AIM) {
                        struck = false;
                        next(2);
                    }
                }
                case 2 -> {
                    Vec3 way = to.subtract(mob.position());
                    if (t < 4 || way.length() > 1) fly(way, 1.05, 0.5);
                    if (mob.level() instanceof ServerLevel server && t % 2 == 0) {
                        Vec3 b = mob.position().subtract(mob.getDeltaMovement().scale(1.5));
                        server.sendParticles(ParticleTypes.END_ROD, b.x, b.y + 0.7, b.z, 3, 0.25, 0.2, 0.25, 0.01);
                    }
                    if (!struck) {
                        for (LivingEntity e : mob.level().getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(0.5), mob::canHit)) {
                            struck = true;
                            mob.triggerAnim("action", "attack");
                            mob.doHurtTarget(e);
                            break;
                        }
                    }
                    if (t >= DIVE || t > 3 && (struck || way.length() < 1.2 || mob.horizontalCollision || mob.verticalCollision)) {
                        mob.playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.8F, 1.6F);
                        next(3);
                    }
                }
                default -> {
                    mob.setDeltaMovement(mob.getDeltaMovement().scale(0.7));
                    if (t >= OPEN) next(0);
                }
            }
        }
    }
}
