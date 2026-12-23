package com.moonDark.rift;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Идущий разлом: слот в измерении разломов, участники и точка возврата (у трещины в обычном мире).
 */
public final class RiftInstance {

    final int id;
    final int slot;
    final RiftTheme theme;
    final RiftStage stage;
    final int depth;
    /** Игроков на старте: масштаб мобов считается один раз (этап 4.2). */
    final int startPlayers;
    final Set<UUID> participants = new LinkedHashSet<>();
    /** Отключившиеся участники: с какого игрового тика их нет. */
    final Map<UUID, Long> offlineSince = new HashMap<>();
    final ResourceKey<Level> returnLevel;
    final Vec3 returnPos;
    final UUID entryEntity;
    final BlockPos start;

    // ===== Подземелье (этап 4.2) =====
    /** Комнат с мобами, без зала босса. */
    int rooms;
    /** Последняя комната, где уже появились мобы (-1 — ни одной); зал босса имеет номер {@code rooms}. */
    int activated = -1;
    /** Сколько комнат зачищено: ворота их выхода открыты. */
    int cleared;
    /** Живые мобы старых сохранений (до раскладки по помещениям); теперь мобы хранятся в помещениях. */
    final Set<UUID> roomMobs = new LinkedHashSet<>();
    /** Помещения подземелья по порядку постройки (правки 7: Jigsaw-сборка или линейная раскладка). */
    final java.util.List<RiftRoom> layout = new java.util.ArrayList<>();
    /** Куда смотрят вошедшие: на проход из начала. */
    float startYaw;
    @org.jetbrains.annotations.Nullable
    UUID boss;
    boolean bossDefeated;
    /** Где босса видели в последний раз — место прощального эффекта; не сохраняется. */
    @org.jetbrains.annotations.Nullable
    net.minecraft.world.phys.Vec3 bossPos;
    /** Когда разлом схлопнется после смерти босса (игровое время мира), 0 — не назначено. */
    long closeAt;

    RiftInstance(int id, int slot, RiftTheme theme, RiftStage stage, int depth, int startPlayers,
                 ResourceKey<Level> returnLevel, Vec3 returnPos, UUID entryEntity, BlockPos start) {
        this.id = id;
        this.slot = slot;
        this.theme = theme;
        this.stage = stage;
        this.depth = depth;
        this.startPlayers = startPlayers;
        this.returnLevel = returnLevel;
        this.returnPos = returnPos;
        this.entryEntity = entryEntity;
        this.start = start;
    }

    public int id() {
        return id;
    }

    public int slot() {
        return slot;
    }

    public RiftTheme theme() {
        return theme;
    }

    public RiftStage stage() {
        return stage;
    }

    public int depth() {
        return depth;
    }

    public int rooms() {
        return rooms;
    }

    public int cleared() {
        return cleared;
    }

    public int activated() {
        return activated;
    }

    @org.jetbrains.annotations.Nullable
    public UUID boss() {
        return boss;
    }

    public boolean bossDefeated() {
        return bossDefeated;
    }

    public long closeAt() {
        return closeAt;
    }

    /** Живые мобы всех комнат, где сейчас бой. */
    public Set<UUID> roomMobs() {
        Set<UUID> out = new LinkedHashSet<>(roomMobs);
        for (RiftRoom room : layout) if (room.state == RiftRoom.ACTIVE) out.addAll(room.mobs);
        return out;
    }

    public java.util.List<RiftRoom> layout() {
        return layout;
    }

    public float startYaw() {
        return startYaw;
    }

    public int startPlayers() {
        return startPlayers;
    }

    public Set<UUID> participants() {
        return participants;
    }

    public BlockPos start() {
        return start;
    }

    public ResourceKey<Level> returnLevel() {
        return returnLevel;
    }

    public Vec3 returnPos() {
        return returnPos;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Id", id);
        tag.putInt("Slot", slot);
        tag.putString("Theme", theme.id());
        tag.putString("Stage", stage.id());
        tag.putInt("Depth", depth);
        tag.putInt("StartPlayers", startPlayers);
        ListTag list = new ListTag();
        for (UUID uuid : participants) list.add(NbtUtils.createUUID(uuid));
        tag.put("Participants", list);
        CompoundTag offline = new CompoundTag();
        offlineSince.forEach((uuid, since) -> offline.putLong(uuid.toString(), since));
        tag.put("Offline", offline);
        tag.putString("ReturnLevel", returnLevel.location().toString());
        tag.putDouble("ReturnX", returnPos.x);
        tag.putDouble("ReturnY", returnPos.y);
        tag.putDouble("ReturnZ", returnPos.z);
        tag.putUUID("Entry", entryEntity);
        tag.put("Start", NbtUtils.writeBlockPos(start));
        tag.putInt("Rooms", rooms);
        tag.putInt("Activated", activated);
        tag.putInt("Cleared", cleared);
        ListTag mobs = new ListTag();
        for (UUID uuid : roomMobs) mobs.add(NbtUtils.createUUID(uuid));
        tag.put("RoomMobs", mobs);
        if (boss != null) tag.putUUID("Boss", boss);
        tag.putBoolean("BossDefeated", bossDefeated);
        tag.putLong("CloseAt", closeAt);
        ListTag rooms = new ListTag();
        for (RiftRoom room : layout) rooms.add(room.save());
        tag.put("Layout", rooms);
        tag.putFloat("StartYaw", startYaw);
        return tag;
    }

    static RiftInstance load(CompoundTag tag) {
        RiftInstance instance = new RiftInstance(tag.getInt("Id"), tag.getInt("Slot"),
                RiftTheme.byId(tag.getString("Theme")), RiftStage.byId(tag.getString("Stage")), tag.getInt("Depth"),
                tag.getInt("StartPlayers"),
                ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(tag.getString("ReturnLevel"))),
                new Vec3(tag.getDouble("ReturnX"), tag.getDouble("ReturnY"), tag.getDouble("ReturnZ")),
                tag.getUUID("Entry"), NbtUtils.readBlockPos(tag, "Start").orElse(BlockPos.ZERO));
        for (Tag t : tag.getList("Participants", Tag.TAG_INT_ARRAY)) instance.participants.add(NbtUtils.loadUUID(t));
        CompoundTag offline = tag.getCompound("Offline");
        for (String key : offline.getAllKeys()) instance.offlineSince.put(UUID.fromString(key), offline.getLong(key));
        instance.rooms = tag.getInt("Rooms");
        instance.activated = tag.contains("Activated") ? tag.getInt("Activated") : -1;
        instance.cleared = tag.getInt("Cleared");
        for (Tag t : tag.getList("RoomMobs", Tag.TAG_INT_ARRAY)) instance.roomMobs.add(NbtUtils.loadUUID(t));
        if (tag.hasUUID("Boss")) instance.boss = tag.getUUID("Boss");
        instance.bossDefeated = tag.getBoolean("BossDefeated");
        instance.closeAt = tag.getLong("CloseAt");
        for (Tag t : tag.getList("Layout", Tag.TAG_COMPOUND)) instance.layout.add(RiftRoom.load((CompoundTag) t));
        instance.startYaw = tag.getFloat("StartYaw");
        return instance;
    }
}
