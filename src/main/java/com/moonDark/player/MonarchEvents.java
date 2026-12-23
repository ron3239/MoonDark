package com.moonDark.player;

import com.moonDark.entity.ShadowEntity;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.utils.StatsCalculator;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.List;

@EventBusSubscriber
public class MonarchEvents {

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        refreshAllWarriors(event.getEntity());
    }

    @SubscribeEvent
    public static void onMobKilled(LivingDeathEvent event) {
        LivingEntity target = event.getEntity();
        Entity killer = event.getSource().getEntity();

        if (killer instanceof ShadowEntity shadow && shadow.getOwnerUUID() != null) {
            Player owner = shadow.level().getPlayerByUUID(shadow.getOwnerUUID());
            if (owner != null) {
                int xp = (int) Math.round(MonarchLeveling.mobXp(target)
                        * com.moonDark.config.MoonDarkConfig.XP_WARRIOR_SHARE.get());
                giveMonarchXP(owner, xp);
            }
        }

        if (killer instanceof Player player) {
            giveMonarchXP(player, MonarchLeveling.mobXp(target));
        }
    }

    public static void giveMonarchXP(Player player, int xpGain) {
        // Опыт получает только игрок с классом: без класса прокачки нет
        if (!PlayerClasses.hasClass(player) || xpGain <= 0) return;
        xpGain = (int) Math.round(xpGain * MonarchManager.get(player).getXpMultiplier()); // «Жатва»
        int before = MonarchManager.get(player).getLevel();
        boolean leveledUp = MonarchManager.addXp(player, xpGain);
        // Вехи — каждый десятый уровень, а не каждый
        if (MonarchManager.get(player).getLevel() / 10 > before / 10) com.moonDark.effects.MoonEffects.milestone(player);

        MonarchStats monarch = MonarchManager.get(player);

        int xpToNext = monarch.getXpForNextLevel();
        if (monarch.promotionReady()) {
            player.displayClientMessage(Component.translatable("message.moon_dark.promotion.need_seal"), true);
        } else if (xpToNext > 0) {
            player.displayClientMessage(
                    Component.literal("§7+§f" + xpGain + " §7XP §8(§f" +
                            monarch.getXp() + "§7/§f" + (monarch.getXp() + xpToNext) + "§8)"),
                    true
            );
        }

        if (leveledUp) {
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

    private static void refreshAllWarriors(Player player) {
        AABB area = player.getBoundingBox().inflate(100);
        List<ShadowEntity> warriors = player.level().getEntitiesOfClass(ShadowEntity.class, area);

        for (ShadowEntity warrior : warriors) {
            if (warrior.getOwnerUUID() != null && warrior.getOwnerUUID().equals(player.getUUID())) {
                StatsCalculator.applyStats(warrior);
            }
        }
    }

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
