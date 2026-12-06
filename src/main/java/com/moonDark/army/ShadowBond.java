package com.moonDark.army;

import com.moonDark.entity.ShadowRole;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Связь взломанного моба с Монархом (attachment {@code moon_dark:shadow_bond}).
 * <p>
 * Взломанный моб остаётся своим типом — с родной моделью, анимациями и атаками
 * (геймкарта, раздел 7: «возрождается настоящий моб»), а эта запись делает его воином:
 * чей он, из коллекции ли, какой у него класс и приказ.
 * Пустая связь ({@link #owner} = null) — обычный моб.
 */
public final class ShadowBond {

    @Nullable
    UUID owner;
    /** Запись коллекции или null — временный воин. */
    @Nullable
    String recordId;
    ShadowRole role = ShadowRole.SWORDSMAN;
    /**
     * Здоровье и урон моба до усиления (-1 — ещё не усилен). Нужны, чтобы бонусы Монарха и класса
     * считались от исходного моба, а не накладывались повторно — при повторном применении
     * и при сохранении воина в коллекцию.
     */
    double baseHealth = -1;
    double baseDamage = -1;

    // Не сохраняются: после загрузки — следовать
    ArmyOrder order = ArmyOrder.FOLLOW;
    @Nullable
    BlockPos holdPos;

    public ShadowBond() {
    }

    public boolean isBound() {
        return owner != null;
    }

    @Nullable
    public UUID owner() {
        return owner;
    }

    @Nullable
    public String recordId() {
        return recordId;
    }

    public ShadowRole role() {
        return role;
    }

    public double baseHealth() {
        return baseHealth;
    }

    public double baseDamage() {
        return baseDamage;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (baseHealth >= 0) tag.putDouble("BaseHealth", baseHealth);
        if (baseDamage >= 0) tag.putDouble("BaseDamage", baseDamage);
        if (owner != null) tag.putUUID("Owner", owner);
        if (recordId != null) tag.putString("RecordId", recordId);
        tag.putString("Role", role.id());
        return tag;
    }

    public static ShadowBond load(CompoundTag tag) {
        ShadowBond bond = new ShadowBond();
        if (tag.hasUUID("Owner")) bond.owner = tag.getUUID("Owner");
        if (tag.contains("RecordId")) bond.recordId = tag.getString("RecordId");
        bond.role = ShadowRole.byId(tag.getString("Role"));
        if (tag.contains("BaseHealth")) bond.baseHealth = tag.getDouble("BaseHealth");
        if (tag.contains("BaseDamage")) bond.baseDamage = tag.getDouble("BaseDamage");
        return bond;
    }
}
