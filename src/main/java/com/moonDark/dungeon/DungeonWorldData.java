package com.moonDark.dungeon;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Номера экземпляров Чистилища (файл {@code data/moon_dark_dungeon.dat} верхнего мира).
 * <p>
 * Каждый игрок получает постоянный номер, экземпляр стоит в измерении данжа
 * по X со смещением {@code номер × dungeon.instanceSpacing}. Так несколько игроков
 * проходят испытание одновременно, не мешая друг другу.
 */
public class DungeonWorldData extends SavedData {

    private static final String FILE_NAME = "moon_dark_dungeon";

    private final Map<UUID, Integer> slots = new HashMap<>();
    private int nextSlot = 0;

    public static DungeonWorldData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(new Factory<>(DungeonWorldData::new, DungeonWorldData::load), FILE_NAME);
    }

    public int slotOf(UUID player) {
        Integer slot = slots.get(player);
        if (slot == null) {
            slot = nextSlot++;
            slots.put(player, slot);
            setDirty();
        }
        return slot;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag slotsTag = new CompoundTag();
        slots.forEach((uuid, slot) -> slotsTag.putInt(uuid.toString(), slot));
        tag.put("Slots", slotsTag);
        tag.putInt("NextSlot", nextSlot);
        return tag;
    }

    public static DungeonWorldData load(CompoundTag tag, HolderLookup.Provider registries) {
        DungeonWorldData data = new DungeonWorldData();
        CompoundTag slotsTag = tag.getCompound("Slots");
        for (String key : slotsTag.getAllKeys()) {
            try {
                data.slots.put(UUID.fromString(key), slotsTag.getInt(key));
            } catch (IllegalArgumentException ignored) {
                // повреждённая запись — игрок получит новый номер
            }
        }
        data.nextSlot = tag.getInt("NextSlot");
        return data;
    }
}
