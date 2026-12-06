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
        boolean built;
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

        /** Центр участка (центр Замка) на уровне ног. */
        public BlockPos center() {
            return new BlockPos(index * MoonDarkConfig.DOMAIN_PLOT_SPACING.get(), FLOOR_Y, 0);
        }

        /** Где появляется Монарх: перед воротами Замка, лицом к нему. */
        public Vec3 arrival() {
            BlockPos c = center();
            return new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + DomainBuilder.CASTLE_HALF + 5.5);
        }

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putInt("Index", index);
            tag.putBoolean("Built", built);
            if (returnLevel != null) {
                tag.putString("ReturnLevel", returnLevel.location().toString());
                tag.putDouble("ReturnX", returnPos.x);
                tag.putDouble("ReturnY", returnPos.y);
                tag.putDouble("ReturnZ", returnPos.z);
                tag.putFloat("ReturnYaw", returnYaw);
            }
            return tag;
        }

        static Plot load(CompoundTag tag) {
            Plot plot = new Plot(tag.getInt("Index"));
            plot.built = tag.getBoolean("Built");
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
            plots.put(player, plot);
            setDirty();
        }
        return plot;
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
        for (String key : list.getAllKeys()) manager.plots.put(UUID.fromString(key), Plot.load(list.getCompound(key)));
        return manager;
    }
}
