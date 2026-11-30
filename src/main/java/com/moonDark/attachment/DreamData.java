package com.moonDark.attachment;

import net.minecraft.nbt.CompoundTag;

public class DreamData {

    private int dayCount;
    private long lastDayTime = -1;
    private boolean dreamTriggered;
    private boolean dreamCompleted;

    public static final int DREAM_DAY = 40;

    public int getDayCount() { return dayCount; }
    public void setDayCount(int count) { this.dayCount = count; }

    public long getLastDayTime() { return lastDayTime; }
    public void setLastDayTime(long time) { this.lastDayTime = time; }

    public boolean isDreamTriggered() { return dreamTriggered; }
    public void setDreamTriggered(boolean triggered) { this.dreamTriggered = triggered; }

    public boolean isDreamCompleted() { return dreamCompleted; }
    public void setDreamCompleted(boolean completed) { this.dreamCompleted = completed; }

    public boolean isDreamReady() {
        return dayCount >= DREAM_DAY && !dreamTriggered && !dreamCompleted;
    }

    public void reset() {
        this.dayCount = 0;
        this.lastDayTime = -1;
        this.dreamTriggered = false;
    }

    public CompoundTag serialize() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("DayCount", dayCount);
        tag.putLong("LastDayTime", lastDayTime);
        tag.putBoolean("DreamTriggered", dreamTriggered);
        tag.putBoolean("DreamCompleted", dreamCompleted);
        return tag;
    }

    public static DreamData deserialize(CompoundTag tag) {
        DreamData data = new DreamData();
        data.dayCount = tag.getInt("DayCount");
        data.lastDayTime = tag.contains("LastDayTime") ? tag.getLong("LastDayTime") : -1;
        data.dreamTriggered = tag.getBoolean("DreamTriggered");
        data.dreamCompleted = tag.getBoolean("DreamCompleted");
        return data;
    }
}
