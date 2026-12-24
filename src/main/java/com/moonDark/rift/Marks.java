package com.moonDark.rift;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Удары по отмеченным кругам: круг светится на полу, через {@code delay} тиков по нему приходит удар.
 * Метка рисуется редко и малым числом частиц — их бывает десяток сразу. Не сохраняется: бой короче.
 */
public final class Marks {

    private record Mark(Vec3 at, double radius, long time, float damage) {
    }

    private final RiftMob mob;
    private final ParticleOptions burst;
    private final SoundEvent sound;
    private final List<Mark> marks = new ArrayList<>();

    public Marks(RiftMob mob, ParticleOptions burst, SoundEvent sound) {
        this.mob = mob;
        this.burst = burst;
        this.sound = sound;
    }

    public void add(Vec3 floor, double radius, int delay, float damage) {
        marks.add(new Mark(floor, radius, mob.level().getGameTime() + delay, damage));
    }

    /** Полоса кругов от точки в сторону {@code dir}. */
    public void line(Vec3 from, Vec3 dir, double length, double radius, int delay, float damage) {
        for (double d = radius; d <= length; d += radius * 1.8) add(from.add(dir.scale(d)), radius, delay, damage);
    }

    public boolean isEmpty() {
        return marks.isEmpty();
    }

    public void tick(ServerLevel level) {
        if (marks.isEmpty()) return;
        long now = level.getGameTime();
        DustParticleOptions color = mob.circuitColor();
        boolean sounded = false;
        for (Iterator<Mark> it = marks.iterator(); it.hasNext(); ) {
            Mark m = it.next();
            if (now < m.time) {
                if ((m.time - now) % 5 != 0) continue;
                int n = Math.max(6, (int) (m.radius * 6));
                float turn = now * 0.05F;
                for (int i = 0; i < n; i++) {
                    float a = i * Mth.TWO_PI / n + turn;
                    level.sendParticles(color, m.at.x + Mth.cos(a) * m.radius, m.at.y + 0.1, m.at.z + Mth.sin(a) * m.radius, 1, 0, 0, 0, 0);
                }
                continue;
            }
            it.remove();
            level.sendParticles(burst, m.at.x, m.at.y + 0.6, m.at.z, 14, m.radius * 0.45, 0.6, m.radius * 0.45, 0.06);
            level.sendParticles(color, m.at.x, m.at.y + 1.8, m.at.z, 8, 0.15, 1.6, 0.15, 0);
            if (!sounded) level.playSound(null, m.at.x, m.at.y, m.at.z, sound, SoundSource.HOSTILE, 1.0F, 0.8F + mob.getRandom().nextFloat() * 0.3F);
            sounded = true;
            AABB box = new AABB(m.at, m.at).inflate(m.radius, 2.5, m.radius);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, mob::canHit)) {
                if (e.position().subtract(m.at).horizontalDistance() <= m.radius + e.getBbWidth() / 2) e.hurt(mob.damageSources().mobAttack(mob), m.damage);
            }
        }
    }
}
