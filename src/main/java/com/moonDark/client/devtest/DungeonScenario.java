package com.moonDark.client.devtest;

import com.moonDark.attachment.ModAttachments;
import com.moonDark.dungeon.DungeonManager;
import com.moonDark.dungeon.DungeonSession;
import com.moonDark.dungeon.DungeonTrial;
import com.moonDark.dungeon.chess.CalculationRounds;
import com.moonDark.dungeon.chess.ChessArenaController;
import com.moonDark.dungeon.hall.HallLayout;
import com.moonDark.dungeon.hall.HallMarkers;
import com.moonDark.dungeon.trial.EchoTrial;
import com.moonDark.dungeon.trial.ShadowTrial;
import com.moonDark.entity.ModEntities;
import com.moonDark.item.Items;
import com.moonDark.world.ModDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;

/**
 * Сценарий «данж»: вход, «Тень» до и после смерти, повторный заход в данж,
 * «Эхо» (плита, жертва, алтарь факела, выход) и Алтарь.
 */
final class DungeonScenario {

    private DungeonScenario() {
    }

    // ==================== ПОМОЩНИКИ ====================

    private static DungeonSession session(ServerPlayer p) {
        return DungeonManager.getInstance().session(p);
    }

    private static HallLayout hall(ServerPlayer p) {
        return DungeonManager.getInstance().currentHall(p);
    }

    private static boolean inDungeon(ServerPlayer p) {
        return p.isAlive() && p.level().dimension() == ModDimensions.DUNGEON_LEVEL && session(p).isActive();
    }

    private static long shadows(ServerPlayer p) {
        if (!(p.level() instanceof ServerLevel level)) return 0;
        long n = 0;
        for (Entity e : level.getAllEntities()) {
            if (e.getType() == ModEntities.TRIAL_SHADOW.get() && e.isAlive()) n++;
        }
        return n;
    }

    private static String state(ServerPlayer p) {
        DungeonSession s = session(p);
        return "данж=" + s.isActive() + " испытание=" + s.getTrial().id() + " факелы=" + s.getFuel()
                + " измерение=" + p.level().dimension().location() + " жив=" + p.isAlive()
                + " | тень: " + ShadowTrial.getInstance().debugState(p) + ", фантомов=" + shadows(p)
                + " | эхо: " + EchoTrial.getInstance().debugState(p);
    }

    private static Vec3 center(BlockPos cell) {
        return new Vec3(cell.getX() + 0.5, cell.getY(), cell.getZ() + 0.5);
    }

    private static BlockPos nearest(List<BlockPos> cells, BlockPos to) {
        return cells.stream().min(Comparator.comparingDouble(c -> c.distSqr(to))).orElseThrow();
    }

    /** Подойти к точке шагами по 0,25 блока за тик (запись видит обычное движение). */
    private static void walk(ScenarioRunner r, String name, java.util.function.Function<ServerPlayer, Vec3> target) {
        r.repeat(name, 400, p -> {
            Vec3 to = target.apply(p);
            Vec3 d = to.subtract(p.position());
            double len = Math.sqrt(d.x * d.x + d.z * d.z);
            if (len < 0.05) return true;
            Vec3 step = len <= 0.25 ? to : p.position().add(d.x / len * 0.25, 0, d.z / len * 0.25);
            p.teleportTo(step.x, to.y, step.z);
            return false;
        });
    }

    private static void teleport(ScenarioRunner r, String name, java.util.function.Function<ServerPlayer, Vec3> target) {
        r.server(name, p -> {
            Vec3 to = target.apply(p);
            p.teleportTo(to.x, to.y, to.z);
        });
    }

    private static void sneak(ScenarioRunner r, int ticks) {
        r.client("Shift вниз", mc -> mc.options.keyShift.setDown(true));
        r.waitTicks(ticks);
        r.client("Shift вверх", mc -> mc.options.keyShift.setDown(false));
    }

