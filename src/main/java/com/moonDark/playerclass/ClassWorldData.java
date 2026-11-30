package com.moonDark.playerclass;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Флаги мира, связанные с классами (файл {@code data/moon_dark_classes.dat} верхнего мира).
 * <p>
 * Хранит, кто занимает каждый класс, и был ли класс когда-либо в мире
 * (нужно для флагов вроде «яйцо Дракона выдано»: при смене класса флаг
 * меняется, только если такого класса в мире ещё не было).
 */
public class ClassWorldData extends SavedData {

    private static final String FILE_NAME = "moon_dark_classes";

    private final Map<PlayerClass, UUID> holders = new EnumMap<>(PlayerClass.class);
    private final Map<PlayerClass, Boolean> everTaken = new EnumMap<>(PlayerClass.class);

    public static ClassWorldData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(new Factory<>(ClassWorldData::new, ClassWorldData::load), FILE_NAME);
    }

    /** Кто сейчас занимает класс. */
    public Optional<UUID> getHolder(PlayerClass playerClass) {
        return Optional.ofNullable(holders.get(playerClass));
    }

    public boolean wasEverTaken(PlayerClass playerClass) {
        return everTaken.getOrDefault(playerClass, false);
    }

    void setHolder(PlayerClass playerClass, @Nullable UUID holder) {
        if (playerClass.isNone()) return;
        if (holder == null) {
            holders.remove(playerClass);
        } else {
            holders.put(playerClass, holder);
            everTaken.put(playerClass, true);
        }
        setDirty();
    }

    /** Снимает игрока со всех классов, которые за ним числятся. */
    void releaseAll(UUID holder) {
        if (holders.values().removeIf(holder::equals)) {
            setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag holdersTag = new CompoundTag();
        holders.forEach((cls, uuid) -> holdersTag.putUUID(cls.id(), uuid));
        tag.put("Holders", holdersTag);

        CompoundTag everTag = new CompoundTag();
        everTaken.forEach((cls, taken) -> everTag.putBoolean(cls.id(), taken));
        tag.put("EverTaken", everTag);
        return tag;
    }

    public static ClassWorldData load(CompoundTag tag, HolderLookup.Provider registries) {
        ClassWorldData data = new ClassWorldData();
        CompoundTag holdersTag = tag.getCompound("Holders");
        for (String key : holdersTag.getAllKeys()) {
            PlayerClass cls = PlayerClass.byId(key);
            if (!cls.isNone() && holdersTag.hasUUID(key)) {
                data.holders.put(cls, holdersTag.getUUID(key));
            }
        }
        CompoundTag everTag = tag.getCompound("EverTaken");
        for (String key : everTag.getAllKeys()) {
            PlayerClass cls = PlayerClass.byId(key);
            if (!cls.isNone()) {
                data.everTaken.put(cls, everTag.getBoolean(key));
            }
        }
        return data;
    }
}
