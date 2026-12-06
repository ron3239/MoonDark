package com.moonDark.domain;

import com.moonDark.MoonDark;
import com.moonDark.config.MoonDarkConfig;
import com.moonDark.player.MonarchManager;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.rift.RiftManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Переход во владения и обратно (геймкарта, раздел 8): Монарх с {@code domain.unlockLevel} уровня
 * нажимает кнопку — затемнение — и оказывается на своём участке перед Замком. Повторное нажатие
 * во владениях возвращает туда, откуда он ушёл. Из разлома во владения не уйти (правила разлома).
 */
public final class Domain {

    private Domain() {
    }

    /** Кнопка «Владения»: войти или выйти. */
    public static boolean toggle(ServerPlayer player) {
        if (DomainManager.isDomainLevel(player.level())) {
            leave(player);
            return true;
        }
        return enter(player);
    }

    /** Почему нельзя войти, или null — можно. */
    public static Component denyReason(ServerPlayer player) {
        if (!PlayerClasses.isMonarch(player)) return Component.translatable("message.moon_dark.domain.only_monarch");
        int unlock = MoonDarkConfig.DOMAIN_UNLOCK_LEVEL.get();
        if (MonarchManager.get(player).getLevel() < unlock) return Component.translatable("message.moon_dark.domain.locked", unlock);
        if (RiftManager.isRiftLevel(player.level())) return Component.translatable("message.moon_dark.domain.from_rift");
        return null;
    }

    public static boolean enter(ServerPlayer player) {
        Component deny = denyReason(player);
        if (deny != null) {
            player.displayClientMessage(deny, true);
            return false;
        }
        ServerLevel domain = DomainManager.domainLevel(player.server);
        if (domain == null) {
            MoonDark.LOGGER.error("Измерение владений недоступно");
            return false;
        }
        DomainManager manager = DomainManager.get(player.server);
        DomainManager.Plot plot = manager.plotFor(player.getUUID());
        if (!plot.built) {
            DomainBuilder.build(domain, plot, MoonDarkConfig.DOMAIN_PLOT_RADIUS.get());
            plot.built = true;
            player.sendSystemMessage(Component.translatable("message.moon_dark.domain.castle"));
        }
        plot.returnLevel = player.level().dimension();
        plot.returnPos = player.position();
        plot.returnYaw = player.getYRot();
        manager.setDirty();
        fade(player);
        Vec3 at = plot.arrival();
        player.teleportTo(domain, at.x, at.y, at.z, 180, 0); // лицом к воротам Замка
        player.displayClientMessage(Component.translatable("message.moon_dark.domain.entered"), true);
        return true;
    }

    public static void leave(ServerPlayer player) {
        DomainManager.Plot plot = DomainManager.get(player.server).existing(player.getUUID());
        ServerLevel target = plot == null || plot.returnLevel == null ? null : player.server.getLevel(plot.returnLevel);
        fade(player);
        if (target == null || RiftManager.isRiftLevel(target)) {
            ServerLevel overworld = player.server.overworld();
            BlockPos spawn = overworld.getSharedSpawnPos();
            player.teleportTo(overworld, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, player.getYRot(), 0);
        } else {
            player.teleportTo(target, plot.returnPos.x, plot.returnPos.y, plot.returnPos.z, plot.returnYaw, 0);
        }
    }

    /** Затемнение на время загрузки и звук Малхора. */
    private static void fade(ServerPlayer player) {
        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, false, false));
        player.level().playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.7F, 0.5F);
    }

    /** Упал с острова — обратно к Замку. */
    static void rescue(ServerPlayer player) {
        DomainManager.Plot plot = DomainManager.get(player.server).existing(player.getUUID());
        player.fallDistance = 0;
        player.setDeltaMovement(Vec3.ZERO);
        if (plot == null) {
            leave(player);
            return;
        }
        Vec3 at = plot.arrival();
        player.teleportTo(at.x, at.y, at.z);
    }

    public static boolean isDomain(Level level) {
        return DomainManager.isDomainLevel(level);
    }
}