    private static boolean isAir(ServerPlayer p, String kind) {
        List<BlockPos> cells = hall(p).markers(kind);
        return !cells.isEmpty() && p.level().getBlockState(cells.get(0)).isAir();
    }

    // ==================== СЦЕНАРИЙ ====================

    static void build(ScenarioRunner r) {
        r.server("день 20 и вход", p -> {
            p.getData(ModAttachments.DREAM_DATA).setDayCount(20);
            DungeonManager.getInstance().enter(p);
        });
        r.expect("игрок в Чистилище", 100, DungeonScenario::inDungeon, DungeonScenario::state);

        r.client("без интерфейса", mc -> mc.options.hideGui = true);
        double[][] views = {{4.5, 0.2, 21, -90, -5}, {12, 9, 40, -135, 25}, {44, 3, 21, 90, -4}, {40, 2, 10, -70, -8}};
        for (int i = 0; i < views.length; i++) {
            double[] v = views[i];
            r.server("обзор " + i, p -> {
                p.getAbilities().mayfly = p.getAbilities().flying = true;
                p.onUpdateAbilities();
                BlockPos o = session(p).getOrigin();
                p.connection.teleport(o.getX() + v[0], o.getY() + 1 + v[1], o.getZ() + v[2], (float) v[3], (float) v[4]);
            });
            r.waitTicks(12);
            r.shot("arena_" + i);
        }
        r.server("обратно на площадку", p -> {
            p.getAbilities().mayfly = p.getAbilities().flying = false;
            p.onUpdateAbilities();
            BlockPos o = session(p).getOrigin();
            p.connection.teleport(o.getX() + 4, o.getY() + 1, o.getZ() + 21, -90, 0);
        });
        r.client("интерфейс обратно", mc -> mc.options.hideGui = false);
        // ---------- «Расчёт»: фигуры копятся, игрок каждый раунд встаёт на безопасную клетку ----------
        ChessArenaController chess = ChessArenaController.getInstance();
        r.client("замер фигур на клиенте", mc -> FigureMotion.start());
        r.expect("«Расчёт» запущен", 200, chess::isInArena, p -> chess.debugState(p));
        int[] lastCount = {0};
        for (int round = 1; round <= CalculationRounds.count(); round++) {
            int expectedRound = round;
            r.expect("раунд " + round, 400, p -> chess.round(p) == expectedRound && chess.safeCell(p) != null,
                    p -> chess.debugState(p) + " | " + state(p));
            r.expect("фигур стало больше в раунде " + round, 5, p -> {
                boolean more = chess.pieceCount(p) > lastCount[0];
                lastCount[0] = chess.pieceCount(p);
                return more;
            }, p -> chess.debugState(p));
            r.server("встать на безопасную клетку " + round, p -> {
                BlockPos cell = chess.safeCell(p);
                if (cell != null) p.teleportTo(cell.getX() + 0.5, cell.getY(), cell.getZ() + 0.5);
            });
            if (round == 1) r.shot("calculation_round1");
            if (round == 6) r.shot("calculation_round6");
        }
        r.expect("«Расчёт» пройден, дальше «Тень»", 400, p -> session(p).getTrial() == DungeonTrial.SHADOW
                && session(p).getFuel() == 3, DungeonScenario::state);
        r.client("пешки падают один раз, фигуры идут плавно", mc -> {
            FigureMotion.stop();
            if (FigureMotion.rises == 0 && FigureMotion.stalls * 10 <= FigureMotion.movingTicks) {
                r.ok("пешки падают один раз, фигуры идут плавно", FigureMotion.report());
            } else {
                r.fail("пешки падают один раз, фигуры идут плавно", FigureMotion.report());
            }
        });

        // ---------- «Тень», первая попытка ----------
        r.server("к «Тени»", p -> DungeonManager.getInstance().jumpToTrial(p, DungeonTrial.SHADOW));
        r.expect("«Тень» запущена", 200, p -> ShadowTrial.getInstance().isRunning(p), DungeonScenario::state);
        // Стоять на месте нельзя: тень выходит на след через 3 с и догоняет
        walk(r, "отойти со старта", p -> center(hall(p).spawn()).add(4, 0, 0));
        teleport(r, "к руне", p -> center(hall(p).markers(HallMarkers.RUNE).get(0)).add(1.2, 0, 0));
        r.expect("тень появилась", 150, p -> shadows(p) == 1, DungeonScenario::state);
        r.expect("руна активируется", 100, p -> ShadowTrial.getInstance().activeRunes(p) >= 1, DungeonScenario::state);
        r.shot("shadow_first");

        // ---------- Смерть и вторая попытка ----------
        r.server("смерть", p -> p.hurt(p.damageSources().magic(), Float.MAX_VALUE));
        r.expect("факел погас", 40, p -> session(p).getFuel() == 2, DungeonScenario::state);
        r.waitTicks(20);
        r.client("возродиться", mc -> {
            if (mc.player != null) mc.player.respawn();
        });
        r.expect("снова в «Тени»", 200, p -> inDungeon(p) && session(p).getTrial() == DungeonTrial.SHADOW,
                DungeonScenario::state);
        r.expect("«Тень» снова запущена", 250, p -> ShadowTrial.getInstance().isRunning(p), DungeonScenario::state);
        r.expect("руны сброшены, маяки на месте", 5, p -> ShadowTrial.getInstance().activeRunes(p) == 0
                && p.level().getBlockState(hall(p).markers(HallMarkers.RUNE).get(0).below()).is(Blocks.BEACON),
                DungeonScenario::state);
        walk(r, "отойти со старта снова", p -> center(hall(p).spawn()).add(4, 0, 0));
        teleport(r, "к руне снова", p -> center(hall(p).markers(HallMarkers.RUNE).get(0)).add(1.2, 0, 0));
        r.expect("тень снова появилась (одна)", 150, p -> shadows(p) == 1, DungeonScenario::state);
        r.expect("руна снова активируется", 100, p -> ShadowTrial.getInstance().activeRunes(p) >= 1,
                DungeonScenario::state);
        r.shot("shadow_second");

        // ---------- Повторный заход в данж ----------
        r.server("выход администратором", p -> DungeonManager.getInstance().exitByAdmin(p));
        r.expect("вышел из данжа", 60, p -> !session(p).isActive(), DungeonScenario::state);
        r.expect("тень убрана", 40, p -> !ShadowTrial.getInstance().isRunning(p), DungeonScenario::state);
        r.server("вход снова", p -> DungeonManager.getInstance().enter(p));
        r.expect("снова в Чистилище", 100, DungeonScenario::inDungeon, DungeonScenario::state);
        r.server("к «Тени» во втором заходе", p -> DungeonManager.getInstance().jumpToTrial(p, DungeonTrial.SHADOW));
        r.expect("«Тень» во втором заходе запущена", 200, p -> ShadowTrial.getInstance().isRunning(p),
                DungeonScenario::state);
        walk(r, "отойти со старта во втором заходе", p -> center(hall(p).spawn()).add(4, 0, 0));
        teleport(r, "к руне во втором заходе", p -> center(hall(p).markers(HallMarkers.RUNE).get(1)).add(1.2, 0, 0));
        r.expect("тень во втором заходе появилась", 150, p -> shadows(p) == 1, DungeonScenario::state);
        r.expect("руна во втором заходе активируется", 100, p -> ShadowTrial.getInstance().activeRunes(p) >= 1,
                DungeonScenario::state);

        // ---------- «Эхо» ----------
        r.server("к «Эху»", p -> DungeonManager.getInstance().jumpToTrial(p, DungeonTrial.ECHO));
        r.expect("«Эхо» запущено", 200, p -> EchoTrial.getInstance().isRunning(p), DungeonScenario::state);
        r.shot("echo_start");

        // Комната 1: эхо держит плиту a, дверь A открыта
        recordTo(r, "a", HallMarkers.PLATE + "a");
        r.expect("дверь A открыта эхом", 300, p -> isAir(p, HallMarkers.DOOR + "a"), DungeonScenario::state);

        // Комната 3: жертва эха на плите c открывает дверь C навсегда
        recordTo(r, "c", HallMarkers.SACRIFICE + "c");
        r.waitTicks(20);
        teleport(r, "встать у эха", p -> center(hall(p).markers(HallMarkers.SACRIFICE + "c").get(0)).add(0, 0, 1.2));
        sneak(r, 45);
        r.expect("дверь C открыта жертвой", 40, p -> isAir(p, HallMarkers.DOOR + "c"), DungeonScenario::state);
        r.shot("echo_sacrifice");

        // Алтарь факела: короткий путь за факел
        teleport(r, "на алтарь факела", p -> center(hall(p).markers(HallMarkers.TORCH_GATE + "f").get(0)));
        sneak(r, 50);
        r.expect("короткий путь открыт за факел", 40, p -> isAir(p, HallMarkers.DOOR + "f")
                && session(p).getFuel() == 2, DungeonScenario::state);

        // Выход → Алтарь → меч и класс
        teleport(r, "к выходу", p -> center(hall(p).markers(HallMarkers.EXIT).get(0)));
        r.expect("зал Алтаря, меч над постаментом", 100, p -> session(p).getTrial() == DungeonTrial.ALTAR
                && com.moonDark.dungeon.trial.AltarTrial.getInstance().isRunning(p), DungeonScenario::state);
        r.waitTicks(60);
        r.shot("altar_hall");
        teleport(r, "по ступеням", p -> center(hall(p).markers(HallMarkers.ALTAR).get(0)).add(-7, -1, 0));
        r.waitTicks(10);
        r.shot("altar_sword");
        walk(r, "к алтарю", p -> center(hall(p).markers(HallMarkers.ALTAR).get(0)).add(-2, 0, 0));
        r.waitTicks(30);
        r.shot("altar_rite");
        r.expect("данж пройден", 200, p -> !session(p).isActive()
                && p.getInventory().contains(new net.minecraft.world.item.ItemStack(Items.MOONDARK_SWORD.get())),
                DungeonScenario::state);
    }

