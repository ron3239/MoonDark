package com.moonDark.rift;

import com.moonDark.config.MoonDarkConfig;
import com.moonDark.entity.ModEntities;
import com.moonDark.player.MonarchManager;
import com.moonDark.playerclass.PlayerClasses;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Разлом — трещина в реальности (геймкарта, «Сущность разлома» и «Вход, группа и жизнь разлома»).
 * <ul>
 *     <li>ПКМ — вступить в группу; первый запускает отсчёт, до {@code rifts.groupSize} игроков;
 *     ушедший дальше {@link #JOIN_RADIUS} блоков выбывает, пустая группа сбрасывает отсчёт.</li>
 *     <li>По окончании отсчёта группа переносится в разлом, трещина помечается «занят»,
 *     поздний вход невозможен; когда экземпляр закрыт — трещина исчезает.</li>
 *     <li>Нетронутая трещина живёт {@code rifts.lifetimeTicks} и исчезает.</li>
 *     <li>Трещина выхода (внутри разлома): ПКМ — выйти.</li>
 * </ul>
 */
public class RiftEntity extends Entity {

    public static final double JOIN_RADIUS = 8.0;

    public enum State { WAITING, COUNTDOWN, BUSY }

    private static final EntityDataAccessor<String> THEME = SynchedEntityData.defineId(RiftEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> STAGE = SynchedEntityData.defineId(RiftEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DEPTH = SynchedEntityData.defineId(RiftEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(RiftEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> COUNTDOWN = SynchedEntityData.defineId(RiftEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PARTY = SynchedEntityData.defineId(RiftEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PARTY_MAX = SynchedEntityData.defineId(RiftEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> EXIT = SynchedEntityData.defineId(RiftEntity.class, EntityDataSerializers.BOOLEAN);

    private final Set<UUID> party = new LinkedHashSet<>();
    /** Тиков без входа (нетронутая трещина). */
    private int age;
    private int instanceId;
    @Nullable
    private UUID spawnedFor;

    public RiftEntity(EntityType<? extends RiftEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        // Размер по стадии по умолчанию: значение Царапины не приходит обновлением данных
        refreshDimensions();
    }

    public static RiftEntity create(Level level, RiftTheme theme, RiftStage stage, int depth) {
        RiftEntity rift = new RiftEntity(ModEntities.RIFT.get(), level);
        rift.entityData.set(THEME, theme.id());
        rift.entityData.set(STAGE, stage.ordinal());
        rift.entityData.set(DEPTH, Math.max(1, Math.min(5, depth)));
        return rift;
    }

    static RiftEntity exit(Level level, RiftInstance instance) {
        RiftEntity rift = create(level, instance.theme, RiftStage.SCRATCH, 1);
        rift.entityData.set(EXIT, true);
        rift.instanceId = instance.id;
        return rift;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(THEME, RiftTheme.CASTELLAN.id());
        builder.define(STAGE, 0);
        builder.define(DEPTH, 1);
        builder.define(STATE, State.WAITING.ordinal());
        builder.define(COUNTDOWN, 0);
        builder.define(PARTY, 0);
        builder.define(PARTY_MAX, 4);
        builder.define(EXIT, false);
    }

    // ===== Свойства =====

    public RiftTheme theme() {
        return RiftTheme.byId(entityData.get(THEME));
    }

    public RiftStage stage() {
        return RiftStage.byIndex(entityData.get(STAGE));
    }

    public int depth() {
        return entityData.get(DEPTH);
    }

    public State state() {
        return State.values()[Math.floorMod(entityData.get(STATE), State.values().length)];
    }

    public int countdownTicks() {
        return entityData.get(COUNTDOWN);
    }

    public int partySize() {
        return entityData.get(PARTY);
    }

    /** Наибольший размер группы (из конфига сервера, передаётся клиенту для подписи). */
    public int partyMax() {
        return entityData.get(PARTY_MAX);
    }

    public boolean isExit() {
        return entityData.get(EXIT);
    }

    public int age() {
        return age;
    }

    /** Для сценариев проверки: «состарить» нетронутую трещину. */
    public void setAge(int age) {
        this.age = age;
    }

    public void setSpawnedFor(@Nullable UUID player) {
        this.spawnedFor = player;
    }

    @Nullable
    public UUID spawnedFor() {
        return spawnedFor;
    }

    private void setState(State state) {
        entityData.set(STATE, state.ordinal());
    }

    // ===== Вход =====

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer serverPlayer) use(serverPlayer);
        return InteractionResult.CONSUME;
    }

    /** ПКМ по трещине (и для сценариев проверки). */
    public void use(ServerPlayer player) {
        if (isExit()) {
            RiftManager manager = RiftManager.get(player.server);
            if (manager.instanceOf(player.getUUID()) != null) manager.leave(player, true);
            return;
        }
        if (state() == State.BUSY) {
            player.displayClientMessage(Component.translatable("message.moon_dark.rift.busy"), true);
            return;
        }
        if (!PlayerClasses.hasClass(player)) {
            player.displayClientMessage(Component.translatable("message.moon_dark.rift.no_class"), true);
            return;
        }
        RiftStage own = RiftStage.forLevel(playerLevel(player));
        if (Math.abs(own.ordinal() - stage().ordinal()) > 1) {
            player.displayClientMessage(Component.translatable("message.moon_dark.rift.stage_mismatch",
                    Component.translatable("rift.moon_dark.stage." + own.id())), true);
            return;
        }
        if (party.contains(player.getUUID())) {
            player.displayClientMessage(Component.translatable("message.moon_dark.rift.waiting", countdownTicks() / 20 + 1), true);
            return;
        }
        if (party.size() >= MoonDarkConfig.RIFT_GROUP_SIZE.get()) {
            player.displayClientMessage(Component.translatable("message.moon_dark.rift.full"), true);
            return;
        }
        party.add(player.getUUID());
        entityData.set(PARTY_MAX, MoonDarkConfig.RIFT_GROUP_SIZE.get());
        if (state() == State.WAITING) {
            setState(State.COUNTDOWN);
            entityData.set(COUNTDOWN, MoonDarkConfig.RIFT_COUNTDOWN_TICKS.get());
        }
        entityData.set(PARTY, party.size());
        level().playSound(null, blockPosition(), SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.NEUTRAL, 1.0F, 0.6F);
        for (Player nearby : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(24))) {
            nearby.sendSystemMessage(Component.translatable("message.moon_dark.rift.joined", player.getDisplayName(),
                    party.size(), MoonDarkConfig.RIFT_GROUP_SIZE.get()));
        }
    }

    /** Уровень игрока для стадии (В10): уровень класса; уровни пока есть только у Монарха. */
    public static int playerLevel(Player player) {
        return PlayerClasses.isMonarch(player) ? MonarchManager.get(player).getLevel() : 1;
    }

    // ===== Жизнь =====

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            clientEffects();
            return;
        }
        RiftManager manager = RiftManager.get(((ServerLevel) level()).getServer());
        if (isExit() || state() == State.BUSY) {
            if (manager.get(instanceId) == null) discard(); // разлом закрыт
            return;
        }
        if (state() == State.WAITING) {
            if (++age > MoonDarkConfig.RIFT_LIFETIME_TICKS.get()) {
                ((ServerLevel) level()).sendParticles(ParticleTypes.REVERSE_PORTAL, getX(), getY() + 1.5, getZ(), 60, 0.4, 1.2, 0.4, 0.05);
                discard();
            }
            return;
        }
        // Отсчёт: выбывают ушедшие, погибшие и отключившиеся
        List<ServerPlayer> members = new ArrayList<>();
        for (UUID uuid : new ArrayList<>(party)) {
            ServerPlayer member = ((ServerLevel) level()).getServer().getPlayerList().getPlayer(uuid);
            if (member == null || !member.isAlive() || member.level() != level() || member.distanceTo(this) > JOIN_RADIUS) {
                party.remove(uuid);
                if (member != null) member.displayClientMessage(Component.translatable("message.moon_dark.rift.left_group"), true);
            } else {
                members.add(member);
            }
        }
        entityData.set(PARTY, party.size());
        if (party.isEmpty()) {
            setState(State.WAITING);
            entityData.set(COUNTDOWN, 0);
            return;
        }
        int left = countdownTicks() - 1;
        entityData.set(COUNTDOWN, left);
        if (left % 20 == 0 && left > 0) {
            level().playSound(null, blockPosition(), SoundEvents.NOTE_BLOCK_BASEDRUM.value(), SoundSource.NEUTRAL, 1.0F, 0.5F);
        }
        if (left <= 0) {
            RiftInstance instance = manager.start(this, members);
            party.clear();
            entityData.set(PARTY, 0);
            if (instance == null) {
                setState(State.WAITING);
            } else {
                instanceId = instance.id;
                setState(State.BUSY);
            }
        }
    }

    private void clientEffects() {
        RiftTheme theme = theme();
        int stage = stage().ordinal();
        float height = RiftEntity.crackHeight(stage(), isExit());
        Vector3f edge = rgb(theme.edgeColor());
        Vector3f accent = rgb(theme.accentColor());
        // Искры по краям: со стадии «Трещина» и чаще с каждой ступенью
        if (stage >= 1 && random.nextInt(8 - stage) == 0) {
            level().addParticle(new DustParticleOptions(random.nextBoolean() ? edge : accent, 0.8F),
                    getX() + (random.nextDouble() - 0.5) * crackWidth(stage(), isExit()), getY() + random.nextDouble() * height,
                    getZ() + (random.nextDouble() - 0.5) * crackWidth(stage(), isExit()), 0, 0.02, 0);
        }
        // Кольцо рун над трещиной: зажжено столько, какова глубина; во время отсчёта вспыхивают
        if (!isExit() && tickCount % 3 == 0) {
            int depth = depth();
            boolean flare = state() == State.COUNTDOWN;
            double ring = 0.6 + crackWidth(stage(), false) * 0.4;
            for (int i = 0; i < 5; i++) {
                double angle = Math.PI * 2 * i / 5 + tickCount * 0.02;
                boolean lit = i < depth;
                if (!lit && tickCount % 12 != 0) continue;
                level().addParticle(new DustParticleOptions(lit ? edge : new Vector3f(0.25F, 0.22F, 0.3F), lit && flare ? 1.6F : 0.9F),
                        getX() + Math.cos(angle) * ring, getY() + height + 0.6, getZ() + Math.sin(angle) * ring, 0, 0, 0);
            }
        }
        themeParticles(theme, stage, height);
        // Бездна: столб света в небо, виден издалека
        if (stage() == RiftStage.ABYSS && tickCount % 2 == 0) {
            level().addAlwaysVisibleParticle(ParticleTypes.END_ROD, true, getX(), getY() + height + random.nextDouble() * 40,
                    getZ(), 0, 0.3, 0);
        }
        // Низкий гул рядом
        if (tickCount % 80 == 0) {
            float pitch = switch (theme) {
                case CASTELLAN -> 0.6F;
                case ASKADAR -> 0.8F;
                case MALKHOR -> 0.5F;
            };
            level().playLocalSound(getX(), getY() + 1, getZ(), SoundEvents.BEACON_AMBIENT, SoundSource.AMBIENT, 0.6F, pitch, false);
        }
    }

    /** Частицы темы: Кастелан — руны чертежа, Аскадар — тлеющие искры и звёзды, Малхор — дым и порталы. */
    private void themeParticles(RiftTheme theme, int stage, float height) {
        double spread = crackWidth(stage(), isExit()) * 0.6;
        if (random.nextInt(Math.max(1, 6 - stage)) != 0) return;
        double x = getX() + (random.nextDouble() - 0.5) * spread * 2;
        double y = getY() + random.nextDouble() * height;
        double z = getZ() + (random.nextDouble() - 0.5) * spread * 2;
        switch (theme) {
            case CASTELLAN -> level().addParticle(ParticleTypes.ENCHANT, x, y, z,
                    (random.nextDouble() - 0.5) * 1.5, 0.3, (random.nextDouble() - 0.5) * 1.5);
            case ASKADAR -> {
                level().addParticle(ParticleTypes.SMALL_FLAME, x, y, z, 0, 0.02, 0);
                if (random.nextInt(3) == 0) level().addParticle(ParticleTypes.WAX_OFF, x, y, z, 0, 0.05, 0);
            }
            case MALKHOR -> {
                level().addParticle(ParticleTypes.PORTAL, x, y, z, (random.nextDouble() - 0.5) * 2, -0.3, (random.nextDouble() - 0.5) * 2);
                if (random.nextInt(3) == 0) level().addParticle(ParticleTypes.LARGE_SMOKE, x, getY() + 0.2, z, 0, 0.01, 0);
            }
        }
    }

    private static Vector3f rgb(int color) {
        return new Vector3f((color >> 16 & 0xFF) / 255F, (color >> 8 & 0xFF) / 255F, (color & 0xFF) / 255F);
    }

    /** Высота трещины в блоках: растёт со стадией (Царапина 3,2 — Бездна 8,0). */
    public static float crackHeight(RiftStage stage, boolean exit) {
        return exit ? 3.0F : 3.2F + stage.ordinal() * 1.2F;
    }

    /** Ширина трещины в блоках (Царапина 1,1 — Бездна 3,5). */
    public static float crackWidth(RiftStage stage, boolean exit) {
        return exit ? 1.4F : 1.1F + stage.ordinal() * 0.6F;
    }

    /** Хитбокс по размеру трещины: по ней проще попасть, и она не «висит» над маленькой рамкой. */
    @Override
    public net.minecraft.world.entity.EntityDimensions getDimensions(net.minecraft.world.entity.Pose pose) {
        if (entityData == null) return super.getDimensions(pose); // ещё в конструкторе
        return net.minecraft.world.entity.EntityDimensions.scalable(
                Math.max(1.2F, crackWidth(stage(), isExit()) * 0.7F), crackHeight(stage(), isExit()));
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STAGE.equals(key) || EXIT.equals(key)) refreshDimensions();
    }

    // ===== Прочее =====

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isNoGravity() {
        return true;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 256 * 256;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(THEME, tag.getString("Theme"));
        entityData.set(STAGE, tag.getInt("Stage"));
        entityData.set(DEPTH, Math.max(1, tag.getInt("Depth")));
        entityData.set(EXIT, tag.getBoolean("Exit"));
        State state = State.values()[Math.floorMod(tag.getInt("State"), State.values().length)];
        setState(state == State.COUNTDOWN ? State.WAITING : state); // группа после перезагрузки собирается заново
        age = tag.getInt("Age");
        instanceId = tag.getInt("Instance");
        if (tag.hasUUID("SpawnedFor")) spawnedFor = tag.getUUID("SpawnedFor");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("Theme", entityData.get(THEME));
        tag.putInt("Stage", entityData.get(STAGE));
        tag.putInt("Depth", entityData.get(DEPTH));
        tag.putBoolean("Exit", isExit());
        tag.putInt("State", state().ordinal());
        tag.putInt("Age", age);
        tag.putInt("Instance", instanceId);
        if (spawnedFor != null) tag.putUUID("SpawnedFor", spawnedFor);
    }
}
