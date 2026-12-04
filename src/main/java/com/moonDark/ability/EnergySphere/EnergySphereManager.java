package com.moonDark.ability.EnergySphere;

import com.moonDark.MoonDark;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.entity.projectile.EnergySphereProjectile;
import com.moonDark.entity.shadowType.ShadowMageEntity;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.chat.Component;

import java.util.*;

//TODO Проблема спавно и разделение в коллекции и не в коллекции магов
//Доделать
public class EnergySphereManager {
    private static EnergySphereManager instance;
    private final Map<Player, SphereData> activeSpheres = new HashMap<>();

    public static EnergySphereManager getInstance() {
        if (instance == null) {
            instance = new EnergySphereManager();
        }
        return instance;
    }

    public boolean isSphereActive(Player player) {
        return activeSpheres.containsKey(player);
    }

    public boolean startSphere(Player player) {
        if (isSphereActive(player)) {
            fireSphere(player);
            return true;
        }

        // Ранг IV: групповые ульты открываются с уровня unlocks.ultimates (20)
        int need = com.moonDark.config.MoonDarkConfig.UNLOCK_ULTIMATES_LEVEL.get();
        if (!com.moonDark.playerclass.PlayerClasses.isMonarch(player)
                || com.moonDark.player.MonarchManager.get(player).getLevel() < need) {
            player.displayClientMessage(Component.translatable("message.moon_dark.unlock.ultimates", need), true);
            return false;
        }

        ShadowArmy army = ArmyManager.getArmy(player);

        List<ShadowMageEntity> magesOnField = new ArrayList<>();
        for (net.minecraft.world.entity.Mob entity : army.getEliteWarriors()) {
            if (entity instanceof ShadowMageEntity && entity.isAlive()) {
                magesOnField.add((ShadowMageEntity) entity);
            }
        }

        MoonDark.LOGGER.debug("=== START SPHERE ===");
        MoonDark.LOGGER.debug("Магов на поле: " + magesOnField.size());

        if (magesOnField.size() < 3) {
            player.sendSystemMessage(
                    Component.literal("§cНужно минимум 3 призванных мага! Найдено: " + magesOnField.size())
            );
            return false;
        }

        int count = Math.min(magesOnField.size(), 8);
        List<ShadowMageEntity> mages = new ArrayList<>(magesOnField.subList(0, count));

        double px = player.getX();
        double py = player.getY();
        double pz = player.getZ();
        double radius = 3.0;

        for (int i = 0; i < count; i++) {
            ShadowMageEntity mage = mages.get(i);

            double angle = (2 * Math.PI / count) * i;
            Vec3 pos = new Vec3(
                    px + radius * Math.cos(angle),
                    py,
                    pz + radius * Math.sin(angle)
            );

            MoonDark.LOGGER.debug("  [" + i + "] Телепорт: " + mage.getName().getString() + " → " + pos);

            mage.setNoAi(true);
            mage.teleportTo(pos.x, pos.y, pos.z);

            double dx = player.getX() - pos.x;
            double dz = player.getZ() - pos.z;
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));

            mage.setYRot(yaw);
            mage.yRotO = yaw;
            mage.yBodyRot = yaw;
            mage.yHeadRot = yaw;

            mage.setNoActionTime(12);
            mage.setInvisible(false);
            mage.setIsCharging(true);
            mage.triggerAnimation("big_attack");
        }

        SphereData data = new SphereData();
        data.player = player;
        data.mages = mages;
        data.phase = 0;
        data.timer = 0;
        data.maxTimer = 40;
        data.spherePosition = player.getEyePosition().add(0, 4, 0);

// ===== СОЗДАЁМ СНАРЯД (MageFireball) =====
        //TODO расчет монарх и уровень магов
        // Создаём fireball в позиции над головой
        Snowball snowball = new Snowball(player.getCommandSenderWorld(), player);
        snowball.setPos(data.spherePosition.x, data.spherePosition.y, data.spherePosition.z);
        snowball.setDeltaMovement(0, 0, 0);  // Стоит на месте
        snowball.setNoGravity(true);

// Добавляем в мир
        player.getCommandSenderWorld().addFreshEntity(snowball);

