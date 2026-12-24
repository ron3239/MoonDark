package com.moonDark.dungeon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * Состояние прохождения данжа 20-го дня (attachment {@code moon_dark:dungeon_session}).
 * <p>
 * Хранится на игроке и копируется при смерти, поэтому прохождение переживает смерть,
 * выход из игры и перезапуск сервера: игрок возвращается к началу текущего испытания.
 */
public class DungeonSession {

    public static final int MAX_FUEL = 3;

    private boolean active;
    private int fuel = MAX_FUEL;
    private DungeonTrial trial = DungeonTrial.CALCULATION;
    /** Начало экземпляра Чистилища этого игрока в измерении данжа. */
    private BlockPos origin = BlockPos.ZERO;
    /** Все факелы погасли: при возрождении игрок покидает данж с провалом. */
    private boolean failPending;
    /** Тиков до автоматического старта текущего испытания (не сохраняется: после входа считается заново). */
    private int trialStartDelay;

    // Куда вернуть игрока
    @Nullable
    private ResourceKey<Level> returnDimension;
    private Vec3 returnPos = Vec3.ZERO;
    private float returnYRot;
    private GameType returnGameMode = GameType.SURVIVAL;

    /** Вещи игрока на время данжа, см. {@link InventoryStash}. */
    private CompoundTag stash = new CompoundTag();

    // ==================== ЖИЗНЕННЫЙ ЦИКЛ ====================

    public void start(BlockPos origin, ResourceKey<Level> returnDimension, Vec3 returnPos, float returnYRot,
                      GameType returnGameMode, CompoundTag stash) {
        this.active = true;
        this.fuel = MAX_FUEL;
        this.trial = DungeonTrial.CALCULATION;
        this.origin = origin;
        this.failPending = false;
        this.returnDimension = returnDimension;
        this.returnPos = returnPos;
        this.returnYRot = returnYRot;
        this.returnGameMode = returnGameMode;
        this.stash = stash;
    }

    public void clear() {
        this.active = false;
        this.fuel = MAX_FUEL;
        this.trial = DungeonTrial.CALCULATION;
        this.failPending = false;
        this.trialStartDelay = 0;
        this.stash = new CompoundTag();
    }

    // ==================== ГЕТТЕРЫ / СЕТТЕРЫ ====================

    public boolean isActive() { return active; }

    public int getFuel() { return fuel; }

    /** Погасить один факел. @return оставшееся число факелов */
    public int extinguishOne() {
        fuel = Math.max(0, fuel - 1);
        return fuel;
    }

    public void setFuel(int fuel) { this.fuel = Math.max(0, Math.min(MAX_FUEL, fuel)); }

    public DungeonTrial getTrial() { return trial; }
    public void setTrial(DungeonTrial trial) { this.trial = trial; }

    public BlockPos getOrigin() { return origin; }

    public boolean isFailPending() { return failPending; }
    public void setFailPending(boolean failPending) { this.failPending = failPending; }

    public int getTrialStartDelay() { return trialStartDelay; }
    public void setTrialStartDelay(int ticks) { this.trialStartDelay = ticks; }

    @Nullable
    public ResourceKey<Level> getReturnDimension() { return returnDimension; }
    public Vec3 getReturnPos() { return returnPos; }
    public float getReturnYRot() { return returnYRot; }
    public GameType getReturnGameMode() { return returnGameMode; }
    public CompoundTag getStash() { return stash; }

    // ==================== NBT ====================

    public CompoundTag serialize() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Active", active);
        tag.putInt("Fuel", fuel);
        tag.putString("Trial", trial.id());
        tag.put("Origin", NbtUtils.writeBlockPos(origin));
        tag.putBoolean("FailPending", failPending);
        if (returnDimension != null) {
            tag.putString("ReturnDimension", returnDimension.location().toString());
        }
        tag.putDouble("ReturnX", returnPos.x);
        tag.putDouble("ReturnY", returnPos.y);
        tag.putDouble("ReturnZ", returnPos.z);
        tag.putFloat("ReturnYRot", returnYRot);
        tag.putString("ReturnGameMode", returnGameMode.getName());
        tag.put("Stash", stash);
        return tag;
    }

    public static DungeonSession deserialize(CompoundTag tag) {
        DungeonSession s = new DungeonSession();
        s.active = tag.getBoolean("Active");
        s.fuel = tag.contains("Fuel") ? tag.getInt("Fuel") : MAX_FUEL;
        s.trial = DungeonTrial.byId(tag.getString("Trial"));
        s.origin = NbtUtils.readBlockPos(tag, "Origin").orElse(BlockPos.ZERO);
        s.failPending = tag.getBoolean("FailPending");
        if (tag.contains("ReturnDimension")) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString("ReturnDimension"));
            if (id != null) s.returnDimension = ResourceKey.create(Registries.DIMENSION, id);
        }
        s.returnPos = new Vec3(tag.getDouble("ReturnX"), tag.getDouble("ReturnY"), tag.getDouble("ReturnZ"));
        s.returnYRot = tag.getFloat("ReturnYRot");
        s.returnGameMode = GameType.byName(tag.getString("ReturnGameMode"), GameType.SURVIVAL);
        s.stash = tag.getCompound("Stash");
        return s;
    }
}
