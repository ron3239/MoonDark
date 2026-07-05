//package com.moonDark.entity.ShadowDomainEntity;
//
//import net.minecraft.nbt.CompoundTag;
//import net.minecraft.network.syncher.SynchedEntityData;
//import net.minecraft.world.entity.Entity;
//import net.minecraft.world.entity.EntityType;
//import net.minecraft.world.level.Level;
//
//public class ShadowDomainEntity extends Entity {
//
//    public ShadowDomainEntity(EntityType<?> entityType, Level level) {
//        super(entityType, level);
//        this.noPhysics = true; // Сквозь неё можно ходить
//    }
//
//
//    @Override
//    protected void defineSynchedData(SynchedEntityData.Builder builder) {
//        // Можно добавить параметры (например, радиус)
//    }
//
//    @Override
//    protected void readAdditionalSaveData(CompoundTag tag) {}
//
//    @Override
//    protected void addAdditionalSaveData(CompoundTag tag) {}
//
//    @Override
//    public void tick() {
//        super.tick();
//        // Удаляем через 10 секунд (200 тиков)
//        if (!this.level().isClientSide && this.tickCount > 200) {
//            this.discard();
//        }
//    }
//
//
//}