package com.moonDark.rift.askadar;

import com.moonDark.rift.RiftMob;
import com.moonDark.rift.RiftTheme;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;

import java.util.List;

/** Кристалл затмения: стоит на арене Старейшины и светится в темноте; разбить все — свет вернётся. Не нападает. */
public class ZatmennyKristall extends RiftMob {

    public ZatmennyKristall(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 12)
                .add(Attributes.MOVEMENT_SPEED, 0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    public RiftTheme theme() {
        return RiftTheme.ASKADAR;
    }

    @Override
    public String modelName() {
        return "zatmenny_kristall";
    }

    @Override
    protected List<String> actions() {
        return List.of();
    }

    @Override
    protected void registerGoals() {
    }

    @Override
    protected void addCombatGoals() {
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    /** Трёх ударов хватает любому оружию: важно дойти, а не бить. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        return super.hurt(source, source.getEntity() instanceof RiftMob m && sameSide(this, m) ? 0 : scaleDamage(source, Math.max(amount, 4), 1));
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.AMETHYST_BLOCK_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.AMETHYST_CLUSTER_BREAK;
    }
}
