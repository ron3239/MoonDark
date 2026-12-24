package com.moonDark.rift.castellan;

import com.moonDark.rift.RiftMob;
import com.moonDark.rift.RiftTheme;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Ремонтный автомат — тяжёлый боец-регенератор (геймкарта: медленный, очень много здоровья;
 * четырьмя руками бьёт быстро, но слабо; время от времени выпускает волну регенерации — шкала
 * копится, ядро в груди мигает, по земле расходится кольцо; сильный удар или оглушение прерывает
 * зарядку). Оглушение — замедление IV и сильнее (своего эффекта оглушения в моде пока нет).
 * Взломанный лечит волной всех своих: Монарха и его воинов.
 */
public class RemontnyAvtomat extends RiftMob {

    /** Шкала до зарядки (тики боя), длительность зарядки, радиус и сила волны, порог прерывания. TODO(balance) */
    static final int METER_FULL = 160, CHARGE = 60;
    static final double WAVE_RADIUS = 10;
    static final float WAVE_HEAL = 0.35F, INTERRUPT_DAMAGE = 6;

    private int meter, charging = -1;

    public RemontnyAvtomat(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 12;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 80)
                .add(Attributes.ATTACK_DAMAGE, 2.5)
                .add(Attributes.MOVEMENT_SPEED, 0.18)
                .add(Attributes.ARMOR, 8)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.6)
                .add(Attributes.FOLLOW_RANGE, 32);
    }

    @Override
    public RiftTheme theme() {
        return RiftTheme.CASTELLAN;
    }

    @Override
    public String modelName() {
        return "remontny_avtomat";
    }

    @Override
    protected List<String> actions() {
        return List.of("attack", "wave");
    }

    @Override
    protected void addCombatGoals() {
        this.goalSelector.addGoal(2, new WindupAttackGoal(this, 1.0, 2, 12, 0.4, false));
    }

    public boolean charging() {
        return charging >= 0;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (charging >= 0) {
            if (hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && getEffect(MobEffects.MOVEMENT_SLOWDOWN).getAmplifier() >= 3) {
                interrupt();
                return;
            }
            if (level() instanceof ServerLevel server && charging % 5 == 0) {
                // Кольцо по земле: расходится за время зарядки
                double r = WAVE_RADIUS * (1 - charging / (double) CHARGE);
                for (int i = 0; i < 24; i++) {
                    double a = i * Math.PI * 2 / 24;
                    server.sendParticles(circuitColor(), getX() + Math.cos(a) * r, getY() + 0.1, getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0);
                }
            }
            if (--charging < 0) wave();
            return;
        }
        if (getTarget() != null && ++meter >= METER_FULL) {
            meter = 0;
            charging = CHARGE;
            setConstructPose(POSE_CHARGE);
            playSound(SoundEvents.BEACON_ACTIVATE, 1.0F, 1.4F);
        }
    }

    private void wave() {
        charging = -1;
        setConstructPose(POSE_NONE);
        triggerAnim("action", "wave");
        playSound(SoundEvents.BEACON_POWER_SELECT, 1.2F, 1.2F);
        // Дикий лечит конструктов Цитадели, взломанный — всех своих: Монарха и его воинов
        boolean owned = com.moonDark.army.Warriors.owner(this) != null;
        for (net.minecraft.world.entity.LivingEntity ally : level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                getBoundingBox().inflate(WAVE_RADIUS), c -> c.isAlive() && c.distanceTo(this) <= WAVE_RADIUS
                        && (c == this || (owned ? com.moonDark.army.Warriors.isAlly(this, c) : c instanceof RiftMob && sameSide(this, c))))) {
            ally.heal(ally.getMaxHealth() * WAVE_HEAL);
            if (level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.HAPPY_VILLAGER, ally.getX(), ally.getY() + ally.getBbHeight() / 2, ally.getZ(), 6, 0.4, 0.5, 0.4, 0);
            }
        }
        if (level() instanceof ServerLevel server) {
            for (int i = 0; i < 48; i++) {
                double a = i * Math.PI * 2 / 48;
                server.sendParticles(ParticleTypes.END_ROD, getX() + Math.cos(a) * 1.5, getY() + 0.3, getZ() + Math.sin(a) * 1.5, 0,
                        Math.cos(a), 0.02, Math.sin(a), 0.6);
            }
        }
    }

    private void interrupt() {
        charging = -1;
        meter = METER_FULL / 3;
        setConstructPose(POSE_NONE);
        playSound(SoundEvents.BEACON_DEACTIVATE, 1.0F, 1.5F);
        if (level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 1.0, getZ(), 20, 0.4, 0.4, 0.4, 0.3);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && charging >= 0 && amount >= INTERRUPT_DAMAGE) interrupt();
        return hurt;
    }
}
