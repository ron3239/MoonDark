package com.moonDark.domain;

import com.moonDark.config.MoonDarkConfig;
import com.moonDark.world.ModDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Участки Монархов во владениях (геймкарта, раздел 8: «у каждого Монарха свой участок в общем измерении»).
 * Участок закрепляется навсегда при первом входе; номер задаёт место: {@code номер × domain.plotSpacing} по X.
 * Хранит, построен ли остров, и куда вернуть игрока при выходе.
 */
public final class DomainManager extends SavedData {

    private static final String FILE_NAME = "moon_dark_domains";
    static final int FLOOR_Y = 64;

    /** Участок одного Монарха. */
    public static final class Plot {
        final int index;
        /** Владелец (ключ в карте участков). */
        UUID owner;
        boolean built;
        /** Здания по номеру; Замок ставится при первом входе. */
        public final Map<Integer, Building> buildings = new LinkedHashMap<>();
        int nextBuildingId = 1;
        public DomainStorage storage = new DomainStorage();
        /** Изучено в Скриптории, пока владельца не было в сети: получит при входе. */
        public final java.util.Set<String> researched = new java.util.LinkedHashSet<>();
        /** Навыки Ремесленников владельца — копия: здания работают и без него. */
        boolean quickHands, thrift;
        /** Радиус уже насыпанного острова (растёт с Замком). */
        int islandRadius;
        /** Передатчики владельца в мирах (для выдачи со склада и окна). */
        public final java.util.Set<net.minecraft.core.GlobalPos> transmitters = new java.util.LinkedHashSet<>();
        @Nullable
        ResourceKey<Level> returnLevel;
        Vec3 returnPos = Vec3.ZERO;
        float returnYaw;

        Plot(int index) {
            this.index = index;
        }

        public int index() {
            return index;
        }

        public boolean built() {
            return built;
        }

        public UUID owner() {
            return owner;
        }

        @Nullable
        public Building castle() {
            for (Building b : buildings.values()) {
                if (b.type == BuildingType.CASTLE) return b;
            }
            return null;
        }

        /** Уровень Замка (0 — Замка нет). */
        public int castleLevel() {
            Building castle = castle();
            return castle == null ? 0 : castle.level;
        }

        /** Характеристика Замка текущего уровня (радиус, ёмкость склада, места рабочих). */
        public double castleStat(String key, double fallback, boolean client) {
            BuildingDefs.Level def = BuildingDefs.level(BuildingType.CASTLE, Math.max(1, castleLevel()), client);
            return def == null ? fallback : def.stats().getOrDefault(key, fallback);
        }

        public int radius(boolean client) {
            return (int) castleStat("radius", MoonDarkConfig.DOMAIN_PLOT_RADIUS.getDefault(), client);
        }

        public long capacity(boolean client) {
            return (long) castleStat("capacity", 1000, client);
        }

        public int slots(boolean client) {
            return (int) castleStat("slots", 5, client);
        }

        public int workerCount() {
            int n = 0;
            for (Building b : buildings.values()) n += b.workers.size();
            return n;
        }

        public int count(BuildingType type) {
            int n = 0;
            for (Building b : buildings.values()) {
                if (b.type == type) n++;
            }
            return n;
        }

        @Nullable
        public Building workplaceOf(String recordId) {
            for (Building b : buildings.values()) {
                for (Building.Worker w : b.workers) {
                    if (w.recordId().equals(recordId)) return b;
                }
            }
            return null;
        }

        public int nextBuildingId() {
            return nextBuildingId++;
        }

        /** Здание под точкой участка (координаты относительно центра). */
        @Nullable
        public Building buildingAt(int rx, int rz) {
            for (Building b : buildings.values()) {
                if (b.contains(rx, rz)) return b;
            }
            return null;
        }

        /** Клиент: центр из пакета (конфиг сервера у клиента может быть другим). */
        @Nullable
        BlockPos clientCenter;

        /** Центр участка (центр Замка) на уровне ног. */
        public BlockPos center() {
            if (clientCenter != null) return clientCenter;
            return new BlockPos(index * MoonDarkConfig.DOMAIN_PLOT_SPACING.get(), FLOOR_Y, 0);
        }

