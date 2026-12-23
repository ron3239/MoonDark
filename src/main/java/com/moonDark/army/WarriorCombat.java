package com.moonDark.army;

import com.moonDark.MoonDark;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.item.MoonDark.MoonDarkSword;
import com.moonDark.player.MonarchLeveling;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import com.moonDark.stats.ShadowRecord;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;

import javax.annotation.Nullable;

/**
 * Бой армии со своими (правки 2, пункты 5, 8, 10).
 * <ul>
 *     <li>Воин не ранит владельца и других воинов того же владельца ничем: ни ударом, ни стрелой,
 *     ни зельем, ни взрывом, ни дыханием. Причина урона берётся из {@link DamageSource#getEntity()} —
 *     это стрелок, бросивший зелье, взорвавшийся крипер, — поэтому работает и для мобов других модов
 *     без обращения к их классам. Снаряды пролетают сквозь своих, вредные эффекты на своих не ложатся.</li>
 *     <li>Монарх добивает своего воина своим мечом — воин не гибнет, а восстанавливает здоровье до максимума.</li>
 *     <li>Урон и убийства воина из коллекции дают ему опыт ранга — для любых мобов, не только шаблонов.</li>
 * </ul>
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID)
public final class WarriorCombat {

    private WarriorCombat() {
    }

    /** {@code culprit} — воин, а {@code victim} — его владелец или воин того же владельца. */
    public static boolean isFriendlyFire(@Nullable Entity culprit, @Nullable Entity victim) {
        if (culprit == null || victim == null || culprit == victim) return false;
        return Warriors.isWarrior(culprit) && Warriors.isAlly(culprit, victim);
    }

    /** Свой воин этого игрока. */
    public static boolean isOwnWarrior(Player player, Entity entity) {
        return Warriors.isWarrior(entity) && player.getUUID().equals(Warriors.owner(entity));
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) return;
        DamageSource source = event.getSource();
        Entity culprit = source.getEntity();

        if (culprit instanceof Player player && isOwnWarrior(player, victim)) {
            // Добить своего воина своим мечом — восстановить его (правки 2, п. 8)
            if (source.getDirectEntity() == player && player.getMainHandItem().getItem() instanceof MoonDarkSword
                    && event.getAmount() >= victim.getHealth()) {
                event.setCanceled(true);
                restore(victim, player);
            }
            return;
        }
        if (isFriendlyFire(culprit, victim)) {
            event.setCanceled(true);
            return;
        }
        if (culprit instanceof Mob attacker && !Warriors.isAlly(attacker, victim)
                && !(victim instanceof Player) && source.getDirectEntity() == attacker) {
            if (victim instanceof Mob tank && SkillCombat.bastion(tank)) event.setAmount(event.getAmount() * 0.5F);
            if (victim instanceof Mob defender && WarriorSkill.PARRY.active(defender)
                    && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)
                    && SkillCombat.ready(defender, WarriorSkill.PARRY, 160)) {
                event.setCanceled(true);
                defender.playSound(SoundEvents.SHIELD_BLOCK, 1, 1);
                return;
            }
            if (victim.getHealth() <= victim.getMaxHealth() * 0.25F && WarriorSkill.EXECUTE.active(attacker)) {
                event.setAmount(event.getAmount() * 1.5F);
            }
        }
    }

    /** Снаряд воина (стрела, зелье, огненный шар) пролетает сквозь своих. */
    @SubscribeEvent
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (event.getRayTraceResult() instanceof EntityHitResult hit
                && isFriendlyFire(event.getProjectile().getOwner(), hit.getEntity())) {
            event.setCanceled(true);
        }
    }

    /** Вредные эффекты от воина (зелья ведьмы, отравленные стрелы, облака) не ложатся на своих. */
    @SubscribeEvent
    public static void onEffect(MobEffectEvent.Applicable event) {
        if (event.getEffectInstance().getEffect().value().getCategory() == MobEffectCategory.HARMFUL
                && isFriendlyFire(event.getEffectSource(), event.getEntity())) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }

    /** «Контрудар» танка: 30% полученного в ближнем бою возвращается атакующему. */
    @SubscribeEvent
    public static void onCounter(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof Mob tank) || tank.level().isClientSide || event.getNewDamage() <= 0) return;
        if (!(event.getSource().getDirectEntity() instanceof LivingEntity attacker) || attacker == tank
                || event.getSource().is(net.minecraft.world.damagesource.DamageTypes.THORNS)
                || !SkillCombat.enemy(tank, attacker) || !WarriorSkill.COUNTER.active(tank)) return;
        attacker.hurt(tank.damageSources().thorns(tank), event.getNewDamage() * 0.3F);
    }

    /** Опыт ранга воину из коллекции за нанесённый урон и убийство. */
    @SubscribeEvent
    public static void onDamageDealt(LivingDamageEvent.Post event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || !(event.getSource().getEntity() instanceof Mob warrior)) return;
        if (!Warriors.isWarrior(warrior)) return;
        String recordId = Warriors.recordId(warrior);
        Player owner = Warriors.ownerPlayer(warrior);
        if (recordId == null || owner == null || event.getNewDamage() <= 0) return;
        ShadowArmy army = ArmyManager.getArmy(owner);
        ShadowRecord record = army.getFromCollection(recordId);
        if (record == null) return;

        int oldRank = record.getCurrentRank();
        record.addDamage(Math.max(1, Math.round(event.getNewDamage())), victim.isDeadOrDying(), MonarchLeveling.isBoss(victim),
                1 + com.moonDark.domain.DomainLogic.scriptoriumXp(owner));
        army.markDirty();
        if (record.getCurrentRank() > oldRank) {
            if (warrior instanceof ShadowEntity shadow) shadow.updateStatsFromRecord(record);
            else ShadowConversion.applyStats(warrior, owner, record);
            owner.sendSystemMessage(Component.translatable("message.moon_dark.warrior.rank_up",
                    record.displayName(), com.moonDark.utils.XPCalculator.rankComponent(record.getCurrentRank())));
        }
    }

    private static void restore(LivingEntity warrior, Player owner) {
        warrior.setHealth(warrior.getMaxHealth());
        warrior.clearFire();
        if (warrior.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, warrior.getX(), warrior.getY() + warrior.getBbHeight() / 2,
                    warrior.getZ(), 24, warrior.getBbWidth() / 2, warrior.getBbHeight() / 3, warrior.getBbWidth() / 2, 0.02);
            level.playSound(null, warrior.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 1.0F, 0.8F);
        }
        owner.displayClientMessage(Component.translatable("message.moon_dark.warrior.restored", warrior.getName()), true);
    }
}
