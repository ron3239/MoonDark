package com.moonDark.rift.malkhor;

import com.moonDark.rift.RiftMob;
import com.moonDark.rift.RiftTheme;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Фигуры Малхора — заглушки до решения автора об обитателях этого разлома: Осколок-пешка (быстрый рядовой),
 * Слепой слон (бьёт издали лучом Пустоты), Пустая ладья (медленная, тяжёлый удар). Поведение самое простое.
 */
public class Figura extends RiftMob {

    public enum Kind {PAWN, BISHOP, ROOK}

    private final Kind kind;

    public Figura(EntityType<? extends Monster> type, Level level, Kind kind) {
        super(type, level);
        this.kind = kind;
        this.xpReward = kind == Kind.PAWN ? 5 : kind == Kind.BISHOP ? 8 : 18;
        // Конструктор предка уже позвал registerGoals, когда вид ещё не был известен
        if (level != null && !level.isClientSide) fight();
    }

    public static AttributeSupplier.Builder attributes(Kind kind) {
        var a = Monster.createMonsterAttributes().add(Attributes.FOLLOW_RANGE, 32);
        return switch (kind) {
            case PAWN -> a.add(Attributes.MAX_HEALTH, 16).add(Attributes.ATTACK_DAMAGE, 4).add(Attributes.MOVEMENT_SPEED, 0.29);
            case BISHOP -> a.add(Attributes.MAX_HEALTH, 24).add(Attributes.ATTACK_DAMAGE, 6).add(Attributes.MOVEMENT_SPEED, 0.24);
            case ROOK -> a.add(Attributes.MAX_HEALTH, 80).add(Attributes.ATTACK_DAMAGE, 11).add(Attributes.MOVEMENT_SPEED, 0.18)
                    .add(Attributes.ARMOR, 12).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.STEP_HEIGHT, 1.0);
        };
    }

    @Override
    public RiftTheme theme() {
        return RiftTheme.MALKHOR;
    }

    @Override
    public String modelName() {
        return switch (kind) {
            case PAWN -> "oskolok_peshka";
            case BISHOP -> "slepoy_slon";
            case ROOK -> "pustaya_ladya";
        };
    }

    @Override
    public float maxHeadTurn() {
        return kind == Kind.ROOK ? 0 : 40;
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
    }

    private void fight() {
        switch (kind) {
            case PAWN -> goalSelector.addGoal(2, new WindupAttackGoal(this, 1.0, 5, 18, 0.2, false));
            case ROOK -> goalSelector.addGoal(2, new WindupAttackGoal(this, 1.0, 12, 30, 0.8, true));
            case BISHOP -> goalSelector.addGoal(2, new com.moonDark.rift.MoveGoal(this, 1.0, 5, 24)
                    .move("attack", 20, 20, t -> distanceTo(t) < 12, this::beam));
        }
    }

    /** Луч Пустоты: цель видит линию до выстрела и успевает уйти. */
    private void beam(LivingEntity target, int tick) {
        if (target != null && tick < 10) {
            getLookControl().setLookAt(target, 40, 40);
            aim = target.getBoundingBox().getCenter();
        }
        if (aim == null || !(level() instanceof net.minecraft.server.level.ServerLevel server)) return;
        Vec3 from = getEyePosition();
        Vec3 end = from.add(aim.subtract(from).normalize().scale(13));
        if (tick == 6) line(server, VIOLET, from, aim, 0.9);
        if (tick != 14) return;
        line(server, VIOLET, from, end, 0.45);
        playSound(SoundEvents.EVOKER_CAST_SPELL, 0.8F, 0.7F);
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(from, end).inflate(1), this::canHit)) {
            if (e.getBoundingBox().inflate(0.3).clip(from, end).isPresent() && hasLineOfSight(e)) e.hurt(damageSources().mobAttack(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE));
        }
    }

    @org.jetbrains.annotations.Nullable
    private Vec3 aim;

    @Override
    public float getVoicePitch() {
        return kind == Kind.ROOK ? 0.6F : 1.1F;
    }
}