        /** Где появляется Монарх: перед воротами Замка, лицом к нему. */
        public Vec3 arrival() {
            BlockPos c = center();
            return new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + DomainBuilder.CASTLE_HALF + 5.5);
        }

        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putInt("Index", index);
            tag.putBoolean("Built", built);
            tag.putInt("NextBuilding", nextBuildingId);
            tag.putInt("Island", islandRadius);
            net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
            for (Building b : buildings.values()) list.add(b.save());
            tag.put("Buildings", list);
            tag.put("Storage", storage.save());
            tag.putString("Researched", String.join(",", researched));
            tag.putBoolean("QuickHands", quickHands);
            tag.putBoolean("Thrift", thrift);
            net.minecraft.nbt.ListTag tx = new net.minecraft.nbt.ListTag();
            for (net.minecraft.core.GlobalPos gp : transmitters) {
                CompoundTag t = new CompoundTag();
                t.putString("Dim", gp.dimension().location().toString());
                t.putLong("Pos", gp.pos().asLong());
                tx.add(t);
            }
            tag.put("Transmitters", tx);
            if (returnLevel != null) {
                tag.putString("ReturnLevel", returnLevel.location().toString());
                tag.putDouble("ReturnX", returnPos.x);
                tag.putDouble("ReturnY", returnPos.y);
                tag.putDouble("ReturnZ", returnPos.z);
                tag.putFloat("ReturnYaw", returnYaw);
            }
            return tag;
        }

        public static Plot load(CompoundTag tag) {
            Plot plot = new Plot(tag.getInt("Index"));
            plot.built = tag.getBoolean("Built");
            plot.nextBuildingId = Math.max(1, tag.getInt("NextBuilding"));
            plot.islandRadius = tag.getInt("Island");
            net.minecraft.nbt.ListTag list = tag.getList("Buildings", net.minecraft.nbt.Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                Building b = Building.load(list.getCompound(i));
                if (b != null) plot.buildings.put(b.id, b);
            }
            plot.storage = DomainStorage.load(tag.getCompound("Storage"));
            for (String s : tag.getString("Researched").split(",")) if (!s.isEmpty()) plot.researched.add(s);
            plot.quickHands = tag.getBoolean("QuickHands");
            plot.thrift = tag.getBoolean("Thrift");
            for (Building b : plot.buildings.values()) b.quickHands = plot.quickHands;
            net.minecraft.nbt.ListTag tx = tag.getList("Transmitters", net.minecraft.nbt.Tag.TAG_COMPOUND);
            for (int i = 0; i < tx.size(); i++) {
                CompoundTag t = tx.getCompound(i);
                plot.transmitters.add(net.minecraft.core.GlobalPos.of(
                        ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(t.getString("Dim"))), BlockPos.of(t.getLong("Pos"))));
            }
            if (tag.contains("ReturnLevel")) {
                plot.returnLevel = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(tag.getString("ReturnLevel")));
                plot.returnPos = new Vec3(tag.getDouble("ReturnX"), tag.getDouble("ReturnY"), tag.getDouble("ReturnZ"));
                plot.returnYaw = tag.getFloat("ReturnYaw");
            }
            return plot;
        }
    }

    private final Map<UUID, Plot> plots = new LinkedHashMap<>();
    /** Участок 0 у начала координат не выдаётся. */
    private int nextIndex = 1;

    public static DomainManager get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(new Factory<>(DomainManager::new, DomainManager::load), FILE_NAME);
    }

    @Nullable
    public static ServerLevel domainLevel(MinecraftServer server) {
        return server.getLevel(ModDimensions.DOMAIN_LEVEL);
    }

    public static boolean isDomainLevel(Level level) {
        return level.dimension() == ModDimensions.DOMAIN_LEVEL;
    }

    /** Участок игрока; при первом обращении закрепляется следующий свободный. */
    public Plot plotFor(UUID player) {
        Plot plot = plots.get(player);
        if (plot == null) {
            plot = new Plot(nextIndex++);
            plot.owner = player;
            plots.put(player, plot);
            setDirty();
        }
        return plot;
    }

    public java.util.Collection<Plot> plots() {
        return plots.values();
    }

    @Nullable
    public Plot existing(UUID player) {
        return plots.get(player);
    }

    /** Чей участок под этой точкой измерения владений (ближайший центр), или null. */
    @Nullable
    public Plot plotAt(Vec3 pos) {
        int index = (int) Math.round(pos.x / MoonDarkConfig.DOMAIN_PLOT_SPACING.get());
        for (Plot plot : plots.values()) {
            if (plot.index == index) return plot;
        }
        return null;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("NextIndex", nextIndex);
        CompoundTag list = new CompoundTag();
        plots.forEach((uuid, plot) -> list.put(uuid.toString(), plot.save()));
        tag.put("Plots", list);
        return tag;
    }

    private static DomainManager load(CompoundTag tag, HolderLookup.Provider registries) {
        DomainManager manager = new DomainManager();
        manager.nextIndex = Math.max(1, tag.getInt("NextIndex"));
        CompoundTag list = tag.getCompound("Plots");
        for (String key : list.getAllKeys()) {
            Plot plot = Plot.load(list.getCompound(key));
            plot.owner = UUID.fromString(key);
            manager.plots.put(plot.owner, plot);
        }
        return manager;
    }
}
