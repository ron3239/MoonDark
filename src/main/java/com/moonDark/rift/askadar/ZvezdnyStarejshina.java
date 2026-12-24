package com.moonDark.rift.askadar;

import com.moonDark.entity.ModEntities;
import com.moonDark.rift.Marks;
import com.moonDark.rift.MoveGoal;
import com.moonDark.rift.RiftBoss;
import com.moonDark.rift.RiftMob;
import com.moonDark.rift.RiftTheme;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Звёздный Старейшина — босс Аскадара (геймкарта). «Земля»: когти, хвост по кругу, дыхание линией.
 * «Небо»: взлетает, пикирует по размеченной линии и роняет звёзды на отмеченные круги, затем садится —
 * тогда его и бьют. «Затмение»: арена темнеет, вокруг встают кристаллы; пока они целы, Старейшину почти
 * не ранить; разбить все — свет вернётся, а он на время оглушён. Взломанный роняет звёзды на цель.
 */
public class ZvezdnyStarejshina extends RiftBoss {

    /** Поза полёта: кроме общих поз {@link RiftMob}. */
    private static final int POSE_FLY = 5;
    private static final int LINE = 22;
    private static final float STAR_DAMAGE = 8, BREATH_DAMAGE = 5, DIVE_DAMAGE = 12;
    /** Доля урона, пока стоят кристаллы затмения, и прибавка по оглушённому. TODO(balance) */
    private static final float ECLIPSE_DAMAGE = 0.25F, STUNNED_DAMAGE = 1.4F;

    /** Что босс делает вместо ближнего боя: 0 — на земле, 1 — взлёт, 2 — разметка пике, 3 — пике, 4 — звёзды, 5 — посадка, 6 — оглушён. */
    private int act;
    private int actTime, groundTime, starWait;
    private Vec3 from = Vec3.ZERO, to = Vec3.ZERO, beam = Vec3.ZERO;
    private final Set<UUID> struck = new HashSet<>();
    private final List<UUID> crystals = new ArrayList<>();
    private int eclipseIn = 60;
    private final Marks marks = new Marks(this, ParticleTypes.END_ROD, SoundEvents.AMETHYST_CLUSTER_BREAK);

