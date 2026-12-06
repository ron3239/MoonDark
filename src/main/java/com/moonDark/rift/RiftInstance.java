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
        return instance;
    }
}
