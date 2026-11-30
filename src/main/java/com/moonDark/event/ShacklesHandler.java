package com.moonDark.event;

import com.moonDark.MoonDark;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.item.Items;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@EventBusSubscriber(modid = MoonDark.MOD_ID)
public class ShacklesHandler {

    private static final Map<UUID, Long> cooldowns = new HashMap<>();
    private static final int COOLDOWN_TICKS = 5 * 20;

    @SubscribeEvent
    public static void onPlayerHurt(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;

        if (!PlayerClasses.isMonarch(player)) return;
        if (!hasShacklesInCurios(player)) return;

        UUID uuid = player.getUUID();
        long currentTime = System.currentTimeMillis();
        if (cooldowns.containsKey(uuid)) {
            long lastUse = cooldowns.get(uuid);
            if (currentTime - lastUse < COOLDOWN_TICKS * 50) {
                return;
            }
        }

        ShadowArmy army = ArmyManager.getArmy(player);
        List<ShadowEntity> warriors = army.getAllActiveWarriors();

        if (warriors.isEmpty()) return;

        ShadowEntity targetWarrior = getNearestWarrior(player, warriors);
        if (targetWarrior == null || !targetWarrior.isAlive()) return;

        MonarchStats stats = MonarchManager.get(player);
        int level = stats.getLevel();

        double redirectPercent = getRedirectPercent(level);
        float maxRedirectDamage = getMaxRedirectDamage(level);

        float originalDamage = event.getAmount();
        float redirectDamage = (float) (originalDamage * redirectPercent);
        redirectDamage = Math.min(redirectDamage, maxRedirectDamage);

        if (redirectDamage <= 0) return;

        targetWarrior.hurt(targetWarrior.damageSources().magic(), redirectDamage);
        event.setAmount(originalDamage - redirectDamage);

        spawnRedirectParticles(player, targetWarrior);
        player.playSound(net.minecraft.sounds.SoundEvents.CHAIN_STEP, 1.0f, 0.5f);

        cooldowns.put(uuid, currentTime);
    }

    private static boolean hasShacklesInCurios(Player player) {
        return CuriosApi.getCuriosInventory(player).map(handler -> {
            return handler.isEquipped(Items.SHACKLES_OF_HUMILITY.asItem());
        }).orElse(false);
    }

    private static ShadowEntity getNearestWarrior(Player player, List<ShadowEntity> warriors) {
        ShadowEntity nearest = null;
        double nearestDist = Double.MAX_VALUE;

        for (ShadowEntity warrior : warriors) {
            if (!warrior.isAlive()) continue;
            double dist = warrior.distanceTo(player);
            if (dist < nearestDist) {
                nearestDist = dist;
                nearest = warrior;
            }
        }
        return nearest;
    }

    private static double getRedirectPercent(int level) {
        if (level >= 100) return 0.9;
        if (level >= 80) return 0.8;
        if (level >= 60) return 0.7;
        if (level >= 40) return 0.6;
        if (level >= 20) return 0.5;
        if (level >= 10) return 0.4;
        return 0.3;
    }

    private static float getMaxRedirectDamage(int level) {
        if (level >= 100) return 75;
        if (level >= 80) return 60;
        if (level >= 60) return 50;
        if (level >= 40) return 40;
        if (level >= 20) return 30;
        if (level >= 10) return 20;
        return 10;
    }

    private static void spawnRedirectParticles(Player player, ShadowEntity warrior) {
        if (!(player.level() instanceof ServerLevel serverLevel)) return;

        for (int i = 0; i < 20; i++) {
            double progress = (double) i / 20;
            double x = player.getX() + (warrior.getX() - player.getX()) * progress;
            double y = player.getY() + 1.5 + (warrior.getY() - player.getY()) * progress;
            double z = player.getZ() + (warrior.getZ() - player.getZ()) * progress;

            serverLevel.sendParticles(
                    ParticleTypes.ENCHANT,
                    x, y, z,
                    1,
                    0, 0, 0,
                    0
            );
        }

        for (int i = 0; i < 10; i++) {
            double angle = Math.random() * 2 * Math.PI;
            double radius = 0.5 + Math.random() * 0.5;
            serverLevel.sendParticles(
                    ParticleTypes.GLOW,
                    player.getX() + Math.cos(angle) * radius,
                    player.getY() + 1.5 + Math.random() * 0.5,
                    player.getZ() + Math.sin(angle) * radius,
                    1,
                    0, 0, 0,
                    0
            );
        }
    }
}