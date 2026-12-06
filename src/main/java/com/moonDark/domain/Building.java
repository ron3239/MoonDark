package com.moonDark.domain;

import com.moonDark.entity.ShadowRole;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

/**
 * Здание на участке. Координаты — центр здания относительно центра участка (центра Замка).
 * Уровень 0 — первая стройка ещё идёт. Пока идёт стройка ({@link #targetLevel} &gt; 0),
 * здание работает на прежнем уровне, а блоки следующего уровня встают по мере работы.
 */
public final class Building {

    /** Рабочий: запись воина коллекции и его класс (класс нужен, когда владельца нет в сети). */
    public record Worker(String recordId, ShadowRole role) {
        /** Сколько работы в секунду: ремесленник втрое быстрее обычного воина (правки 7). TODO(balance) */
        public double speed() {
            return role == ShadowRole.CRAFTSMAN ? 2.5 : 1.0;
        }
    }

    public final int id;
    public final BuildingType type;
    public int level;
    public final int x;
    public final int z;
    public final int rotation;
    /** Уровень, который строится; 0 — стройки нет. */
    public int targetLevel;
    /** Сделано работы (секунды обычного воина). */
    public double progress;
    public final List<Worker> workers = new ArrayList<>();
    /** Накопленная доля единицы продукции (Шахта, Трансмутатор, Казарма). */
    public double buffer;
    /** Трансмутатор: что делает (id предмета) и сколько материи потратил за текущие сутки. */
    public String transmuteTarget = "";
    public long day;
    public long dayUsed;

    public Building(int id, BuildingType type, int x, int z, int rotation) {
        this.id = id;
        this.type = type;
        this.x = x;
        this.z = z;
        this.rotation = rotation & 3;
    }

    public boolean constructing() {
        return targetLevel > 0;
    }

    /** Уровень, на котором здание сейчас работает (0 — ещё не достроено). */
    public int workingLevel() {
        return level;
    }

    /** Мировая точка центра здания на полу. */
    public BlockPos origin(BlockPos plotCenter) {
        return plotCenter.offset(x, 0, z);
    }

    public int halfWidth() {
        return type.width(rotation) / 2;
    }

    public int halfDepth() {
        return type.depth(rotation) / 2;
    }

    /** Пересекаются ли прямоугольники с зазором {@code gap}. */
    public boolean overlaps(int ox, int oz, int halfW, int halfD, int gap) {
        return Math.abs(ox - x) <= halfW + halfWidth() + gap && Math.abs(oz - z) <= halfD + halfDepth() + gap;
    }

    public boolean contains(int rx, int rz) {
        return Math.abs(rx - x) <= halfWidth() && Math.abs(rz - z) <= halfDepth();
    }

    public double workSpeed() {
        double s = 0;
        for (Worker w : workers) s += w.speed();
        return s;
    }

    public boolean hasRole(ShadowRole role) {
        for (Worker w : workers) {
            if (w.role() == role) return true;
        }
        return false;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Id", id);
        tag.putString("Type", type.id());
        tag.putInt("Level", level);
        tag.putInt("X", x);
        tag.putInt("Z", z);
        tag.putInt("Rot", rotation);
        tag.putInt("Target", targetLevel);
        tag.putDouble("Progress", progress);
        tag.putDouble("Buffer", buffer);
        tag.putString("Transmute", transmuteTarget);
        tag.putLong("Day", day);
        tag.putLong("DayUsed", dayUsed);
        ListTag list = new ListTag();
        for (Worker w : workers) {
            CompoundTag wt = new CompoundTag();
            wt.putString("Record", w.recordId());
            wt.putString("Role", w.role().id());
            list.add(wt);
        }
        tag.put("Workers", list);
        return tag;
    }

    public static Building load(CompoundTag tag) {
        BuildingType type = BuildingType.byId(tag.getString("Type"));
        if (type == null) return null;
        Building b = new Building(tag.getInt("Id"), type, tag.getInt("X"), tag.getInt("Z"), tag.getInt("Rot"));
        b.level = tag.getInt("Level");
        b.targetLevel = tag.getInt("Target");
        b.progress = tag.getDouble("Progress");
        b.buffer = tag.getDouble("Buffer");
        b.transmuteTarget = tag.getString("Transmute");
        b.day = tag.getLong("Day");
        b.dayUsed = tag.getLong("DayUsed");
        ListTag list = tag.getList("Workers", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag wt = list.getCompound(i);
            b.workers.add(new Worker(wt.getString("Record"), ShadowRole.byId(wt.getString("Role"))));
        }
        return b;
    }
}
