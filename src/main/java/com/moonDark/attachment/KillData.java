package com.moonDark.attachment;

import net.minecraft.nbt.CompoundTag;

public class KillData {

    private int shadowKills;
    private int totalKills;

    public int getShadowKills() { return shadowKills; }
    public void setShadowKills(int kills) { this.shadowKills = kills; }

    public int getTotalKills() { return totalKills; }
    public void setTotalKills(int kills) { this.totalKills = kills; }

    public void addShadowKill() {
        this.shadowKills++;
        this.totalKills++;
    }

    public void addTotalKill() {
        this.totalKills++;
    }

    public void reset() {
        this.shadowKills = 0;
        this.totalKills = 0;
    }

    public CompoundTag serialize() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("ShadowKills", shadowKills);
        tag.putInt("TotalKills", totalKills);
        return tag;
    }

    public static KillData deserialize(CompoundTag tag) {
        KillData data = new KillData();
        data.shadowKills = tag.getInt("ShadowKills");
        data.totalKills = tag.getInt("TotalKills");
        return data;
    }
}
