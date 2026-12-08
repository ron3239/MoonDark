package com.moonDark.rift.castellan;

import com.moonDark.army.Warriors;
import com.moonDark.rift.RiftDungeon;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Босс разлома Кастелана (этап 4.4; геймкарта: при заходе случайно появляется Командор-автомат или
 * Страж Цитадели; три фазы, полоса здоровья). Фазы меняются по здоровью или по событию боя;
 * у босса есть арена — зал босса подземелья (границы, метки появления), с которой он взаимодействует.
 * Вне разлома (яйцо призыва) ареной служит круг вокруг места появления, блоки не меняются.
 * Взломанный босс — элитный воин: фаз нет, остаётся особое свойство (знамя-аура, щит Эгиды).
 */
public abstract class CastellanBoss extends CastellanConstruct {

    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(CastellanBoss.class, EntityDataSerializers.INT);

    @Nullable
    protected BoundingBox arena;
    protected final List<BlockPos> arenaSpawns = new ArrayList<>();
    /** Позванные в бой: исчезают вместе с боссом. */
    protected final List<UUID> minions = new ArrayList<>();

    protected CastellanBoss(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 120;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(PHASE, 0);
    }

    /** Фаза 0, 1, 2. */
    public int phase() {
        return this.entityData.get(PHASE);
    }

    protected void setPhase(int phase) {
        int old = phase();
        if (phase <= old) return;
        this.entityData.set(PHASE, phase);
        onPhase(phase);
        if (level() instanceof ServerLevel server) {
            for (ServerPlayer p : server.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(48))) {
                p.displayClientMessage(Component.translatable("message.moon_dark.boss.phase." + modelName() + "." + phase), true);
            }
        }
        playSound(SoundEvents.BEACON_POWER_SELECT, 2.0F, 0.6F);
    }

    protected abstract void onPhase(int phase);

    /** Взломан — воин Монарха, фаз нет. */
    public boolean owned() {
        return Warriors.owner(this) != null;
    }

    /** Арена: зал босса подземелья и метки появления в нём (зовёт {@link RiftDungeon}). */
    public void setArena(BoundingBox box, List<BlockPos> spawns) {
        this.arena = box;
        this.arenaSpawns.clear();
        this.arenaSpawns.addAll(spawns);
    }

    public int minionCount() {
        return minions.size();
    }

    @Nullable
    public BoundingBox arenaBox() {
        return arena;
    }

    /** Пол арены (y стоящих) и центр. */
    protected Vec3 arenaCenter() {
        if (arena == null) return position();
        return new Vec3((arena.minX() + arena.maxX() + 1) / 2.0, arena.minY() + 1, (arena.minZ() + arena.maxZ() + 1) / 2.0);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (owned()) {
            ownedTick();
            return;
        }
        float hp = getHealth() / getMaxHealth();
        if (phase() == 0 && hp <= phaseOneAt()) setPhase(1);
        if (phase() == 1 && hp <= phaseTwoAt()) setPhase(2);
        minions.removeIf(id -> {
            Entity e = ((ServerLevel) level()).getEntity(id);
            return e == null || !e.isAlive();
        });
    }

    /** Доля здоровья для фазы 1 (Страж уходит из фазы 1 по своему событию). */
    protected float phaseOneAt() {
        return 0.66F;
    }

    /** Доля здоровья для фазы 2. */
    protected float phaseTwoAt() {
        return 0.33F;
    }

    /** Свойство взломанного босса. */
    protected void ownedTick() {
    }

    /** Позвать в бой конструкта у меток арены (или рядом), с уроном разлома босса. */
    @Nullable
    protected Mob summon(EntityType<? extends Mob> type) {
        if (!(level() instanceof ServerLevel server)) return null;
        Mob mob = type.create(server);
        if (mob == null) return null;
        BlockPos at;
        if (!arenaSpawns.isEmpty()) {
            at = arenaSpawns.get(getRandom().nextInt(arenaSpawns.size()));
        } else {
            at = blockPosition().offset(getRandom().nextInt(9) - 4, 0, getRandom().nextInt(9) - 4);
        }
        mob.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, getRandom().nextFloat() * 360, 0);
        mob.setPersistenceRequired();
        double damage = getPersistentData().getDouble(RiftDungeon.TAG_DAMAGE);
        if (damage > 0) mob.getPersistentData().putDouble(RiftDungeon.TAG_DAMAGE, damage);
        if (getPersistentData().contains(RiftDungeon.TAG_RIFT)) {
            mob.getPersistentData().putInt(RiftDungeon.TAG_RIFT, getPersistentData().getInt(RiftDungeon.TAG_RIFT));
        }
        if (getTarget() != null) mob.setTarget(getTarget());
        if (!server.addFreshEntity(mob)) return null;
        server.sendParticles(circuitColor(), mob.getX(), mob.getY() + 1, mob.getZ(), 30, 0.3, 0.8, 0.3, 0);
        minions.add(mob.getUUID());
        return mob;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel server && !owned()) {
            for (UUID id : minions) {
                Entity e = server.getEntity(id);
                if (e != null && e.isAlive()) e.kill();
            }
            minions.clear();
        }
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("BossPhase", phase());
        if (arena != null) {
            tag.putIntArray("Arena", new int[]{arena.minX(), arena.minY(), arena.minZ(), arena.maxX(), arena.maxY(), arena.maxZ()});
        }
        ListTag spawns = new ListTag();
        for (BlockPos pos : arenaSpawns) spawns.add(new IntArrayTag(new int[]{pos.getX(), pos.getY(), pos.getZ()}));
        tag.put("ArenaSpawns", spawns);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.entityData.set(PHASE, tag.getInt("BossPhase"));
        int[] b = tag.getIntArray("Arena");
        if (b.length == 6) arena = new BoundingBox(b[0], b[1], b[2], b[3], b[4], b[5]);
        arenaSpawns.clear();
        for (Tag t : tag.getList("ArenaSpawns", Tag.TAG_INT_ARRAY)) {
            int[] p = ((IntArrayTag) t).getAsIntArray();
            if (p.length == 3) arenaSpawns.add(new BlockPos(p[0], p[1], p[2]));
        }
    }

    /** Направление от босса к источнику урона в пределах {@code cos} от взгляда (спереди). */
    protected boolean fromFront(DamageSource source, double cos) {
        Vec3 from = source.getSourcePosition();
        if (from == null && source.getDirectEntity() != null) from = source.getDirectEntity().position();
        if (from == null) return false;
        Vec3 look = Vec3.directionFromRotation(0, yBodyRot);
        Vec3 to = from.subtract(position()).multiply(1, 0, 1);
        if (to.lengthSqr() < 1e-4) return false;
        return look.dot(to.normalize()) > cos;
    }
}