    /** Записать эхо: встать на ближайший к цели круг записи, дойти до цели, закончить Shift. */
    private static void recordTo(ScenarioRunner r, String label, String targetKind) {
        java.util.function.Function<ServerPlayer, BlockPos> target =
                p -> hall(p).markers(targetKind).get(0);
        java.util.function.Function<ServerPlayer, BlockPos> circle =
                p -> nearest(hall(p).markers(HallMarkers.RECORD), target.apply(p));
        teleport(r, "рядом с кругом " + label, p -> center(circle.apply(p)).add(1.0, 0, 0));
        r.waitTicks(3);
        teleport(r, "на круг " + label, p -> center(circle.apply(p)));
        r.expect("запись " + label + " началась", 20,
                p -> EchoTrial.getInstance().debugState(p).contains("запись=") && !EchoTrial.getInstance()
                        .debugState(p).contains("запись=-1"), DungeonScenario::state);
        // До цели: сначала по Z, затем по X (комнаты открыты, а в нишу входят снизу)
        walk(r, "к цели " + label + " по Z", p -> {
            Vec3 t = center(target.apply(p));
            return new Vec3(p.getX(), t.y, t.z + (targetKind.startsWith(HallMarkers.SACRIFICE) ? 1 : 0));
        });
        walk(r, "к цели " + label + " по X", p -> {
            Vec3 t = center(target.apply(p));
            return new Vec3(t.x, t.y, p.getZ());
        });
        walk(r, "на цель " + label, p -> center(target.apply(p)));
        sneak(r, 14);
        r.expect("эхо " + label + " записано", 20, p -> EchoTrial.getInstance().debugState(p).contains("запись=-1"),
                DungeonScenario::state);
    }
}
