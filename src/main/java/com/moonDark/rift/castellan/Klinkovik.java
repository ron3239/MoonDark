package com.moonDark.rift.castellan;

import com.moonDark.rift.RiftMob;
import com.moonDark.rift.RiftTheme;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Клинковик — рядовой с мечом (геймкарта: группами по 6–12, поодиночке слабые; рядом трое и
 * больше — держат строй, меньше урона спереди). Строй: если рядом ещё двое своих клинковиков,
 * удар спереди ослаблен, стоящий клинковик выставляет клинок.
 */
public class Klinkovik extends RiftMob {

    /** Радиус строя и сколько ещё своих нужно рядом (вместе с ним — трое). */
    static final double FORMATION_RADIUS = 4.0;
    static final int FORMATION_OTHERS = 2;
    /** Доля урона спереди в строю. TODO(balance) */
    static final float FORMATION_FRONT_DAMAGE = 0.5F;

    private boolean formation;

    public Klinkovik(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 5;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 18)
                .add(Attributes.ATTACK_DAMAGE, 4)
                .add(Attributes.MOVEMENT_SPEED, 0.27)
                .add(Attributes.ARMOR, 4)
                .add(Attributes.FOLLOW_RANGE, 32);
    }

    @Override
    public RiftTheme theme() {
        return RiftTheme.CASTELLAN;
    }

    @Override
    public String modelName() {
        return "klinkovik";
    }

    @Override
    public boolean hasReactionAnimations() {
        return true;
    }

    @Override
    protected List<String> actions() {
        return List.of("attack");
    }

    @Override
    protected void addCombatGoals() {
        this.goalSelector.addGoal(2, new WindupAttackGoal(this, 1.0, 5, 20, 0.2, false));
    }

    public boolean inFormation() {
        return formation;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (tickCount % 10 == 0) {
            List<Klinkovik> others = level().getEntitiesOfClass(Klinkovik.class, getBoundingBox().inflate(FORMATION_RADIUS),
                    k -> k != this && k.isAlive() && sameSide(this, k));
            formation = others.size() >= FORMATION_OTHERS;
            setConstructPose(formation && getTarget() != null ? POSE_GUARD : POSE_NONE);
            // Раз в 2 с строй виден: искры к двум ближним соседям; пару рисует тот, у кого номер меньше
            if (formation && getTarget() != null && level().getGameTime() % 40 < 10 && level() instanceof net.minecraft.server.level.ServerLevel server) {
                others.sort(java.util.Comparator.comparingDouble(this::distanceToSqr));
                for (Klinkovik k : others.subList(0, Math.min(2, others.size()))) {
                    if (getId() < k.getId()) com.moonDark.effects.MoonEffects.formationLink(server, this, k);
                }
            }
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (formation && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR) && fromFront(source)) {
            amount = scaleDamage(source, amount, FORMATION_FRONT_DAMAGE);
            playSound(SoundEvents.SHIELD_BLOCK, 0.6F, 1.3F);
        }
        return super.hurt(source, amount);
    }

    /** Удар пришёл спереди: источник в пределах 60° от взгляда. */
    private boolean fromFront(DamageSource source) {
        Vec3 from = source.getSourcePosition();
        Entity direct = source.getDirectEntity();
        if (from == null && direct != null) from = direct.position();
        if (from == null) return false;
        Vec3 look = Vec3.directionFromRotation(0, getYRot());
        Vec3 to = from.subtract(position()).multiply(1, 0, 1);
        if (to.lengthSqr() < 1e-4) return false;
        return look.dot(to.normalize()) > 0.5;
    }
}
