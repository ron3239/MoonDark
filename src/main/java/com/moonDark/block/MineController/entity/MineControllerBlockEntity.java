package com.moonDark.block.MineController.entity;

import com.moonDark.MoonDark;
import com.moonDark.block.MineController.manager.*;
import com.moonDark.block.ModBlockEntities;
import com.moonDark.network.SyncBlockStatePacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.instance.SingletonAnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.RenderUtil;

public class MineControllerBlockEntity extends BlockEntity implements GeoBlockEntity {

    private final AnimatableInstanceCache cache = new SingletonAnimatableInstanceCache(this);

    private final MineControllerState state = new MineControllerState();

    private final AnimationManager animationManager;
    private final RaidManager raidManager;
    private final FarmingManager farmingManager;
    private final BossBarManager bossBarManager;

    public MineControllerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MINE_CONTROLLER.get(), pos, state);

        this.animationManager = new AnimationManager(this);
        this.raidManager = new RaidManager(this);
        this.farmingManager = new FarmingManager(this);
        this.bossBarManager = new BossBarManager(this);
    }

    // ==================== ТИК ====================

    public void tick(Level level, BlockPos pos, BlockState state) {
        if (level.isClientSide) return;

        // ===== ВСЕГДА СИНХРОНИЗИРУЕМ СОСТОЯНИЕ =====
        syncStateFromManagers();

        raidManager.tick(level);
        farmingManager.tick(level);
    }

    public void clientTick() {
        if (level != null && level.isClientSide) {
            BlockState state = level.getBlockState(worldPosition);
            boolean blockIsActive = state.getValue(com.moonDark.block.MineController.MineControllerBlock.ACTIVE);
            if (blockIsActive != this.state.isActive()) {
                this.state.setActive(blockIsActive);
                if (this.state.isActive() && !animationManager.isActive()) {
                    animationManager.startAnimation();
                }
            }
        }
    }

    private void syncStateFromManagers() {
        state.setRaidActive(raidManager.isActive());
        state.setCurrentWave(raidManager.getCurrentWave());
        state.setMobsAlive(raidManager.getMobsAlive());
        state.setWaveCooldown(raidManager.getWaveCooldown());
        state.setRaidId(raidManager.getRaidId());
        state.setWaveSpawning(raidManager.isWaveSpawning());

        state.setFarming(farmingManager.isFarming());
        state.setFarmProgress(farmingManager.getProgress());
        state.setFarmTime(farmingManager.getTime());
        state.setWorkersCount(farmingManager.getWorkersCount());
    }

    // ==================== МЕТОДЫ ДЛЯ БЛОКА ====================

    public void activate() {
        if (state.isRaidActive()) return;

        if (raidManager.isWavesComplete()) {
            startAnimation();
        } else {
            raidManager.startRaid();
            syncToClient();
        }
    }

    public void startAnimation() {
        if (state.isActive()) {
            return;
        }

        state.setActive(true);
        animationManager.startAnimation();
        setChanged();
        syncToClient();
    }

    public void onMobKilled(Monster mob) {
        if (!state.isRaidActive()) {
            return;
        }
        raidManager.onMobKilled(mob);
        syncToClient();
    }

    // ==================== ДЛЯ БОСС-БАРА ====================

    public void addPlayerToBossBar(ServerPlayer player) {
        bossBarManager.addPlayer(player);
    }

    public void removePlayerFromBossBar(ServerPlayer player) {
        bossBarManager.removePlayer(player);
    }

    // ==================== ГЕТТЕРЫ ДЛЯ БЛОКА ====================

    public boolean isActive() { return state.isActive(); }
    public boolean isRaidActive() { return state.isRaidActive(); }
    public int getCurrentWave() { return state.getCurrentWave(); }
    public int getTotalWaves() { return RaidManager.TOTAL_WAVES; }
    public int getMobsAlive() { return state.getMobsAlive(); }
    public int getRaidId() {
        // ===== ВОЗВРАЩАЕМ ИЗ МЕНЕДЖЕРА, А НЕ ИЗ STATE =====
        return raidManager.getRaidId();
    }

    public boolean isWavesComplete() {
        return state.getCurrentWave() >= RaidManager.TOTAL_WAVES && !state.isRaidActive();
    }

    public MineControllerState getState() { return state; }
    public RaidManager getRaidManager() { return raidManager; }
    public FarmingManager getFarmingManager() { return farmingManager; }
    public AnimationManager getAnimationManager() { return animationManager; }
    public BossBarManager getBossBarManager() { return bossBarManager; }


    public void setActive(boolean active) {
        this.state.setActive(active);
        if (active && !animationManager.isActive()) {
            animationManager.startAnimation();
        }
    }

    public void setRaidActive(boolean raidActive) {
        this.raidManager.setActive(raidActive);
    }

    public void setCurrentWave(int wave) {
        this.raidManager.setCurrentWave(wave);
    }

    public void setMobsAlive(int count) {
        this.raidManager.setMobsAlive(count);
    }

    // ==================== ФАРМ ====================

    public void startFarming() {
        if (!state.isActive()) return;
        if (state.isRaidActive()) return;
        if (state.isFarming()) return;

        farmingManager.startFarming();
        syncToClient();
    }

    public boolean addWorker(String warriorId) {
        if (farmingManager.addWorker(warriorId)) {
            syncToClient();
            return true;
        }
        return false;
    }

    public boolean removeWorker(String warriorId) {
        if (farmingManager.removeWorker(warriorId)) {
            syncToClient();
            return true;
        }
        return false;
    }

    public MineData getMineData() {
        MoonDark.LOGGER.debug("🔥 getMineData() вызван! isFarming=" + farmingManager.isFarming() +
                ", state.isFarming=" + state.isFarming());

        MineData data = new MineData();
        data.setWave(state.getCurrentWave());
        data.setCleared(state.isWavesComplete());

        data.setWorkersCount(farmingManager.getWorkersCount());
        data.setFarming(farmingManager.isFarming());
        data.setFarmProgress(farmingManager.getProgress());
        data.setFarmTime(farmingManager.getTime());

        return data;
    }


    // ==================== СИНХРОНИЗАЦИЯ ====================

    public void syncToClient() {
        if (level != null && !level.isClientSide) {
            syncStateFromManagers();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
            setChanged();
        }
    }
    public void syncStateFromPacket(SyncBlockStatePacket packet) {
        packet.applyTo(this);
        if (state.isActive() && !animationManager.isActive()) {
            animationManager.startAnimation();
        }
    }

    // ==================== NBT ====================

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        tag.put("State", state.save(provider));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);

        if (tag.contains("State")) {
            state.load(tag.getCompound("State"), provider);
        }

        raidManager.loadFromState(state);
        farmingManager.loadFromState(state);

        if (state.isActive() && !animationManager.isActive()) {
            animationManager.startAnimation();
        }
    }

    // ==================== GECKOLIB ====================

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public double getTick(Object blockEntity) {
        return RenderUtil.getCurrentTick();
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        animationManager.registerControllers(controllers);
    }

    // ==================== ПАКЕТЫ ====================

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        CompoundTag tag = super.getUpdateTag(provider);
        saveAdditional(tag, provider);
        return tag;
    }
}