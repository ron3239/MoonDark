package com.moonDark.client.devtest;

import com.moonDark.entity.figure.ArenaFigureEntity;
import com.moonDark.entity.figure.ArenaPawnEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.HashMap;
import java.util.Map;

/**
 * Замер движения фигур «Расчёта» на клиенте (правки 2, пп. 2–3).
 * <ul>
 *     <li>{@link #rises} — пешка падала и снова взлетела выше чем на блок: «падает дважды»;</li>
 *     <li>{@link #stalls} — фигура в пути простояла тик между двумя тиками движения: рывок.</li>
 * </ul>
 */
final class FigureMotion {

    static int rises;
    static int stalls;
    static int movingTicks;
    private static boolean active;
    private static boolean registered;
    private static final Map<Integer, double[]> last = new HashMap<>(); // x, y, z, падала, стояла
    private static final Map<Integer, Integer> idle = new HashMap<>();

    private FigureMotion() {
    }

    static void start() {
        rises = stalls = movingTicks = 0;
        last.clear();
        idle.clear();
        active = true;
        if (!registered) {
            registered = true;
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick());
        }
    }

    static void stop() {
        active = false;
    }

    static String report() {
        return "повторных подъёмов пешек=" + rises + ", застываний в пути=" + stalls + " из " + movingTicks + " тиков движения";
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!active || mc.level == null || mc.isPaused()) return;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof ArenaFigureEntity)) continue;
            double[] prev = last.get(e.getId());
            if (prev != null) {
                double dy = e.getY() - prev[1];
                double moved = Math.abs(e.getX() - prev[0]) + Math.abs(dy) + Math.abs(e.getZ() - prev[2]);
                if (e instanceof ArenaPawnEntity) {
                    if (prev[3] > 0 && dy > 1.0) rises++;
                    if (dy < -0.05) prev[3] = 1;
                } else {
                    int still = idle.getOrDefault(e.getId(), -1);
                    if (moved > 1.0E-4) {
                        movingTicks++;
                        if (still == 1) stalls++; // ровно один тик стоял между движениями — рывок
                        idle.put(e.getId(), 0);
                    } else if (still >= 0) {
                        idle.put(e.getId(), still + 1);
                    }
                }
                prev[0] = e.getX();
                prev[1] = e.getY();
                prev[2] = e.getZ();
            } else {
                last.put(e.getId(), new double[]{e.getX(), e.getY(), e.getZ(), 0});
            }
        }
    }
}
