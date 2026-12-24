package com.moonDark.rift.castellan;

import com.moonDark.rift.RiftBoss;
import com.moonDark.rift.RiftMob;
import com.moonDark.rift.RiftTheme;
import com.moonDark.army.Warriors;
import com.moonDark.entity.ModEntities;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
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
 * Командор-автомат — босс разлома Кастелана (геймкарта):
 * <ol>
 *     <li>несёт знамя с эмблемой солнца, оно усиливает ближайших конструктов; знамя нужно сбить —
 *     удары сзади и сверху (снаряды выше плеч) приходятся по знамени, а не по Командору;</li>
 *     <li>(⅔ здоровья) зовёт отряды клинковиков и топорников к меткам арены и идёт в рывок;</li>
 *     <li>(⅓ здоровья) сбрасывает щит — урон по нему больше — и бьёт сериями из трёх ударов с
 *     заметными замахами.</li>
 * </ol>
 * Пока щит в руке, удар спереди ослаблен. Взломанный — элитный мечник; знамя остаётся аурой и
 * усиливает ближайших воинов Монарха.
 */
public class KomandorAvtomat extends RiftBoss {

    private static final EntityDataAccessor<Boolean> BANNER = SynchedEntityData.defineId(KomandorAvtomat.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> SHIELD = SynchedEntityData.defineId(KomandorAvtomat.class, EntityDataSerializers.BOOLEAN);
    private static final ResourceLocation RAGE = ResourceLocation.fromNamespaceAndPath("moon_dark", "komandor_rage");

    /** Прочность знамени, радиус ауры, отряд, рывок, серия. TODO(balance) */
    static final float BANNER_HP = 40, SHIELD_FRONT = 0.7F, NO_SHIELD = 1.25F, DASH_DAMAGE = 10;
    static final double AURA_RADIUS = 12, DASH_SPEED = 0.75;
    static final int SUMMON_EVERY = 400, DASH_EVERY = 120;

    private float bannerHp = BANNER_HP;
    private int summonWait;

    public KomandorAvtomat(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 220)
                .add(Attributes.ATTACK_DAMAGE, 12)
                .add(Attributes.ATTACK_KNOCKBACK, 1.0)
                .add(Attributes.MOVEMENT_SPEED, 0.24)
                .add(Attributes.ARMOR, 12)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(BANNER, true);
        builder.define(SHIELD, true);
    }

    public boolean bannerUp() {
        return this.entityData.get(BANNER);
    }

    public boolean hasShield() {
        return this.entityData.get(SHIELD);
    }

    public float bannerHp() {
        return bannerHp;
    }

    @Override
    public boolean boneHidden(String bone) {
        return switch (bone) {
            case "banner" -> !bannerUp();
            case "shield" -> !hasShield();
            default -> false;
        };
    }

    @Override
    public RiftTheme theme() {
        return RiftTheme.CASTELLAN;
    }

    @Override
    public String modelName() {
        return "komandor_avtomat";
    }

    @Override
    protected List<String> actions() {
        return List.of("attack", "combo", "summon", "shield_drop");
    }

    @Override
    protected void addCombatGoals() {
        this.goalSelector.addGoal(1, new DashGoal(this));
        this.goalSelector.addGoal(2, new ComboGoal(this));
        this.goalSelector.addGoal(3, new WindupAttackGoal(this, 1.0, 9, 30, 1.0, true) {
            @Override
            public boolean canUse() {
                return phase() < 2 && super.canUse();
            }
        });
    }

    @Override
    protected String poseAnimation(int pose, boolean moving) {
        return pose == POSE_CHARGE ? "dash" : super.poseAnimation(pose, moving);
    }

    // ===== Фазы =====

