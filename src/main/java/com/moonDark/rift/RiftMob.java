package com.moonDark.rift;

import com.moonDark.army.Warriors;
import com.moonDark.hackvisual.OwnShadowLook;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.EnumSet;
import java.util.List;
import java.util.Objects;

/**
 * Общий предок своих мобов разлома (геймкарта, «Темы разломов»): Кастелан, Аскадар, Малхор. После взлома —
 * своя теневая текстура, см. {@link OwnShadowLook}.
 * <p>
 * Анимации: контроллер «move» — покой, шаг или особая поза (прицел, зарядка, оглушение, строй),
 * контроллер «action» — разовые действия, которые сервер запускает через {@link #triggerAnim}.
 * Удары с замахом: урон приходит не сразу, а в конце замаха, — от удара можно уйти.
 */
public abstract class RiftMob extends Monster implements GeoEntity, OwnShadowLook {

    private static final EntityDataAccessor<Integer> POSE_ID = SynchedEntityData.defineId(RiftMob.class, EntityDataSerializers.INT);
    public static final int POSE_NONE = 0, POSE_AIM = 1, POSE_CHARGE = 2, POSE_STUNNED = 3, POSE_GUARD = 4;
    /** Синяя линия прицела и схем. */
    public static final DustParticleOptions BLUE = new DustParticleOptions(new Vector3f(0.35F, 0.85F, 1.0F), 1.0F);
    public static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(1.0F, 0.8F, 0.35F), 1.0F);
    public static final DustParticleOptions VIOLET = new DustParticleOptions(new Vector3f(0.7F, 0.35F, 1.0F), 1.0F);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    protected RiftMob(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 8;
    }

    /** Тема разлома: папка текстур, звуки и цвет частиц. */
    public abstract RiftTheme theme();

    /** Насколько голова поворачивается за взглядом, градусы; у вросшей в корпус — меньше. */
    public float maxHeadTurn() {
        return 45;
    }

    /** Имя модели: {@code geo/<имя>.geo.json}, анимации {@code <имя>.<действие>}. */
    public abstract String modelName();

    /** Разовые действия модели (запускаются с сервера). */
    protected abstract List<String> actions();

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(POSE_ID, POSE_NONE);
    }

    public int constructPose() {
        return this.entityData.get(POSE_ID);
    }

    public void setConstructPose(int pose) {
        if (constructPose() != pose) this.entityData.set(POSE_ID, pose);
    }

    /** Занят особым действием (полёт, оглушение): обычный бой {@link MoveGoal} ждёт. */
    public boolean busy() {
        return false;
    }

    /** Цвет частиц: у диких — цвет темы, у взломанных — фиолетовый. */
    public DustParticleOptions circuitColor() {
        if (Warriors.owner(this) != null) return VIOLET;
        return switch (theme()) {
            case CASTELLAN -> BLUE;
            case ASKADAR -> GOLD;
            case MALKHOR -> VIOLET;
        };
    }

    // ===== ИИ =====

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        addCombatGoals();
        this.goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.8));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        // Случайный удар своего не ссорит строй, но взломанный конструкт — уже враг
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() {
                LivingEntity by = this.mob.getLastHurtByMob();
                return !(by instanceof RiftMob && sameSide(this.mob, by)) && super.canUse();
            }
        }.setAlertOthers());
        // Ближайший враг: игрок или воин Монарха, в том числе тень такого же конструкта
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false,
                e -> e instanceof Player || Warriors.isWarrior(e)));
    }

    protected abstract void addCombatGoals();

    /** Цель в досягаемости удара (с запасом {@code extra} блоков). */
    public boolean inReach(LivingEntity target, double extra) {
        return getAttackBoundingBox().inflate(extra, 0, extra).intersects(target.getHitbox());
    }

    /**
     * Можно ли задеть сущность ударом по площади (волна, линия, замах). Дикий конструкт бьёт
     * игроков и воинов Монарха; взломанный — врагов владельца, но не игроков и не своих.
     */
    public boolean canHit(Entity other) {
        if (other == this || !(other instanceof LivingEntity living) || !living.isAlive()) return false;
        if (Warriors.owner(this) != null) return !(other instanceof Player) && !Warriors.isAlly(this, other);
        if (other instanceof Player player) return !player.isCreative() && !player.isSpectator();
        return Warriors.owner(other) != null;
    }

    /** Одна сторона: оба дикие или у обоих один владелец. */
    public static boolean sameSide(Entity a, Entity b) {
        return Objects.equals(Warriors.owner(a), Warriors.owner(b));
    }

    /** Удар с замахом: анимация сразу, урон через {@code windup} тиков, если цель ещё рядом. */
    protected static class WindupAttackGoal extends Goal {
        protected final RiftMob mob;
        private final double speed;
        private final int windup, cooldown;
        private final double reach;
        private final boolean stopOnSwing;
        private int swing = -1, wait, repath;

        public WindupAttackGoal(RiftMob mob, double speed, int windup, int cooldown, double reach, boolean stopOnSwing) {
            this.mob = mob;
            this.speed = speed;
            this.windup = windup;
            this.cooldown = cooldown;
            this.reach = reach;
            this.stopOnSwing = stopOnSwing;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = mob.getTarget();
            return target != null && target.isAlive() && mob.canAttack(target);
        }

        @Override
        public boolean canContinueToUse() {
            return canUse() || swing >= 0;
        }

        @Override
        public void stop() {
            swing = -1;
            mob.getNavigation().stop();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity target = mob.getTarget();
            if (wait > 0) wait--;
            if (swing >= 0) {
                if (target != null) mob.getLookControl().setLookAt(target, 30, 30);
                if (--swing == 0) {
                    swing = -1;
                    if (target != null && target.isAlive() && mob.inReach(target, reach + 1.0)) mob.strike(target);
                    else mob.whiff();
                }
                return;
            }
            if (target == null) return;
            mob.getLookControl().setLookAt(target, 30, 30);
            if (mob.inReach(target, reach)) {
                if (stopOnSwing) mob.getNavigation().stop();
                if (wait <= 0) {
                    wait = cooldown;
                    swing = Math.max(1, windup);
                    mob.triggerAnim("action", "attack");
                    if (stopOnSwing) mob.getNavigation().stop();
                }
            } else if (--repath <= 0) {
                repath = 8 + mob.getRandom().nextInt(6);
                mob.getNavigation().moveTo(target, speed);
            }
        }
    }

    /**
     * Множитель входящего урона (строй, щит, оглушение). Урон «вне мира» и /kill не трогает и не
     * даёт бесконечности: Float.MAX × 1,25 = ∞, дальше здоровье NaN — моб «жив» и не умирает.
     */
    protected static float scaleDamage(DamageSource source, float amount, float mult) {
        if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return amount;
        return Math.min(Float.MAX_VALUE, amount * mult);
    }

    /** Удар в конце замаха. По умолчанию — обычный удар по цели. */
    protected void strike(LivingEntity target) {
        doHurtTarget(target);
    }

    /** Замах впустую. */
    protected void whiff() {
    }

    // ===== Анимации =====

    /** Скрыть кость модели (сбитое знамя, сброшенный щит, разбитое кольцо). */
    public boolean boneHidden(String bone) {
        return false;
    }

    /** Особая поза модели для {@link #constructPose()} или null — обычные покой и шаг. */
    protected String poseAnimation(int pose, boolean moving) {
        return switch (pose) {
            case POSE_AIM -> "aim";
            case POSE_CHARGE -> "charge";
            case POSE_STUNNED -> "stunned";
            case POSE_GUARD -> moving ? null : "guard";
            default -> null;
        };
    }

    /**
     * У модели есть свои анимации «hurt» и «death».
     * Без них остаются ванильные красная вспышка и заваливание на бок.
     */
    public boolean hasReactionAnimations() {
        return false;
    }

    @Override
    protected void actuallyHurt(DamageSource source, float amount) {
        super.actuallyHurt(source, amount);
        if (hasReactionAnimations() && !level().isClientSide && isAlive()) triggerAnim("hurt", "hurt");
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        String name = modelName();
        RawAnimation idle = RawAnimation.begin().thenLoop(name + ".idle");
        RawAnimation walk = RawAnimation.begin().thenLoop(name + ".walk");
        RawAnimation death = RawAnimation.begin().thenPlayAndHold(name + ".death");
        controllers.add(new AnimationController<>(this, "move", 4, state -> {
            if (hasReactionAnimations() && isDeadOrDying()) return state.setAndContinue(death);
            String special = poseAnimation(constructPose(), state.isMoving());
            if (special != null) return state.setAndContinue(RawAnimation.begin().thenLoop(name + "." + special));
            return state.setAndContinue(state.isMoving() ? walk : idle);
        }));
        if (hasReactionAnimations()) {
            // Отдельный контроллер: вздрагивание не обрывает удар, удар (ниже) важнее вздрагивания
            AnimationController<RiftMob> hurt = new AnimationController<>(this, "hurt", 0, state -> PlayState.STOP);
            hurt.triggerableAnim("hurt", RawAnimation.begin().thenPlay(name + ".hurt"));
            controllers.add(hurt);
        }
        AnimationController<RiftMob> action = new AnimationController<>(this, "action", 0, state -> PlayState.STOP);
        for (String a : actions()) action.triggerableAnim(a, RawAnimation.begin().thenPlay(name + "." + a));
        controllers.add(action);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    // ===== Звуки: металл и мрамор, чешуя, камень Пустоты =====

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return switch (theme()) {
            case CASTELLAN -> SoundEvents.IRON_GOLEM_HURT;
            case ASKADAR -> SoundEvents.RAVAGER_HURT;
            case MALKHOR -> SoundEvents.DEEPSLATE_BREAK;
        };
    }

    @Override
    protected SoundEvent getDeathSound() {
        return switch (theme()) {
            case CASTELLAN -> SoundEvents.IRON_GOLEM_DEATH;
            case ASKADAR -> SoundEvents.RAVAGER_DEATH;
            case MALKHOR -> SoundEvents.WARDEN_DEATH;
        };
    }

    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * 1.25F;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        switch (theme()) {
            case CASTELLAN -> playSound(SoundEvents.NETHERITE_BLOCK_STEP, 0.35F, 1.1F);
            case ASKADAR -> playSound(SoundEvents.HOGLIN_STEP, 0.3F, 1.1F);
            case MALKHOR -> playSound(SoundEvents.DEEPSLATE_STEP, 0.4F, 0.8F);
        }
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        // Смерть: тело рассыпается материалом темы
        if (level() instanceof ServerLevel server) {
            var block = switch (theme()) {
                case CASTELLAN -> net.minecraft.world.level.block.Blocks.CALCITE;
                case ASKADAR -> net.minecraft.world.level.block.Blocks.LAPIS_BLOCK;
                case MALKHOR -> net.minecraft.world.level.block.Blocks.OBSIDIAN;
            };
            server.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, block.defaultBlockState()),
                    getX(), getY() + getBbHeight() / 2, getZ(), 30, getBbWidth() / 2, getBbHeight() / 3, getBbWidth() / 2, 0.1);
            playSound(block.defaultBlockState().getSoundType().getBreakSound(), 1.0F, 0.8F);
        }
    }

    /** Частицы вдоль отрезка (линия прицела, волна). */
    public static void line(ServerLevel level, DustParticleOptions color, Vec3 from, Vec3 to, double step) {
        Vec3 d = to.subtract(from);
        double len = d.length();
        if (len < 1e-3) return;
        Vec3 dir = d.scale(1 / len);
        for (double t = 0; t <= len; t += step) {
            Vec3 p = from.add(dir.scale(t));
            level.sendParticles(color, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
    }
}
