package com.moonDark.client.devtest;

import com.moonDark.army.Warriors;
import com.moonDark.block.ModBlocks;
import com.moonDark.block.PylonBlock;
import com.moonDark.block.TransmitterBlock;
import com.moonDark.block.TransmitterStructure;
import com.moonDark.client.domain.DomainAppear;
import com.moonDark.client.domain.DomainRts;
import com.moonDark.client.domain.DomainScreen;
import com.moonDark.client.gui.PlayerTreeScreen;
import com.moonDark.domain.Building;
import com.moonDark.domain.BuildingType;
import com.moonDark.domain.Domain;
import com.moonDark.domain.DomainLogic;
import com.moonDark.domain.DomainManager;
import com.moonDark.domain.DomainResource;
import com.moonDark.effects.MoonEffects;
import com.moonDark.player.MonarchEvents;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.tree.PlayerTree;
import com.moonDark.player.tree.PlayerTreeNode;
import com.moonDark.playerclass.PlayerClass;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.rift.RiftTheme;
import com.moonDark.rift.castellan.Klinkovik;
import com.moonDark.stats.ArmyManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Сценарий {@code effects}: эффекты событий из «Эффекты_места» — каждый вызван настоящим событием,
 * на экране прибавилось частиц, снят снимок. Комнаты и босс разлома — в сценарии {@code rift}.
 */
final class EffectsScenario {

    private EffectsScenario() {
    }

    private static final int Y = -60;
    /** Площадка у игрока: события происходят в четырёх блоках перед камерой. */
    private static final Vec3 STAGE = new Vec3(60.5, Y, 4.5);
    private static final BlockPos TX = new BlockPos(80, Y, 4);
    private static final List<Klinkovik> line = new ArrayList<>();
    private static int before;
    private static int mineId, forgeId;

    private static int particles(Minecraft mc) {
        return Integer.parseInt(mc.particleEngine.countParticles());
    }

    /** Событие на сервере, проверка прибавки частиц и снимок через {@code ticks} тактов. */
    private static void effect(ScenarioRunner r, String name, String shot, int ticks, int min, java.util.function.Consumer<ServerPlayer> event) {
        r.client("частиц до: " + name, mc -> before = particles(mc));
        r.server(name, event);
        r.waitTicks(ticks);
        r.client(name, mc -> {
            int now = particles(mc);
            if (now - before >= min) r.ok(name, "частиц " + before + " → " + now);
            else r.fail(name, "частиц " + before + " → " + now + ", ждали +" + min);
        });
        r.shot(shot);
    }

    private static void look(ServerPlayer p, double x, double z) {
        p.connection.teleport(x, Y, z, 0, 12);
    }

    private static Mob spawn(ServerPlayer p, EntityType<?> type, double dx, double dz) {
        Mob mob = (Mob) type.create(p.level());
        mob.moveTo(STAGE.x + dx, Y, STAGE.z + dz, 180, 0);
        mob.setYBodyRot(180);
        mob.setYHeadRot(180);
        mob.setPersistenceRequired();
        p.level().addFreshEntity(mob);
        return mob;
    }

    private static DomainManager.Plot plot(ServerPlayer p) {
        return DomainManager.get(p.server).plotFor(p.getUUID());
    }

