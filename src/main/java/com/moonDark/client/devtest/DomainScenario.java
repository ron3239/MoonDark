package com.moonDark.client.devtest;

import com.moonDark.army.ShadowConversion;
import com.moonDark.block.ModBlocks;
import com.moonDark.block.PylonBlock;
import com.moonDark.block.TransmitterStructure;
import com.moonDark.block.TransmitterBlockEntity;
import com.moonDark.client.domain.DomainAppear;
import com.moonDark.client.domain.DomainRts;
import com.moonDark.client.domain.DomainScreen;
import com.moonDark.domain.Building;
import com.moonDark.domain.BuildingType;
import com.moonDark.domain.Domain;
import com.moonDark.domain.DomainLogic;
import com.moonDark.domain.DomainManager;
import com.moonDark.domain.DomainResource;
import com.moonDark.domain.DomainTransfer;
import com.moonDark.player.MonarchManager;
import com.moonDark.playerclass.PlayerClass;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowRecord;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Сценарий «domain» (правки 7): владения открываются на 10 уровне Монарха; вход сразу ставит в режим
 * камеры (тело стоит на площадке, камера сверху, блоки острова вылетают снизу); стройка Шахты
 * силами тени-рабочего, производство Тёмной материи; рабочий не призывается в бой; Передатчик в
 * обычном мире переносит ресурсы на склад без потерь и копий, со сбором материи, ступенями
 * постройки и портом для воронок; выдача со склада. Снимки: появление, камера, призрак,
 * стройка, окна склада и рабочих, три облика Передатчика и его ступени, окно Передатчика.
 */
final class DomainScenario {

    private DomainScenario() {
    }

    private static final Vec3 HOME = new Vec3(3.5, -60, 7.5);
    /** Передатчик проверки — в обычном мире, у дома. */
    private static final BlockPos TX = new BlockPos(9, -60, 7);
    /** Порт через цепочку: второй порт за основанием ступени III, воронки у него. */
    private static final BlockPos PORT = TX.east(2);
    /** Витрина обликов и ступеней. */
    private static final int SHOW_Z = 24;

    private static int mineId = -1;
    private static int forgeId = -1, transId = -1;
    private static long goods0;

    private static void clickOrder(DomainScreen screen, String item) {
        int[] at = screen.debugCell(item);
        if (at == null) throw new IllegalStateException("В списке нет " + item);
        screen.mouseClicked(at[0], at[1], 0);
    }

    private static void clickStart(DomainScreen screen) {
        int[] at = screen.debugStartButton();
        screen.mouseClicked(at[0], at[1], 0);
    }

    private static long stone0, dm0, wood0;
    private static String workerId = "";

    private static DomainManager.Plot plot(ServerPlayer p) {
        return DomainManager.get(p.server).plotFor(p.getUUID());
    }

    private static String state(ServerPlayer p) {
        DomainManager.Plot plot = DomainManager.get(p.server).existing(p.getUUID());
        return "мир=" + p.level().dimension().location() + String.format(" поз=%.1f,%.1f,%.1f", p.getX(), p.getY(), p.getZ())
                + " rts=" + Domain.inRts(p) + "/" + DomainRts.active()
                + " участок=" + (plot == null ? "нет" : "#" + plot.index() + " зданий " + plot.buildings.size()
                + " склад " + storage(plot))
                + " воины=" + ArmyManager.getArmy(p).getEliteWarriors().stream().map(m -> m.level().dimension().location().getPath()).toList();
    }

    private static String storage(DomainManager.Plot plot) {
        StringBuilder sb = new StringBuilder();
        for (DomainResource r : DomainResource.values()) {
            long n = plot.storage.get(r);
            if (n > 0) sb.append(r.name().toLowerCase()).append('=').append(n).append(' ');
        }
        return sb.toString().trim();
    }

    private static Building mine(ServerPlayer p) {
        return plot(p).buildings.get(mineId);
    }

    private static String mineState(ServerPlayer p) {
        Building b = mine(p);
        return b == null ? "шахты нет" : "уровень " + b.level + " → " + b.targetLevel + " работа " + String.format("%.1f", b.progress)
                + " рабочих " + b.workers.size() + " буфер " + String.format("%.2f", b.buffer) + "; " + state(p);
    }

    private static int matched0;

    /** Сколько блоков чертежа Шахты 1 уровня уже стоит на своих местах. */
    private static int builtBlocks(ServerPlayer p) {
        Building b = mine(p);
        BlockPos o = b.origin(plot(p).center());
        int n = 0;
        for (var e : com.moonDark.domain.BuildingBlueprints.get(BuildingType.MINE, 1, b.rotation).blocks().entrySet()) {
            if (p.level().getBlockState(o.offset(e.getKey())).equals(e.getValue())) n++;
        }
        return n;
    }

