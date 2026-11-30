package com.moonDark.attachment;

import net.minecraft.nbt.CompoundTag;

public class DreamData {

    private int dayCount;
    private long lastDayTime = -1;
    private boolean dreamTriggered;
    private boolean dreamCompleted;
    /** Пыль Малхора использована: следующий сон откроет Чистилище. */
    private boolean dustActive;

    public int getDayCount() { return dayCount; }
    public void setDayCount(int count) { this.dayCount = count; }

    public long getLastDayTime() { return lastDayTime; }
    public void setLastDayTime(long time) { this.lastDayTime = time; }

    public boolean isDreamTriggered() { return dreamTriggered; }
    public void setDreamTriggered(boolean triggered) { this.dreamTriggered = triggered; }

    public boolean isDreamCompleted() { return dreamCompleted; }
    public void setDreamCompleted(boolean completed) { this.dreamCompleted = completed; }

    public boolean isDustActive() { return dustActive; }
    public void setDustActive(boolean dustActive) { this.dustActive = dustActive; }

    /** Наступил ли день сна (личный счётчик дней не меньше {@code dreamDay}). */
    public boolean isDreamDayReached(int dreamDay) {
        return dayCount >= dreamDay;
    }

    /** Можно ли войти в Чистилище этой ночью: день наступил, пыль использована, данж не пройден. */
    public boolean isDreamReady(int dreamDay) {
        return isDreamDayReached(dreamDay) && dustActive && !dreamTriggered && !dreamCompleted;
    }

    /**
     * Провал испытания (погасли все факелы): дни откатываются назад, пыль сгорает,
     * повторный вход снова открыт.
     */
    public void failAndRollback(int rollbackDays) {
        this.dayCount = Math.max(0, dayCount - rollbackDays);
        this.dreamTriggered = false;
        this.dustActive = false;
    }

    public void reset() {
        this.dayCount = 0;
        this.lastDayTime = -1;
        this.dreamTriggered = false;
        this.dustActive = false;
    }

    public CompoundTag serialize() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("DayCount", dayCount);
        tag.putLong("LastDayTime", lastDayTime);
        tag.putBoolean("DreamTriggered", dreamTriggered);
        tag.putBoolean("DreamCompleted", dreamCompleted);
        tag.putBoolean("DustActive", dustActive);
        return tag;
    }

    public static DreamData deserialize(CompoundTag tag) {
        DreamData data = new DreamData();
        data.dayCount = tag.getInt("DayCount");
        data.lastDayTime = tag.contains("LastDayTime") ? tag.getLong("LastDayTime") : -1;
        data.dreamTriggered = tag.getBoolean("DreamTriggered");
        data.dreamCompleted = tag.getBoolean("DreamCompleted");
        data.dustActive = tag.getBoolean("DustActive");
        return data;
    }
}
