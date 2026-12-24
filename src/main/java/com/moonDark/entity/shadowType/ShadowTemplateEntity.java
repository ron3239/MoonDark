package com.moonDark.entity.shadowType;

import com.moonDark.entity.ModEntities;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.entity.ShadowRole;
import com.moonDark.entity.ai.ShadowStrikeGoal;
import com.moonDark.rift.RiftMob;
import com.moonDark.stats.ShadowRecord;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Шаблонные целитель, танк и ремесленник (геймкарта, «Шаблоны воинов Малхора»). Дело класса — лечение,
 * строй, навыки — общее для всех воинов ({@link com.moonDark.army.WarriorRoles},
 * {@link com.moonDark.army.SkillCombat}); здесь только свой удар. Целитель бьёт лучом посоха издали,
 * танк — булавой и щитом, ремесленник не воюет и время от времени постукивает молотом по руде.
 */
public class ShadowTemplateEntity extends ShadowEntity {

    public enum Kind {
        HEALER(ShadowRole.HEALER, "attack", "heal"),
        TANK(ShadowRole.TANK, "attack", "bash"),
        ARTISAN(ShadowRole.CRAFTSMAN, "work", "attack");

        final ShadowRole role;
        final List<String> actions;

        Kind(ShadowRole role, String... actions) {
            this.role = role;
            this.actions = List.of(actions);
        }

        public String model() {
            return "shadow_" + name().toLowerCase(Locale.ROOT);
        }

        Supplier<EntityType<ShadowTemplateEntity>> type() {
            return switch (this) {
                case HEALER -> ModEntities.SHADOW_HEALER;
                case TANK -> ModEntities.SHADOW_TANK;
                case ARTISAN -> ModEntities.SHADOW_ARTISAN;
            };
        }
    }

    private final Kind kind;
    private int nextWork = 100;

    public ShadowTemplateEntity(EntityType<? extends ShadowEntity> type, Level level, Kind kind) {
        super(type, level);
        this.kind = kind;
        setRole(kind.role);
        if (level != null && !level.isClientSide) goals(); // вид ещё не известен, когда предок зовёт registerGoals
    }

    public static ShadowTemplateEntity create(Kind kind, Level level) {
        return new ShadowTemplateEntity(kind.type().get(), level, kind);
    }

    public static ShadowTemplateEntity createFromRecord(Kind kind, ShadowRecord record, Level level, Player owner) {
        ShadowTemplateEntity warrior = create(kind, level);
        warrior.initFromRecord(record, owner);
        return warrior;
    }

    public static ShadowTemplateEntity createFromMob(Kind kind, LivingEntity original, Player owner) {
        ShadowTemplateEntity warrior = create(kind, original.level());
        warrior.initFromMob(original, "entity.moon_dark.temporary_" + kind.name().toLowerCase(Locale.ROOT));
        return warrior;
    }

    public static AttributeSupplier.Builder attributes(Kind kind) {
        var a = Monster.createMonsterAttributes().add(Attributes.FOLLOW_RANGE, 16);
        return switch (kind) {
            case HEALER -> a.add(Attributes.MAX_HEALTH, 20).add(Attributes.ATTACK_DAMAGE, 3).add(Attributes.MOVEMENT_SPEED, 0.27);
            case TANK -> a.add(Attributes.MAX_HEALTH, 40).add(Attributes.ATTACK_DAMAGE, 5).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.STEP_HEIGHT, 1);
            case ARTISAN -> a.add(Attributes.MAX_HEALTH, 20).add(Attributes.ATTACK_DAMAGE, 2).add(Attributes.MOVEMENT_SPEED, 0.28);
        };
    }

    public Kind kind() {
        return kind;
    }

    @Override
    protected List<String> actions() {
        return kind.actions;
    }

    @Override
    protected void registerGoals() {
    }

    private void goals() {
        goalSelector.addGoal(3, new FloatGoal(this));
        goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(5, new RandomLookAroundGoal(this));
        if (kind == Kind.ARTISAN) return;
        goalSelector.addGoal(2, kind == Kind.TANK ? new ShadowStrikeGoal(this, 1.15, 1.1, 9, 26, "attack", "attack", "bash")
                : new ShadowStrikeGoal(this, 1.0, 8, 8, 36, "attack"));
        targetSelector.addGoal(1, new com.moonDark.entity.ai.OwnerHurtByTargetGoalCustom(this));
        targetSelector.addGoal(2, new com.moonDark.entity.ai.OwnerHurtTargetGoalCustom(this));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Monster.class, 10, true, true, t -> !(t instanceof ShadowEntity)));
        targetSelector.addGoal(4, new HurtByTargetGoal(this).setAlertOthers());
    }

    @Override
    public void strike(LivingEntity target) {
        if (kind != Kind.HEALER) {
            doHurtTarget(target);
            return;
        }
        if (level() instanceof ServerLevel server) {
            RiftMob.line(server, RiftMob.VIOLET, getEyePosition().add(0, 0.2, 0), target.getBoundingBox().getCenter(), 0.5);
        }
        playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.9F, 1.5F);
        target.hurt(damageSources().indirectMagic(this, this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE));
    }

    @Override
    public void tick() {
        super.tick();
        if (kind == Kind.ARTISAN && !level().isClientSide && --nextWork <= 0) {
            nextWork = 160 + random.nextInt(160);
            if (getNavigation().isDone() && getDeltaMovement().horizontalDistanceSqr() < 1e-3) play("work");
        }
    }
}
