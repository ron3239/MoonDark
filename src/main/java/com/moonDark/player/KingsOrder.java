package com.moonDark.player;

import com.moonDark.MoonDark;
import com.moonDark.army.Warriors;
import com.moonDark.playerclass.PlayerClasses;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * «Приказ Короля» — способность Монарха 50 уровня (геймкарта, «Способности 50 уровня»): на 8 секунд
 * воины не могут умереть (остаются на 1 здоровья) и бьют сильнее. Клавиша G; время действия и
 * перезарядка — в данных игрока (игровое время), переживают перезаход.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID)
public final class KingsOrder {

    /** Уровень, длительность, перезарядка, усиление урона. TODO(balance) */
    public static final int LEVEL = MonarchLeveling.PROMOTION_LEVEL + 1;
    public static final int DURATION = 160, COOLDOWN = 1800;
    public static final float DAMAGE = 1.5F;
    /** Радиус, в котором видны частицы приказа на воинах. */
    static final double RADIUS = 64;

    private static final String TAG = "moon_dark_kings_order";

    private KingsOrder() {
    }

    private static CompoundTag data(Player player) {
        return player.getPersistentData().getCompound(TAG);
    }

    public enum Result { OK, NOT_MONARCH, LOW_LEVEL, COOLDOWN }

    /** Отдать приказ: проверки, затем 8 секунд бессмертия воинов. */
    public static Result activate(ServerPlayer player) {
        if (!PlayerClasses.isMonarch(player)) return Result.NOT_MONARCH;
        if (MonarchManager.get(player).getLevel() < LEVEL) {
            player.displayClientMessage(Component.translatable("message.moon_dark.kings_order.level", LEVEL), true);
            return Result.LOW_LEVEL;
        }
        long now = player.serverLevel().getGameTime();
        CompoundTag tag = data(player);
        long ready = tag.getLong("Ready");
        if (now < ready) {
            player.displayClientMessage(Component.translatable("message.moon_dark.kings_order.cooldown", (ready - now + 19) / 20), true);
            return Result.COOLDOWN;
        }
        tag.putLong("Until", now + DURATION);
        tag.putLong("Ready", now + COOLDOWN);
        player.getPersistentData().put(TAG, tag);
        player.level().playSound(null, player.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.PLAYERS, 2.0F, 0.7F);
        player.level().playSound(null, player.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.5F, 1.6F);
        ServerLevel level = player.serverLevel();
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, player.getX(), player.getY() + 1, player.getZ(), 60, 1.2, 0.8, 1.2, 0.05);
        player.displayClientMessage(Component.translatable("message.moon_dark.kings_order.used", DURATION / 20), true);
        return Result.OK;
    }

    /** Приказ этого игрока действует сейчас. */
    public static boolean active(Player player) {
        return player.level().getGameTime() < data(player).getLong("Until");
    }

    /** Секунд до готовности (0 — готов). */
    public static int cooldownSeconds(Player player) {
        long left = data(player).getLong("Ready") - player.level().getGameTime();
        return left <= 0 ? 0 : (int) ((left + 19) / 20);
    }

    /** Воин, на котором сейчас лежит приказ владельца. */
    public static boolean protects(@Nullable LivingEntity entity) {
        if (entity == null || entity.level().isClientSide || !Warriors.isWarrior(entity)) return false;
        UUID owner = Warriors.owner(entity);
        if (owner == null || entity.getServer() == null) return false;
        ServerPlayer player = entity.getServer().getPlayerList().getPlayer(owner);
        return player != null && active(player);
    }

    /** Воин под приказом бьёт сильнее. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof LivingEntity attacker && protects(attacker)) {
            event.setAmount(Math.min(Float.MAX_VALUE, event.getAmount() * DAMAGE));
        }
    }

    /** Смертельный удар оставляет воину 1 здоровья (урон «вне мира» и /kill проходят). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !protects(victim)) return;
        float health = victim.getHealth();
        if (event.getNewDamage() >= health) event.setNewDamage(Math.max(0, health - 1));
    }

    /** Запасной путь: смерть мимо урона (эффекты, чужие моды) — отменить, 1 здоровья. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !protects(victim)) return;
        event.setCanceled(true);
        victim.setHealth(1);
    }

    /** Пока приказ действует — души вокруг воинов. */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 5 != 0 || !active(player)) return;
        ServerLevel level = player.serverLevel();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(RADIUS),
                e -> e.isAlive() && player.getUUID().equals(Warriors.owner(e)))) {
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ(),
                    3, e.getBbWidth() * 0.4, e.getBbHeight() * 0.3, e.getBbWidth() * 0.4, 0.01);
        }
    }
}
