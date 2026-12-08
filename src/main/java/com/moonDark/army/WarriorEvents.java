package com.moonDark.army;

import com.moonDark.MoonDark;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.stats.ArmyManager;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Жизнь взломанного настоящего моба как воина армии.
 * <ul>
 *     <li>при каждом появлении в мире ИИ перенастраивается ({@link ShadowConversion#bindAi});</li>
 *     <li>не выбирает целью владельца, его воинов и игроков;</li>
 *     <li>смерть коллекционного уводит запись в КД, временный гибнет навсегда; лута и опыта нет;</li>
 *     <li>временный исчезает без владельца рядом (В29); солнце не поджигает воинов-нежить;</li>
 *     <li>мобы на «мозге» (пиглины и т.п.) получают цель и движение через память мозга.</li>
 * </ul>
 * Шаблонные воины {@link ShadowEntity} живут по своим правилам и здесь не обрабатываются.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID)
public final class WarriorEvents {

    private static final double ENEMY_RANGE = 16.0;
    private static final double SLOT_LEFT = 3.0;

    private WarriorEvents() {
    }

    private static boolean isBonded(net.minecraft.world.entity.Entity entity) {
        return !(entity instanceof ShadowEntity) && Warriors.bond(entity) != null;
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof Mob mob && isBonded(mob)) {
            // Воин коллекции из сохранённого чанка, когда эта запись уже призвана в другом месте, — лишняя копия
            String recordId = Warriors.recordId(mob);
            java.util.UUID ownerId = Warriors.owner(mob);
            net.minecraft.server.level.ServerPlayer owner = ownerId == null || mob.getServer() == null ? null
                    : mob.getServer().getPlayerList().getPlayer(ownerId);
            if (recordId != null && owner != null) {
                var army = ArmyManager.getArmy(owner);
                if (army.hasOtherOnField(mob, recordId)) {
                    event.setCanceled(true);
                    return;
                }
                // Загрузился там же, где владелец, а в списке поля его нет (дальше 100 блоков при входе) — вернуть в список
                if (owner.level() == mob.level() && !army.getEliteWarriors().contains(mob)) army.addEliteWarrior(mob);
            }
            ShadowConversion.bindAi(mob);
            WarriorBossBars.hide(mob); // тень-босс — союзник: без полосы здоровья вверху экрана
        }
    }

    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity self = event.getEntity();
        LivingEntity target = event.getNewAboutToBeSetTarget();
        if (target == null || !Warriors.isWarrior(self)) return;
        if (Warriors.isAlly(self, target) || (isBonded(self) && target instanceof Player)) {
            event.setCanceled(true);
        }
    }

    /** Раньше всех: облик моба, убитого мечом Монарха, — пока снаряжение ещё на нём. */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGHEST)
    public static void onDeathSnapshot(LivingDeathEvent event) {
        if (event.getEntity() instanceof Mob mob && !mob.level().isClientSide
                && event.getSource().getEntity() instanceof Player player
                && player.getMainHandItem().getItem() instanceof com.moonDark.item.MoonDark.MoonDarkSword) {
            ShadowConversion.rememberAtDeath(mob);
        }
    }

    /**
     * Когда погиб воин: через {@link #CORPSE_TICKS} тело убирается. Ванильные мобы исчезают сами,
     * а некоторые моды оставляют тушу, которую можно разделать на ресурсы (дракон Ice and Fire) —
     * так воин ронял лут в обход {@link LivingDropsEvent}.
     */
    private static final java.util.Map<Mob, Long> DIED_AT = new java.util.WeakHashMap<>();
    private static final int CORPSE_TICKS = 20;

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || !isBonded(mob) || mob.level().isClientSide) return;
        DIED_AT.put(mob, mob.level().getGameTime());
        Player owner = Warriors.ownerPlayer(mob);
        if (owner != null) ArmyManager.getArmy(owner).onWarriorDeath(mob, owner);
    }

    /** Погиб владелец: вся армия уходит с поля, воины коллекции — на перезарядку (правки 4). */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onOwnerDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) return;
        if (ArmyManager.getArmy(player).onOwnerDeath(player) > 0) ArmyManager.syncToClient(player);
    }

    /** Тушу погибшего воина нельзя разделать или обыскать. */
    @SubscribeEvent
    public static void onInteract(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract event) {
        if (isDeadWarrior(event.getTarget())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onInteractAt(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific event) {
        if (isDeadWarrior(event.getTarget())) event.setCanceled(true);
    }

    private static boolean isDeadWarrior(net.minecraft.world.entity.Entity entity) {
        net.minecraft.world.entity.Entity body = entity instanceof net.neoforged.neoforge.entity.PartEntity<?> part ? part.getParent() : entity;
        return body instanceof LivingEntity living && living.isDeadOrDying() && isBonded(living);
    }

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (isBonded(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onExperience(LivingExperienceDropEvent event) {
        if (isBonded(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide) return;
        ShadowBond bond = Warriors.bond(mob);
        if (bond == null || mob instanceof ShadowEntity) return;
        if (mob.isDeadOrDying()) {
            Long died = DIED_AT.get(mob);
            if (died == null) DIED_AT.put(mob, mob.level().getGameTime());
            else if (mob.level().getGameTime() - died >= CORPSE_TICKS) mob.discard();
            return;
        }
        // Устаревшая или запрещённая цель (побеждена, стала своей, игрок) сбрасывается сразу:
        // иначе, например, крипер-воин взорвётся рядом со своими
        LivingEntity current = mob.getTarget();
        if (current != null && (!current.isAlive() || Warriors.isAlly(mob, current) || current instanceof Player)) {
            mob.setTarget(null);
        }
        if (mob instanceof net.minecraft.world.entity.boss.wither.WitherBoss wither) witherHeads(wither);
        if (mob.tickCount % 10 != 0) return;
        if (mob.tickCount % 20 == 0) WarriorBossBars.hide(mob);

        Player owner = Warriors.ownerPlayer(mob);
        if (owner == null) {
            // Временный воин без владельца рядом (вышел, другое измерение) исчезает
            if (bond.recordId == null) mob.discard();
            return;
        }
        // Приказ «атаковать»: цель побеждена — снова следовать
        if (bond.order == ArmyOrder.ATTACK && (mob.getTarget() == null || !mob.getTarget().isAlive())) {
            Warriors.setOrder(mob, ArmyOrder.FOLLOW);
        }
        if (mob.getBrain().checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)) {
            driveBrain(mob, owner, bond);
        }
    }

    /**
     * Боковые головы Иссушителя выбирают цели сами, мимо целей моба и событий смены цели:
     * любое живое существо в 20 блоках, в том числе владельца. Голова, «прицелившаяся» в своего
     * или в игрока, переводится на цель самого воина (или остаётся без цели).
     */
    private static void witherHeads(net.minecraft.world.entity.boss.wither.WitherBoss wither) {
        LivingEntity main = wither.getTarget();
        int mainId = main != null && main.isAlive() && !(main instanceof Player) && !Warriors.isAlly(wither, main) ? main.getId() : 0;
        for (int head = 1; head <= 2; head++) {
            int id = wither.getAlternativeTarget(head);
            if (id == 0) continue;
            net.minecraft.world.entity.Entity target = wither.level().getEntity(id);
            if (target == null || target instanceof Player || Warriors.isAlly(wither, target)) {
                wither.setAlternativeTarget(head, mainId);
            }
        }
    }

    /**
     * Взрыв от воина (череп Иссушителя, крипер, огненный шар) не задевает владельца и его армию:
     * урон уже отменён в {@link WarriorCombat}, но отбрасывание взрыв применяет сам.
     */
    @SubscribeEvent
    public static void onExplosion(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate event) {
        net.minecraft.world.entity.Entity source = event.getExplosion().getIndirectSourceEntity();
        if (source == null && event.getExplosion().getDirectSourceEntity() instanceof net.minecraft.world.entity.projectile.Projectile projectile) {
            source = projectile.getOwner();
        }
        if (source == null || !Warriors.isWarrior(source)) return;
        net.minecraft.world.entity.Entity culprit = source;
        event.getAffectedEntities().removeIf(e -> e instanceof Player player
                ? player.getUUID().equals(Warriors.owner(culprit)) : WarriorCombat.isFriendlyFire(culprit, e));
    }

    /** Мобы на «мозге» не используют цели goalSelector: задаём им цель и движение через память. */
    private static void driveBrain(Mob mob, Player owner, ShadowBond bond) {
        var brain = mob.getBrain();
        LivingEntity target = brain.getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null);
        if (target != null && (Warriors.isAlly(mob, target) || target instanceof Player || !target.isAlive()
                || !Warriors.mayEngage(mob, target))) {
            brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
            brain.eraseMemory(MemoryModuleType.ANGRY_AT);
            target = null;
        }
        if (target == null && bond.order != ArmyOrder.GATHER) {
            LivingEntity enemy = owner.getLastHurtByMob() != null && owner.getLastHurtByMob().isAlive()
                    && !Warriors.isAlly(mob, owner.getLastHurtByMob()) ? owner.getLastHurtByMob() : null;
            if (enemy == null) {
                enemy = mob.level().getNearestEntity(LivingEntity.class,
                        net.minecraft.world.entity.ai.targeting.TargetingConditions.forCombat().range(ENEMY_RANGE)
                                .selector(e -> e instanceof Enemy && !(e instanceof Player) && !Warriors.isAlly(mob, e)),
                        mob, mob.getX(), mob.getY(), mob.getZ(), mob.getBoundingBox().inflate(ENEMY_RANGE));
            }
            if (enemy != null && bond.order != ArmyOrder.HOLD) {
                brain.setMemory(MemoryModuleType.ATTACK_TARGET, enemy);
                target = enemy;
            }
        }
        if (target == null && bond.order != ArmyOrder.HOLD
                && brain.checkMemory(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED)) {
            net.minecraft.world.phys.Vec3 slot = Formation.slot(mob, owner, bond.order == ArmyOrder.GATHER);
            if (mob.distanceToSqr(slot.x, mob.getY(), slot.z) > SLOT_LEFT * SLOT_LEFT) {
                brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(slot, 1.1F, 1));
            }
        }
    }
}