    public ZvezdnyStarejshina(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 480)
                .add(Attributes.ATTACK_DAMAGE, 13)
                .add(Attributes.MOVEMENT_SPEED, 0.26)
                .add(Attributes.ARMOR, 10)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.STEP_HEIGHT, 2.0);
    }

    @Override
    public RiftTheme theme() {
        return RiftTheme.ASKADAR;
    }

    @Override
    public String modelName() {
        return "zvezdny_starejshina";
    }

    @Override
    public boolean hasReactionAnimations() {
        return true;
    }

    @Override
    protected List<String> actions() {
        return List.of("attack", "tail", "breath", "roar");
    }

    @Override
    protected String poseAnimation(int pose, boolean moving) {
        return switch (pose) {
            case POSE_FLY -> "fly";
            case POSE_CHARGE -> "charge";
            default -> null;
        };
    }

    @Override
    public boolean busy() {
        return act != 0;
    }

    // ===== «Земля» =====

    @Override
    protected void addCombatGoals() {
        this.goalSelector.addGoal(2, new MoveGoal(this, 1.0, 1.0, 14)
                .move("tail", 26, 90, t -> inReach(t, 2.4) && (getRandom().nextInt(3) == 0 || behind(t)), this::tail)
                .move("breath", 60, 140, t -> distanceTo(t) > 4 && distanceTo(t) < 20, this::breath)
                .move("attack", 22, 14, t -> inReach(t, 1.8), (t, tick) -> {
                    if (tick < 9 && t != null) getLookControl().setLookAt(t, 20, 20);
                    if (tick != 11) return;
                    Vec3 front = position().add(Vec3.directionFromRotation(0, yBodyRot).scale(3));
                    for (LivingEntity e : around(front, 2.6)) doHurtTarget(e);
                }));
    }

    private boolean behind(LivingEntity t) {
        Vec3 way = t.position().subtract(position()).multiply(1, 0, 1);
        return way.lengthSqr() > 1e-4 && Vec3.directionFromRotation(0, yBodyRot).dot(way.normalize()) < 0.1;
    }

    private List<LivingEntity> around(Vec3 at, double radius) {
        return level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(radius, 4, radius), this::canHit);
    }

    private void tail(LivingEntity target, int tick) {
        if (tick != 14) return;
        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 2.0F, 0.4F);
        for (LivingEntity e : around(position(), 6)) {
            if (e.position().subtract(position()).horizontalDistance() > 6.5) continue;
            e.hurt(damageSources().mobAttack(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.75F);
            Vec3 away = e.position().subtract(position()).multiply(1, 0, 1).normalize();
            e.setDeltaMovement(away.x * 1.3, 0.55, away.z * 1.3);
            e.hurtMarked = true;
        }
    }

    /** Дыхание линией: направление запоминается до выдоха и видно на полу. */
    private void breath(LivingEntity target, int tick) {
        if (tick < 14) {
            if (target != null) {
                getLookControl().setLookAt(target, 30, 30);
                beam = target.position().subtract(position()).multiply(1, 0, 1).normalize();
            }
            if (tick == 1) playSound(SoundEvents.ENDER_DRAGON_GROWL, 1.0F, 0.9F);
            return;
        }
        faceDir(beam);
        Vec3 floor = position().add(0, 0.2, 0);
        if (!(level() instanceof ServerLevel server)) return;
        if (tick < 24) {
            if (tick % 4 == 0) line(server, circuitColor(), floor.add(beam.scale(2)), floor.add(beam.scale(LINE)), 1.5);
            return;
        }
        if (tick > 52) return;
        if (tick % 2 == 0) {
            for (int i = 0; i < 5; i++) {
                Vec3 p = floor.add(beam.scale(3 + i * 4 + getRandom().nextDouble() * 3)).add(0, 0.8, 0);
                server.sendParticles(owned() ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME, p.x, p.y, p.z, 5, 0.8, 0.5, 0.8, 0.02);
            }
        }
        if (tick % 8 == 0) playSound(SoundEvents.BLAZE_SHOOT, 1.5F, 0.4F);
        if (tick % 7 != 0) return;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(LINE, 3, LINE), this::canHit)) {
            if (!onLine(e, position(), beam, LINE, 1.7)) continue;
            e.invulnerableTime = 0;
            e.hurt(damageSources().mobAttack(this), BREATH_DAMAGE);
            e.igniteForSeconds(3);
        }
    }

    private static boolean onLine(Entity e, Vec3 from, Vec3 dir, double length, double half) {
        Vec3 way = e.position().subtract(from).multiply(1, 0, 1);
        double along = way.dot(dir);
        return along > 0 && along < length && way.subtract(dir.scale(along)).length() < half + e.getBbWidth() / 2;
    }

    private void faceDir(Vec3 dir) {
        if (dir.lengthSqr() < 1e-4) return;
        setYRot((float) Math.toDegrees(Math.atan2(-dir.x, dir.z)));
        yBodyRot = yHeadRot = getYRot();
    }

    // ===== Фазы =====

    @Override
    protected void onPhase(int phase) {
        triggerAnim("action", "roar");
        playSound(SoundEvents.ENDER_DRAGON_GROWL, 3.0F, 0.7F);
        groundTime = phase == 1 ? 30 : 60;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerLevel server = (ServerLevel) level();
        marks.tick(server);
        if (owned()) {
            if (act != 0) land();
            return;
        }
        if (phase() >= 2) eclipse(server);
        LivingEntity target = getTarget();
        if (act == 0) {
            if (phase() >= 1 && target != null && --groundTime <= 0) begin(1);
            return;
        }
        actTime++;
        getNavigation().stop();
        switch (act) {
            case 1 -> { // взлёт
                rise(server, target);
                if (actTime >= 34) begin(getRandom().nextBoolean() ? 2 : 4);
            }
            case 2 -> { // разметка пике: линия через цель и дальше
                hover();
                if (actTime == 1 && target != null) {
                    from = position();
                    Vec3 dir = target.position().subtract(from).multiply(1, 0, 1).normalize();
                    beam = dir.lengthSqr() < 0.5 ? Vec3.directionFromRotation(0, getYRot()) : dir;
                    to = clampToArena(from.add(beam.scale(26)));
                    playSound(SoundEvents.ENDER_DRAGON_GROWL, 2.0F, 1.2F);
                }
                faceDir(beam);
                double floor = floorY();
                if (actTime % 4 == 0) line(server, circuitColor(), new Vec3(from.x, floor + 0.2, from.z), new Vec3(to.x, floor + 0.2, to.z), 1.2);
                if (actTime >= 26) {
                    struck.clear();
                    begin(3);
                }
            }
            case 3 -> dive(server);
            case 4 -> { // звёзды на отмеченные круги
                hover();
                if (target != null) getLookControl().setLookAt(target, 30, 30);
                if (actTime == 1) triggerAnim("action", "roar");
                if (actTime % 12 == 4 && actTime < 76) stars(server, phase() >= 2 ? 4 : 3, 26);
                if (actTime >= 96) begin(5);
            }
            case 5 -> { // посадка: дальше открытое окно на земле
                setDeltaMovement(getDeltaMovement().x * 0.8, -0.45, getDeltaMovement().z * 0.8);
                if (onGround() || actTime > 60) {
                    land();
                    server.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.2, getZ(), 24, 2, 0.1, 2, 0.12);
                    playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.2F, 0.7F);
                }
            }
            default -> { // оглушён светом
                if (actTime >= 100) land();
            }
        }
    }

    private void begin(int next) {
        act = next;
        actTime = 0;
        setNoGravity(next >= 1 && next <= 4);
        setConstructPose(next == 3 ? POSE_CHARGE : next >= 1 && next <= 5 ? POSE_FLY : POSE_NONE);
    }

    private void land() {
        begin(0);
        groundTime = phase() >= 2 ? 170 : 140;
    }

    private double floorY() {
        return arena == null ? from.y - 8 : arena.minY() + 1;
    }

    private Vec3 clampToArena(Vec3 p) {
        if (arena == null) return p;
        return new Vec3(Mth.clamp(p.x, arena.minX() + 5, arena.maxX() - 4), p.y, Mth.clamp(p.z, arena.minZ() + 5, arena.maxZ() - 4));
    }

    private void rise(ServerLevel server, @Nullable LivingEntity target) {
        if (actTime == 1) {
            from = position();
            triggerAnim("action", "roar");
        }
        double top = from.y + 8;
        setDeltaMovement(getDeltaMovement().x * 0.8, Mth.clamp((top - getY()) * 0.12, -0.2, 0.42), getDeltaMovement().z * 0.8);
        if (actTime % 10 == 0) {
            playSound(SoundEvents.ENDER_DRAGON_FLAP, 2.0F, 0.8F);
            server.sendParticles(ParticleTypes.CLOUD, getX(), from.y + 0.2, getZ(), 8, 2, 0.1, 2, 0.1);
        }
        if (target != null) getLookControl().setLookAt(target, 30, 30);
    }

    private void hover() {
        setDeltaMovement(getDeltaMovement().scale(0.8).add(0, Mth.sin(tickCount * 0.3F) * 0.01, 0));
        if (actTime % 20 == 0) playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.6F, 0.9F);
    }

    private void dive(ServerLevel server) {
        double floor = floorY(), total = to.subtract(from).multiply(1, 0, 1).length();
        double along = position().subtract(from).multiply(1, 0, 1).dot(beam), k = Mth.clamp(along / Math.max(1, total), 0, 1);
        // Дуга: вниз к середине линии, потом снова вверх
        double want = Mth.lerp(Math.sin(Math.PI * Math.min(1, k * 1.15)), from.y, floor + 0.6);
        setDeltaMovement(beam.x * 1.15, Mth.clamp(want - getY(), -1.1, 1.1), beam.z * 1.15);
        faceDir(beam);
        if (actTime == 1) playSound(SoundEvents.ENDER_DRAGON_GROWL, 2.5F, 1.4F);
        if (actTime % 2 == 0) server.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 2, getZ(), 4, 1.6, 0.8, 1.6, 0.02);
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(1.2, 0.5, 1.2), this::canHit)) {
            if (!struck.add(e.getUUID())) continue;
            e.hurt(damageSources().mobAttack(this), DIVE_DAMAGE);
            e.setDeltaMovement(beam.x * 1.2, 0.6, beam.z * 1.2);
            e.hurtMarked = true;
        }
        if (k >= 1 || actTime > 50 || actTime > 6 && horizontalCollision) begin(5);
    }

    /** Звёзды: по одной под каждого противника и ещё {@code extra} вокруг. */
    private void stars(ServerLevel server, int extra, int delay) {
        double floor = floorY();
        List<ServerPlayer> players = server.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(32), this::canHit);
        Vec3 center = arena == null ? position() : arenaCenter();
        for (ServerPlayer p : players) marks.add(new Vec3(p.getX(), floor, p.getZ()), 2.2, delay, STAR_DAMAGE);
        for (int i = 0; i < extra; i++) {
            float a = getRandom().nextFloat() * Mth.TWO_PI;
            double r = 3 + getRandom().nextDouble() * 11;
            Vec3 at = clampToArena(center.add(Mth.cos(a) * r, 0, Mth.sin(a) * r));
            marks.add(new Vec3(at.x, floor, at.z), 2.2, delay, STAR_DAMAGE);
        }
        playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 2.0F, 0.6F);
    }

    // ===== «Затмение» =====

    private void eclipse(ServerLevel server) {
        crystals.removeIf(id -> {
            Entity e = server.getEntity(id);
            return e == null || !e.isAlive();
        });
        if (!crystals.isEmpty()) {
            eclipseIn = -1;
            if (tickCount % 20 == 0) {
                for (ServerPlayer p : fighters(server)) p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false));
            }
            return;
        }
        if (eclipseIn < 0) { // последний кристалл разбит: свет вернулся
            eclipseIn = 500;
            for (ServerPlayer p : fighters(server)) p.removeEffect(MobEffects.DARKNESS);
            tell(server, "light");
            playSound(SoundEvents.BEACON_ACTIVATE, 2.0F, 1.4F);
            begin(onGround() ? 6 : 5);
            groundTime = 200;
            return;
        }
        if (--eclipseIn > 0) return;
        Vec3 center = arena == null ? position() : arenaCenter();
        double r = arena == null ? 8 : Math.min(arena.getXSpan(), arena.getZSpan()) / 2.0 - 7;
        for (int i = 0; i < 4; i++) {
            double a = Math.PI / 4 + i * Math.PI / 2;
            Mob crystal = summon(ModEntities.ZATMENNY_KRISTALL.get());
            if (crystal == null) continue;
            crystal.moveTo(center.x + Math.cos(a) * r, center.y, center.z + Math.sin(a) * r, i * 90, 0);
            crystals.add(crystal.getUUID());
        }
        tell(server, "eclipse");
        triggerAnim("action", "roar");
        playSound(SoundEvents.WARDEN_ROAR, 2.0F, 0.8F);
    }

    private List<ServerPlayer> fighters(ServerLevel server) {
        return server.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(48));
    }

    private void tell(ServerLevel server, String what) {
        for (ServerPlayer p : fighters(server)) p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.moon_dark.boss.starejshina." + what), true);
    }

    /** Сколько кристаллов затмения ещё цело (проверки). */
    public int crystalsLeft() {
        return crystals.size();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!owned()) {
            if (act == 6) amount = scaleDamage(source, amount, STUNNED_DAMAGE);
            else if (!crystals.isEmpty()) {
                amount = scaleDamage(source, amount, ECLIPSE_DAMAGE);
                playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0F, 0.7F);
            }
        }
        return super.hurt(source, amount);
    }

    // ===== Взломанный =====

    @Override
    protected void ownedTick() {
        LivingEntity target = getTarget();
        if (target == null || !target.isAlive() || --starWait > 0) return;
        starWait = 160;
        for (int i = 0; i < 3; i++) {
            Vec3 at = target.position().add(getRandom().nextGaussian() * i, 0, getRandom().nextGaussian() * i);
            marks.add(at, 2, 16 + i * 6, STAR_DAMAGE);
        }
        playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.5F, 0.6F);
    }

    @Override
    public float getVoicePitch() {
        return 0.6F;
    }
}
