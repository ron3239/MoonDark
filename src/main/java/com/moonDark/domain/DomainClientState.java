package com.moonDark.domain;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.Nullable;

/**
 * Копия участка на клиенте (из {@link com.moonDark.network.ClientboundDomainStatePacket}).
 * Без клиентских классов: её читают и общие расчёты эффектов зданий на стороне клиента (окно коллекции).
 */
public final class DomainClientState {

    @Nullable
    private static DomainManager.Plot plot;
    private static BlockPos center = BlockPos.ZERO;
    private static boolean rts;
    /** Растёт при каждом обновлении: окна узнают, что данные сменились. */
    private static int version;

    private DomainClientState() {
    }

    public static void accept(CompoundTag tag) {
        version++;
        if (!tag.contains("Index")) {
            plot = null;
            rts = false;
            return;
        }
        plot = DomainManager.Plot.load(tag);
        center = BlockPos.of(tag.getLong("Center"));
        plot.clientCenter = center;
        rts = tag.getBoolean("Rts");
    }

    @Nullable
    public static DomainManager.Plot plot() {
        return plot;
    }

    public static BlockPos center() {
        return center;
    }

    public static boolean rts() {
        return rts && plot != null;
    }

    public static int version() {
        return version;
    }

    public static void clear() {
        plot = null;
        rts = false;
        version++;
    }
}
