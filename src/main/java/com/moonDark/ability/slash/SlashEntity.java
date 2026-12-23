package com.moonDark.ability.slash;

import com.moonDark.army.WarriorCombat;
import com.moonDark.config.MoonDarkConfig;
import com.moonDark.entity.ModEntities;
import com.moonDark.item.MoonDark.MoonDarkSword;
import com.moonDark.player.MonarchManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

/**
 * Разрез пространства (правки 4, «Разрезы»): возникает перед игроком, рывком уходит вперёд на
 * {@link MoonDarkConfig#SLASH_DISTANCE} блоков и гаснет. Бьёт каждого, через кого прошёл, один раз и не
 * останавливается о цель. Вид ({@link Variant}) случаен и на урон и размер области не влияет.
 * <p>
 * Сама сущность стоит на месте старта: пройденный путь считается от возраста одинаково на сервере и на
 * клиенте ({@link #travel}), поэтому пакеты движения не нужны и рывок рисуется плавно.
 */
public class SlashEntity extends Entity {

    /** Вид разреза. Первые три — из правок, «Расщелина» и «Когти» придуманы к ним. */
    public enum Variant { HORIZONTAL, CROSS, DIAGONAL, CLEFT, CLAWS }

    private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(SlashEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> REACH = SynchedEntityData.defineId(SlashEntity.class, EntityDataSerializers.FLOAT);

    /** Сколько тиков живёт разрез и за сколько проходит путь. */
    public static final int LIFE = 7;
    private static final float MOVE_TICKS = 3.5F;
    /** Откуда начинается путь, блоки от глаз. */
    private static final float START = 0.7F;
    /** Радиус области поражения поперёк пути. */
    private static final double RADIUS = 1.2;

    private ServerPlayer owner;
    private float damage;
    private float passed = START;
    private final Set<Integer> hit = new HashSet<>();

    public SlashEntity(EntityType<? extends SlashEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;
    }

    /** Разрез от удара игрока. */
    public static SlashEntity spawn(ServerPlayer player, Variant variant) {
        SlashEntity slash = new SlashEntity(ModEntities.SLASH.get(), player.level());
        slash.owner = player;
        slash.damage = damage(player);
        slash.entityData.set(VARIANT, variant.ordinal());
        Vec3 eye = player.getEyePosition().subtract(0, 0.2, 0);
        slash.moveTo(eye.x, eye.y, eye.z, player.getYRot(), player.getXRot());
        // Стена: разрез не проходит сквозь блоки
        float reach = MoonDarkConfig.SLASH_DISTANCE.get().floatValue();
        Vec3 wall = player.level().clip(new ClipContext(eye, eye.add(slash.forward().scale(reach)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation();
        slash.entityData.set(REACH, Math.max(START, Math.min(reach, (float) wall.distanceTo(eye))));
        player.level().addFreshEntity(slash);
        player.level().playSound(null, eye.x, eye.y, eye.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8F,
                0.45F + player.getRandom().nextFloat() * 0.12F);
        player.level().playSound(null, eye.x, eye.y, eye.z, SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 0.5F, 1.5F);
        return slash;
    }

    /** Доля полного удара: атрибут урона и, для «Чёрной Луны», прибавка Монарха. */
    public static float damage(Player player) {
        double full = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        if (player.getMainHandItem().getItem() instanceof MoonDarkSword) full += MoonDarkSword.monarchBonus(MonarchManager.get(player).getLevel());
        return (float) (full * MoonDarkConfig.SLASH_DAMAGE.get());
    }

    public Variant variant() {
        return Variant.values()[Mth.clamp(entityData.get(VARIANT), 0, Variant.values().length - 1)];
    }

    public Vec3 forward() {
        return Vec3.directionFromRotation(getXRot(), getYRot());
    }

    /** Путь от глаз к возрасту {@code age} (в тиках, с долями): быстро в начале, мягко в конце. */
    public float travel(float age) {
        float t = Mth.clamp(age / MOVE_TICKS, 0, 1);
        return Mth.lerp(1 - (1 - t) * (1 - t), START, entityData.get(REACH));
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        if (owner == null || !owner.isAlive() || tickCount > LIFE) {
            discard();
            return;
        }
        float to = travel(tickCount);
        if (tickCount <= MOVE_TICKS + 1) strike(passed, to);
        passed = to;
    }

    /** Ударить всех, кого разрез задел на отрезке пути. */
    private void strike(float from, float to) {
        Vec3 fwd = forward();
        Vec3 right = new Vec3(-Mth.cos(getYRot() * Mth.DEG_TO_RAD), 0, -Mth.sin(getYRot() * Mth.DEG_TO_RAD));
        Vec3 up = right.cross(fwd);
        Vec3 a = position().add(fwd.scale(from)), b = position().add(fwd.scale(to));
        for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, new AABB(a, b).inflate(RADIUS + 0.2), this::canHit)) {
            if (hit.contains(target.getId()) || !touches(target.getBoundingBox().inflate(0.15), fwd, right, up, from, to)) continue;
            if (!owner.hasLineOfSight(target)) continue;
            hit.add(target.getId());
            target.invulnerableTime = 0; // удар меча только что дал неуязвимость — разрез бьёт отдельно
            if (target.hurt(damageSources().playerAttack(owner), damage)) {
                target.knockback(0.15, -fwd.x, -fwd.z);
                if (target.isDeadOrDying() && owner.getMainHandItem().getItem() instanceof MoonDarkSword) MoonDarkSword.onKill(owner, target);
            }
        }
    }

    private static final double GRID = 0.4;

    private boolean touches(AABB box, Vec3 fwd, Vec3 right, Vec3 up, float from, float to) {
        for (double d = from; ; d = Math.min(to, d + 0.25)) {
            for (double u = -RADIUS; u <= RADIUS + 1e-6; u += GRID) {
                for (double v = -RADIUS; v <= RADIUS + 1e-6; v += GRID) {
                    if (u * u + v * v > RADIUS * RADIUS + 1e-6) continue;
                    if (box.contains(getX() + fwd.x * d + right.x * u + up.x * v, getY() + fwd.y * d + up.y * v,
                            getZ() + fwd.z * d + right.z * u + up.z * v)) return true;
                }
            }
            if (d >= to) return false;
        }
    }

    private boolean canHit(LivingEntity target) {
        if (target == owner || !target.isAlive() || !target.isAttackable() || target.isSpectator() || target instanceof ArmorStand) return false;
        if (WarriorCombat.isOwnWarrior(owner, target)) return false;
        if (target instanceof OwnableEntity pet && owner.getUUID().equals(pet.getOwnerUUID())) return false;
        if (target.isPassengerOfSameVehicle(owner)) return false;
        return !(target instanceof Player other) || owner.canHarmPlayer(other);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(VARIANT, 0);
        builder.define(REACH, 2F);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
