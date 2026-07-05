package com.moonDark.entity.shadowRift;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;

public class ShadowRiftEntity extends Entity {

    // Для анимации
    private float particleAngle = 0;
    private float pulseScale = 0;
    private boolean pulseGrowing = true;

    public ShadowRiftEntity(EntityType<? extends Entity> entityType, Level level) {
        super(entityType, level);
        this.noPhysics = true;
        this.noCulling = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {

    }

    @Override
    public void tick() {
        super.tick();

        // Обновляем анимацию
        updateAnimation();

        // Спавним эффекты на СЕРВЕРЕ (чтобы все игроки видели)
        if (!this.level().isClientSide()) {
            spawnRiftParticles();
        }
    }

    private void updateAnimation() {
        particleAngle += 0.03f;

        if (pulseGrowing) {
            pulseScale += 0.02f;
            if (pulseScale >= 1.0f) pulseGrowing = false;
        } else {
            pulseScale -= 0.02f;
            if (pulseScale <= 0.3f) pulseGrowing = true;
        }
    }

    private void spawnRiftParticles() {
        if (!(level() instanceof ServerLevel serverLevel)) return;

        // ===== 1. Вращающееся кольцо частиц =====
        for (int i = 0; i < 12; i++) {
            double angle = particleAngle + (i * Math.PI * 2 / 12);
            double radius = 1.2 + Math.sin(particleAngle * 2) * 0.2;
            double x = this.getX() + Math.cos(angle) * radius;
            double z = this.getZ() + Math.sin(angle) * radius;
            double y = this.getY() + 0.2 + Math.sin(angle * 2) * 0.1;

            serverLevel.sendParticles(
                    ParticleTypes.SOUL_FIRE_FLAME,
                    x, y, z, 1,
                    0, 0.02, 0, 0
            );

            serverLevel.sendParticles(
                    ParticleTypes.PORTAL,
                    x, y - 0.1, z, 1,
                    0, 0.01, 0, 0
            );
        }

        // ===== 2. Внутренний вихрь =====
        for (int i = 0; i < 8; i++) {
            double angle = -particleAngle * 1.5 + (i * Math.PI * 2 / 8);
            double radius = 0.8 + pulseScale * 0.3;
            double x = this.getX() + Math.cos(angle) * radius;
            double z = this.getZ() + Math.sin(angle) * radius;
            double y = this.getY() + 0.5 + Math.sin(particleAngle * 3) * 0.2;

            serverLevel.sendParticles(
                    ParticleTypes.REVERSE_PORTAL,
                    x, y, z, 1,
                    0, 0.03, 0, 0
            );
        }

        // ===== 3. Центральный столб =====
        for (int i = 0; i < 6; i++) {
            double y = this.getY() + i * 0.3;
            double offset = Math.sin(particleAngle * 4 + i) * 0.2;

            serverLevel.sendParticles(
                    ParticleTypes.DRAGON_BREATH,
                    this.getX() + offset, y, this.getZ() + offset, 1,
                    0, 0.05, 0, 0
            );
        }

        // ===== 4. Глаз разлома (центр) =====
        double centerY = this.getY() + 0.5 + pulseScale * 0.2;

        serverLevel.sendParticles(
                ParticleTypes.SOUL_FIRE_FLAME,
                this.getX(), centerY, this.getZ(), 1,
                0, 0.08, 0, 0
        );

        // ===== 5. Электрические разряды =====
        if (this.random.nextFloat() < 0.3f) {
            for (int i = 0; i < 3; i++) {
                double angle = Math.random() * Math.PI * 2;
                double x = this.getX() + Math.cos(angle) * 1.0;
                double z = this.getZ() + Math.sin(angle) * 1.0;

                serverLevel.sendParticles(
                        ParticleTypes.ELECTRIC_SPARK,
                        x, this.getY() + 0.5, z, 1,
                        (Math.random() - 0.5) * 0.2,
                        Math.random() * 0.1,
                        (Math.random() - 0.5) * 0.2, 0
                );
            }
        }

        // ===== 6. Теневые щупальца =====
        for (int i = 0; i < 4; i++) {
            double angle = particleAngle * 0.5 + (i * Math.PI * 2 / 4);
            double x = this.getX() + Math.cos(angle) * 1.3;
            double z = this.getZ() + Math.sin(angle) * 1.3;

            serverLevel.sendParticles(
                    ParticleTypes.SCULK_SOUL,
                    x, this.getY() - 0.2, z, 1,
                    0, -0.02, 0, 0
            );
        }

        // ===== 7. Хаотичные искры =====
        for (int i = 0; i < 8; i++) {
            double x = this.getX() + (this.random.nextDouble() - 0.5) * 2.5;
            double z = this.getZ() + (this.random.nextDouble() - 0.5) * 2.5;
            double y = this.getY() + this.random.nextDouble() * 1.5;

            serverLevel.sendParticles(
                    ParticleTypes.WITCH,
                    x, y, z, 1,
                    (this.random.nextDouble() - 0.5) * 0.05,
                    this.random.nextDouble() * 0.02,
                    (this.random.nextDouble() - 0.5) * 0.05, 0
            );
        }

        // ===== 8. Фиолетовый туман =====
        for (int i = 0; i < 4; i++) {
            double x = this.getX() + (this.random.nextDouble() - 0.5) * 2.0;
            double z = this.getZ() + (this.random.nextDouble() - 0.5) * 2.0;

            serverLevel.sendParticles(
                    ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    x, this.getY() - 0.2, z, 1,
                    0, 0.01, 0, 0
            );
        }

        // ===== 9. Инфернальные искры =====
        if (this.random.nextFloat() < 0.2f) {
            for (int i = 0; i < 5; i++) {
                double angle = Math.random() * Math.PI * 2;
                double x = this.getX() + Math.cos(angle) * 1.5;
                double z = this.getZ() + Math.sin(angle) * 1.5;

                serverLevel.sendParticles(
                        ParticleTypes.FLAME,
                        x, this.getY() + 0.8, z, 1,
                        0, 0.1, 0, 0
                );
            }
        }
    }



    @Override
    protected void readAdditionalSaveData(CompoundTag compoundTag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag compoundTag) {}

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }


}