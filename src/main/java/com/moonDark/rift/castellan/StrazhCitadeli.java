package com.moonDark.rift.castellan;

import com.moonDark.rift.RiftBoss;
import com.moonDark.rift.RiftTheme;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Страж Цитадели — босс разлома Кастелана (геймкарта):
 * <ol>
 *     <li>«Эгида»: кольца за спиной держат щит — удар спереди не проходит вовсе; кольцо ломает
 *     сильный удар сзади или собственный таран Стража в стену (тогда он и оглушён);</li>
 *     <li>«Клинки»: серии из трёх ударов по линиям — крестом по сторонам света и косым крестом,
 *     по очереди; линии заранее светятся на полу, между ними можно встать;</li>
 *     <li>«Перегрузка» (40% здоровья): пол арены шахматкой клеток 3×3 краснеет и через полторы
 *     секунды бьёт тех, кто стоит на красном; блоки пола потом возвращаются.</li>
 * </ol>
 * Взломанный — элитный танк: спереди держит удар (урон ×0,4).
 */
public class StrazhCitadeli extends RiftBoss {

    private static final EntityDataAccessor<Boolean> AEGIS = SynchedEntityData.defineId(StrazhCitadeli.class, EntityDataSerializers.BOOLEAN);
    static final DustParticleOptions WARN = new DustParticleOptions(new Vector3f(1.0F, 0.25F, 0.2F), 2.0F);

    /** Эгида, таран, линии, перегрузка. TODO(balance) */
    static final float BREAK_HIT = 3, CHARGE_DAMAGE = 12, LINE_DAMAGE = 12, OVERLOAD_DAMAGE = 10, STUNNED_DAMAGE = 1.5F, OWNED_FRONT = 0.4F;
    static final int CHARGE_WINDUP = 20, CHARGE_RUSH = 26, CHARGE_EVERY = 100, STUN = 60;
    static final int LINE_TELEGRAPH = 20, LINE_GAP = 10, LINE_EVERY = 80, OVERLOAD_WARN = 30, OVERLOAD_EVERY = 60, CELL = 3, FLOOR_RISE = 5;
    static final double CHARGE_SPEED = 0.75, LINE_LENGTH = 14, LINE_WIDTH = 0.9, NO_ARENA_RADIUS = 9;

    private int stunned;
    /** Линии светятся на полу — удар скоро. */
    private boolean lineWarning;
    /** Пол арены под перегрузкой: исходные блоки, чтобы вернуть. */
    private final Map<BlockPos, BlockState> heated = new HashMap<>();

