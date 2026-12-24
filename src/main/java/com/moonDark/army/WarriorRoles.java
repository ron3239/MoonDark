package com.moonDark.army;

import com.moonDark.MoonDark;
import com.moonDark.config.MoonDarkConfig;
import com.moonDark.entity.ShadowRole;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.EnumSet;

/**
 * Базовое поведение классов воинов (этап 3; геймкарта, «Классы воинов» и «Навыки воинов»).
 * Навыки из Скриптория (Агр, Бастион, Купол…) — этап 5а; здесь только то, что есть с самого начала:
 * <ul>
 *     <li><b>Танк</b> — держит фронт: стоит в строю перед Монархом, а не позади, и почти не отлетает.</li>
 *     <li><b>Целитель</b> — «Исцеление»: раз в несколько секунд лечит самого раненого из своих рядом
 *     (Монарха или воина). Сражается своим обычным оружием.</li>
 *     <li><b>Ремесленник</b> — не воюет: не выбирает целей, держится в тылу и обходит врагов.
 *     Его дело — стройка и ковка на базе (этап 5).</li>
 * </ul>
 */
public final class WarriorRoles {

    private static final ResourceLocation TANK_KNOCKBACK_ID = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "role_tank_knockback");

    private WarriorRoles() {
    }

    /** Воюет ли класс (ремесленник — нет). */
    public static boolean fights(ShadowRole role) {
        return role != ShadowRole.CRAFTSMAN;
    }

    /** Стоит ли воин в переднем ряду строя. */
    public static boolean frontLine(Mob warrior) {
        return Warriors.role(warrior) == ShadowRole.TANK;
    }

    /** Цели и свойства класса; вызывается при каждом появлении: у оригиналов — из {@link ShadowConversion#bindAi}, у шаблонов — из первого тика. */
    public static void bind(Mob mob) {
        ShadowRole role = Warriors.role(mob);
        AttributeInstance knockback = mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (knockback != null) {
            if (role == ShadowRole.TANK) {
                knockback.addOrUpdateTransientModifier(new AttributeModifier(TANK_KNOCKBACK_ID,
                        MoonDarkConfig.TANK_KNOCKBACK_RESISTANCE.get(), AttributeModifier.Operation.ADD_VALUE));
            } else {
                knockback.removeModifier(TANK_KNOCKBACK_ID);
            }
        }
        mob.goalSelector.removeAllGoals(goal -> goal instanceof HealGoal);
        if (role == ShadowRole.HEALER) mob.goalSelector.addGoal(0, new HealGoal(mob));
        if (role == ShadowRole.CRAFTSMAN && mob instanceof PathfinderMob pathfinder) {
            mob.goalSelector.removeAllGoals(goal -> goal instanceof AvoidEntityGoal<?>);
            mob.goalSelector.addGoal(0, new AvoidEntityGoal<>(pathfinder, LivingEntity.class, 6.0F, 1.0, 1.3,
                    e -> e instanceof Enemy && !Warriors.isAlly(mob, e)));
        }
    }

    /** Самый раненый свой рядом (доля здоровья меньше 95%), или null. */
    @Nullable
    public static LivingEntity mostWounded(Mob healer, double range) {
        return healer.level().getEntitiesOfClass(LivingEntity.class, healer.getBoundingBox().inflate(range),
                        e -> e.isAlive() && (e == healer || Warriors.isAlly(healer, e)) && e.getHealth() < e.getMaxHealth() * 0.95F)
                .stream()
                .min(Comparator.comparingDouble(e -> e.getHealth() / e.getMaxHealth()))
                .orElse(null);
    }

    /** Лечение целителя: доля максимального здоровья цели, нить частиц от целителя к цели. */
    public static float heal(Mob healer, LivingEntity target) {
        float amount = (float) Math.max(1.0, target.getMaxHealth() * MoonDarkConfig.HEALER_HEAL_FRACTION.get());
        target.heal(amount);
        if (healer instanceof com.moonDark.entity.ShadowEntity template) template.play("heal");
        if (healer.level() instanceof ServerLevel level) {
            thread(level, healer, target);
            level.playSound(null, target.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.8F, 1.4F);
        }
        return amount;
    }

    /** Нить частиц от целителя к цели. */
    static void thread(ServerLevel level, Mob healer, LivingEntity target) {
        Vec3 from = healer.position().add(0, healer.getBbHeight() * 0.7, 0);
        Vec3 to = target.position().add(0, target.getBbHeight() * 0.6, 0);
        int steps = (int) Math.max(4, from.distanceTo(to) * 3);
        for (int i = 0; i <= steps; i++) {
            Vec3 p = from.lerp(to, i / (double) steps);
            level.sendParticles(ParticleTypes.WITCH, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
        level.sendParticles(ParticleTypes.HEART, to.x, to.y + 0.4, to.z, 2, 0.3, 0.2, 0.3, 0);
    }

    /** «Исцеление»: без флагов движения — работает параллельно бою и строю. */
    static final class HealGoal extends Goal {
        private final Mob healer;
        private int cooldown;

        HealGoal(Mob healer) {
            this.healer = healer;
            this.setFlags(EnumSet.noneOf(Flag.class));
        }

        @Override
        public boolean canUse() {
            return Warriors.owner(healer) != null && healer.isAlive();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (--cooldown > 0) return;
            LivingEntity target = mostWounded(healer, MoonDarkConfig.HEALER_RANGE.get());
            if (target == null) {
                cooldown = 10; // проверять чаще, пока все целы
                return;
            }
            heal(healer, target);
            // «Нить Пустоты»: шанс вылечить ещё одного раненого
            if (WarriorSkill.THREAD.active(healer) && healer.getRandom().nextFloat() < 0.35F) {
                healer.level().getEntitiesOfClass(LivingEntity.class, healer.getBoundingBox().inflate(MoonDarkConfig.HEALER_RANGE.get()),
                                e -> e != target && e.isAlive() && (e == healer || Warriors.isAlly(healer, e)) && e.getHealth() < e.getMaxHealth() * 0.95F)
                        .stream().min(Comparator.comparingDouble(e -> e.getHealth() / e.getMaxHealth())).ifPresent(e -> heal(healer, e));
            }
            cooldown = MoonDarkConfig.HEALER_INTERVAL_TICKS.get();
        }
    }
}
