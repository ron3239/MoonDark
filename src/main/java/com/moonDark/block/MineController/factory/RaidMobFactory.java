package com.moonDark.block.MineController.factory;

import com.moonDark.MoonDark;
import com.moonDark.block.MineController.manager.RaidManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * Фабрика для создания мобов рейда
 */
public class RaidMobFactory {

    // ===== НАСТРОЙКИ =====
    public static final int BASE_MOBS = 3;
    public static final int MOBS_PER_WAVE = 2;
    public static final int BOSS_WAVE_BONUS = 5;
    private static final int RAID_RADIUS = 30;

    private final List<EntityType<? extends Monster>> mobTypes = new ArrayList<>();

    public RaidMobFactory() {
        initMobTypes();
    }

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

    // ==================== СПАВН ====================

    public boolean spawnMob(Level level, BlockPos center, int currentWave, int raidId) {
        if (level.isClientSide) return false;

        EntityType<? extends Monster> type = getMobForWave(level,currentWave);
        Monster mob = type.create(level);
        if (mob == null) return false;

        // Теги рейда
        String raidTag = "raid_" + raidId;
        mob.addTag(raidTag);
        mob.getPersistentData().putInt("RaidId", raidId);
        mob.getPersistentData().putLong("RaidPos", center.asLong());
        mob.getPersistentData().putString("RaidTag", raidTag);

        // Настройка моба
        configureMob(mob);

        // Позиция вокруг контроллера
        double angle = level.random.nextDouble() * 2 * Math.PI;
        double distance = 5 + level.random.nextDouble() * 6;
        double x = center.getX() + 0.5 + distance * Math.cos(angle);
        double z = center.getZ() + 0.5 + distance * Math.sin(angle);
        double y = center.getY() + 1;

        mob.setPos(x, y, z);
        mob.setPersistenceRequired();

        // Усиление
        applyDifficulty(mob, currentWave);

        level.addFreshEntity(mob);
        return true;
    }

    // ==================== НАСТРОЙКА МОБОВ ====================

    private void configureMob(Monster mob) {
        // Зомби
        if (mob instanceof net.minecraft.world.entity.monster.Zombie zombie) {
            zombie.setBaby(false);
            zombie.setNoActionTime(0);
        }

        // Скелеты
        if (mob instanceof net.minecraft.world.entity.monster.Skeleton skeleton) {
            skeleton.setItemInHand(
                    net.minecraft.world.InteractionHand.MAIN_HAND,
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOW)
            );
        }

        // Иллиджеры уже агрессивны
    }

    // ==================== УСИЛЕНИЕ ====================

    private void applyDifficulty(Monster mob, int currentWave) {
        // Здоровье
        float difficulty = 1 + currentWave * 0.15f;
        mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH)
                .setBaseValue(mob.getMaxHealth() * difficulty);
        mob.setHealth(mob.getMaxHealth());

        // Броня со второй половины
        if (currentWave > 2) {
            mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR)
                    .setBaseValue(currentWave * 0.5f);
        }

        // Бафф на поздних волнах
        if (currentWave > 4) {
            mob.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.DAMAGE_BOOST,
                    999999, currentWave / 3
            ));
        }
    }

    // ==================== ВЫБОР МОБА ====================

    private EntityType<? extends Monster> getMobForWave(Level level, int wave) {
        MoonDark.LOGGER.debug("===== GET MOB FOR WAVE =====");
        MoonDark.LOGGER.debug("wave: " + wave);
        MoonDark.LOGGER.debug("TOTAL_WAVES: " + RaidManager.TOTAL_WAVES);
        MoonDark.LOGGER.debug("mobTypes size: " + mobTypes.size());

        // ===== БОСС-ВОЛНА (последняя) =====
        if (wave == RaidManager.TOTAL_WAVES) {
            MoonDark.LOGGER.debug("BOSS WAVE!");
            List<EntityType<? extends Monster>> eliteMobs = new ArrayList<>();
            eliteMobs.add(EntityType.EVOKER);
            eliteMobs.add(EntityType.VINDICATOR);
            eliteMobs.add(EntityType.WITHER_SKELETON);
            EntityType<? extends Monster> result = eliteMobs.get(level.random.nextInt(eliteMobs.size()));
            MoonDark.LOGGER.debug("Selected boss: " + result.getDescriptionId());
            return result;
        }

        // ===== ПОЗДНИЕ ВОЛНЫ (>70%) =====
        if (wave > RaidManager.TOTAL_WAVES * 0.7) {
            MoonDark.LOGGER.debug("LATE WAVE (>70%)");
            EntityType<? extends Monster> result = mobTypes.get(level.random.nextInt(mobTypes.size()));
            MoonDark.LOGGER.debug("Selected: " + result.getDescriptionId());
            return result;
        }

        // ===== СРЕДНИЕ ВОЛНЫ (40-70%) =====
        if (wave > RaidManager.TOTAL_WAVES * 0.4) {
            MoonDark.LOGGER.debug("MID WAVE (40-70%)");
            List<EntityType<? extends Monster>> normalMobs = new ArrayList<>(mobTypes);
            normalMobs.remove(EntityType.EVOKER);
            normalMobs.remove(EntityType.VINDICATOR);
            EntityType<? extends Monster> result = normalMobs.get(level.random.nextInt(normalMobs.size()));
            MoonDark.LOGGER.debug("Selected: " + result.getDescriptionId());
            return result;
        }

        // ===== РАННИЕ ВОЛНЫ (0-40%) =====
        MoonDark.LOGGER.debug("EARLY WAVE (0-40%)");
        List<EntityType<? extends Monster>> weakMobs = new ArrayList<>();
        weakMobs.add(EntityType.ZOMBIE);
        weakMobs.add(EntityType.SKELETON);
        weakMobs.add(EntityType.SPIDER);
        EntityType<? extends Monster> result = weakMobs.get(level.random.nextInt(weakMobs.size()));
        MoonDark.LOGGER.debug("Selected: " + result.getDescriptionId());
        return result;
    }

    // ==================== ПОДСЧЕТ ====================

    public int countAliveMobs(Level level, BlockPos center, int raidId) {
        if (level == null) return 0;

        net.minecraft.world.phys.AABB area = new net.minecraft.world.phys.AABB(center).inflate(RAID_RADIUS);
        List<Monster> monsters = level.getEntitiesOfClass(Monster.class, area);

        int count = 0;
        for (Monster mob : monsters) {
            if (!mob.isAlive() || mob.isRemoved()) continue;

            net.minecraft.nbt.CompoundTag data = mob.getPersistentData();
            if (data.contains("RaidId") && data.getInt("RaidId") == raidId) {
                count++;
            }
        }
        return count;
    }

    // ==================== КОЛИЧЕСТВО МОБОВ ====================

    public int getMobsForWave(int wave) {
        int mobs = BASE_MOBS + wave * MOBS_PER_WAVE;
        if (wave == RaidManager.TOTAL_WAVES) { // Босс-волна
            mobs += BOSS_WAVE_BONUS;
        }
        MoonDark.LOGGER.debug("getMobsForWave: wave=" + wave + ", result=" + mobs);
        return mobs;
    }
}