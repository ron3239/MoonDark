package com.moonDark.entity.projectile;

import com.moonDark.entity.ShadowEntity;
import com.moonDark.entity.shadowType.ShadowMageEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Fireball;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class MageFireball extends Fireball {

    private double damage = 8.0;
    private ShadowMageEntity mageOwner = null;  // ⬅️ ДОБАВЛЕНО

    public MageFireball(EntityType<? extends Fireball> type, Level level) {
        super(type, level);
    }

    public MageFireball(Level level, LivingEntity shooter, LivingEntity target, double damage) {
        super(EntityType.FIREBALL, level);
        this.damage = damage;
        this.setOwner(shooter);

        // ⬇️ СОХРАНЯЕМ ССЫЛКУ НА МАГА
        if (shooter instanceof ShadowMageEntity mage) {
            this.mageOwner = mage;
        }

        // Вычисляем направление к цели
        Vec3 toTarget = target.position().subtract(shooter.position());
        Vec3 velocity = toTarget.normalize().scale(1.5);

        this.setPos(shooter.getX(), shooter.getY() + 1.5, shooter.getZ());
        this.setDeltaMovement(velocity);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        Entity owner = this.getOwner();

        // ===== ЗАЩИТА ОТ УРОНА ПО СВОИМ =====
        if (owner != null && target == owner) {
            this.discard();
            return;
        }

        if (owner instanceof ShadowEntity && target instanceof ShadowEntity) {
            this.discard();
            return;
        }

        // ===== НАНЕСЕНИЕ УРОНА =====
        if (owner != null && target instanceof LivingEntity livingTarget) {
            // Наносим урон
            livingTarget.hurt(
                    this.damageSources().indirectMagic(this, owner),
                    (float) damage
            );

            if (this.mageOwner != null && !level().isClientSide) {
                boolean wasKill = !livingTarget.isAlive();
                boolean isBoss = this.mageOwner.isBossEntity(livingTarget);

                // ⬇️ Просто вызываем метод владельца
                this.mageOwner.addXPToRecord((int) damage, wasKill, isBoss);

            }

            // Поджигаем цель
            livingTarget.setRemainingFireTicks(60);  // 3 секунды

            // Эффект взрыва
            this.level().explode(
                    this,
                    this.getX(), this.getY(), this.getZ(),
                    1.0f,
                    false,
                    Level.ExplosionInteraction.NONE
            );
        }

        this.discard();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        // Небольшой взрыв при попадании в блок
        this.level().explode(
                this,
                this.getX(), this.getY(), this.getZ(),
                1.0f,
                false,
                Level.ExplosionInteraction.NONE
        );
        this.discard();
    }
}