package com.moonDark.domain;

import com.moonDark.MoonDark;
import com.moonDark.player.tree.PlayerTree;
import com.moonDark.player.tree.PlayerTreeNode;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Переход во владения и обратно (геймкарта, раздел 8; правки 7 — камера как в RTS).
 * Монарх с {@code domain.unlockLevel} уровня нажимает кнопку — затемнение — и сразу попадает в режим
 * камеры над своим участком: по земле не ходит, только смотрит, строит и раздаёт работу. Тело стоит
 * на невидимой площадке над Замком (так сервер держит чанки острова загруженными), урона не получает.
 * Повторное нажатие или кнопка «Выйти» возвращает туда, откуда он ушёл. Из разлома не войти.
 */
public final class Domain {

    private static final String RTS_TAG = "MoonDarkDomainRts";
    /** Высота площадки тела над полом острова. */
    public static final int PARK_HEIGHT = 34;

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

    public static boolean inRts(ServerPlayer player) {
        return player.getPersistentData().getBoolean(RTS_TAG) && DomainManager.isDomainLevel(player.level());
    }

    /** Почему нельзя войти, или null — можно. */
    public static Component denyReason(ServerPlayer player) {
        if (!PlayerClasses.isMonarch(player)) return Component.translatable("message.moon_dark.domain.only_monarch");
        PlayerTreeNode node = PlayerTreeNode.DOMAIN;
        if (!PlayerTree.has(player, node)) {
            return Component.translatable("message.moon_dark.domain.locked", node.level(), node.cost());
        }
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
        // Чанки острова загружаются до постройки: иначе setBlock грузил бы их по одному
        BlockPos c = plot.center();
        int r = Math.max(plot.radius(false), 24) + 2;
        for (int cx = (c.getX() - r) >> 4; cx <= (c.getX() + r) >> 4; cx++)
            for (int cz = (c.getZ() - r) >> 4; cz <= (c.getZ() + r) >> 4; cz++) domain.getChunk(cx, cz);
        if (plot.built && plot.castle() == null) {
            // Участок до правок 7: Замок был построен кодом без данных — убрать старый и поставить по чертежу
            for (BlockPos pos : BlockPos.betweenClosed(c.offset(-6, 0, -6), c.offset(6, 10, 6))) {
                domain.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            plot.built = false;
        }
        if (!plot.built) {
            DomainLogic.setup(domain, plot);
            plot.built = true;
            player.sendSystemMessage(Component.translatable("message.moon_dark.domain.castle"));
        } else {
            DomainLogic.syncBlocks(domain, plot);
        }
        plot.returnLevel = player.level().dimension();
        plot.returnPos = player.position();
        plot.returnYaw = player.getYRot();
        manager.setDirty();
        fade(player);
        Vec3 at = park(domain, plot);
        player.getPersistentData().putBoolean(RTS_TAG, true);
        // Сбросить опору из прежнего измерения, как при возврате через SafeSpot.
        player.setOnGround(false);
        player.teleportTo(domain, at.x, at.y, at.z, 180, 60);
        DomainLogic.reconcile(player, plot);
        DomainSync.send(player, plot);
        return true;
    }

    /** Невидимая площадка для тела над Замком. */
    private static Vec3 park(ServerLevel level, DomainManager.Plot plot) {
        BlockPos pad = plot.center().above(PARK_HEIGHT - 1);
        level.setBlock(pad, Blocks.BARRIER.defaultBlockState(), Block.UPDATE_CLIENTS);
        return Vec3.atBottomCenterOf(pad.above());
    }

    public static void leave(ServerPlayer player) {
        DomainManager.Plot plot = DomainManager.get(player.server).existing(player.getUUID());
        ServerLevel target = plot == null || plot.returnLevel == null ? null : player.server.getLevel(plot.returnLevel);
        player.getPersistentData().remove(RTS_TAG);
        fade(player);
        if (target == null || RiftManager.isRiftLevel(target) || DomainManager.isDomainLevel(target)) {
            ServerLevel overworld = player.server.overworld();
            BlockPos spawn = overworld.getSharedSpawnPos();
            com.moonDark.utils.SafeSpot.teleport(player, overworld, net.minecraft.world.phys.Vec3.atBottomCenterOf(spawn), player.getYRot(), 0);
        } else {
            com.moonDark.utils.SafeSpot.teleport(player, target, plot.returnPos, plot.returnYaw, 0);
        }
        if (plot != null) DomainSync.send(player, plot);
    }

    /** Затемнение на время загрузки и звук Малхора. */
    private static void fade(ServerPlayer player) {
        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, false, false));
        player.level().playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.7F, 0.5F);
    }

    /** Тело ушло с площадки (упало, сдвинулось) — обратно на площадку. */
    static void rescue(ServerPlayer player) {
        DomainManager.Plot plot = DomainManager.get(player.server).existing(player.getUUID());
        player.fallDistance = 0;
        player.setDeltaMovement(Vec3.ZERO);
        if (plot == null || !(player.level() instanceof ServerLevel level)) {
            leave(player);
            return;
        }
        Vec3 at = park(level, plot);
        player.teleportTo(at.x, at.y, at.z);
    }

    /** Где должно стоять тело владельца. */
    static Vec3 parkPos(DomainManager.Plot plot) {
        return Vec3.atBottomCenterOf(plot.center().above(PARK_HEIGHT));
    }

    public static boolean isDomain(Level level) {
        return DomainManager.isDomainLevel(level);
    }
}