    static void build(ScenarioRunner r) {
        r.client("русский язык", mc -> {
            mc.options.guiScale().set(2);
            mc.resizeDisplay();
            mc.getLanguageManager().setSelected("ru_ru");
            mc.reloadResourcePacks();
        });
        r.waitTicks(80);
        r.server("Монарх 100, площадка", p -> {
            PlayerClasses.assign(p, PlayerClass.MONARCH);
            MonarchManager.setLevel(p, 100);
            PlayerTree.grant(p, PlayerTreeNode.AURA, PlayerTreeNode.DOMAIN);
            var army = ArmyManager.getArmy(p);
            army.returnAllEliteToCollection();
            army.clearCollection();
            p.setGameMode(GameType.CREATIVE);
            for (String c : List.of("difficulty normal", "gamerule doMobSpawning false", "gamerule doDaylightCycle false", "time set 6000", "weather clear 1000000")) {
                p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withSuppressedOutput().withPermission(4), c);
            }
            for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(STAGE).offset(-12, -1, -8), BlockPos.containing(STAGE).offset(30, -1, 12))) {
                p.level().setBlock(pos, Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_ALL);
            }
            look(p, STAGE.x, STAGE.z - 4);
        });
        r.waitTicks(40);

        // ===== Монарх и тени =====
        r.client("частиц до подъёма", mc -> before = particles(mc));
        r.repeat("убить зомби, пока взлом не удастся (97%)", 60, p -> {
            var army = ArmyManager.getArmy(p);
            if (!army.getTemporaryWarriors().isEmpty()) return true;
            if (p.tickCount % 5 == 0) {
                // Взлом — от удара «Чёрной Луной»
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(com.moonDark.item.Items.MOONDARK_SWORD.get()));
                Mob zombie = spawn(p, EntityType.ZOMBIE, 0, 0);
                zombie.setHealth(1);
                p.attack(zombie);
            }
            return false;
        });
        r.waitTicks(8);
        r.client("подъём", mc -> {
            int now = particles(mc);
            if (now - before >= 30) r.ok("подъём тени", "частиц " + before + " → " + now);
            else r.fail("подъём тени", "частиц " + before + " → " + now);
        });
        r.shot("rise");
        r.waitTicks(40);
        r.server("в коллекцию", p -> {
            var army = ArmyManager.getArmy(p);
            for (LivingEntity w : List.copyOf(army.getTemporaryWarriors())) {
                army.saveToCollection(w);
                w.discard();
            }
            army.clearAllTemporary();
            if (army.getCollectionSize() == 0) r.fail("тень в коллекции", "пусто");
        });
        r.waitTicks(30);
        effect(r, "призыв: лужа тени", "summon", 6, 20, p -> {
            var army = ArmyManager.getArmy(p);
            army.summonEliteAtPosition(army.getRecordsAsList().get(0).getId(), p, STAGE);
        });
        r.waitTicks(50);
        effect(r, "отзыв: лужа стягивается", "recall", 6, 20, p -> {
            var army = ArmyManager.getArmy(p);
            for (Mob w : List.copyOf(army.getEliteWarriors())) {
                w.moveTo(STAGE.x, Y, STAGE.z);
                army.returnEliteToCollection(w);
            }
        });
        r.waitTicks(50);
        effect(r, "схемы конструкта: фиолетовая волна", "circuit", 6, 40, p -> {
            Klinkovik k = (Klinkovik) spawn(p, BuiltInRegistries.ENTITY_TYPE.get(net.minecraft.resources.ResourceLocation.parse("moon_dark:klinkovik")), 0, 0);
            k.setNoAi(true);
            line.add(k);
            MoonEffects.circuitWave(k);
        });
        r.server("убрать", p -> line.forEach(net.minecraft.world.entity.Entity::discard));
        r.client("вид сзади", mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        r.waitTicks(40);
        r.server("уровень 9, без одного очка", p -> {
            MonarchManager.setLevel(p, 9);
            MonarchManager.syncToClient(p);
        });
        effect(r, "веха: 10 уровень", "milestone", 8, 30, p -> {
            int guard = 0;
            while (MonarchManager.get(p).getLevel() < 10 && guard++ < 1000) MonarchEvents.giveMonarchXP(p, 50);
        });
        r.waitTicks(60);
        effect(r, "не веха: 11 уровень — без кольца", "level_plain", 8, 0, p -> {
            int guard = 0;
            while (MonarchManager.get(p).getLevel() < 11 && guard++ < 1000) MonarchEvents.giveMonarchXP(p, 50);
        });
        r.server("Монарх 100", p -> {
            MonarchManager.setLevel(p, 100);
            MonarchManager.syncToClient(p);
        });
        r.client("от первого лица", mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));

        // ===== Дерево: вспышка и свет по рамке =====
        r.server("узлы до «Разрезов»", p -> {
            for (PlayerTreeNode n : PlayerTreeNode.values()) {
                if (n != PlayerTreeNode.SLASHES) PlayerTree.grant(p, n);
            }
            MonarchManager.syncToClient(p);
        });
        r.waitTicks(10);
        r.client("дерево", mc -> {
            PlayerTreeScreen screen = new PlayerTreeScreen();
            mc.setScreen(screen);
            screen.focus(PlayerTreeNode.SLASHES, 1.6F);
        });
        r.waitTicks(10);
        r.server("изучить «Разрезы»", p -> {
            if (!PlayerTree.learn(p, PlayerTreeNode.SLASHES)) r.fail("«Разрезы»", "не изучаются");
            MonarchManager.syncToClient(p);
        });
        r.waitTicks(1);
        r.shot("tree_flash");
        r.waitTicks(3);
        r.client("анимация узла", mc -> {
            if (((PlayerTreeScreen) mc.screen).celebrating()) r.ok("анимация изучения узла", "идёт");
            else r.fail("анимация изучения узла", "не началась");
        });
        r.shot("tree_run");
        r.client("закрыть", mc -> mc.setScreen(null));

        // ===== Клинковики =====
        r.server("строй из трёх", p -> {
            line.clear();
            look(p, STAGE.x, STAGE.z - 5);
            p.setGameMode(GameType.SURVIVAL);
            p.setInvulnerable(true);
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(net.minecraft.resources.ResourceLocation.parse("moon_dark:klinkovik"));
            for (int i = -1; i <= 1; i++) {
                Klinkovik k = (Klinkovik) spawn(p, type, i * 2.2, 1);
                k.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
                line.add(k);
            }
        });
        r.waitTicks(60); // догорают частицы вехи
        r.client("частиц до строя", mc -> before = particles(mc));
        r.repeat("строй виден искрами", 100, p -> {
            line.forEach(k -> k.setTarget(p));
            return line.get(0).tickCount > 20 && (p.level().getGameTime() - 3) % 40 < 10 && line.get(0).tickCount % 10 == 3;
        });
        r.client("искры строя", mc -> {
            int now = particles(mc);
            if (now - before >= 6) r.ok("искры строя", "частиц " + before + " → " + now);
            else r.fail("искры строя", "частиц " + before + " → " + now);
        });
        r.shot("formation");
        r.server("убрать строй", p -> {
            line.forEach(net.minecraft.world.entity.Entity::discard);
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
        });

        // ===== Босс и проход: облик по темам =====
        int[] n = {0};
        for (RiftTheme theme : RiftTheme.values()) {
            r.waitTicks(40);
            effect(r, "босс повержен: " + theme, "boss_" + n[0]++, 16, 100, p -> {
                p.connection.teleport(STAGE.x, Y, STAGE.z - 8, 0, -8);
                MoonEffects.bossFallen(p.serverLevel(), STAGE, theme);
            });
        }

        r.waitTicks(100);
        effect(r, "проход открыт: свет по контуру", "passage", 4, 25, p -> {
            BlockPos base = BlockPos.containing(STAGE).south(3);
            var gate = new com.moonDark.rift.RiftRoom.Gate(base, net.minecraft.core.Direction.SOUTH);
            for (int x = -4; x <= 4; x++) for (int y = 0; y < 6; y++) p.level().setBlock(base.offset(x, y, 0), Blocks.QUARTZ_BRICKS.defaultBlockState(), Block.UPDATE_ALL);
            for (BlockPos pos : gate.opening()) p.level().setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            look(p, STAGE.x, STAGE.z - 4);
            MoonEffects.passageOpened(p.serverLevel(), gate);
        });

        // ===== Передатчик: потеря ступени =====
        r.server("Передатчик III", p -> {
            look(p, TX.getX() + 0.5, TX.getZ() - 5);
            p.level().setBlock(TX, ModBlocks.TRANSMITTER.get().defaultBlockState(), Block.UPDATE_ALL);
            TransmitterStructure.build(p.level(), TX, 3);
        });
        r.waitTicks(60);
        r.shot("tx_lit");
        r.server("сломать пилон", p -> {
            for (BlockPos pos : BlockPos.betweenClosed(TX.offset(-2, 0, -2), TX.offset(2, 3, 2))) {
                if (p.level().getBlockState(pos).getBlock() instanceof PylonBlock) {
                    p.level().destroyBlock(pos.immutable(), false);
                    return;
                }
            }
            r.fail("пилон", "не найден");
        });
        r.expect("ядро погасло", 60, p -> !p.level().getBlockState(TX).getValue(TransmitterBlock.LIT), p -> p.level().getBlockState(TX).toString());
        r.shot("tx_dim");
        r.expect("ядро снова горит", 40, p -> p.level().getBlockState(TX).getValue(TransmitterBlock.LIT), p -> p.level().getBlockState(TX).toString());

        // ===== Владения =====
        r.server("во владения", Domain::toggle);
        r.expect("камера владений", 80, p -> Domain.inRts(p) && DomainRts.active() && Minecraft.getInstance().screen instanceof DomainScreen, p -> "rts " + Domain.inRts(p));
        r.waitTicks(20);
        r.expect("появление закончилось", 300, p -> !DomainAppear.running(), p -> "идёт " + DomainAppear.running());
        r.server("Шахта и Кузня строятся", p -> {
            DomainManager.Plot plot = plot(p);
            Building m = new Building(plot.nextBuildingId(), BuildingType.MINE, 16, 0, 0);
            m.targetLevel = 1;
            plot.buildings.put(m.id, m);
            mineId = m.id;
            Building f = new Building(plot.nextBuildingId(), BuildingType.FORGE, -16, 0, 0);
            f.targetLevel = 3;
            plot.buildings.put(f.id, f);
            forgeId = f.id;
            for (DomainResource res : DomainResource.values()) plot.storage.add(res, 100, plot.capacity(false));
            String id = ArmyManager.getArmy(p).getRecordsAsList().get(0).getId();
            var e = DomainLogic.assign(p, id, mineId);
            if (e != null) r.fail("рабочий", e.getString());
            DomainLogic.changed(p.server, plot);
        });
        r.client("камера на Шахту", mc -> {
            centerCursor(mc);
            DomainRts.debugFocus(16, 0, 14, 180);
        });
        r.waitTicks(30);
        effect(r, "стройка: пыль блоков", "building", 22, 3, p -> plot(p).buildings.get(mineId).progress += 8);
        r.waitTicks(20);
        effect(r, "здание готово: искры по углам", "built", 5, 40, p -> DomainLogic.finishAll(p.server, plot(p)));
        r.waitTicks(40);
        r.client("частиц до добычи", mc -> before = particles(mc));
        r.server("Шахта добыла", p -> plot(p).buildings.get(mineId).buffer = 3);
        r.waitTicks(24);
        r.shot("mined");
        r.server("Кузне — заказ", p -> {
            String id = ArmyManager.getArmy(p).getRecordsAsList().get(0).getId();
            DomainLogic.assign(p, id, forgeId);
            var e = DomainLogic.setTransmute(p, forgeId, "moon_dark:dusk_sword");
            if (e != null) r.fail("заказ", e.getString());
            DomainLogic.debugSpeed = 60;
        });
        r.client("камера на Кузню", mc -> DomainRts.debugFocus(-16, 0, 12, 180));
        r.repeat("меч выкован", 300, p -> plot(p).storage.goods(com.moonDark.item.ShadowGear.ITEMS.get(com.moonDark.item.ShadowGear.Grade.DUSK)
                .get(com.moonDark.item.ShadowGear.Piece.SWORD).get()) >= 1);
        r.shot("forged");
        r.server("склад полон", p -> {
            DomainLogic.debugSpeed = 1;
            DomainLogic.setTransmute(p, forgeId, "");
            DomainManager.Plot plot = plot(p);
            plot.storage.add(DomainResource.STONE, plot.capacity(false), plot.capacity(false));
            DomainLogic.changed(p.server, plot);
        });
        r.client("камера на Замок", mc -> DomainRts.debugFocus(0, 0, 40, 180));
        r.waitTicks(50);
        r.shot("storage_full");
        r.server("домой", Domain::toggle);
        r.waitTicks(40);
    }

    private static void centerCursor(Minecraft mc) {
        GrowthScenario.cursor(mc, mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0);
    }
}
