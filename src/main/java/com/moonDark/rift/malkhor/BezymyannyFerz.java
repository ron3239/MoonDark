package com.moonDark.rift.malkhor;

import com.moonDark.entity.ModEntities;
import com.moonDark.rift.Marks;
import com.moonDark.rift.MoveGoal;
import com.moonDark.rift.RiftBoss;
import com.moonDark.rift.RiftTheme;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Безымянный ферзь — босс-заглушка Малхора: ходит и бьёт как ферзь. Фаза 0 — скипетр; фаза 1 — зовёт
 * Осколков-пешек; фаза 2 — линии Пустоты по прямым и диагоналям, как ход ферзя: линии видны заранее.
 */
public class BezymyannyFerz extends RiftBoss {

    private static final float LINE_DAMAGE = 9;
    private final Marks marks = new Marks(this, ParticleTypes.REVERSE_PORTAL, SoundEvents.WARDEN_SONIC_BOOM);

    public BezymyannyFerz(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 400)
                .add(Attributes.ATTACK_DAMAGE, 12)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.ARMOR, 8)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    public RiftTheme theme() {
        return RiftTheme.MALKHOR;
    }

    @Override
    public String modelName() {
        return "bezymyanny_ferz";
    }

    @Override
    public boolean hasReactionAnimations() {
        return true;
    }

    @Override
    protected List<String> actions() {
        return List.of("attack", "summon");
    }

    @Override
    protected void addCombatGoals() {
        this.goalSelector.addGoal(2, new MoveGoal(this, 1.0, 0.8, 14)
                .move("summon", 32, 240, t -> phase() >= 1 && !owned() && minionCount() < 3, (t, tick) -> {
                    if (tick == 12) for (int i = 0; i < 3 + phase(); i++) summon(ModEntities.OSKOLOK_PESHKA.get());
                })
                .move("summon", 32, 110, t -> phase() >= 2 || owned(), (t, tick) -> {
                    if (tick == 4 && t != null) lines(t);
                })
                .move("attack", 20, 14, t -> inReach(t, 1.4), (t, tick) -> {
                    if (tick < 8 && t != null) getLookControl().setLookAt(t, 20, 20);
                    if (tick == 11 && t != null && inReach(t, 2.2)) doHurtTarget(t);
                }));
    }

    /** Восемь направлений ферзя через цель; на одном ходу — либо прямые, либо диагонали. */
    private void lines(LivingEntity target) {
        double shift = getRandom().nextBoolean() ? 0 : Math.PI / 4;
        Vec3 at = target.position();
        for (int i = 0; i < 4; i++) {
            double a = shift + i * Math.PI / 2;
            marks.line(at, new Vec3(Math.cos(a), 0, Math.sin(a)), 9, 1.2, 30, LINE_DAMAGE);
        }
        marks.add(at, 1.2, 30, LINE_DAMAGE);
        playSound(SoundEvents.WARDEN_SONIC_CHARGE, 1.5F, 0.8F + Mth.nextFloat(getRandom(), 0, 0.2F));
    }

    @Override
    protected void onPhase(int phase) {
        triggerAnim("action", "summon");
        playSound(SoundEvents.WARDEN_ROAR, 1.5F, 1.2F);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        marks.tick((ServerLevel) level());
    }

    @Override
    public float getVoicePitch() {
        return 0.7F;
    }
}
