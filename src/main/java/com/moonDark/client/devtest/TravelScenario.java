package com.moonDark.client.devtest;

import com.moonDark.army.ShadowConversion;
import com.moonDark.domain.Domain;
import com.moonDark.domain.DomainManager;
import com.moonDark.player.MonarchManager;
import com.moonDark.playerclass.PlayerClass;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.rift.RiftEntity;
import com.moonDark.rift.RiftManager;
import com.moonDark.stats.ArmyManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * Сценарий {@code travel} (правки 8): переходы между измерениями в обычном (не плоском) мире —
 * вход и выход из Разлома и Владений, с воинами на поле. После выхода игрок 5 секунд должен стоять:
 * не падать, не терять здоровье, клиент и сервер видят его в одном месте, команды из чата работают.
 */
final class TravelScenario {

    private static double minY, maxDrift, startY;
    private static float startHealth;
    private static int ticks;
    private static long exitMs;

    private TravelScenario() {
    }

    private static void command(ServerPlayer p, String command) {
        p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withSuppressedOutput().withPermission(4), command);
    }

    /** Точка на поверхности у начала мира. */
    private static BlockPos surface(ServerPlayer p, int x, int z) {
        ServerLevel level = p.server.overworld();
        level.getChunk(x >> 4, z >> 4);
        return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    /** Пять секунд после выхода: стоит ли игрок, совпадают ли клиент и сервер, работают ли команды. */
    private static void watchAfterExit(ScenarioRunner r, String what) {
        r.server(what + ": начать наблюдение", p -> {
            startY = p.getY();
            minY = p.getY();
            maxDrift = 0;
            startHealth = p.getHealth();
            ticks = 0;
        });
        r.repeat(what + ": 5 секунд после выхода", 200, p -> {
            minY = Math.min(minY, p.getY());
            var c = Minecraft.getInstance().player;
            if (c != null && c.level().dimension() == p.level().dimension()) maxDrift = Math.max(maxDrift, c.position().distanceTo(p.position()));
            return ++ticks >= 100;
        });
        r.expect(what + ": игрок не падает и цел", 5, p -> p.isAlive() && p.getY() > startY - 1.5 && minY > startY - 1.5
                        && p.getHealth() >= startHealth - 0.01F && p.level().dimension() == Level.OVERWORLD,
                p -> String.format("y %.2f (старт %.2f, минимум %.2f), здоровье %.1f/%.1f, мир %s", p.getY(), startY, minY,
                        p.getHealth(), startHealth, p.level().dimension().location()));
        r.expect(what + ": клиент там же, где сервер", 5, p -> maxDrift < 1.0, p -> String.format("расхождение до %.2f", maxDrift));
        r.expect(what + ": на клиенте нет окна и обычная камера", 20, p -> {
            Minecraft mc = Minecraft.getInstance();
            return mc.screen == null && mc.getCameraEntity() == mc.player && mc.level != null
                    && mc.level.dimension() == Level.OVERWORLD;
        }, p -> {
            Minecraft mc = Minecraft.getInstance();
            return "окно " + (mc.screen == null ? "-" : mc.screen.getClass().getSimpleName()) + " камера "
                    + (mc.getCameraEntity() == null ? "-" : mc.getCameraEntity().getType().toShortString());
        });
        r.client(what + ": команда из чата", mc -> mc.player.connection.sendCommand("time set 4321"));
        r.expect(what + ": команда выполнена", 40, p -> p.server.overworld().getDayTime() % 24000 == 4321,
                p -> "время " + p.server.overworld().getDayTime());
        r.server(what + ": время назад", p -> command(p, "time set noon"));
    }

    static void build(ScenarioRunner r) {
        r.server("Монарх 100 на поверхности обычного мира, воин на поле", p -> {
            command(p, "gamerule doDaylightCycle false");
            command(p, "difficulty normal");
            command(p, "gamerule doMobSpawning false");
            com.moonDark.config.MoonDarkConfig.RIFT_COUNTDOWN_TICKS.set(40);
            PlayerClasses.assign(p, PlayerClass.MONARCH);
            MonarchManager.setLevel(p, 100);
            com.moonDark.player.tree.PlayerTree.grant(p, com.moonDark.player.tree.PlayerTreeNode.DOMAIN);
            BlockPos s = surface(p, 8, 8);
            p.teleportTo(p.server.overworld(), s.getX() + 0.5, s.getY(), s.getZ() + 0.5, 0, 0);
            var army = ArmyManager.getArmy(p);
            army.clearCollection();
            Mob zombie = EntityType.ZOMBIE.create(p.level());
            zombie.moveTo(s.getX() + 2.5, s.getY(), s.getZ() + 0.5, 0, 0);
            Mob w = ShadowConversion.convert(zombie, p);
            zombie.discard();
            army.saveToCollection(w);
            army.summonAllEliteAtPlayer(p);
        });
        r.waitTicks(40);

        // ===== Разлом: выход через трещину выхода =====
        r.server("трещина разлома рядом", p -> command(p, "md rift spawn castellan abyss 5"));
        r.waitTicks(20);
        r.server("войти", p -> p.serverLevel().getEntitiesOfClass(RiftEntity.class, new AABB(p.blockPosition()).inflate(160),
                e -> !e.isExit()).stream().findFirst().ifPresent(e -> e.use(p)));
        r.expect("в разломе", 200, p -> RiftManager.isRiftLevel(p.level()), p -> p.level().dimension().location().toString());
        r.waitTicks(60);
        r.server("выйти через трещину выхода", p -> {
            long t0 = System.nanoTime();
            RiftManager.get(p.server).leave(p, true);
            exitMs = (System.nanoTime() - t0) / 1_000_000;
        });
        r.expect("выход из разлома не подвешивает сервер (< 250 мс в такте)", 5, p -> exitMs < 250, p -> exitMs + " мс");
        r.expect("дома", 100, p -> p.level().dimension() == Level.OVERWORLD, p -> p.level().dimension().location().toString());
        watchAfterExit(r, "после Разлома");

        // ===== Владения: H туда и обратно =====
        r.server("H: во владения", Domain::toggle);
        r.expect("во владениях", 200, p -> DomainManager.isDomainLevel(p.level()), p -> p.level().dimension().location().toString());
        r.waitTicks(80);
        r.server("H: обратно", p -> {
            long t0 = System.nanoTime();
            Domain.toggle(p);
            exitMs = (System.nanoTime() - t0) / 1_000_000;
        });
        r.expect("выход из владений не подвешивает сервер (< 250 мс)", 5, p -> exitMs < 250, p -> exitMs + " мс");
        r.expect("дома после владений", 100, p -> p.level().dimension() == Level.OVERWORLD, p -> p.level().dimension().location().toString());
        watchAfterExit(r, "после Владений");

        // ===== Владения сразу после входа (облёт острова ещё идёт) =====
        r.server("H: во владения (быстро)", Domain::toggle);
        r.expect("во владениях снова", 200, p -> DomainManager.isDomainLevel(p.level()), p -> "");
        r.waitTicks(10);
        r.server("H: сразу обратно", Domain::toggle);
        r.expect("дома после быстрого выхода", 100, p -> p.level().dimension() == Level.OVERWORLD, p -> "");
        watchAfterExit(r, "после быстрого выхода");

        // ===== Разлом закрывается сам, пока игрок внутри =====
        r.server("снова в разлом", p -> {
            command(p, "md rift spawn castellan abyss 5");
        });
        r.waitTicks(20);
        r.server("войти ещё раз", p -> p.serverLevel().getEntitiesOfClass(RiftEntity.class, new AABB(p.blockPosition()).inflate(160),
                e -> !e.isExit()).stream().findFirst().ifPresent(e -> e.use(p)));
        r.expect("в разломе снова", 200, p -> RiftManager.isRiftLevel(p.level()), p -> "");
        r.waitTicks(40);
        r.server("разлом закрыт", p -> {
            var manager = RiftManager.get(p.server);
            var inst = manager.instanceOf(p.getUUID());
            long t0 = System.nanoTime();
            if (inst != null) manager.close(p.server, inst);
            exitMs = (System.nanoTime() - t0) / 1_000_000;
        });
        r.expect("закрытие разлома не подвешивает сервер (< 250 мс)", 5, p -> exitMs < 250, p -> exitMs + " мс");
        r.expect("выброшен домой при закрытии", 100, p -> p.level().dimension() == Level.OVERWORLD, p -> "");
        watchAfterExit(r, "после закрытия разлома");

        r.server("уборка", p -> {
            ArmyManager.getArmy(p).clearAllArmy();
            PlayerClasses.reset(p);
        });
    }
}
