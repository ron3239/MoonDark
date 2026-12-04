package com.moonDark.playerclass;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;

import java.util.*;

/**
 * Флаги мира, связанные с классами (файл {@code data/moon_dark_classes.dat} верхнего мира).
 * <p>
 * Хранит, кто занимает каждый класс (одного или нескольких игроков — см. {@link ClassDistribution}),
 * и был ли класс когда-либо в мире
 * (нужно для флагов вроде «яйцо Дракона выдано»: при смене класса флаг
 * меняется, только если такого класса в мире ещё не было).
 */
public class ClassWorldData extends SavedData {

    private static final String FILE_NAME = "moon_dark_classes";

    private final Map<PlayerClass, Set<UUID>> holders = new EnumMap<>(PlayerClass.class);
    private final Map<PlayerClass, Boolean> everTaken = new EnumMap<>(PlayerClass.class);

    public static ClassWorldData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(new Factory<>(ClassWorldData::new, ClassWorldData::load), FILE_NAME);
    }

    /** Кто-нибудь из занимающих класс (для сообщений). */
    public Optional<UUID> getHolder(PlayerClass playerClass) {
        return getHolders(playerClass).stream().findFirst();
    }

    /** Все игроки, занимающие класс. */
    public Set<UUID> getHolders(PlayerClass playerClass) {
        return Collections.unmodifiableSet(holders.getOrDefault(playerClass, Set.of()));
    }

    public boolean wasEverTaken(PlayerClass playerClass) {
        return everTaken.getOrDefault(playerClass, false);
    }

    void addHolder(PlayerClass playerClass, UUID holder) {
        if (playerClass.isNone()) return;
        holders.computeIfAbsent(playerClass, c -> new LinkedHashSet<>()).add(holder);
        everTaken.put(playerClass, true);
        setDirty();
    }

    /** Снимает игрока со всех классов, которые за ним числятся. */
    void releaseAll(UUID holder) {
        boolean changed = false;
        for (Set<UUID> set : holders.values()) changed |= set.remove(holder);
        if (changed) setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag holdersTag = new CompoundTag();
        holders.forEach((cls, set) -> {
            ListTag list = new ListTag();
            for (UUID uuid : set) list.add(NbtUtils.createUUID(uuid));
            holdersTag.put(cls.id(), list);
        });
        tag.put("HolderLists", holdersTag);

        CompoundTag everTag = new CompoundTag();
        everTaken.forEach((cls, taken) -> everTag.putBoolean(cls.id(), taken));
        tag.put("EverTaken", everTag);
        return tag;
    }

    public static ClassWorldData load(CompoundTag tag, HolderLookup.Provider registries) {
        ClassWorldData data = new ClassWorldData();
        // Старый формат: один владелец на класс
        CompoundTag oldTag = tag.getCompound("Holders");
        for (String key : oldTag.getAllKeys()) {
            PlayerClass cls = PlayerClass.byId(key);
            if (!cls.isNone() && oldTag.hasUUID(key)) {
                data.holders.computeIfAbsent(cls, c -> new LinkedHashSet<>()).add(oldTag.getUUID(key));
            }
        }
        CompoundTag listsTag = tag.getCompound("HolderLists");
        for (String key : listsTag.getAllKeys()) {
            PlayerClass cls = PlayerClass.byId(key);
            if (cls.isNone()) continue;
            for (Tag t : listsTag.getList(key, Tag.TAG_INT_ARRAY)) {
                data.holders.computeIfAbsent(cls, c -> new LinkedHashSet<>()).add(NbtUtils.loadUUID(t));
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