    private static TransmitterBlockEntity tx(ServerPlayer p) {
        return p.server.overworld().getBlockEntity(TX) instanceof TransmitterBlockEntity be ? be : null;
    }

    private static String txState(ServerPlayer p) {
        TransmitterBlockEntity be = tx(p);
        if (be == null) return "Передатчика нет";
        int in = 0, out = 0;
        for (int i = 0; i < TransmitterBlockEntity.SLOTS; i++) {
            in += be.input().getStackInSlot(i).getCount();
            out += be.outputView().getStackInSlot(i).getCount();
        }
        return "ступень " + be.tier() + " вход " + in + " выход " + out + " предоплата " + be.prepaid()
                + " склад " + storage(plot(p));
    }

    /** Курсор в точку острова (смещение от центра), чтобы призрак встал туда. */
    private static void cursorAt(Minecraft mc, double dx, double dz) {
        BlockPos c = com.moonDark.domain.DomainClientState.center();
        double[] s = DomainRts.project(new Vec3(c.getX() + 0.5 + dx, c.getY(), c.getZ() + 0.5 + dz));
        if (s != null) GrowthScenario.cursor(mc, s[0], s[1]);
    }

    private static void centerCursor(Minecraft mc) {
        GrowthScenario.cursor(mc, mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0);
    }

