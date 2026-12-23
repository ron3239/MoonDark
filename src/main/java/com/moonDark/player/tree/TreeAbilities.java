package com.moonDark.player.tree;

import com.moonDark.MoonDark;
import com.moonDark.army.WarriorCombat;
import com.moonDark.config.MoonDarkConfig;
import com.moonDark.player.MonarchDefense;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * Способности в конце ветвей «Тень» и «Охота» (правки 4): «Растворение» — пробитая аура ненадолго прячет
 * и ускоряет Монарха, «Жатва душ» — убийства возвращают ауру. «Разрезы» — {@link com.moonDark.ability.slash.Slashes}.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID)
public final class TreeAbilities {

    private TreeAbilities() {
    }

    /** Аура пробита: игрок растворяется, мобы вокруг теряют его. */
    public static void onAuraBroken(ServerPlayer player) {
        int ticks = MoonDarkConfig.DISSOLVE_TICKS.get();
        if (ticks <= 0 || !PlayerTree.has(player, PlayerTreeNode.DISSOLVE)) return;
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, ticks, 0, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, ticks, 1, false, false, true));
        ServerLevel level = player.serverLevel();
        for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(24), m -> m.getTarget() == player)) {
            mob.setTarget(null);
            mob.setLastHurtByMob(null);
        }
        level.sendParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getY() + 1, player.getZ(), 40, 0.35, 0.8, 0.35, 0.02);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 1, player.getZ(), 40, 0.4, 0.8, 0.4, 0.1);
        level.playSound(null, player.blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 1.0F, 0.7F);
    }

    /** Убийство игроком: аура восполняется, а перезарядка пробитой — короче. */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || event.getEntity() == player) return;
        if (!PlayerTree.has(player, PlayerTreeNode.SOUL_HARVEST) || WarriorCombat.isOwnWarrior(player, event.getEntity())) return;
        MonarchDefense.restoreAura(player, MoonDarkConfig.SOUL_HARVEST_AURA.get().floatValue(), MoonDarkConfig.SOUL_HARVEST_COOLDOWN_CUT.get());
        ((ServerLevel) player.level()).sendParticles(ParticleTypes.SOUL, event.getEntity().getX(), event.getEntity().getY(0.6),
                event.getEntity().getZ(), 6, 0.2, 0.3, 0.2, 0.03);
    }
}
