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
        // Дерево развития: «Добивание» — больше урона по ослабленной цели
        ShadowRecord record = treeRecord(culprit);
        if (record != null && victim.getHealth() < victim.getMaxHealth() * com.moonDark.army.tree.WarriorTree.EXECUTE_THRESHOLD) {
            double bonus = com.moonDark.army.tree.WarriorTree.executeBonus(record);
            if (bonus > 0) event.setAmount((float) (event.getAmount() * (1 + bonus)));
        }
    }

    /** Запись коллекции воина-виновника (шаблона или моба) — для эффектов дерева развития. */
    @Nullable
    private static ShadowRecord treeRecord(@Nullable Entity culprit) {
        if (!(culprit instanceof Mob warrior) || !Warriors.isWarrior(warrior)) return null;
        String recordId = Warriors.recordId(warrior);
        Player owner = Warriors.ownerPlayer(warrior);
        if (recordId == null || owner == null) return null;
        return ArmyManager.getArmy(owner).getFromCollection(recordId);
    }

    /** Дерево развития: «Вампиризм» — воин лечится долей нанесённого урона. */
    @SubscribeEvent
    public static void onLifesteal(LivingDamageEvent.Post event) {
        if (event.getEntity().level().isClientSide || event.getNewDamage() <= 0) return;
        Entity culprit = event.getSource().getEntity();
        ShadowRecord record = treeRecord(culprit);
        if (record == null) return;
        double share = com.moonDark.army.tree.WarriorTree.lifesteal(record);
        if (share > 0 && culprit instanceof LivingEntity warrior && warrior.isAlive()) {
            warrior.heal((float) (event.getNewDamage() * share));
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

    /** Опыт ранга воину из коллекции за нанесённый урон и убийство. */
    @SubscribeEvent
    public static void onDamageDealt(LivingDamageEvent.Post event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || !(event.getSource().getEntity() instanceof Mob warrior)) return;
        // Шаблонные воины MoonDark начисляют опыт сами (ShadowEntity#addXPToRecord)
        if (warrior instanceof ShadowEntity || !Warriors.isWarrior(warrior)) return;
        String recordId = Warriors.recordId(warrior);
        Player owner = Warriors.ownerPlayer(warrior);
        if (recordId == null || owner == null || event.getNewDamage() <= 0) return;
        ShadowArmy army = ArmyManager.getArmy(owner);
        ShadowRecord record = army.getFromCollection(recordId);
        if (record == null) return;

        int oldRank = record.getCurrentRank();
        record.addDamage(Math.max(1, Math.round(event.getNewDamage())), victim.isDeadOrDying(), MonarchLeveling.isBoss(victim));
        army.markDirty();
        if (record.getCurrentRank() > oldRank) {
            ShadowConversion.applyStats(warrior, owner, record);
            owner.sendSystemMessage(Component.translatable("message.moon_dark.warrior.rank_up",
                    record.getName(), com.moonDark.utils.XPCalculator.rankComponent(record.getCurrentRank())));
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
