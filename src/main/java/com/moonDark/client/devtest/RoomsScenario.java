package com.moonDark.client.devtest;

import com.moonDark.rift.RiftDungeon;
import com.moonDark.rift.RiftManager;
import com.moonDark.rift.RiftTheme;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Сценарий «комнаты»: каждая комната каждой темы разлома — снимок изнутри, при её собственном свете. */
final class RoomsScenario {

    private static final Map<String, BoundingBox> PLACED = new HashMap<>();
    private static final BlockPos ORIGIN = new BlockPos(200_000, 64, 0);

    private RoomsScenario() {
    }

    static void build(ScenarioRunner r) {
        String only = System.getProperty("moondark.theme", "");
        for (RiftTheme theme : RiftTheme.values()) {
            if (!only.isEmpty() && !only.equals(theme.id())) continue;
            List<String> names = RiftDungeon.debugRooms(theme);
            r.server("комнаты темы " + theme.id(), p -> {
                ServerLevel rift = RiftManager.riftLevel(p.server);
                p.setGameMode(GameType.SPECTATOR);
                int x = 0, z = 0, row = 0;
                for (String name : names) {
                    BlockPos at = ORIGIN.offset(x, 0, theme.ordinal() * 2000 + z);
                    BoundingBox box = RiftDungeon.debugRoom(rift, theme, name, at);
                    PLACED.put(theme.id() + "/" + name, box);
                    row = Math.max(row, box.getZSpan());
                    x += box.getXSpan() + 3;
                    if (x > 130) {
                        x = 0;
                        z += row + 3;
                        row = 0;
                    }
                }
                p.teleportTo(rift, ORIGIN.getX() + 60, 100, theme.ordinal() * 2000 + 40, 0, 30);
                r.ok("тема " + theme.id(), names.size() + " комнат");
            });
            r.client("снимки без интерфейса, шире угол", mc -> {
                mc.options.hideGui = true;
                mc.options.fov().set(95);
            });
            r.waitTicks(100);
            for (String name : names) {
                r.server("в комнату " + name, p -> look(p, PLACED.get(theme.id() + "/" + name)));
                r.waitTicks(22);
                r.shot(theme.id() + "_" + name);
            }
        }
        r.client("интерфейс обратно", mc -> {
            mc.options.hideGui = false;
            mc.options.fov().set(70);
        });
        r.server("убрать", p -> {
            ServerLevel rift = RiftManager.riftLevel(p.server);
            for (BoundingBox b : PLACED.values()) {
                for (BlockPos pos : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) {
                    rift.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2 | 16);
                }
            }
            PLACED.clear();
            p.setGameMode(GameType.SURVIVAL);
            p.teleportTo(p.server.overworld(), 0.5, -60, 0.5, -90, 0);
        });
    }

    /** Камера в свободной точке, откуда дальше всего видно середину и дальний угол комнаты. */
    private static void look(net.minecraft.server.level.ServerPlayer p, BoundingBox b) {
        ServerLevel level = p.serverLevel();
        double cx = (b.minX() + b.maxX() + 1) / 2.0, cz = (b.minZ() + b.maxZ() + 1) / 2.0, best = -1;
        net.minecraft.world.phys.Vec3 eye = new net.minecraft.world.phys.Vec3(cx, b.minY() + 3, cz), to = eye.add(1, 0, 0);
        for (int sx = -1; sx <= 1; sx++) {
            for (int sz = -1; sz <= 1; sz++) {
                if (sx == 0 && sz == 0) continue;
                for (double k = 0; k <= 0.9; k += 0.1) {
                    for (int h = 2; h < b.getYSpan() - 1; h++) {
                        BlockPos at = BlockPos.containing(cx + sx * k * b.getXSpan() / 2, b.minY() + h, cz + sz * k * b.getZSpan() / 2);
                        boolean free = true;
                        for (BlockPos q : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) free &= level.getBlockState(q).isAir();
                        if (!free) continue;
                        boolean floor = false, roof = false;
                        for (int y = b.minY(); y <= b.maxY(); y++) {
                            boolean solid = !level.getBlockState(new BlockPos(at.getX(), y, at.getZ())).isAir();
                            if (y < at.getY()) floor |= solid;
                            else roof |= solid;
                        }
                        var from = at.getCenter();
                        double score = (floor ? 1000 : 0) + (roof ? 1000 : 0); // сперва внутри помещения
                        for (int[] aim : new int[][]{{0, 0}, {-sx, -sz}, {-sx, 0}, {0, -sz}, {sx, -sz}, {-sx, sz}}) {
                            for (int y : new int[]{2, b.getYSpan() / 2, b.getYSpan() - 2}) {
                                var target = new net.minecraft.world.phys.Vec3(cx + aim[0] * 0.7 * b.getXSpan() / 2, b.minY() + y, cz + aim[1] * 0.7 * b.getZSpan() / 2);
                                score += level.clip(new net.minecraft.world.level.ClipContext(from, target, net.minecraft.world.level.ClipContext.Block.VISUAL,
                                        net.minecraft.world.level.ClipContext.Fluid.NONE, p)).getLocation().distanceTo(from);
                            }
                        }
                        if (score > best) {
                            best = score;
                            eye = from;
                            to = new net.minecraft.world.phys.Vec3(cx - sx * 0.2 * b.getXSpan(), b.minY() + b.getYSpan() * 0.28, cz - sz * 0.2 * b.getZSpan());
                        }
                    }
                }
            }
        }
        var d = to.subtract(eye);
        p.teleportTo(level, eye.x, eye.y - p.getEyeHeight(), eye.z, (float) Math.toDegrees(Math.atan2(-d.x, d.z)),
                (float) Math.toDegrees(Math.atan2(-d.y, Math.hypot(d.x, d.z))));
    }
}