    private static void set(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_ALL);
    }

    /** Передатчик с постройкой ступени: 1 — один, 2 — с пилонами, 3 — ещё и с камнем алтаря. */
    private static void showcase(ServerLevel level, BlockPos at, Block core, int tier) {
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-2, 0, -2), at.offset(2, 3, 2))) set(level, pos, Blocks.AIR.defaultBlockState());
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-2, -1, -2), at.offset(2, -1, 2))) set(level, pos, Blocks.SMOOTH_STONE.defaultBlockState());
        set(level, at, core.defaultBlockState());
        TransmitterStructure.build(level, at, tier);
    }

    /** Очистить площадку витрины: светлый пол для контраста. */
    private static ServerLevel clearShowcase(ServerPlayer p) {
        ServerLevel level = p.server.overworld();
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(12, -60, SHOW_Z - 5), new BlockPos(44, -55, SHOW_Z + 5))) {
            set(level, pos, Blocks.AIR.defaultBlockState());
        }
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(12, -61, SHOW_Z - 5), new BlockPos(44, -61, SHOW_Z + 5))) {
            set(level, pos, Blocks.SMOOTH_STONE.defaultBlockState());
        }
        // Забредшие животные заслоняют вид
        level.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class,
                new net.minecraft.world.phys.AABB(0, -64, SHOW_Z - 30, 60, -40, SHOW_Z + 30)).forEach(net.minecraft.world.entity.Entity::discard);
        return level;
    }

    /** Встать в точку съёмки: в полёте, чтобы не упасть до снимка. */
    private static void view(ServerPlayer p, double x, double y, double z, float yaw, float pitch) {
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        p.connection.teleport(x, y, z, yaw, pitch);
    }

    static void build(ScenarioRunner r) {
        r.server("Монарх 20 уровня с воином на поле", p -> {
            PlayerClasses.assign(p, PlayerClass.MONARCH);
            MonarchManager.setLevel(p, 20);
            p.teleportTo(p.server.overworld(), HOME.x, HOME.y, HOME.z, 90, 0);
            var army = ArmyManager.getArmy(p);
            army.clearCollection();
            Mob zombie = EntityType.ZOMBIE.create(p.level());
            zombie.moveTo(HOME.x + 2, HOME.y, HOME.z, 0, 0);
            Mob w = ShadowConversion.convert(zombie, p);
            zombie.discard();
            army.saveToCollection(w);
            army.summonAllEliteAtPlayer(p);
            workerId = army.getAllRecords().iterator().next().getId();
        });
        r.server("узел не изучен: H", Domain::toggle);
        r.expect("без узла «Владения» вход закрыт", 10, p -> p.level().dimension() == Level.OVERWORLD, DomainScenario::state);
        r.client("курсор в центр, русский язык", mc -> {
            centerCursor(mc);
            mc.getLanguageManager().setSelected("ru_ru");
            mc.reloadResourcePacks();
        });
        r.waitTicks(80);
        r.server("изучить «Владения», H", p -> {
            if (!com.moonDark.player.tree.PlayerTree.learn(p, com.moonDark.player.tree.PlayerTreeNode.DOMAIN)) r.fail("узел «Владения»", "не изучается");
            MonarchManager.syncToClient(p);
            Domain.toggle(p);
        });
        r.expect("узел изучен — сразу режим камеры, тело на площадке над Замком", 40, p -> DomainManager.isDomainLevel(p.level())
                && Domain.inRts(p) && p.position().distanceTo(Vec3.atBottomCenterOf(plot(p).center().above(Domain.PARK_HEIGHT))) < 1.5,
                DomainScenario::state);
        r.expect("клиент: камера сверху, окно владений", 40, p -> DomainRts.active()
                && Minecraft.getInstance().screen instanceof DomainScreen
                && Minecraft.getInstance().getCameraEntity() != Minecraft.getInstance().player, DomainScenario::state);
        r.expect("блоки острова вылетают снизу", 120, p -> DomainAppear.running() && DomainAppear.blackout() < 0.3F, DomainScenario::state);
        r.waitTicks(8);
        r.shot("appear_1");
        r.waitTicks(14);
        r.shot("appear_2");
        r.expect("появление закончилось", 200, p -> !DomainAppear.running(), DomainScenario::state);
        r.expect("Замок 1 уровня и стартовая материя", 5, p -> {
            DomainManager.Plot plot = plot(p);
            return plot.castleLevel() == 1 && plot.storage.get(DomainResource.DARK_MATTER) == DomainTransfer.STARTER_DARK_MATTER
                    && !p.level().getBlockState(plot.center().above(1)).isAir();
        }, DomainScenario::state);
        r.waitTicks(30);
        r.shot("rts");
        r.expect("воин вернулся в коллекцию (в бой из владений не идёт)", 40, p -> ArmyManager.getArmy(p).getEliteWarriors().stream()
                .noneMatch(m -> m.isAlive() && m.level() == p.level()), DomainScenario::state);

        // ===== Постройка =====
        r.server("ресурсы на складе", p -> {
            DomainManager.Plot plot = plot(p);
            plot.storage.add(DomainResource.WOOD, 300, Long.MAX_VALUE);
            plot.storage.add(DomainResource.STONE, 300, Long.MAX_VALUE);
            DomainLogic.changed(p.server, plot);
        });
        r.server("занятое место — нельзя", p -> {
            Component e = DomainLogic.placeError(plot(p), BuildingType.MINE, 0, 0, 0, false);
            Component e2 = DomainLogic.placeError(plot(p), BuildingType.MINE, 40, 0, 0, false);
            Component e3 = DomainLogic.placeError(plot(p), BuildingType.BARRACKS, 15, 0, 0, false);
            if (e != null && e.getString().equals(Component.translatable("message.moon_dark.domain.occupied").getString())
                    && e2 != null && e3 != null) {
                r.ok("проверка места: занято, за краем, Замок мал", e.getString() + " | " + e2.getString() + " | " + e3.getString());
            } else {
                r.fail("проверка места: занято, за краем, Замок мал", e + " | " + e2 + " | " + e3);
            }
        });
        r.client("призрак Шахты: нельзя (на Замке)", mc -> {
            DomainRts.debugFocus(8, 0, 48, 180);
            if (mc.screen instanceof DomainScreen s) s.debugPlacing(BuildingType.MINE, 0);
        });
        r.waitTicks(30);
        r.client("курсор на Замок", mc -> cursorAt(mc, 0, 0));
        r.waitTicks(4);
        r.shot("ghost_invalid");
        r.client("курсор на свободное место", mc -> cursorAt(mc, 16, 0));
        r.waitTicks(4);
        r.shot("ghost_valid");
        r.client("поставить Шахту", mc -> {
            if (mc.screen instanceof DomainScreen s) {
                s.debugPlacing(null, 0);
                s.debugPlace(BuildingType.MINE, 16, 0, 0);
            }
            centerCursor(mc);
        });
        r.expect("Шахта заложена, ресурсы списаны", 20, p -> {
            for (Building b : plot(p).buildings.values()) {
                if (b.type == BuildingType.MINE) {
                    mineId = b.id;
                    return b.level == 0 && b.targetLevel == 1 && plot(p).storage.get(DomainResource.WOOD) == 300 - 37;
                }
            }
            return false;
        }, DomainScenario::state);
        r.waitTicks(45);
        r.expect("без рабочих стройка стоит", 2, p -> mine(p).progress == 0, DomainScenario::mineState);
        r.server("тень — рабочим на Шахту", p -> {
            matched0 = builtBlocks(p);
            Component e = DomainLogic.assign(p, workerId, mineId);
            if (e != null) r.fail("назначение рабочего", e.getString());
        });
        r.expect("рабочий назначен, помечен «работает»", 5, p -> {
            ShadowRecord rec = ArmyManager.getArmy(p).getFromCollection(workerId);
            return rec != null && rec.isWorking() && mine(p).workers.size() == 1;
        }, DomainScenario::mineState);
        r.expect("стройка идёт, блоки встают", 100, p -> mine(p).progress >= 3 && builtBlocks(p) > matched0, p -> mineState(p) + " блоков " + matched0 + " → " + builtBlocks(p));
        r.client("выбрать Шахту, окно рабочих", mc -> {
            DomainRts.debugFocus(16, 0, 36, 200);
            if (mc.screen instanceof DomainScreen s) s.debugSelect(mineId, true);
        });
        r.waitTicks(40);
        r.shot("mine_building");
        r.server("ускорить стройку", p -> mine(p).progress = 43);
        r.expect("Шахта 1 уровня построена", 80, p -> mine(p).level == 1 && !mine(p).constructing(), DomainScenario::mineState);
        r.client("значки над зданием", mc -> {
            if (mc.screen instanceof DomainScreen s) s.debugSelect(mineId, false);
        });
        r.waitTicks(20);
        r.shot("mine_built");
        r.server("Шахта копит материю", p -> {
            dm0 = plot(p).storage.get(DomainResource.DARK_MATTER);
            mine(p).buffer = 0.97;
        });
        r.expect("Шахта добыла Тёмную материю", 60, p -> plot(p).storage.get(DomainResource.DARK_MATTER) > dm0, DomainScenario::mineState);
        // Рабочий у Шахты (правки 8): кукла шахтёра в штольне
        r.client("рабочий у Шахты", mc -> {
            DomainRts.debugFocus(16, 0, 18, 140);
            if (mc.screen instanceof DomainScreen s) s.debugSelect(-1, false);
        });
        r.waitTicks(40);
        r.shot("workers_mine");
        r.client("куклы у Шахты", mc -> r.ok("куклы рабочих (Шахта)", com.moonDark.client.domain.DomainWorkersRender.debugState()));
        // Кузня (правки 8): заказ снаряжения → предмет на складе
        r.server("Кузня 3 уровня, рабочий — в Кузню", p -> {
            DomainManager.Plot plot = plot(p);
            Building f = new Building(plot.nextBuildingId(), BuildingType.FORGE, -16, 0, 0);
            f.targetLevel = 3;
            plot.buildings.put(f.id, f);
            forgeId = f.id;
            DomainLogic.finishAll(p.server, plot);
            for (DomainResource res : DomainResource.values()) plot.storage.add(res, 500, plot.capacity(false));
            Component e = DomainLogic.assign(p, workerId, forgeId);
            if (e != null) r.fail("рабочий в Кузню", e.getString());
            DomainLogic.debugSpeed = 40;
            Component t = DomainLogic.setTransmute(p, forgeId, "moon_dark:dusk_sword");
            if (t != null) r.fail("заказ Кузне", t.getString());
            Component locked = DomainLogic.setTransmute(p, forgeId, "moon_dark:legate_helmet");
            if (locked != null) r.ok("закрытое уровнем не куётся", locked.getString());
            else r.fail("закрытое уровнем не куётся", "заказ принят");
            DomainLogic.setTransmute(p, forgeId, "moon_dark:dusk_sword");
        });
        r.expect("Кузня выковала Сумеречный меч на склад", 120, p -> plot(p).storage.goods(com.moonDark.item.ShadowGear.ITEMS
                .get(com.moonDark.item.ShadowGear.Grade.DUSK).get(com.moonDark.item.ShadowGear.Piece.SWORD).get()) >= 1, DomainScenario::state);
        r.server("скорость обратно", p -> DomainLogic.debugSpeed = 1);
        r.client("Кузня: карточка, панель, рабочий", mc -> {
            DomainRts.debugFocus(-16, 0, 2, 120);
            if (mc.screen instanceof DomainScreen s) s.debugForge(forgeId);
        });
        r.waitTicks(40);
        r.shot("forge_panel");
        // Заказ настоящими щелчками (правки 4): раньше фон панели съедал щелчки, и заказ не уходил
        r.server("остановить Кузню", p -> DomainLogic.setTransmute(p, forgeId, ""));
        r.waitTicks(10);
        r.client("щелчок по топору", mc -> clickOrder((DomainScreen) mc.screen, "moon_dark:dusk_axe"));
        r.waitTicks(5);
        r.client("ввести 2", mc -> mc.screen.charTyped('2', 0));
        r.waitTicks(5);
        r.shot("forge_order");
        r.client("щелчок «Начать»", mc -> clickStart((DomainScreen) mc.screen));
        r.expect("заказ на 2 топора дошёл до сервера", 40, p -> {
            Building f = plot(p).buildings.get(forgeId);
            return f.transmuteTarget.equals("moon_dark:dusk_axe") && f.orderTotal == 2;
        }, p -> plot(p).buildings.get(forgeId).transmuteTarget + " × " + plot(p).buildings.get(forgeId).orderTotal);
        r.server("ускорить", p -> DomainLogic.debugSpeed = 200);
        r.expect("заказ выполнен ровно", 400, p -> plot(p).buildings.get(forgeId).transmuteTarget.isEmpty()
                && plot(p).storage.goods(com.moonDark.item.ShadowGear.ITEMS.get(com.moonDark.item.ShadowGear.Grade.DUSK)
                .get(com.moonDark.item.ShadowGear.Piece.AXE).get()) == 2, DomainScenario::state);
        // Трансмутатор — тем же путём
        r.server("Трансмутатор, рабочий — в него", p -> {
            DomainManager.Plot plot = plot(p);
            Building t = new Building(plot.nextBuildingId(), BuildingType.TRANSMUTER, 0, 18, 0);
            t.targetLevel = 1;
            plot.buildings.put(t.id, t);
            transId = t.id;
            DomainLogic.finishAll(p.server, plot);
            Component e = DomainLogic.assign(p, workerId, transId);
            if (e != null) r.fail("рабочий в Трансмутатор", e.getString());
            goods0 = plot.storage.goods(Items.EMERALD);
        });
        r.waitTicks(10);
        r.client("окно Трансмутатора", mc -> ((DomainScreen) mc.screen).debugTransmute(transId));
        r.waitTicks(10);
        r.client("щелчок по изумруду", mc -> clickOrder((DomainScreen) mc.screen, "minecraft:emerald"));
        r.waitTicks(5);
        r.client("ввести 3", mc -> mc.screen.charTyped('3', 0));
        r.waitTicks(5);
        r.shot("transmute_order");
        r.client("щелчок «Начать»", mc -> clickStart((DomainScreen) mc.screen));
        r.expect("Трансмутатор сделал 3 изумруда", 400, p -> plot(p).storage.goods(Items.EMERALD) == goods0 + 3, DomainScenario::state);
        r.server("скорость и рабочий обратно", p -> {
            DomainLogic.debugSpeed = 1;
            DomainLogic.assign(p, workerId, forgeId);
            DomainLogic.setTransmute(p, forgeId, "moon_dark:dusk_sword");
        });
        r.client("Кузня без панели — рабочий у наковальни", mc -> {
            if (mc.screen instanceof DomainScreen s) s.debugSelect(-1, false);
            DomainRts.debugFocus(-16, 0, 6, 60);
        });
        r.waitTicks(30);
        r.shot("workers_forge");
        r.client("куклы у Кузни", mc -> r.ok("куклы рабочих (Кузня)", com.moonDark.client.domain.DomainWorkersRender.debugState()));
        r.server("рабочий обратно в Шахту", p -> DomainLogic.assign(p, workerId, mineId));
        r.server("призыв всех: рабочий не идёт", p -> {
            var army = ArmyManager.getArmy(p);
            army.summonAllEliteAtPlayer(p);
            boolean onField = army.getEliteWarriors().stream().anyMatch(m -> workerId.equals(com.moonDark.army.Warriors.recordId(m)));
            if (onField) r.fail("рабочего нельзя призвать", "рабочий на поле");
            else r.ok("рабочего нельзя призвать", "на поле " + army.getEliteWarriors().size());
        });
        r.client("окно склада", mc -> {
            if (mc.screen instanceof DomainScreen s) s.debugStorage();
        });
        r.waitTicks(10);
        r.shot("storage");
        r.server("тело сдвинули с площадки", p -> p.teleportTo(p.getX() + 60, 20, p.getZ()));
        r.expect("тело возвращается на площадку", 60, p -> DomainManager.isDomainLevel(p.level())
                && p.position().distanceTo(Vec3.atBottomCenterOf(plot(p).center().above(Domain.PARK_HEIGHT))) < 1.5, DomainScenario::state);
        r.server("H ещё раз", Domain::toggle);
        r.expect("вернулся туда, откуда ушёл", 40, p -> p.level().dimension() == Level.OVERWORLD
                && p.position().distanceTo(HOME) < 1.5, DomainScenario::state);
        r.expect("клиент: обычная камера", 40, p -> !DomainRts.active() && Minecraft.getInstance().getCameraEntity() == Minecraft.getInstance().player
                && !(Minecraft.getInstance().screen instanceof DomainScreen), DomainScenario::state);

        // ===== Передатчик =====
        r.server("Передатчик у дома", p -> {
            ServerLevel level = p.server.overworld();
            showcase(level, TX, ModBlocks.TRANSMITTER.get(), 1);
            Component e = DomainTransfer.register(level, TX, p.getUUID());
            if (e != null) r.fail("привязка Передатчика", e.getString());
            tx(p).setOwner(p);
            DomainManager.Plot plot = plot(p);
            stone0 = plot.storage.get(DomainResource.STONE);
            dm0 = plot.storage.get(DomainResource.DARK_MATTER);
            ItemStack named = new ItemStack(Items.COBBLESTONE, 5);
            named.set(DataComponents.CUSTOM_NAME, Component.literal("особый"));
            ItemStack rest = tx(p).input().insertItem(0, named, false);
            if (rest.getCount() == 5) r.ok("предмет с данными не принимается", "вернулось " + rest.getCount());
            else r.fail("предмет с данными не принимается", "вернулось " + rest.getCount());
            tx(p).input().insertItem(0, new ItemStack(Items.COBBLESTONE, 64), false);
            ItemStack dirt = tx(p).input().insertItem(1, new ItemStack(Items.DIRT, 3), false);
            if (dirt.getCount() == 3) r.ok("не ресурс владений не принимается", "земля вернулась");
            else r.fail("не ресурс владений не принимается", "вернулось " + dirt.getCount());
        });
        r.expect("ступень I: передача идёт по одному", 60, p -> tx(p).tier() == 1
                && plot(p).storage.get(DomainResource.STONE) > stone0 && plot(p).storage.get(DomainResource.STONE) < stone0 + 10, DomainScenario::txState);
        r.server("пилоны в один блок — ступень не растёт", p -> {
            for (int sx = -2; sx <= 2; sx += 4)
                for (int sz = -2; sz <= 2; sz += 4) set(p.server.overworld(), TX.offset(sx, 0, sz), ModBlocks.TRANSMITTER_PYLON.get().defaultBlockState());
        });
        r.waitTicks(50);
        r.server("ступень I при низких пилонах", p -> {
            if (tx(p).tier() == 1) r.ok("пилон в один блок не засчитан", "ступень " + tx(p).tier());
            else r.fail("пилон в один блок не засчитан", "ступень " + tx(p).tier());
        });
        r.server("пилоны в два блока", p -> {
            for (int sx = -2; sx <= 2; sx += 4)
                for (int sz = -2; sz <= 2; sz += 4) {
                    BlockPos top = TX.offset(sx, 1, sz);
                    p.server.overworld().setBlock(top, Block.updateFromNeighbourShapes(ModBlocks.TRANSMITTER_PYLON.get().defaultBlockState(),
                            p.server.overworld(), top), Block.UPDATE_ALL);
                }
            BlockState low = p.server.overworld().getBlockState(TX.offset(2, 0, 2)), high = p.server.overworld().getBlockState(TX.offset(2, 1, 2));
            if (low.getValue(PylonBlock.PART) == PylonBlock.Part.BOTTOM && high.getValue(PylonBlock.PART) == PylonBlock.Part.TOP)
                r.ok("части пилона по соседям", low.getValue(PylonBlock.PART) + "/" + high.getValue(PylonBlock.PART));
            else r.fail("части пилона по соседям", low.getValue(PylonBlock.PART) + "/" + high.getValue(PylonBlock.PART));
        });
        r.expect("ступень II", 60, p -> tx(p).tier() == 2, DomainScenario::txState);
        r.server("основание из камня алтаря", p -> {
            for (BlockPos pos : BlockPos.betweenClosed(TX.offset(-1, -1, -1), TX.offset(1, -1, 1))) set(p.server.overworld(), pos, ModBlocks.ALTAR_STONE.get().defaultBlockState());
        });
        r.expect("ступень III", 60, p -> tx(p).tier() == 3, DomainScenario::txState);
        r.expect("64 камня на складе, ни больше, ни меньше; земля не ушла", 200, p -> {
            int in = 0;
            for (int i = 0; i < TransmitterBlockEntity.SLOTS; i++) {
                ItemStack s = tx(p).input().getStackInSlot(i);
                if (s.is(Items.COBBLESTONE)) in += s.getCount();
            }
            return in == 0 && plot(p).storage.get(DomainResource.STONE) == stone0 + 64;
        }, DomainScenario::txState);
        r.server("плата: 2 материи за 64 предмета", p -> {
            long paid = dm0 - plot(p).storage.get(DomainResource.DARK_MATTER);
            if (paid == 2 && tx(p).prepaid() == 0) r.ok("плата: 1 материя за 32 предмета", "плата " + paid);
            else r.fail("плата: 1 материя за 32 предмета", "плата " + paid + " предоплата " + tx(p).prepaid());
        });
        r.server("порт и воронки", p -> {
            ServerLevel level = p.server.overworld();
            wood0 = plot(p).storage.get(DomainResource.WOOD);
            set(level, TX.east(), ModBlocks.TRANSMITTER_PORT.get().defaultBlockState());
            set(level, PORT, ModBlocks.TRANSMITTER_PORT.get().defaultBlockState());
            set(level, PORT.above(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
            set(level, PORT.below(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.EAST));
            set(level, PORT.below().east(), Blocks.CHEST.defaultBlockState());
            if (level.getBlockEntity(PORT.above()) instanceof HopperBlockEntity h) h.setItem(0, new ItemStack(Items.OAK_LOG, 16));
        });
        r.expect("воронка сверху через цепочку портов кладёт на склад, ступень III цела", 300, p -> plot(p).storage.get(DomainResource.WOOD) == wood0 + 16
                && tx(p).tier() == 3,
                DomainScenario::txState);
        r.server("выдать со склада 20 камня", p -> {
            stone0 = plot(p).storage.get(DomainResource.STONE);
            Component e = DomainTransfer.requestWithdraw(p, "minecraft:stone", 20);
            if (e != null) r.fail("выдача со склада", e.getString());
        });
        r.expect("выданное уходит воронкой снизу; склад уменьшился ровно на 20", 400, p -> {
            int got = 0;
            if (p.server.overworld().getBlockEntity(PORT.below().east()) instanceof net.minecraft.world.Container c) {
                for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(Items.STONE)) got += c.getItem(i).getCount();
            }
            return got == 20 && plot(p).storage.get(DomainResource.STONE) == stone0 - 20;
        }, DomainScenario::txState);
        r.server("окно Передатчика", p -> {
            p.teleportTo(TX.getX() + 0.5, TX.getY(), TX.getZ() - 3.5);
            p.getInventory().add(new ItemStack(Items.COBBLESTONE, 40));
            p.getInventory().add(new ItemStack(Items.OAK_LOG, 12));
            p.openMenu(tx(p), TX);
        });
        r.waitTicks(20);
        r.shot("transmitter_ui");
        r.server("закрыть окно", ServerPlayer::closeContainer);
        // Сборка: Алтарь без одного пилона и с чужим блоком на месте камня — чек-лист, схема и призрак
        r.server("недостроенный Алтарь рядом", p -> {
            ServerLevel level = p.server.overworld();
            BlockPos a = TX.offset(0, 0, 10);
            showcase(level, a, ModBlocks.TRANSMITTER.get(), 1);
            set(level, a.offset(2, 0, 2), ModBlocks.TRANSMITTER_PYLON.get().defaultBlockState());
            set(level, a.offset(-2, 0, 2), Blocks.COBBLESTONE.defaultBlockState());
            if (level.getBlockEntity(a) instanceof TransmitterBlockEntity be) {
                be.setOwner(p);
                p.teleportTo(a.getX() + 0.5, a.getY(), a.getZ() - 4.5);
                p.setYRot(0);
                p.setXRot(35);
                p.openMenu(be, a);
            }
        });
        r.waitTicks(10);
        r.client("вкладка «Сборка» и призрак", mc -> {
            if (mc.screen instanceof com.moonDark.client.gui.TransmitterScreen ts) ts.showAssembly();
            com.moonDark.client.TransmitterGhost.toggle(TX.offset(0, 0, 10));
        });
        r.waitTicks(10);
        r.shot("transmitter_assembly");
        r.server("закрыть окно сборки", ServerPlayer::closeContainer);
        r.waitTicks(10);
        r.shot("transmitter_ghost");
        r.client("убрать призрак", mc -> com.moonDark.client.TransmitterGhost.toggle(TX.offset(0, 0, 10)));

        // ===== Витрина обликов и ступеней (снимки для выбора) =====
        r.client("снимки без интерфейса", mc -> {
            mc.options.hideGui = true;
            mc.getToasts().clear();
            mc.gui.getChat().clearMessages(false);
        });
        r.server("витрина: блоки Алтаря", p -> {
            ServerLevel level = clearShowcase(p);
            set(level, new BlockPos(22, -60, SHOW_Z), ModBlocks.TRANSMITTER_PYLON.get().defaultBlockState());
            set(level, new BlockPos(25, -60, SHOW_Z), ModBlocks.TRANSMITTER_PYLON.get().defaultBlockState());
            set(level, new BlockPos(25, -59, SHOW_Z), Block.updateFromNeighbourShapes(ModBlocks.TRANSMITTER_PYLON.get().defaultBlockState(), level, new BlockPos(25, -59, SHOW_Z)));
            set(level, new BlockPos(28, -60, SHOW_Z), ModBlocks.TRANSMITTER.get().defaultBlockState());
            set(level, new BlockPos(31, -60, SHOW_Z), ModBlocks.ALTAR_STONE.get().defaultBlockState());
            set(level, new BlockPos(34, -60, SHOW_Z), ModBlocks.TRANSMITTER_PORT.get().defaultBlockState());
            view(p, 28.5, -58.2, SHOW_Z + 6.5, 180, 24);
        });
        r.waitTicks(30);
        r.shot("transmitter_blocks");
        r.server("витрина: ступени I, II, III", p -> {
            ServerLevel level = clearShowcase(p);
            int[] xs = {18, 28, 38};
            for (int t = 1; t <= 3; t++) {
                BlockPos at = new BlockPos(xs[t - 1], -60, SHOW_Z);
                showcase(level, at, ModBlocks.TRANSMITTER.get(), t);
            }
            view(p, 28.5, -53.5, SHOW_Z + 13.5, 180, 30);
        });
        r.waitTicks(30);
        r.shot("transmitter_tiers");
        r.server("витрина: собранный Алтарь вблизи", p -> {
            ServerLevel level = clearShowcase(p);
            BlockPos a = new BlockPos(28, -60, SHOW_Z);
            showcase(level, a, ModBlocks.TRANSMITTER.get(), 3);
            set(level, a.offset(3, 0, 0), ModBlocks.TRANSMITTER_PORT.get().defaultBlockState());
            view(p, 28.5, -56.5, SHOW_Z + 6.5, 180, 30);
        });
        r.waitTicks(60);
        r.shot("transmitter_altar");
        r.server("Передатчик с цепочкой портов и воронками", p -> {
            clearShowcase(p);
            view(p, TX.getX() + 7.5, -57.2, TX.getZ() + 0.5, 90, 26);
        });
        r.waitTicks(30);
        r.shot("transmitter_ports");
        r.client("интерфейс обратно", mc -> mc.options.hideGui = false);
        r.server("убрать витрину", p -> {
            clearShowcase(p);
            p.getAbilities().flying = false;
            p.getAbilities().mayfly = p.isCreative();
            p.onUpdateAbilities();
        });

        // ===== Прочее =====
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
        r.client("английский язык", mc -> {
            mc.getLanguageManager().setSelected("en_us");
            mc.reloadResourcePacks();
        });
        r.waitTicks(60);
        // ===== Галерея зданий (правки 8, аудит облика): уровни 1, 4, 7, 10 каждого здания в ряд =====
        r.client("галерея без интерфейса", mc -> mc.options.hideGui = true);
        for (BuildingType type : BuildingType.values()) {
            r.server("галерея: " + type.id(), p -> {
                ServerLevel level = p.server.overworld();
                int[] levels = {1, 4, 7, 10};
                int gx = 200, gz = 200;
                for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(gx - 16, -61, gz - 24), new BlockPos(gx + 86, -20, gz + 24))) {
                    level.setBlock(pos, pos.getY() == -61 ? Blocks.SMOOTH_STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                for (int i = 0; i < levels.length; i++) {
                    BlockPos origin = new BlockPos(gx + i * 24, -60, gz);
                    for (var e : com.moonDark.domain.BuildingBlueprints.get(type, levels[i], 0).blocks().entrySet()) {
                        level.setBlock(origin.offset(e.getKey()), e.getValue(), Block.UPDATE_CLIENTS);
                    }
                }
                view(p, gx + 36.5, -42, gz + 34, 180, 26);
            });
            r.waitTicks(70);
            r.shot("gallery_" + type.id());
            // Крупно 10 уровень: силуэт и детали
            r.server("галерея крупно: " + type.id(), p -> view(p, 200 + 72.5 - 9, -48, 200 + 15, 210, 28));
            r.waitTicks(20);
            r.shot("gallery_" + type.id() + "_10");
        }
        r.client("галерея: интерфейс обратно", mc -> mc.options.hideGui = false);
        r.server("уборка", p -> {
            PlayerClasses.assign(p, PlayerClass.MONARCH);
            DomainLogic.unassign(p, workerId);
            ArmyManager.getArmy(p).returnAllEliteToCollection();
        });
    }
}
