package com.moonDark.client.devtest;

import com.moonDark.army.ShadowConversion;
import com.moonDark.domain.Domain;
import com.moonDark.domain.DomainBuilder;
import com.moonDark.domain.DomainManager;
import com.moonDark.player.MonarchManager;
import com.moonDark.playerclass.PlayerClass;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.stats.ArmyManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Сценарий «domain» (этап 5, первый шаг): владения открываются на 10 уровне Монарха, у каждого
 * Монарха свой участок, остров и Замок строятся при первом входе, воины идут следом, падение
 * с острова возвращает к Замку, повторное нажатие возвращает туда, откуда ушёл; не-Монарху владений нет.
 */
final class DomainScenario {

    private DomainScenario() {
    }

    private static final Vec3 HOME = new Vec3(3.5, -60, 7.5);

    private static DomainManager.Plot plot(ServerPlayer p) {
        return DomainManager.get(p.server).plotFor(p.getUUID());
    }

    private static String state(ServerPlayer p) {
        DomainManager.Plot plot = DomainManager.get(p.server).existing(p.getUUID());
        return "мир=" + p.level().dimension().location() + String.format(" поз=%.1f,%.1f,%.1f", p.getX(), p.getY(), p.getZ())
                + " участок=" + (plot == null ? "нет" : "#" + plot.index() + " центр " + plot.center().toShortString())
                + " воины=" + ArmyManager.getArmy(p).getEliteWarriors().stream().map(m -> m.level().dimension().location().getPath()).toList();
    }

    static void build(ScenarioRunner r) {
        r.server("Монарх 9 уровня с воином на поле", p -> {
            PlayerClasses.assign(p, PlayerClass.MONARCH);
            MonarchManager.setLevel(p, 9);
            p.teleportTo(p.server.overworld(), HOME.x, HOME.y, HOME.z, 90, 0);
            var army = ArmyManager.getArmy(p);
            army.clearCollection();
            Mob zombie = EntityType.ZOMBIE.create(p.level());
            zombie.moveTo(HOME.x + 2, HOME.y, HOME.z, 0, 0);
            Mob w = ShadowConversion.convert(zombie, p);
            zombie.discard();
            army.saveToCollection(w);
            army.summonAllEliteAtPlayer(p);
        });
        r.server("9 уровень: H", Domain::toggle);
        r.expect("на 9 уровне владения закрыты", 10, p -> p.level().dimension() == Level.OVERWORLD, DomainScenario::state);
        r.server("10 уровень: H", p -> {
            MonarchManager.setLevel(p, 10);
            Domain.toggle(p);
        });
        r.expect("на 10 уровне — во владениях, перед своим Замком", 40, p -> DomainManager.isDomainLevel(p.level())
                && p.position().distanceTo(plot(p).arrival()) < 1.5, DomainScenario::state);
        r.expect("остров, сетка и Замок построены", 5, p -> {
            BlockPos c = plot(p).center();
            int h = DomainBuilder.CASTLE_HALF;
            return p.level().getBlockState(c.offset(0, -1, h + 4)).is(Blocks.POLISHED_DEEPSLATE)   // линия сетки
                    && p.level().getBlockState(c.offset(1, -1, h + 6)).is(Blocks.DEEPSLATE_TILES)  // клетка
                    && p.level().getBlockState(c.offset(-h, 1, 0)).is(Blocks.POLISHED_BLACKSTONE_BRICKS) // стена
                    && p.level().getBlockState(c.offset(h, 9, h)).is(Blocks.PEARLESCENT_FROGLIGHT)       // башня
                    && p.level().getBlockState(c.offset(0, 1, h)).isAir();                               // ворота
        }, DomainScenario::state);
        r.expect("воин пошёл следом", 20, p -> ArmyManager.getArmy(p).getEliteWarriors().stream()
                .anyMatch(m -> m.isAlive() && m.level() == p.level()), DomainScenario::state);
        r.waitTicks(40);
        r.shot("domain");
        r.server("упасть с острова", p -> p.teleportTo(p.getX() + 60, 20, p.getZ()));
        r.expect("падение возвращает к Замку", 200, p -> DomainManager.isDomainLevel(p.level())
                && p.position().distanceTo(plot(p).arrival()) < 1.5, DomainScenario::state);
        r.server("H ещё раз", Domain::toggle);
        r.expect("вернулся туда, откуда ушёл", 40, p -> p.level().dimension() == Level.OVERWORLD
                && p.position().distanceTo(HOME) < 1.5, DomainScenario::state);
        r.server("второй Монарх получает свой участок", p -> {
            DomainManager m = DomainManager.get(p.server);
            DomainManager.Plot mine = m.plotFor(p.getUUID());
            DomainManager.Plot other = m.plotFor(UUID.randomUUID());
            if (other.index() != mine.index() && !other.center().equals(mine.center())) {
                r.ok("у второго Монарха свой участок", "#" + mine.index() + " и #" + other.index());
            } else {
                r.fail("у второго Монарха свой участок", "#" + mine.index() + " и #" + other.index());
            }
        });
        r.server("не-Монарх: H", p -> {
            PlayerClasses.reset(p);
            Domain.toggle(p);
        });
        r.expect("не-Монарху владений нет", 10, p -> p.level().dimension() == Level.OVERWORLD, DomainScenario::state);
        r.server("уборка", p -> {
            PlayerClasses.assign(p, PlayerClass.MONARCH);
            ArmyManager.getArmy(p).returnAllEliteToCollection();
        });
    }
}