// Сохраняем снаряд в данных
        data.snowball = snowball;

        activeSpheres.put(player, data);
        player.sendSystemMessage(
                Component.literal("§b✦ " + count + " магов собрано в круг!")
        );

        return true;
    }

    public void fireSphere(Player player) {
        SphereData data = activeSpheres.get(player);
        if (data == null || data.phase < 2) {
            player.sendSystemMessage(
                    Component.literal("§cСфера ещё не заряжена! Подождите...")
            );
            return;
        }

        // ===== ЗАПУСКАЕМ СНЕЖОК =====
        if (data.snowball != null) {
            Vec3 lookVec = player.getLookAngle();
            data.snowball.setDeltaMovement(lookVec.scale(2.0));
            data.snowball.setNoGravity(false);
        }

        // Очищаем магов
        for (ShadowMageEntity mage : data.mages) {
            mage.setIsCharging(false);
            mage.setNoAi(false);
        }

        activeSpheres.remove(player);
        player.sendSystemMessage(
                Component.literal("§a✦ Сфера выпущена!")
        );
    }

    public void resetSphere(Player player) {
        SphereData data = activeSpheres.remove(player);
        if (data != null) {
            for (ShadowMageEntity mage : data.mages) {
                mage.setIsCharging(false);
                mage.setNoAi(false);
            }
            // Удаляем снежок
            if (data.snowball != null) {
                data.snowball.discard();
            }
        }
        player.sendSystemMessage(
                Component.literal("§c✦ Сфера сброшена!")
        );
    }

    // Вызывается каждый тик из CommonEvents
    public void tick(Player player) {
        SphereData data = activeSpheres.get(player);
        if (data == null) return;

        data.timer++;

        // Фаза 0: анимация big_attack играет (2 секунды)
        if (data.phase == 0 && data.timer >= data.maxTimer) {
            data.phase = 1;
            data.timer = 0;

            // Здесь спавним партиклы от магов к сфере
            spawnParticles(data);

            player.sendSystemMessage(
                    Component.literal("§e✦ Энергия собирается в сферу...")
            );
        }

        // Фаза 1: партиклы летят (1 секунда)
        //!TEST заменить 15=180
        if (data.phase == 1 && data.timer >= 60) {
            data.phase = 2;
            data.isReady = true;

            player.sendSystemMessage(
                    Component.literal("§a✦ Сфера заряжена! Нажмите K снова!")
            );
        }

        // Продолжаем спавнить партиклы во время фазы 1
        if (data.phase == 1) {
            spawnParticles(data);
        }
    }

    private void spawnParticles(SphereData data) {
        if (data.player == null) return;

        Level level = data.player.level();

        // Частицы ТОЛЬКО на сервере!
        if (!(level instanceof ServerLevel serverLevel)) return;

        // От каждого мага к сфере
        for (ShadowMageEntity mage : data.mages) {
            Vec3 from = mage.position().add(0, 1.5, 0);
            Vec3 to = data.spherePosition;

            // Направление от мага к сфере
            Vec3 direction = to.subtract(from).normalize();
            double distance = from.distanceTo(to);

            // ===== 1. ОСНОВНАЯ СТРУЯ =====
            int particlesAlongLine = 15;
            for (int i = 0; i < particlesAlongLine; i++) {
                double progress = (double) i / particlesAlongLine;
                double offset = data.timer * 0.08;
                double posProgress = (progress + offset) % 1.0;

                double x = from.x + direction.x * distance * posProgress;
                double y = from.y + direction.y * distance * posProgress;
                double z = from.z + direction.z * distance * posProgress;

                // Выбор частиц в зависимости от фазы
                if (data.phase == 2) {
                    // Заряжена — золотые искры + свечение
                    serverLevel.sendParticles(
                            ParticleTypes.END_ROD,
                            x, y, z,
                            1,
                            0.02, 0.02, 0.02,
                            0
                    );
                    serverLevel.sendParticles(
                            ParticleTypes.GLOW,
                            x, y, z,
                            1,
                            0.01, 0.01, 0.01,
                            0
                    );
                } else {
                    // Сбор — электричество
                    serverLevel.sendParticles(
                            ParticleTypes.ELECTRIC_SPARK,
                            x, y, z,
                            1,
                            0.02, 0.02, 0.02,
                            0
                    );
                }
            }

            // ===== 2. ВТОРИЧНЫЕ ЛИНИИ (для толщины) =====
            for (int j = 0; j < 4; j++) {
                double angleOffset = j * Math.PI / 2;
                double radius = 0.15;

                for (int i = 0; i < 10; i++) {
                    double progress = (double) i / 10;
                    double offset = data.timer * 0.08 + j * 0.2;
                    double posProgress = (progress + offset) % 1.0;

                    double x = from.x + direction.x * distance * posProgress;
                    double y = from.y + direction.y * distance * posProgress;
                    double z = from.z + direction.z * distance * posProgress;

                    // Смещение по кругу (спираль)
                    double spiralAngle = angleOffset + data.timer * 0.03 + i * 0.5;
                    x += radius * Math.cos(spiralAngle);
                    z += radius * Math.sin(spiralAngle);

                    serverLevel.sendParticles(
                            ParticleTypes.END_ROD,
                            x, y, z,
                            1,
                            0, 0, 0,
                            0
                    );
                }
            }

        }
    }


    public static class SphereData {
        public Player player;
        public List<ShadowMageEntity> mages = new ArrayList<>();
        public EnergySphereProjectile projectile;  // Снаряд над головой (для будущего)
        public Snowball snowball;  // Временный снежок для теста
        public int phase = 0;
        public int timer = 0;
        public int maxTimer = 40;
        public Vec3 spherePosition;
        public boolean isReady = false;
    }
}