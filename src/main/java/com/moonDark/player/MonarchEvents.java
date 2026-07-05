package com.moonDark.player;

import com.moonDark.entity.ShadowEntity;
import com.moonDark.utils.StatsCalculator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

@Mod.EventBusSubscriber
public class MonarchEvents {

    /**
     * Прикрепляем Capability (можно удалить, если не используется)
     */
    @SubscribeEvent
    public static void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        // Можно удалить этот метод, если Capability больше не нужна
        // Или оставить для совместимости
    }

    /**
     * Копируем данные при смерти игрока (для respawn)
     */
    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.isWasDeath()) {
            CompoundTag oldData = event.getOriginal().getPersistentData().getCompound("MonarchStats");
            event.getEntity().getPersistentData().put("MonarchStats", oldData.copy());

            // Обновляем воинов
            refreshAllWarriors(event.getEntity());
        }
    }

    /**
     * Очищаем кэш при выходе
     */
    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        MonarchManager.remove(event.getEntity());
    }

    /**
     * ПОЛУЧЕНИЕ XP ЗА УБИЙСТВО
     */
    @SubscribeEvent
    public static void onMobKilled(LivingDeathEvent event) {
        LivingEntity target = event.getEntity();
        Entity killer = event.getSource().getEntity();

        // Если убийца - теневой воин
        if (killer instanceof ShadowEntity shadow) {
            Player owner = shadow.level().getPlayerByUUID(shadow.getOwnerUUID());
            if (owner != null) {
                giveMonarchXP(owner, target);
            }
        }

        // Если игрок сам убил моба
        if (killer instanceof Player player) {
            giveMonarchXP(player, target);
        }
    }

    /**
     * Выдать XP игроку
     */
    private static void giveMonarchXP(Player player, LivingEntity target) {
        int xpGain = calculateMonarchXP(target);
        boolean leveledUp = MonarchManager.addXp(player, xpGain);

        MonarchStats monarch = MonarchManager.get(player);

        // Показываем XP в action bar
        int xpToNext = monarch.getXpForNextLevel();
        if (xpToNext > 0) {
            player.displayClientMessage(
                    Component.literal("§7+§f" + xpGain + " §7XP §8(§f" +
                            monarch.getXp() + "§7/§f" + (monarch.getXp() + xpToNext) + "§8)"),
                    true
            );
        }

        if (leveledUp) {
            // Обновляем всех воинов
            refreshAllWarriors(player);

            player.displayClientMessage(
                    Component.literal(
                            "§5§l╔══════════════════════════════════╗\n" +
                                    "§5§l║     §d§lУРОВЕНЬ МОНАРХА ПОВЫШЕН!    §5§l║\n" +
                                    "§5§l╠══════════════════════════════════╣\n" +
                                    "§5§l║  §7Теперь ты: §f" + monarch.getLevelName() + " §5§l           ║\n" +
                                    "§5§l║  §7Уровень: §f" + monarch.getLevel() + " §5§l                    ║\n" +
                                    "§5§l║  §7Лимит армии: §f" + monarch.getArmyLimit() + " §5§l               ║\n" +
                                    "§5§l║  §7Бонус урона: §a+" + (int)(monarch.getDamageBonus() * 100) + "% §5§l           ║\n" +
                                    "§5§l║  §7Бонус здоровья: §a+" + (int)(monarch.getHealthBonus() * 100) + "% §5§l         ║\n" +
                                    "§5§l╚══════════════════════════════════╝"
                    ),
                    false
            );

            spawnLevelUpEffect(player);
        }
    }

    /**
     * Обновить всех воинов игрока
     */
    private static void refreshAllWarriors(Player player) {
        AABB area = player.getBoundingBox().inflate(100);
        List<ShadowEntity> warriors = player.level().getEntitiesOfClass(ShadowEntity.class, area);

        for (ShadowEntity warrior : warriors) {
            if (warrior.getOwnerUUID() != null && warrior.getOwnerUUID().equals(player.getUUID())) {
                StatsCalculator.applyStats(warrior);
            }
        }
    }

    /**
     * Расчёт XP за убийство
     */
    private static int calculateMonarchXP(LivingEntity target) {
        float health = target.getMaxHealth();
        String name = target.getType().toString().toLowerCase();

        if (name.contains("ender_dragon")) return 500;
        if (name.contains("wither")) return 400;
        if (name.contains("warden")) return 300;
        if (name.contains("elder_guardian")) return 150;

        if (health >= 100) return 50;
        if (health >= 50) return 25;
        if (health >= 30) return 15;
        if (health >= 20) return 10;
        if (health >= 10) return 5;
        return 3;
    }

    /**
     * Эффект повышения уровня
     */
    private static void spawnLevelUpEffect(Player player) {
        if (player.level().isClientSide) return;

        for (int i = 0; i < 50; i++) {
            double angle = Math.random() * Math.PI * 2;
            double radius = 2.0;
            double x = player.getX() + Math.cos(angle) * radius;
            double z = player.getZ() + Math.sin(angle) * radius;
            double y = player.getY() + 0.5 + Math.random() * 2;

            player.level().addParticle(
                    net.minecraft.core.particles.ParticleTypes.DRAGON_BREATH,
                    x, y, z,
                    (Math.random() - 0.5) * 0.5,
                    Math.random() * 0.3,
                    (Math.random() - 0.5) * 0.5
            );
        }

        player.playSound(
                net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP,
                1.0f,
                1.0f
        );
    }
}