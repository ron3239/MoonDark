package com.moonDark.block.MineController;

import com.moonDark.block.ModBlockEntities;
import com.moonDark.utils.XPCalculator;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.WitherSkeleton;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Stray;
import net.minecraft.world.entity.monster.Vindicator;
import net.minecraft.world.entity.monster.Evoker;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.instance.SingletonAnimatableInstanceCache;
import software.bernie.geckolib.animation.*;
import software.bernie.geckolib.util.RenderUtil;

import java.util.ArrayList;
import java.util.List;

import static com.moonDark.player.MonarchManager.addXp;

public class MineControllerBlockEntity extends BlockEntity implements GeoBlockEntity {

    private final AnimatableInstanceCache cache = new SingletonAnimatableInstanceCache(this);

    // ==================== НАСТРОЙКИ РЕЙДА ====================
    // Изменяйте эти значения для настройки сложности

    /** Количество волн в рейде */
    private static final int TOTAL_WAVES = 10;

    /** Задержка между волнами в тиках (20 тиков = 1 секунда) */
    private static final int COOLDOWN_TICKS = 30;

    /** Радиус поиска мобов и спавна */
    private static final int RAID_RADIUS = 30;

    /** Базовое количество мобов в первой волне */
    private static final int BASE_MOBS = 3;

    /** Дополнительные мобы за каждую волну */
    private static final int MOBS_PER_WAVE = 2;

    /** Бонус мобов на последней волне */
    private static final int BOSS_WAVE_BONUS = 5;

    /** Усиление здоровья мобов за волну (0.15 = 15%) */
    private static final float HEALTH_BOOST_PER_WAVE = 0.15f;

    /** Усиление брони мобов за волну (начинается с середины) */
    private static final float ARMOR_BOOST_PER_WAVE = 0.5f;

    // ==========================================================

    // ===== СОСТОЯНИЯ БЛОКА =====
    private boolean isActive = false;
    private boolean hasPlayedRising = false;

    // ===== СОСТОЯНИЕ РЕЙДА =====
    private boolean isRaidActive = false;
    private int currentWave = 0;
    private int mobsAlive = 0;
    private int waveCooldown = 0;
    private int raidId = 0;
    private boolean isWaveSpawning = false;

    // ===== БОСС-БАР =====
    private ServerBossEvent raidBossBar;

    // ===== ТИПЫ МОБОВ =====
    private List<EntityType<? extends Monster>> mobTypes = new ArrayList<>();

