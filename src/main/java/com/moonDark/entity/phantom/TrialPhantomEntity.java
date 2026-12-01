package com.moonDark.entity.phantom;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Фантом испытаний Чистилища: тень погони («Тень») или эхо игрока («Эхо»).
 * <p>
 * Не думает и не ищет путь — сервер каждый тик ставит его в точку записи
 * ({@link #follow(Vec3, float)}). Неуязвим, не толкается, не сохраняется в мир:
 * при перезапуске испытание создаёт фантомов заново.
 */
public class TrialPhantomEntity extends Mob {

    public TrialPhantomEntity(EntityType<? extends Mob> type, Level level) {
        super(type, level);
        this.setNoAi(true);
        this.setNoGravity(true);
        this.setInvulnerable(true);
        this.setSilent(true);
        this.noPhysics = true;
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes();
    }

    /** Поставить фантома в точку записи. */
    public void follow(Vec3 pos, float yaw) {
        this.moveTo(pos.x, pos.y, pos.z, yaw, 0);
        this.setYHeadRot(yaw);
        this.setYBodyRot(yaw);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurt(source, amount);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }
}