    @Override
    protected void onPhase(int phase) {
        if (phase == 1) summonWait = 0;
        if (phase == 2) {
            this.entityData.set(SHIELD, false);
            triggerAnim("action", "shield_drop");
            playSound(SoundEvents.SHIELD_BREAK, 1.5F, 0.6F);
            var speed = getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null) speed.addOrUpdateTransientModifier(new AttributeModifier(RAGE, 0.2, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (owned()) return;
        if (bannerUp() && tickCount % 20 == 0) bannerAura();
        if (phase() >= 1 && getTarget() != null && minions.size() < 2 && --summonWait <= 0) {
            summonWait = SUMMON_EVERY;
            callSquad();
        }
    }

    /** Знамя: ближайшие свои конструкты бьют сильнее и держат удар. */
    private void bannerAura() {
        ServerLevel server = (ServerLevel) level();
        Vec3 top = position().add(0, 3.8, 0);
        for (RiftMob c : server.getEntitiesOfClass(RiftMob.class, getBoundingBox().inflate(AURA_RADIUS),
                c -> c != this && c.isAlive() && sameSide(this, c))) {
            c.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 40, 0, false, true));
            c.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 40, 0, false, true));
            line(server, circuitColor(), top, c.position().add(0, c.getBbHeight() * 0.7, 0), 0.8);
        }
    }

    /** Отряд: два клинковика и топорник, ещё клинковик за каждого лишнего игрока рядом (не больше 6). */
    private void callSquad() {
        triggerAnim("action", "summon");
        playSound(SoundEvents.RAID_HORN.value(), 1.5F, 1.3F);
        int players = level().getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(32)).size();
        int count = Math.min(6, 3 + Math.max(0, players - 1));
        for (int i = 0; i < count; i++) {
            EntityType<? extends Mob> type = i == 2 ? ModEntities.TOPORNIK.get() : ModEntities.KLINKOVIK.get();
            summon(type);
        }
    }

    // ===== Урон: знамя и щит =====

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!owned() && !level().isClientSide && bannerUp() && source.getEntity() != null && hitsBanner(source)) {
            bannerHp -= amount;
            playSound(SoundEvents.WOOL_HIT, 1.2F, 0.8F);
            if (level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.CRIT, getX(), getY() + 3.2, getZ(), 6, 0.4, 0.6, 0.4, 0.1);
            }
            if (bannerHp <= 0) knockBanner();
            return false;
        }
        if (!owned()) {
            if (hasShield() && fromFront(source, 0.3)) {
                amount = scaleDamage(source, amount, SHIELD_FRONT);
                playSound(SoundEvents.SHIELD_BLOCK, 0.8F, 0.9F);
            } else if (!hasShield()) {
                amount = scaleDamage(source, amount, NO_SHIELD);
            }
        }
        return super.hurt(source, amount);
    }

    /** По знамени: удар сзади (за плечом) или снаряд выше плеч. */
    private boolean hitsBanner(DamageSource source) {
        Vec3 from = source.getSourcePosition();
        if (source.getDirectEntity() != null && source.getDirectEntity() != source.getEntity()) {
            return source.getDirectEntity().getY() > getY() + 2.6; // снаряд выше плеч
        }
        return from != null && !fromFront(source, -0.4);
    }

    private void knockBanner() {
        this.entityData.set(BANNER, false);
        playSound(SoundEvents.ANVIL_BREAK, 1.2F, 0.8F);
        if (level() instanceof ServerLevel server) {
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.WHITE_WOOL.defaultBlockState()),
                    getX(), getY() + 3.5, getZ(), 40, 0.5, 0.8, 0.5, 0.2);
            for (ServerPlayer p : server.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(48))) {
                p.displayClientMessage(Component.translatable("message.moon_dark.boss.banner_down"), true);
            }
        }
    }

    // ===== Взломанный: знамя-аура для воинов =====

    @Override
    protected void ownedTick() {
        if (tickCount % 40 != 0) return;
        for (LivingEntity ally : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(10),
                e -> e != this && e.isAlive() && Warriors.isAlly(this, e) && Warriors.owner(e) != null)) {
            ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 60, 0, false, true));
        }
    }

    // ===== Рывок (фаза 2 и дальше) =====

    static class DashGoal extends Goal {
        private final KomandorAvtomat mob;
        private int windup = -1, dash = -1;
        private long nextAt;
        @Nullable
        private Vec3 dir;
        private final Set<UUID> struck = new HashSet<>();

        DashGoal(KomandorAvtomat mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = mob.getTarget();
            if (mob.phase() < 1 || mob.owned() || t == null || !t.isAlive() || mob.level().getGameTime() < nextAt) return false;
            double d = mob.distanceTo(t);
            return d >= 5 && d <= 16 && mob.getSensing().hasLineOfSight(t);
        }

        @Override
        public boolean canContinueToUse() {
            return windup >= 0 || dash >= 0;
        }

        @Override
        public void start() {
            windup = 10;
            mob.getNavigation().stop();
            mob.setConstructPose(POSE_CHARGE);
            mob.playSound(SoundEvents.RAVAGER_ROAR, 0.8F, 1.2F);
        }

        @Override
        public void stop() {
            windup = dash = -1;
            struck.clear();
            mob.setConstructPose(POSE_NONE);
            nextAt = mob.level().getGameTime() + DASH_EVERY;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity t = mob.getTarget();
            if (windup >= 0) {
                if (t != null) mob.getLookControl().setLookAt(t, 30, 30);
                if (--windup < 0) {
                    Vec3 to = t == null ? Vec3.directionFromRotation(0, mob.getYRot()) : t.position().subtract(mob.position());
                    dir = new Vec3(to.x, 0, to.z).normalize();
                    dash = 14;
                }
                return;
            }
            if (dash >= 0 && dir != null) {
                mob.setDeltaMovement(dir.x * DASH_SPEED, mob.getDeltaMovement().y, dir.z * DASH_SPEED);
                mob.setYRot((float) Math.toDegrees(Math.atan2(-dir.x, dir.z)));
                mob.yBodyRot = mob.yHeadRot = mob.getYRot();
                AABB front = mob.getBoundingBox().move(dir.scale(0.6)).inflate(0.4, 0, 0.4);
                for (LivingEntity e : mob.level().getEntitiesOfClass(LivingEntity.class, front, mob::canHit)) {
                    if (!struck.add(e.getUUID())) continue;
                    e.hurt(mob.damageSources().mobAttack(mob), DASH_DAMAGE);
                    e.knockback(1.2, -dir.x, -dir.z);
                    e.hurtMarked = true;
                }
                if (mob.horizontalCollision) dash = 0;
                dash--;
            }
        }
    }

    // ===== Серии (фаза 3) =====

    static class ComboGoal extends Goal {
        /** Удары серии — тики анимации «combo» (0,45 с, 0,9 с, 1,45 с). */
        private static final int[] HITS = {9, 18, 29};
        private static final int LENGTH = 36;
        private final KomandorAvtomat mob;
        private int t = -1, wait, repath;

        ComboGoal(KomandorAvtomat mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = mob.getTarget();
            return mob.phase() >= 2 && !mob.owned() && target != null && target.isAlive();
        }

        @Override
        public boolean canContinueToUse() {
            return canUse() || t >= 0;
        }

        @Override
        public void stop() {
            t = -1;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity target = mob.getTarget();
            if (wait > 0) wait--;
            if (t >= 0) {
                mob.getNavigation().stop();
                if (target != null) mob.getLookControl().setLookAt(target, 30, 30);
                t++;
                for (int hit : HITS) {
                    if (t == hit && target != null && mob.inReach(target, 1.8)) mob.doHurtTarget(target);
                }
                if (t >= LENGTH) {
                    t = -1;
                    wait = 30;
                }
                return;
            }
            if (target == null) return;
            mob.getLookControl().setLookAt(target, 30, 30);
            if (mob.inReach(target, 1.0)) {
                if (wait <= 0) {
                    t = 0;
                    mob.triggerAnim("action", "combo");
                }
            } else if (--repath <= 0) {
                repath = 8;
                mob.getNavigation().moveTo(target, 1.1);
            }
        }
    }
}