    // ===== АНИМАЦИИ =====
    private static final RawAnimation IDLE_ANIM = RawAnimation.begin().then("idle", Animation.LoopType.LOOP);
    private static final RawAnimation RISING_ANIM = RawAnimation.begin().then("rising", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation FLOATING_ANIM = RawAnimation.begin().then("floating", Animation.LoopType.LOOP);

    public MineControllerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MINE_CONTROLLER.get(), pos, state);
        initMobTypes();
        initBossBar();
    }

    // ==================== ИНИЦИАЛИЗАЦИЯ ====================

    private void initMobTypes() {
        mobTypes.add(EntityType.ZOMBIE);
        mobTypes.add(EntityType.SKELETON);
        mobTypes.add(EntityType.SPIDER);
        mobTypes.add(EntityType.CREEPER);
        mobTypes.add(EntityType.ENDERMAN);
        mobTypes.add(EntityType.WITHER_SKELETON);
        mobTypes.add(EntityType.HUSK);
        mobTypes.add(EntityType.STRAY);
        mobTypes.add(EntityType.VINDICATOR);
        mobTypes.add(EntityType.EVOKER);
    }

    private void initBossBar() {
        this.raidBossBar = new ServerBossEvent(
                Component.literal("§c[0/" + TOTAL_WAVES + "]"),
                BossEvent.BossBarColor.RED,
                BossEvent.BossBarOverlay.PROGRESS
        );
        this.raidBossBar.setVisible(false);
        this.raidBossBar.setDarkenScreen(true);
        this.raidBossBar.setCreateWorldFog(true);
    }

    // ==================== АКТИВАЦИЯ ====================

    public void activate() {
        if (isRaidActive) return;

        if (currentWave >= TOTAL_WAVES && !isRaidActive) {
            startAnimation();
        } else {
            startRaid();
        }
    }

    public void startAnimation() {
        this.isActive = true;
        this.hasPlayedRising = false;
        this.setChanged();

        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            sendRaidMessage("§5§l🌀 Контроллер шахты активирован! 🌀", false);
        }
    }

    // ==================== ЗАПУСК РЕЙДА ====================

    private void startRaid() {
        if (isRaidActive || currentWave >= TOTAL_WAVES) return;

        this.raidId++;
        this.isRaidActive = true;
        this.currentWave = 0;
        this.mobsAlive = 0;
        this.waveCooldown = 0;
        this.isWaveSpawning = false;
        this.setChanged();

        raidBossBar.setVisible(true);
        raidBossBar.setProgress(0.0f);
        updateBossBar();

        sendRaidMessage("§c⚔️ Рейд начался! §7Всего §6" + TOTAL_WAVES + " §7волн!", true);

        spawnWave();
    }

    // ==================== СПАВН ВОЛН ====================

    private void spawnWave() {
        if (!isRaidActive) return;
        if (currentWave >= TOTAL_WAVES) {
            checkRaidComplete();
            return;
        }

        this.isWaveSpawning = true;
        currentWave++;

        int mobsToSpawn = BASE_MOBS + currentWave * MOBS_PER_WAVE;
        if (currentWave == TOTAL_WAVES) {
            mobsToSpawn += BOSS_WAVE_BONUS;
        }

        int spawned = 0;
        for (int i = 0; i < mobsToSpawn; i++) {
            if (spawnMob()) {
                spawned++;
            }
        }

        mobsAlive = spawned;
        this.isWaveSpawning = false;
        this.setChanged();

        updateBossBar();

        sendRaidMessage("§c⚔️ Волна §6" + currentWave + "§c/§6" + TOTAL_WAVES +
                " §cначалась! §7(§f" + spawned + "§7 мобов)", false);

        if (mobsAlive == 0) {
            waveCooldown = 10;
        }
    }

    // ==================== СПАВН МОБА ====================

    private boolean spawnMob() {
        if (level == null || level.isClientSide) return false;

        EntityType<? extends Monster> type = getMobForWave(currentWave);
        Monster mob = type.create(level);
        if (mob == null) return false;

        // Добавляем ID рейда
        String raidTag = "raid_" + this.raidId;
        mob.addTag(raidTag);
        mob.getPersistentData().putInt("RaidId", this.raidId);
        mob.getPersistentData().putLong("RaidPos", this.worldPosition.asLong());
        mob.getPersistentData().putString("RaidTag", raidTag);

        // ===== СПЕЦИАЛЬНЫЕ НАСТРОЙКИ ДЛЯ МОБОВ =====
        configureMob(mob);

        // Позиция вокруг контроллера
        double angle = level.random.nextDouble() * 2 * Math.PI;
        double distance = 5 + level.random.nextDouble() * 6;
        double x = worldPosition.getX() + 0.5 + distance * Math.cos(angle);
        double z = worldPosition.getZ() + 0.5 + distance * Math.sin(angle);
        double y = worldPosition.getY() + 1;

        mob.setPos(x, y, z);
        mob.setPersistenceRequired();

        // Усиление
        float difficulty = 1 + currentWave * HEALTH_BOOST_PER_WAVE;
        mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH)
                .setBaseValue(mob.getMaxHealth() * difficulty);
        mob.setHealth(mob.getMaxHealth());

        if (currentWave > TOTAL_WAVES / 2) {
            mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR)
                    .setBaseValue(currentWave * ARMOR_BOOST_PER_WAVE);
        }

        // Эффекты на поздних волнах
        if (currentWave > TOTAL_WAVES * 0.7) {
            mob.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.DAMAGE_BOOST,
                    999999, currentWave / 3
            ));
        }

        level.addFreshEntity(mob);
        return true;
    }

    // ==================== НАСТРОЙКА КОНКРЕТНЫХ МОБОВ ====================

    private void configureMob(Monster mob) {
        // Зомби — защита от солнца
        if (mob instanceof Zombie zombie) {
            zombie.setBaby(false);
            zombie.setNoActionTime(0);
        }

        // Скелеты — лук
        if (mob instanceof Skeleton skeleton) {
            skeleton.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOW));
        }

        // Пауки — агрессивные (у них и так есть AI)
        if (mob instanceof Spider spider) {
            // Пауки уже агрессивны по умолчанию
        }

        // Иллиджеры — уже агрессивны
        if (mob instanceof Vindicator || mob instanceof Evoker) {
            // Уже агрессивны
        }
    }

    // ==================== ПОДСЧЁТ МОБОВ ====================

    private int countAliveMobs() {
        if (level == null) return 0;

        AABB area = new AABB(worldPosition).inflate(RAID_RADIUS);
        List<Monster> monsters = level.getEntitiesOfClass(Monster.class, area);

        int count = 0;
        for (Monster mob : monsters) {
            if (!mob.isAlive() || mob.isRemoved()) continue;

            CompoundTag data = mob.getPersistentData();
            if (data.contains("RaidId") && data.getInt("RaidId") == this.raidId) {
                count++;
            }
        }
        return count;
    }

    // ==================== ОБРАБОТКА УБИЙСТВА ====================

    public void onMobKilled(Monster mob) {
        if (!isRaidActive) return;

        CompoundTag data = mob.getPersistentData();
        if (!data.contains("RaidId") || data.getInt("RaidId") != this.raidId) return;

        mobsAlive = Math.max(0, mobsAlive - 1);

        updateBossBar();
        setChanged();

        checkRaidComplete();
    }

    // ==================== ПРОВЕРКА ЗАВЕРШЕНИЯ ====================

    private void checkRaidComplete() {
        mobsAlive = countAliveMobs();

        if (mobsAlive > 0) return;

        if (currentWave >= TOTAL_WAVES) {
            finishRaid(true);
            Player player = Minecraft.getInstance().player;
            int xpReward = XPCalculator.calculateRaidXp(
                    player,                       // игрок
                    currentWave,                  // текущая волна
                    TOTAL_WAVES,                  // всего волн
                    BASE_MOBS,                    // базовые мобы
                    MOBS_PER_WAVE,                // мобов за волну
                    BOSS_WAVE_BONUS,              // бонус босс-волны
                    true                          // победа
            );
            addXp(player,xpReward);


            return;
        }

        if (isWaveSpawning) return;

        if (waveCooldown <= 0) {
            waveCooldown = COOLDOWN_TICKS;
        }
    }

    // ==================== ЗАВЕРШЕНИЕ РЕЙДА ====================

    private void finishRaid(boolean victory) {
        if (!isRaidActive) return;

        isRaidActive = false;
        raidBossBar.setVisible(false);
        this.setChanged();

        if (victory) {
            sendRaidMessage("§aРейд завершён! Все " + TOTAL_WAVES + " волн зачищены!", true);
            sendRaidMessage("§5§l🌀 Нажмите на контроллер для активации!", false);
        } else {
            sendRaidMessage("§cРейд провален! Попробуйте снова.", true);
            currentWave = 0;
            mobsAlive = 0;
        }

        isWaveSpawning = false;
        waveCooldown = 0;
    }

    // ==================== ТИК ====================

    public void tick(Level level, BlockPos pos, BlockState state) {
        if (level.isClientSide) return;

        if (!isRaidActive) return;

        mobsAlive = countAliveMobs();

        if (mobsAlive > 0) {
            updateBossBar();
            return;
        }

        if (waveCooldown > 0) {
            waveCooldown--;
            return;
        }

        if (currentWave >= TOTAL_WAVES) {
            finishRaid(true);
            return;
        }

        if (!isWaveSpawning) {
            spawnWave();
        }

        updateBossBar();
    }

    // ==================== БОСС-БАР ====================

    private void updateBossBar() {
        if (raidBossBar == null) return;

        float progress = (float) currentWave / TOTAL_WAVES;
        raidBossBar.setProgress(Math.min(progress, 1.0f));

        String status = isRaidActive ? "§c⚔️" : "§a✅";
        raidBossBar.setName(Component.literal(
                status + " Рейд Контроллера §7[§6" + currentWave + "§7/§6" + TOTAL_WAVES +
                        "§7] §fмобов: §c" + mobsAlive
        ));
    }

    // ==================== ИГРОКИ В БОСС-БАР ====================

    public void addPlayerToBossBar(ServerPlayer player) {
        if (raidBossBar != null) {
            raidBossBar.addPlayer(player);
        }
    }

    public void removePlayerFromBossBar(ServerPlayer player) {
        if (raidBossBar != null) {
            raidBossBar.removePlayer(player);
        }
    }

    // ==================== ОТПРАВКА СООБЩЕНИЙ ====================

    private void sendRaidMessage(String message, boolean broadcast) {
        if (level == null) return;

        if (broadcast) {
            level.players().forEach(player ->
                    player.sendSystemMessage(Component.literal(message))
            );
        } else {
            level.players().forEach(player -> {
                double dist = player.distanceToSqr(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ());
                if (dist <= RAID_RADIUS * RAID_RADIUS) {
                    player.sendSystemMessage(Component.literal(message));
                }
            });
        }
    }

    // ==================== ВЫБОР МОБА ПО ВОЛНЕ ====================

    private EntityType<? extends Monster> getMobForWave(int wave) {
        if (wave == TOTAL_WAVES) {
            List<EntityType<? extends Monster>> eliteMobs = new ArrayList<>();
            eliteMobs.add(EntityType.EVOKER);
            eliteMobs.add(EntityType.VINDICATOR);
            eliteMobs.add(EntityType.WITHER_SKELETON);
            return eliteMobs.get(level.random.nextInt(eliteMobs.size()));
        }

        if (wave > TOTAL_WAVES * 0.7) {
            return mobTypes.get(level.random.nextInt(mobTypes.size()));
        } else if (wave > TOTAL_WAVES * 0.4) {
            List<EntityType<? extends Monster>> normalMobs = new ArrayList<>(mobTypes);
            normalMobs.remove(EntityType.EVOKER);
            normalMobs.remove(EntityType.VINDICATOR);
            return normalMobs.get(level.random.nextInt(normalMobs.size()));
        } else {
            List<EntityType<? extends Monster>> weakMobs = new ArrayList<>();
            weakMobs.add(EntityType.ZOMBIE);
            weakMobs.add(EntityType.SKELETON);
            weakMobs.add(EntityType.SPIDER);
            return weakMobs.get(level.random.nextInt(weakMobs.size()));
        }
    }

    // ==================== СБРОС РЕЙДА ====================

    public void resetRaid() {
        if (isRaidActive && level != null) {
            AABB area = new AABB(worldPosition).inflate(RAID_RADIUS);
            List<Monster> monsters = level.getEntitiesOfClass(Monster.class, area);
            for (Monster mob : monsters) {
                CompoundTag data = mob.getPersistentData();
                if (data.contains("RaidId") && data.getInt("RaidId") == this.raidId) {
                    mob.discard();
                }
            }
        }

        this.isRaidActive = false;
        this.currentWave = 0;
        this.mobsAlive = 0;
        this.isWaveSpawning = false;
        this.waveCooldown = 0;
        this.raidBossBar.setVisible(false);
        this.setChanged();
    }

    // ==================== ГЕТТЕРЫ ====================

    public boolean isRaidActive() { return isRaidActive; }
    public int getCurrentWave() { return currentWave; }
    public int getTotalWaves() { return TOTAL_WAVES; }
    public int getMobsAlive() { return mobsAlive; }
    public boolean isWavesComplete() { return currentWave >= TOTAL_WAVES && !isRaidActive; }
    public boolean isActive() { return isActive; }
    public int getRaidId() { return raidId; }

    // ==================== АНИМАЦИИ ====================

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        AnimationController<MineControllerBlockEntity> controller = new AnimationController<>(
                this, "controller", 0, this::animationPredicate
        );
        controllers.add(controller);
    }

    private PlayState animationPredicate(AnimationState<MineControllerBlockEntity> event) {
        AnimationController<?> controller = event.getController();

        if (isActive) {
            if (!hasPlayedRising) {
                controller.setAnimation(RISING_ANIM);
                if (controller.getAnimationState() == AnimationController.State.STOPPED) {
                    hasPlayedRising = true;
                    controller.setAnimation(FLOATING_ANIM);
                }
            } else {
                controller.setAnimation(FLOATING_ANIM);
            }
        } else {
            controller.setAnimation(IDLE_ANIM);
        }
        return PlayState.CONTINUE;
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

    // ==================== ТИКЕР КЛИЕНТА ====================

    public void clientTick() {
        if (level != null && level.isClientSide) {
            BlockState state = level.getBlockState(worldPosition);
            boolean blockIsActive = state.getValue(MineControllerBlock.ACTIVE);
            if (blockIsActive != this.isActive) {
                this.isActive = blockIsActive;
                if (this.isActive) {
                    this.hasPlayedRising = false;
                }
            }
        }
    }

    // ==================== СОХРАНЕНИЕ ====================

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        tag.putBoolean("IsActive", isActive);
        tag.putBoolean("HasPlayedRising", hasPlayedRising);
        tag.putBoolean("IsRaidActive", isRaidActive);
        tag.putInt("CurrentWave", currentWave);
        tag.putInt("MobsAlive", mobsAlive);
        tag.putInt("WaveCooldown", waveCooldown);
        tag.putInt("RaidId", raidId);
        tag.putBoolean("IsWaveSpawning", isWaveSpawning);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        this.isActive = tag.getBoolean("IsActive");
        this.hasPlayedRising = tag.getBoolean("HasPlayedRising");
        this.isRaidActive = tag.getBoolean("IsRaidActive");
        this.currentWave = tag.getInt("CurrentWave");
        this.mobsAlive = tag.getInt("MobsAlive");
        this.waveCooldown = tag.getInt("WaveCooldown");
        this.raidId = tag.getInt("RaidId");
        this.isWaveSpawning = tag.getBoolean("IsWaveSpawning");

        if (isRaidActive) {
            initBossBar();
            raidBossBar.setVisible(true);
            updateBossBar();
        }
    }
}