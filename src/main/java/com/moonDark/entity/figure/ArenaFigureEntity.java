package com.moonDark.entity.figure;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * Фигура «Расчёта»: движение считает только сервер, клиент плавно догоняет присланную позицию.
 * <p>
 * Обычная {@link Entity} на клиенте ставится в новую позицию скачком при каждом пакете движения
 * (раз в несколько тиков) — отсюда рывки ~10 к/с (правки 2, п. 3). Здесь, как у живых мобов,
 * позиция доводится за несколько тиков, а кадры между тиками сглаживает обычная интерполяция рендера.
 * Фигуры регистрируются с {@code updateInterval(1)}: позиция приходит каждый тик.
 */
public abstract class ArenaFigureEntity extends Entity {

    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;

    protected ArenaFigureEntity(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        this.lerpX = x;
        this.lerpY = y;
        this.lerpZ = z;
        this.lerpSteps = Math.max(1, steps);
        this.setRot(yRot, xRot);
    }

    @Override
    public double lerpTargetX() {
        return lerpSteps > 0 ? lerpX : getX();
    }

    @Override
    public double lerpTargetY() {
        return lerpSteps > 0 ? lerpY : getY();
    }

    @Override
    public double lerpTargetZ() {
        return lerpSteps > 0 ? lerpZ : getZ();
    }

    /** Клиент: шаг к присланной сервером позиции. Вызывать в начале {@code tick()} на клиенте. */
    protected void clientLerpTick() {
        if (lerpSteps <= 0) return;
        double k = 1.0 / lerpSteps;
        setPos(getX() + (lerpX - getX()) * k, getY() + (lerpY - getY()) * k, getZ() + (lerpZ - getZ()) * k);
        lerpSteps--;
    }
}