    public StrazhCitadeli(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 280)
                .add(Attributes.ATTACK_DAMAGE, 14)
                .add(Attributes.ATTACK_KNOCKBACK, 1.0)
                .add(Attributes.MOVEMENT_SPEED, 0.2)
                .add(Attributes.ARMOR, 14)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.STEP_HEIGHT, 1.5);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(AEGIS, true);
    }

    public boolean aegis() {
        return this.entityData.get(AEGIS);
    }

    public boolean stunned() {
        return stunned > 0;
    }

    public boolean lineWarning() {
        return lineWarning;
    }

    @Override
    public boolean boneHidden(String bone) {
        return bone.equals("rings") && !aegis();
    }

    @Override
    public RiftTheme theme() {
        return RiftTheme.CASTELLAN;
    }

    @Override
    public String modelName() {
        return "strazh_citadeli";
    }

    @Override
    protected List<String> actions() {
        return List.of("attack", "line", "shield_break");
    }

    @Override
    protected void addCombatGoals() {
        this.goalSelector.addGoal(1, new OverloadGoal(this));
        this.goalSelector.addGoal(1, new ShieldChargeGoal(this));
        this.goalSelector.addGoal(2, new LineStrikeGoal(this));
        this.goalSelector.addGoal(3, new WindupAttackGoal(this, 1.0, 12, 36, 1.5, true));
    }

    @Override
    protected String poseAnimation(int pose, boolean moving) {
        return pose == POSE_GUARD ? "overload" : super.poseAnimation(pose, moving);
    }

    // ===== Фазы =====

    /** Из «Эгиды» уходит по событию — кольцо сломано; здоровье — только запасной путь. */
    @Override
    protected float phaseOneAt() {
        return 0.5F;
    }

    @Override
    protected float phaseTwoAt() {
        return 0.4F;
    }

    @Override
    protected void onPhase(int phase) {
        if (phase >= 1 && aegis()) breakAegis();
        if (phase == 2) playSound(SoundEvents.BEACON_ACTIVATE, 2.0F, 0.5F);
    }

    private void breakAegis() {
        this.entityData.set(AEGIS, false);
        triggerAnim("action", "shield_break");
        playSound(SoundEvents.GLASS_BREAK, 2.0F, 0.5F);
        playSound(SoundEvents.SHIELD_BREAK, 1.5F, 0.6F);
        if (level() instanceof ServerLevel server) {
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState()),
                    getX(), getY() + 2.8, getZ(), 50, 0.8, 0.8, 0.8, 0.2);
        }
        if (phase() == 0) setPhase(1);
    }

    // ===== Урон: Эгида, оглушение =====

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide) return super.hurt(source, amount);
        if (owned()) {
            if (fromFront(source, 0.3)) amount = scaleDamage(source, amount, OWNED_FRONT);
            return super.hurt(source, amount);
        }
        if (stunned > 0) amount = scaleDamage(source, amount, STUNNED_DAMAGE);
        if (aegis() && source.getEntity() != null) {
            if (fromFront(source, 0.3)) {
                playSound(SoundEvents.SHIELD_BLOCK, 1.0F, 0.7F);
                if (level() instanceof ServerLevel server) {
                    Vec3 look = Vec3.directionFromRotation(0, yBodyRot);
                    server.sendParticles(BLUE, getX() + look.x * 1.3, getY() + 2.2, getZ() + look.z * 1.3, 12, 0.4, 0.6, 0.4, 0);
                }
                return false;
            }
            if (amount >= BREAK_HIT && !fromFront(source, -0.3)) breakAegis();
        }
        return super.hurt(source, amount);
    }

    @Override
    public void aiStep() {
        if (!level().isClientSide && stunned > 0) {
            getNavigation().stop();
            if (--stunned == 0) setConstructPose(POSE_NONE);
            if (level() instanceof ServerLevel server && stunned % 10 == 0) {
                server.sendParticles(ParticleTypes.CRIT, getX(), getY() + getBbHeight() + 0.3, getZ(), 6, 0.5, 0.1, 0.5, 0);
            }
        }
        super.aiStep();
    }

    @Override
    public boolean isImmobile() {
        return super.isImmobile() || stunned > 0;
    }

    void stun() {
        stunned = STUN;
        setConstructPose(POSE_STUNNED);
        setDeltaMovement(getDeltaMovement().multiply(-0.3, 1, -0.3));
        playSound(SoundEvents.ANVIL_LAND, 1.5F, 0.5F);
        if (level() instanceof ServerLevel server) {
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.QUARTZ_BRICKS.defaultBlockState()),
                    getX(), getY() + 1.5, getZ(), 40, 1.0, 0.8, 1.0, 0.2);
        }
        if (aegis()) breakAegis();
    }

    // ===== Линии =====

    /** Лучи креста от Стража: по сторонам света или косые. */
    static List<Vec3> rays(boolean diagonal) {
        List<Vec3> out = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            double a = Math.toRadians(i * 90 + (diagonal ? 45 : 0));
            out.add(new Vec3(-Math.sin(a), 0, Math.cos(a)));
        }
        return out;
    }

    /** Длина луча до первой стены. */
    private double rayLength(Vec3 dir) {
        for (double t = 1; t <= LINE_LENGTH; t += 0.5) {
            BlockPos foot = BlockPos.containing(position().add(dir.scale(t)).add(0, 0.2, 0));
            if (!level().getBlockState(foot).getCollisionShape(level(), foot).isEmpty()) return t - 0.5;
        }
        return LINE_LENGTH;
    }

    void telegraphLines(boolean diagonal) {
        ServerLevel server = (ServerLevel) level();
        Vec3 from = position().add(0, 0.15, 0);
        for (Vec3 d : rays(diagonal)) line(server, WARN, from.add(d.scale(1.2)), from.add(d.scale(rayLength(d))), 0.45);
    }

    /** Удар по линиям: все на лучах (ширина {@link #LINE_WIDTH}) получают урон. */
    int strikeLines(boolean diagonal) {
        ServerLevel server = (ServerLevel) level();
        playSound(SoundEvents.TRIDENT_THUNDER.value(), 0.8F, 1.6F);
        Set<UUID> hit = new HashSet<>();
        for (Vec3 d : rays(diagonal)) {
            double len = rayLength(d);
            for (double t = 1; t <= len; t += 1.0) {
                Vec3 p = position().add(d.scale(t));
                server.sendParticles(ParticleTypes.SWEEP_ATTACK, p.x, p.y + 0.4, p.z, 1, 0, 0, 0, 0);
            }
            for (LivingEntity e : server.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(LINE_LENGTH, 2, LINE_LENGTH), this::canHit)) {
                Vec3 v = e.position().subtract(position()).multiply(1, 0, 1);
                double along = v.dot(d);
                if (along < 0 || along > len + e.getBbWidth() / 2) continue;
                double side = v.subtract(d.scale(along)).length();
                if (side > LINE_WIDTH + e.getBbWidth() / 2 || Math.abs(e.getY() - getY()) > 2.5) continue;
                if (!hit.add(e.getUUID())) continue;
                e.hurt(damageSources().mobAttack(this), LINE_DAMAGE);
            }
        }
        return hit.size();
    }

    // ===== Перегрузка пола =====

    /** Опасные клетки: шахматка 3×3 по полу арены (или круг вокруг Стража без арены). */
    public List<BlockPos> overloadCells(boolean odd) {
        List<BlockPos> out = new ArrayList<>();
        int y, x0, x1, z0, z1;
        if (arena != null) {
            y = arena.minY();
            x0 = arena.minX() + 1;
            x1 = arena.maxX() - 1;
            z0 = arena.minZ() + 1;
            z1 = arena.maxZ() - 1;
        } else {
            BlockPos c = blockPosition();
            y = c.getY() - 1;
            int r = (int) NO_ARENA_RADIUS;
            x0 = c.getX() - r;
            x1 = c.getX() + r;
            z0 = c.getZ() - r;
            z1 = c.getZ() + r;
        }
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                int cx = Math.floorDiv(x - x0, CELL), cz = Math.floorDiv(z - z0, CELL);
                if (((cx + cz) & 1) != (odd ? 1 : 0)) continue;
                BlockPos floor = arena != null ? floorAt(x, y, z) : new BlockPos(x, y, z);
                if (floor != null) out.add(floor);
            }
        }
        return out;
    }

    /**
     * Пол столбца арены: верхний блок, на котором можно стоять (помост, ступени), не выше
     * {@link #FLOOR_RISE} над полом зала; null — столбец занят (колонна).
     */
    @Nullable
    private BlockPos floorAt(int x, int y0, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = y0 + FLOOR_RISE; y >= y0; y--) {
            pos.set(x, y, z);
            BlockState state = level().getBlockState(pos);
            if (state.isAir() || state.getCollisionShape(level(), pos).isEmpty()) continue;
            BlockPos above = pos.above();
            return level().getBlockState(above).getCollisionShape(level(), above).isEmpty() ? pos.immutable() : null;
        }
        return null;
    }

    /** Предупреждение: на арене пол краснеет (стекло), без арены — только частицы. */
    void heatFloor(List<BlockPos> cells) {
        ServerLevel server = (ServerLevel) level();
        for (BlockPos pos : cells) {
            if (arena != null) {
                BlockState state = server.getBlockState(pos);
                if (state.isAir() || state.hasBlockEntity() || heated.containsKey(pos)) continue;
                if (!server.getBlockState(pos.above()).getCollisionShape(server, pos.above()).isEmpty()) continue;
                heated.put(pos.immutable(), state);
                server.setBlock(pos, Blocks.RED_STAINED_GLASS.defaultBlockState(), 2);
            } else if (server.random.nextInt(3) == 0) {
                server.sendParticles(WARN, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 1, 0.3, 0, 0.3, 0);
            }
        }
        playSound(SoundEvents.BEACON_AMBIENT, 2.0F, 1.8F);
    }

    /** Разряд: бьёт стоящих на красных клетках, пол возвращается. */
    int dischargeFloor(List<BlockPos> cells) {
        ServerLevel server = (ServerLevel) level();
        Map<Long, Integer> danger = new HashMap<>();
        for (BlockPos pos : cells) danger.put(columnKey(pos.getX(), pos.getZ()), pos.getY());
        Set<UUID> hit = new HashSet<>();
        AABB area = getBoundingBox().inflate(48, 8, 48);
        for (LivingEntity e : server.getEntitiesOfClass(LivingEntity.class, area, this::canHit)) {
            Integer y = danger.get(columnKey((int) Math.floor(e.getX()), (int) Math.floor(e.getZ())));
            if (y == null || e.getY() < y || e.getY() > y + 3) continue;
            if (!hit.add(e.getUUID())) continue;
            e.hurt(damageSources().mobAttack(this), OVERLOAD_DAMAGE);
            server.sendParticles(ParticleTypes.ELECTRIC_SPARK, e.getX(), e.getY() + 0.5, e.getZ(), 15, 0.3, 0.5, 0.3, 0.2);
        }
        for (BlockPos pos : cells) {
            if (server.random.nextInt(4) == 0) {
                server.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 2, 0.3, 0.1, 0.3, 0.05);
            }
        }
        playSound(SoundEvents.LIGHTNING_BOLT_IMPACT, 1.5F, 1.4F);
        restoreFloor();
        return hit.size();
    }

    private static long columnKey(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    void restoreFloor() {
        if (heated.isEmpty() || !(level() instanceof ServerLevel server)) return;
        for (Map.Entry<BlockPos, BlockState> e : heated.entrySet()) {
            if (server.getBlockState(e.getKey()).is(Blocks.RED_STAINED_GLASS)) server.setBlock(e.getKey(), e.getValue(), 2);
        }
        heated.clear();
    }

    public int heatedCount() {
        return heated.size();
    }

    @Override
    public void die(DamageSource source) {
        restoreFloor();
        super.die(source);
    }

    @Override
    public void remove(RemovalReason reason) {
        restoreFloor();
        super.remove(reason);
    }

    // ===== Взломанный: держит удар спереди (см. hurt) =====

    @Override
    protected void ownedTick() {
    }

    // ===== Таран щитом (фаза 1) =====

    static class ShieldChargeGoal extends Goal {
        private final StrazhCitadeli mob;
        private int windup = -1, rush = -1;
        private long nextAt;
        @Nullable
        private Vec3 dir;
        private final Set<UUID> struck = new HashSet<>();

        ShieldChargeGoal(StrazhCitadeli mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = mob.getTarget();
            if (mob.phase() != 0 || mob.owned() || mob.stunned() || t == null || !t.isAlive()) return false;
            if (mob.level().getGameTime() < nextAt) return false;
            double d = mob.distanceTo(t);
            return d >= 5 && d <= 18 && mob.getSensing().hasLineOfSight(t) && Math.abs(t.getY() - mob.getY()) < 2.5;
        }

        @Override
        public boolean canContinueToUse() {
            return (windup >= 0 || rush >= 0) && !mob.stunned();
        }

        @Override
        public void start() {
            windup = CHARGE_WINDUP;
            mob.getNavigation().stop();
            mob.setConstructPose(POSE_CHARGE);
            mob.playSound(SoundEvents.PISTON_EXTEND, 1.5F, 0.4F);
        }

        @Override
        public void stop() {
            windup = rush = -1;
            dir = null;
            struck.clear();
            nextAt = mob.level().getGameTime() + CHARGE_EVERY;
            if (!mob.stunned()) mob.setConstructPose(POSE_NONE);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity t = mob.getTarget();
            if (windup >= 0) {
                mob.getNavigation().stop();
                if (t != null) mob.getLookControl().setLookAt(t, 30, 30);
                if (--windup < 0) {
                    Vec3 to = t == null ? Vec3.directionFromRotation(0, mob.getYRot()) : t.position().subtract(mob.position());
                    dir = new Vec3(to.x, 0, to.z).normalize();
                    rush = CHARGE_RUSH;
                    mob.playSound(SoundEvents.RAVAGER_ROAR, 0.9F, 0.7F);
                }
                return;
            }
            if (rush >= 0 && dir != null) {
                mob.setDeltaMovement(dir.x * CHARGE_SPEED, mob.getDeltaMovement().y, dir.z * CHARGE_SPEED);
                mob.setYRot((float) Math.toDegrees(Math.atan2(-dir.x, dir.z)));
                mob.yBodyRot = mob.yHeadRot = mob.getYRot();
                AABB front = mob.getBoundingBox().move(dir.scale(0.6)).inflate(0.3, 0, 0.3);
                for (LivingEntity e : mob.level().getEntitiesOfClass(LivingEntity.class, front, mob::canHit)) {
                    if (!struck.add(e.getUUID())) continue;
                    e.hurt(mob.damageSources().mobAttack(mob), CHARGE_DAMAGE);
                    e.knockback(1.8, -dir.x, -dir.z);
                    e.setDeltaMovement(e.getDeltaMovement().add(0, 0.4, 0));
                    e.hurtMarked = true;
                }
                if (mob.horizontalCollision && rush < CHARGE_RUSH - 2) {
                    rush = -1;
                    mob.stun();
                    return;
                }
                if (--rush < 0) mob.setConstructPose(POSE_NONE);
            }
        }
    }

    // ===== Серия ударов по линиям (фаза 2 и дальше) =====

    static class LineStrikeGoal extends Goal {
        private final StrazhCitadeli mob;
        private int strike = -1, t;
        private boolean diagonal;
        private long nextAt;

        LineStrikeGoal(StrazhCitadeli mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = mob.getTarget();
            return mob.phase() >= 1 && !mob.owned() && !mob.stunned() && target != null && target.isAlive()
                    && mob.level().getGameTime() >= nextAt && mob.distanceTo(target) <= LINE_LENGTH;
        }

        @Override
        public boolean canContinueToUse() {
            return strike >= 0 && strike < 3 && !mob.stunned();
        }

        @Override
        public void start() {
            strike = 0;
            t = 0;
            diagonal = mob.getRandom().nextBoolean();
            mob.getNavigation().stop();
        }

        @Override
        public void stop() {
            strike = -1;
            mob.lineWarning = false;
            nextAt = mob.level().getGameTime() + LINE_EVERY;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            mob.getNavigation().stop();
            LivingEntity target = mob.getTarget();
            if (target != null) mob.getLookControl().setLookAt(target, 30, 30);
            mob.lineWarning = t < LINE_TELEGRAPH;
            if (t < LINE_TELEGRAPH && t % 2 == 0) mob.telegraphLines(diagonal);
            if (t == LINE_TELEGRAPH - 15) mob.triggerAnim("action", "line");
            if (t == LINE_TELEGRAPH) mob.strikeLines(diagonal);
            if (++t >= LINE_TELEGRAPH + LINE_GAP) {
                t = 0;
                strike++;
                diagonal = !diagonal;
            }
        }
    }

    // ===== Перегрузка (фаза 3) =====

    static class OverloadGoal extends Goal {
        private final StrazhCitadeli mob;
        private int t = -1;
        private boolean odd;
        private long nextAt;
        private List<BlockPos> cells = List.of();

        OverloadGoal(StrazhCitadeli mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return mob.phase() >= 2 && !mob.owned() && !mob.stunned() && mob.getTarget() != null
                    && mob.level().getGameTime() >= nextAt;
        }

        @Override
        public boolean canContinueToUse() {
            return t >= 0 && t <= OVERLOAD_WARN;
        }

        @Override
        public void start() {
            t = 0;
            odd = !odd;
            cells = mob.overloadCells(odd);
            mob.getNavigation().stop();
            mob.setConstructPose(POSE_GUARD);
            mob.heatFloor(cells);
        }

        @Override
        public void stop() {
            if (t >= 0 && t < OVERLOAD_WARN) mob.restoreFloor(); // прервано — пол на место
            t = -1;
            cells = List.of();
            mob.setConstructPose(POSE_NONE);
            nextAt = mob.level().getGameTime() + OVERLOAD_EVERY;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            mob.getNavigation().stop();
            if (mob.arena == null && t % 5 == 0) mob.heatFloor(cells);
            if (mob.level() instanceof ServerLevel server && t % 4 == 0) {
                server.sendParticles(ParticleTypes.ELECTRIC_SPARK, mob.getX(), mob.getY() + 2.8, mob.getZ(), 6, 0.4, 0.4, 0.4, 0.1);
            }
            if (t == OVERLOAD_WARN) {
                mob.dischargeFloor(cells);
                t++;
                return;
            }
            t++;
        }
    }
}
