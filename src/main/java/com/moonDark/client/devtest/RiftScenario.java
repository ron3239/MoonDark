package com.moonDark.client.devtest;

import com.moonDark.army.ShadowConversion;
import com.moonDark.army.Warriors;
import com.moonDark.config.MoonDarkConfig;
import com.moonDark.player.MonarchManager;
import com.moonDark.playerclass.PlayerClass;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.rift.RiftEntity;
import com.moonDark.rift.RiftDungeon;
import com.moonDark.rift.RiftRoom;
import com.moonDark.rift.RiftInstance;
import com.moonDark.rift.RiftManager;
import com.moonDark.rift.RiftSpawner;
import com.moonDark.rift.RiftStage;
import com.moonDark.rift.RiftTheme;
import com.moonDark.stats.ArmyManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Сценарий «rift» (этап 4.1): трещина и её проверки входа (класс, стадия), отсчёт и сброс,
 * перенос в измерение разломов, «занят», запрет жемчуга и кровати, возрождение в начале разлома,
 * выход и закрытие с очисткой слота, временные воины исчезают, жизнь нетронутой трещины,
 * естественное появление (кровать, расстояние между разломами, предел вокруг игрока).
 */
final class RiftScenario {

    private RiftScenario() {
    }

    private static UUID entryId;
    private static Vec3 beforePearl;
    private static UUID tempWarrior;
    private static BlockPos lastStart;

    private static void command(ServerPlayer p, String command) {
        p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withSuppressedOutput().withPermission(4), command);
    }

    private static List<RiftEntity> rifts(ServerPlayer p) {
        ServerLevel overworld = p.server.overworld();
        return overworld.getEntitiesOfClass(RiftEntity.class, new net.minecraft.world.phys.AABB(-300, -100, -300, 300, 100, 300),
                r -> !r.isExit());
    }

    private static RiftEntity entry(ServerPlayer p) {
        return entryId == null ? null : (RiftEntity) p.server.overworld().getEntity(entryId);
    }

    private static RiftManager manager(ServerPlayer p) {
        return RiftManager.get(p.server);
    }

    private static String state(ServerPlayer p) {
        RiftEntity e = entry(p);
        RiftInstance i = manager(p).instanceOf(p.getUUID());
        return "мир=" + p.level().dimension().location() + String.format(" поз=%.1f,%.1f,%.1f", p.getX(), p.getY(), p.getZ())
                + " трещина=" + (e == null ? "нет" : e.state() + "/группа " + e.partySize() + "/отсчёт " + e.countdownTicks())
                + " разлом=" + (i == null ? "нет" : "#" + i.id() + " слот " + i.slot() + " участников " + i.participants().size())
                + " всего разломов=" + manager(p).instances().size();
    }

    private static void clearRifts(ServerPlayer p) {
        rifts(p).forEach(RiftEntity::discard);
    }

    private static RiftInstance inst(ServerPlayer p) {
        return manager(p).instanceOf(p.getUUID());
    }

    /** Боевые комнаты (без зала босса). */
    private static List<RiftRoom> rooms(ServerPlayer p) {
        return RiftDungeon.combatRooms(inst(p));
    }

    private static RiftRoom bossRoom(ServerPlayer p) {
        return RiftDungeon.bossRoom(inst(p));
    }

    private static long bosses(ServerPlayer p) {
        return RiftDungeon.layout(inst(p)).stream().filter(RiftRoom::boss).count();
    }

    /** Первая комната, у которой есть выходы вглубь (у тупиков их нет). */
    private static RiftRoom gatedRoom(ServerPlayer p) {
        return rooms(p).stream().filter(r -> !r.gates().isEmpty()).findFirst().orElse(rooms(p).get(0));
    }

    private static boolean gatesAre(ServerPlayer p, RiftRoom room, java.util.function.Predicate<net.minecraft.world.level.block.state.BlockState> test) {
        for (RiftRoom.Gate gate : room.gates()) {
            for (BlockPos pos : gate.opening()) if (!test.test(p.level().getBlockState(pos))) return false;
        }
        return true;
    }

    /** Войти в комнату: свободная клетка на полу внутри, ближе к середине. */
    private static void enterRoom(ServerPlayer p, RiftRoom room) {
        var box = room.box();
        BlockPos c = room.center();
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(box.minX() + 2, box.minY() + 1, box.minZ() + 2, box.maxX() - 2, box.maxY() - 2, box.maxZ() - 2)) {
            if (!p.level().getBlockState(pos).isAir() || !p.level().getBlockState(pos.above()).isAir()) continue;
            if (!p.level().getBlockState(pos.below()).isSolidRender(p.level(), pos.below())) continue;
            double d = pos.distSqr(c);
            if (d < bestD) {
                bestD = d;
                best = pos.immutable();
            }
        }
        if (best == null) best = c;
        p.teleportTo(best.getX() + 0.5, best.getY(), best.getZ() + 0.5);
    }

    private static List<Mob> roomMobs(ServerPlayer p) {
        List<Mob> list = new java.util.ArrayList<>();
        for (UUID uuid : inst(p).roomMobs()) {
            if (p.serverLevel().getEntity(uuid) instanceof Mob mob && mob.isAlive()) list.add(mob);
        }
        return list;
    }

    /** Здоровье каждого моба комнаты = база × множитель. */
    private static boolean healthScaled(ServerPlayer p, double mult) {
        List<Mob> mobs = roomMobs(p);
        return !mobs.isEmpty() && mobs.stream().allMatch(m -> Math.abs(m.getMaxHealth()
                - m.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).getBaseValue() * mult) < 0.01);
    }

    private static String mobsState(ServerPlayer p) {
        RiftInstance i = inst(p);
        if (i == null) return "разлома нет; " + state(p);
        return "комнат " + i.rooms() + " помещений " + i.layout().size() + " активна " + i.activated() + " зачищено " + i.cleared() + " мобы " + roomMobs(p).stream()
                .map(m -> m.getType().toShortString() + " " + (int) m.getMaxHealth()).toList();
    }

    private static int pearls(ServerPlayer p) {
        return p.getInventory().countItem(com.moonDark.item.Items.VOID_PEARL.get());
    }

    /** Этап 4.2: комнаты по глубине, сила мобов по стадии, ворота, босс, общий сундук, Жемчужины, таймер. */
    private static void dungeon(ScenarioRunner r) {
        r.server("подземелье: Монарх 100, без воинов, обычная сложность", p -> {
            command(p, "difficulty normal");
            var army = ArmyManager.getArmy(p);
            army.returnAllEliteToCollection();
            army.clearCollection();
            PlayerClasses.assign(p, PlayerClass.MONARCH);
            MonarchManager.setLevel(p, 100);
            MoonDarkConfig.RIFT_CLOSE_AFTER_BOSS_TICKS.set(100);
            p.getInventory().clearContent();
            p.setInvulnerable(true);
            p.teleportTo(p.server.overworld(), 0.5, -60, 0.5, -90, 0);
            command(p, "md rift spawn castellan abyss 5");
            entryId = rifts(p).stream().filter(e -> e.state() == RiftEntity.State.WAITING).findFirst().map(RiftEntity::getUUID).orElse(null);
            entry(p).use(p);
        });
        r.expect("в Бездне глубины V", 100, p -> RiftManager.isRiftLevel(p.level()), RiftScenario::state);
        r.expect("глубина V: 6–8 боевых комнат и один зал босса (Jigsaw)", 5, p -> inst(p).rooms() >= 6 && inst(p).rooms() <= 8
                && rooms(p).size() == inst(p).rooms() && bosses(p) == 1, RiftScenario::mobsState);
        r.expect("выходы боевой комнаты закрыты решёткой", 5, p -> gatesAre(p, gatedRoom(p), st -> st.is(Blocks.IRON_BARS)), RiftScenario::mobsState);
        r.waitTicks(10);
        r.shot("dungeon_start");
        r.server("в комнату с выходами", p -> enterRoom(p, gatedRoom(p)));
        r.expect("вошёл — появились мобы", 40, p -> !roomMobs(p).isEmpty(), RiftScenario::mobsState);
        r.expect("Бездна: здоровье мобов ×4", 5, p -> healthScaled(p, 4.0), RiftScenario::mobsState);
        r.waitTicks(10);
        r.shot("dungeon_room");
        // Чанки комнаты грузятся постепенно: часть мобов видна не сразу
        r.repeat("убить мобов комнаты", 100, p -> {
            roomMobs(p).forEach(Mob::kill);
            return gatedRoom(p).state() == RiftRoom.CLEARED;
        });
        r.expect("комната зачищена — выходы открыты", 40, p -> inst(p).cleared() == 1 && gatedRoom(p).state() == RiftRoom.CLEARED
                && gatesAre(p, gatedRoom(p), st -> st.isAir()), RiftScenario::mobsState);
        r.server("взгляд на открывшийся проход", p -> {
            RiftRoom.Gate gate = gatedRoom(p).gates().get(0);
            var in = gate.facing().getOpposite();
            Vec3 at = Vec3.atBottomCenterOf(gate.base()).add(in.getStepX() * 3.5, 0, in.getStepZ() * 3.5);
            p.teleportTo(p.serverLevel(), at.x, at.y, at.z, gate.facing().toYRot(), 0);
        });
        r.waitTicks(4);
        r.shot("dungeon_passage");
        r.repeat("пройти остальные комнаты", 1600, p -> {
            RiftInstance i = inst(p);
            if (!roomMobs(p).isEmpty()) {
                roomMobs(p).forEach(Mob::kill);
                return false;
            }
            RiftRoom next = rooms(p).stream().filter(room -> room.state() == RiftRoom.IDLE).findFirst().orElse(null);
            if (next == null) return i.cleared() >= i.rooms();
            if (p.tickCount % 20 == 0) enterRoom(p, next);
            return false;
        });
        r.server("в зал босса", p -> enterRoom(p, bossRoom(p)));
        r.expect("в зале — босс со званием", 40, p -> inst(p).boss() != null
                        && p.serverLevel().getEntity(inst(p).boss()) instanceof Mob boss && boss.isAlive() && boss.hasCustomName(),
                RiftScenario::mobsState);
        r.expect("босс Кастелана — Командор или Страж, арена — зал босса", 5,
                p -> p.serverLevel().getEntity(inst(p).boss()) instanceof com.moonDark.rift.castellan.CastellanBoss boss
                        && boss.arenaBox() != null && boss.arenaBox().equals(bossRoom(p).box()),
                RiftScenario::mobsState);
        r.expect("здоровье босса Цитадели ×4 (без множителя заместителей)", 5, p -> p.serverLevel().getEntity(inst(p).boss()) instanceof Mob boss
                        // потолок атрибута здоровья в игре — 1024 (Страж 280 × 4 = 1120 упирается в него)
                        && Math.abs(boss.getMaxHealth() - Math.min(1024, boss.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).getBaseValue() * 4)) < 0.01,
                RiftScenario::mobsState);
        r.expect("перегрузка Стража в зале босса: клетки и на полу, и на помосте", 5, p -> {
            var room = bossRoom(p);
            var s = com.moonDark.entity.ModEntities.STRAZH_CITADELI.get().create(p.serverLevel());
            s.setArena(room.box(), room.spawns());
            var cells = new java.util.ArrayList<>(s.overloadCells(false));
            cells.addAll(s.overloadCells(true));
            s.discard();
            long raised = cells.stream().filter(c -> c.getY() > room.box().minY()).count();
            boolean standable = cells.stream().allMatch(c -> !p.level().getBlockState(c).isAir()
                    && p.level().getBlockState(c.above()).getCollisionShape(p.level(), c.above()).isEmpty());
            return cells.size() > 400 && raised > 20 && standable;
        }, p -> "");
        r.waitTicks(20);
        r.shot("dungeon_boss");
        r.server("убить босса", p -> {
            Mob boss = (Mob) p.serverLevel().getEntity(inst(p).boss());
            Vec3 c = Vec3.atBottomCenterOf(bossRoom(p).center());
            Vec3 to = boss.position().subtract(c).multiply(1, 0, 1);
            Vec3 dir = to.length() < 1 ? new Vec3(1, 0, 0) : to.normalize();
            Vec3 at = boss.position().subtract(dir.scale(7));
            p.teleportTo(p.serverLevel(), at.x, boss.getY(), at.z, (float) Math.toDegrees(Math.atan2(-dir.x, dir.z)), -5);
            boss.kill();
        });
        r.expect("босс повержен: таймер", 40, p -> inst(p).bossDefeated() && inst(p).closeAt() > 0, RiftScenario::mobsState);
        r.waitTicks(12);
        r.shot("dungeon_boss_fallen");
        r.expect("глубина V: три общих сундука с лутом", 5, p -> {
            var b = bossRoom(p).box();
            int filled = 0;
            for (BlockPos pos : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) {
                if (p.level().getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
                    chest.unpackLootTable(p);
                    if (!chest.isEmpty()) filled++;
                }
            }
            return filled == 3;
        }, RiftScenario::mobsState);
        r.expect("Монарх получил Жемчужины Пустоты", 5, p -> pearls(p) >= 1, p -> "жемчужин " + pearls(p));
        r.expect("Осколок Печати Кастелана — лично", 5, p -> p.getInventory().countItem(com.moonDark.item.Items.SEAL_SHARD_CASTELLAN.get()) == 1,
                p -> "осколков " + p.getInventory().countItem(com.moonDark.item.Items.SEAL_SHARD_CASTELLAN.get()));
        r.expect("трещина выхода в зале", 5, p -> !p.serverLevel().getEntitiesOfClass(RiftEntity.class,
                bossRoom(p).inside(), RiftEntity::isExit).isEmpty(), RiftScenario::mobsState);
        r.server("не-Монарху жемчужины не выдаются", p -> {
            int before = pearls(p);
            PlayerClasses.reset(p);
            RiftDungeon.givePearls(p, 3);
            if (pearls(p) == before) r.ok("не-Монарху жемчужин нет", "было " + before + ", стало " + pearls(p));
            else r.fail("не-Монарху жемчужин нет", "было " + before + ", стало " + pearls(p));
            PlayerClasses.assign(p, PlayerClass.MONARCH);
        });
        r.expect("после таймера разлом схлопнулся, игрок дома", 200, p -> p.level().dimension() == Level.OVERWORLD
                && manager(p).instances().isEmpty(), RiftScenario::state);

        // Глубина I, Царапина: меньше комнат, мобы без прибавки
        r.server("Царапина глубины I", p -> {
            MonarchManager.setLevel(p, 1);
            command(p, "md rift spawn castellan scratch 1");
            entryId = rifts(p).stream().filter(e -> e.state() == RiftEntity.State.WAITING).findFirst().map(RiftEntity::getUUID).orElse(null);
            entry(p).use(p);
        });
        r.expect("в Царапине", 100, p -> RiftManager.isRiftLevel(p.level()), RiftScenario::state);
        r.expect("глубина I: 2–4 боевые комнаты и один зал босса", 5, p -> inst(p).rooms() >= 2 && inst(p).rooms() <= 4
                && bosses(p) == 1, RiftScenario::mobsState);
        r.server("в первую комнату", p -> {
            dungeonStart = inst(p).start().below();
            enterRoom(p, rooms(p).get(0));
        });
        r.expect("Царапина: здоровье мобов без прибавки", 40, p -> healthScaled(p, 1.0), RiftScenario::mobsState);
        r.server("закрыть", p -> command(p, "md rift closeall"));
        r.expect("дома, площадка убрана", 40, p -> p.level().dimension() == Level.OVERWORLD && manager(p).instances().isEmpty()
                && RiftManager.riftLevel(p.server).getBlockState(lastStartOr(p)).isAir(), RiftScenario::state);
        roomShowcase(r);
        r.server("подземелье: уборка", p -> {
            p.setInvulnerable(false);
            command(p, "difficulty peaceful");
            MoonDarkConfig.RIFT_CLOSE_AFTER_BOSS_TICKS.set(1200);
        });
    }

    // ===== Витрина комнат (этап 4.2): три сборки, планы и снимки каждого вида комнаты =====

    private static final List<List<RiftRoom>> SHOW = new java.util.ArrayList<>();
    private static final String[] SHOW_ROOMS = {"start_hall", "hall_great", "arena_pit", "gallery", "tower_shaft", "forge_l",
            "crossroads", "vault", "boss_citadel", "corridor_bridge", "corridor_stairs", "corridor_cross"};

    private static BlockPos showStart(int i) {
        return new BlockPos(100_000 + i * 4000, 64, 0);
    }

    private static void roomShowcase(ScenarioRunner r) {
        r.server("витрина: три сборки Кастелана", p -> {
            ServerLevel rift = RiftManager.riftLevel(p.server);
            SHOW.clear();
            StringBuilder json = new StringBuilder("[");
            for (int i = 0; i < 3; i++) {
                List<RiftRoom> rooms = RiftDungeon.debugBuild(rift, RiftTheme.CASTELLAN, 2 + i * 2, showStart(i), 900 + i);
                SHOW.add(rooms);
                json.append(i == 0 ? "" : ",").append("[");
                for (int k = 0; k < rooms.size(); k++) {
                    RiftRoom room = rooms.get(k);
                    var b = room.box();
                    json.append(k == 0 ? "" : ",").append(String.format("{\"t\":\"%s\",\"k\":\"%s\",\"b\":[%d,%d,%d,%d,%d,%d],\"g\":[",
                            room.template(), room.kind(), b.minX() - showStart(i).getX(), b.minY(), b.minZ(), b.maxX() - showStart(i).getX(), b.maxY(), b.maxZ()));
                    for (int g = 0; g < room.gates().size(); g++) {
                        RiftRoom.Gate gate = room.gates().get(g);
                        json.append(g == 0 ? "" : ",").append(String.format("[%d,%d,\"%s\"]", gate.base().getX() - showStart(i).getX(),
                                gate.base().getZ(), gate.facing().getName()));
                    }
                    json.append("]}");
                }
                json.append("]");
            }
            json.append("]");
            try {
                java.nio.file.Path out = net.minecraft.client.Minecraft.getInstance().gameDirectory.toPath().resolve("scenario/rift/layouts.json");
                java.nio.file.Files.createDirectories(out.getParent());
                java.nio.file.Files.writeString(out, json.toString());
            } catch (java.io.IOException e) {
                r.fail("витрина: раскладки записаны", e.toString());
            }
            r.ok("витрина: собраны три подземелья", SHOW.stream().map(l -> l.size() + " помещений, боевых "
                    + l.stream().filter(x -> x.kind() == RiftRoom.Kind.COMBAT || x.kind() == RiftRoom.Kind.VAULT).count()).toList().toString());
            p.setGameMode(GameType.SPECTATOR);
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.NIGHT_VISION, 20 * 600, 0, false, false));
        });
        r.client("снимки без интерфейса, шире угол", mc -> {
            mc.options.hideGui = true;
            mc.options.fov().set(95);
        });
        for (String name : SHOW_ROOMS) {
            r.server("в комнату " + name, p -> {
                for (List<RiftRoom> rooms : SHOW) {
                    for (RiftRoom room : rooms) {
                        if (!room.template().equals(name)) continue;
                        var b = room.box();
                        double cx = (b.minX() + b.maxX() + 1) / 2.0, cz = (b.minZ() + b.maxZ() + 1) / 2.0;
                        // Свободная точка на диагонали от угла к середине: чтобы камера не встала в лестницу или балкон
                        ServerLevel rift = RiftManager.riftLevel(p.server);
                        double x = b.minX() + 2.5, z = b.minZ() + 2.5;
                        double y = b.minY() + Math.min(7, Math.max(2, (b.maxY() - b.minY()) / 2));
                        search:
                        for (double t = 0.08; t < 0.5; t += 0.04) {
                            double tx = b.minX() + 1 + (cx - b.minX() - 1) * t * 2, tz = b.minZ() + 1 + (cz - b.minZ() - 1) * t * 2;
                            for (int h = (b.maxY() - b.minY()) * 2 / 3; h >= 2; h--) {
                                BlockPos at = BlockPos.containing(tx, b.minY() + h, tz);
                                boolean free = true;
                                for (BlockPos q : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1)))
                                    if (!rift.getBlockState(q).isAir()) free = false;
                                if (free) {
                                    x = tx;
                                    z = tz;
                                    y = b.minY() + h;
                                    break search;
                                }
                            }
                        }
                        float yaw = (float) Math.toDegrees(Math.atan2(-(cx - x), cz - z));
                        float pitch = (float) Math.toDegrees(Math.atan2(y - (b.minY() + 1), Math.hypot(cx - x, cz - z)));
                        p.teleportTo(RiftManager.riftLevel(p.server), x, y, z, yaw, pitch);
                        return;
                    }
                }
                r.note("комнаты " + name + " нет ни в одной сборке");
            });
            r.waitTicks(110); // чанки на новом месте прорисовываются не сразу
            r.shot("room_" + name);
        }
        r.client("интерфейс обратно", mc -> {
            mc.options.hideGui = false;
            mc.options.fov().set(70);
        });
        r.server("витрина: убрать", p -> {
            ServerLevel rift = RiftManager.riftLevel(p.server);
            for (int i = 0; i < SHOW.size(); i++) RiftDungeon.debugClear(rift, SHOW.get(i), showStart(i));
            p.setGameMode(GameType.SURVIVAL);
            p.removeEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION);
            p.teleportTo(p.server.overworld(), 0.5, -60, 0.5, -90, 0);
        });
    }

    private static BlockPos dungeonStart;

    private static BlockPos lastStartOr(ServerPlayer p) {
        return dungeonStart == null ? BlockPos.ZERO : dungeonStart;
    }

    static void build(ScenarioRunner r) {
        r.server("подготовка", p -> {
            MoonDarkConfig.RIFT_NATURAL.set(false); // своё появление проверяется отдельно, вызовом напрямую
            command(p, "gamerule doMobSpawning false");
            command(p, "time set noon");
            PlayerClasses.reset(p);
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            p.teleportTo(p.serverLevel(), 0.5, -60, 0.5, -90, 0);
            clearRifts(p);
        });

        // Внешний вид: пять стадий в ряд
        r.server("пять стадий", p -> {
            for (RiftStage stage : RiftStage.values()) {
                RiftEntity rift = RiftEntity.create(p.serverLevel(), RiftTheme.CASTELLAN, stage, stage.ordinal() + 1);
                rift.moveTo(17.5, -60, -12.5 + stage.ordinal() * 6, 0, 0);
                p.serverLevel().addFreshEntity(rift);
            }
        });
        r.waitTicks(30);
        r.expect("хитбокс растёт со стадией", 5, p -> rifts(p).stream().allMatch(e ->
                        Math.abs(e.getBbHeight() - RiftEntity.crackHeight(e.stage(), false)) < 0.01),
                p -> rifts(p).stream().map(e -> e.stage().id() + "=" + String.format("%.1f", e.getBbHeight())).toList().toString());
        r.shot("stages");
        r.server("убрать", RiftScenario::clearRifts);
        r.server("три темы", p -> {
            int i = 0;
            for (RiftTheme theme : RiftTheme.values()) {
                RiftEntity rift = RiftEntity.create(p.serverLevel(), theme, RiftStage.CHASM, 3);
                rift.moveTo(13.5, -60, -6.5 + i++ * 7, 0, 0);
                p.serverLevel().addFreshEntity(rift);
            }
        });
        r.waitTicks(30);
        r.shot("themes");
        r.server("убрать", RiftScenario::clearRifts);

        // Вход: нужен класс и подходящая стадия
        r.server("трещина по команде", p -> {
            command(p, "md rift spawn castellan scratch 2");
            RiftEntity rift = rifts(p).stream().findFirst().orElse(null);
            entryId = rift == null ? null : rift.getUUID();
        });
        r.expect("/md rift spawn создаёт трещину перед игроком", 5, p -> entry(p) != null && entry(p).distanceTo(p) < 4
                        && entry(p).stage() == RiftStage.SCRATCH && entry(p).depth() == 2,
                RiftScenario::state);
        r.server("ПКМ без класса", p -> entry(p).use(p));
        r.expect("без класса не пускает", 5, p -> entry(p).state() == RiftEntity.State.WAITING && entry(p).partySize() == 0,
                RiftScenario::state);
        r.server("Монарх 70 уровня (Пропасть)", p -> {
            PlayerClasses.assign(p, PlayerClass.MONARCH);
            MonarchManager.setLevel(p, 70);
            entry(p).use(p);
        });
        r.expect("стадия не по силам (Пропасть → Царапина) — не пускает", 5,
                p -> entry(p).state() == RiftEntity.State.WAITING && entry(p).partySize() == 0, RiftScenario::state);
        r.server("уровень 25 (Трещина, ±1 от Царапины)", p -> {
            MonarchManager.setLevel(p, 25);
            entry(p).use(p);
        });
        r.expect("вступил: отсчёт, группа 1", 5, p -> entry(p).state() == RiftEntity.State.COUNTDOWN && entry(p).partySize() == 1,
                RiftScenario::state);
        r.waitTicks(10);
        r.shot("countdown");
        r.server("отойти на 12 блоков", p -> p.teleportTo(p.serverLevel(), -10.5, -60, 0.5, -90, 0));
        r.expect("ушёл — группа пуста, отсчёт сброшен", 10,
                p -> entry(p).state() == RiftEntity.State.WAITING && entry(p).partySize() == 0, RiftScenario::state);
        r.server("вернуться и вступить", p -> {
            p.teleportTo(p.serverLevel(), 0.5, -60, 0.5, -90, 0);
            entry(p).use(p);
        });
        r.expect("через 10 с игрок в разломе, трещина «занят»", 260,
                p -> RiftManager.isRiftLevel(p.level()) && manager(p).instanceOf(p.getUUID()) != null
                        && entry(p) != null && entry(p).state() == RiftEntity.State.BUSY,
                RiftScenario::state);
        r.expect("на площадке начала, рядом трещина выхода", 20, p -> {
            RiftInstance i = manager(p).instanceOf(p.getUUID());
            lastStart = i.start();
            return p.position().distanceTo(Vec3.atBottomCenterOf(i.start())) < 2
                    && !p.level().getBlockState(i.start().below()).isAir()
                    && !p.level().getEntitiesOfClass(RiftEntity.class, p.getBoundingBox().inflate(8), RiftEntity::isExit).isEmpty();
        }, p -> state(p) + " трещины выхода: " + p.level().getEntitiesOfClass(RiftEntity.class, p.getBoundingBox().inflate(40), RiftEntity::isExit).stream()
                .map(e -> String.format("%.1f бл.", e.distanceTo(p))).toList());
        r.waitTicks(20);
        r.shot("inside");
        r.server("занятая трещина: попытка войти", p -> entry(p).use(p));
        r.expect("в занятую трещину не войти", 5, p -> entry(p).partySize() == 0 && entry(p).state() == RiftEntity.State.BUSY,
                RiftScenario::state);

        // Защита от возврата
        r.server("жемчуг Края", p -> {
            beforePearl = p.position();
            ThrownEnderpearl pearl = new ThrownEnderpearl(p.level(), p);
            pearl.shootFromRotation(p, 60, p.getYRot(), 0, 1.0F, 0);
            p.level().addFreshEntity(pearl);
        });
        r.waitTicks(40);
        r.expect("жемчуг не переносит", 5, p -> p.position().distanceTo(beforePearl) < 0.5 && RiftManager.isRiftLevel(p.level()),
                p -> String.format("сдвиг=%.2f ", p.position().distanceTo(beforePearl)) + state(p));
        r.server("кровать: ПКМ", p -> {
            BlockPos foot = lastStart.offset(2, 0, 2);
            p.level().setBlock(foot, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.EAST)
                    .setValue(BedBlock.PART, BedPart.FOOT), 3);
            p.level().setBlock(foot.east(), Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.EAST)
                    .setValue(BedBlock.PART, BedPart.HEAD), 3);
            p.gameMode.useItemOn(p, p.level(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(foot), Direction.UP, foot, false));
        });
        r.expect("кровать не взрывается и не работает", 10, p -> p.level().getBlockState(lastStart.offset(2, 0, 2)).is(Blocks.RED_BED)
                && p.getHealth() >= p.getMaxHealth() - 0.01 && !p.isSleeping(), RiftScenario::state);

        // Временный воин и гибель
        r.server("временный воин в разломе", p -> {
            Mob zombie = EntityType.ZOMBIE.create(p.level());
            zombie.moveTo(lastStart.getX() + 2, lastStart.getY(), lastStart.getZ() - 2, 0, 0);
            Mob w = ShadowConversion.convert(zombie, p);
            zombie.discard();
            ArmyManager.getArmy(p).addTemporaryWarrior(w);
            tempWarrior = w.getUUID();
        });
        r.server("смерть в разломе", p -> {
            p.teleportTo(lastStart.getX() + 3.5, lastStart.getY(), lastStart.getZ() + 3.5);
            p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
        });
        r.waitTicks(30);
        r.client("возрождение", mc -> mc.player.respawn());
        r.expect("возрождение в начале разлома, всё ещё участник", 60,
                p -> p.isAlive() && RiftManager.isRiftLevel(p.level()) && manager(p).instanceOf(p.getUUID()) != null
                        && p.position().distanceTo(Vec3.atBottomCenterOf(lastStart)) < 2, RiftScenario::state);
        r.client("клиент знает класс после возрождения в разломе", mc -> {
            if (PlayerClasses.getClient(mc.player) == PlayerClass.MONARCH) r.ok("клиент знает класс после возрождения в разломе", "");
            else r.fail("клиент знает класс после возрождения в разломе", "класс=" + PlayerClasses.getClient(mc.player));
        });

        // Выход
        r.server("трещина выхода", p -> p.level().getEntitiesOfClass(RiftEntity.class, p.getBoundingBox().inflate(10), RiftEntity::isExit)
                .forEach(e -> e.use(p)));
        r.expect("выход: у трещины входа в обычном мире", 20, p -> p.level().dimension() == Level.OVERWORLD
                && p.position().distanceTo(new Vec3(3.5, -60, 0.5)) < 4, RiftScenario::state);
        r.expect("все вышли — разлом закрыт, слот очищен, трещина входа исчезла", 40, p -> {
            ServerLevel rift = RiftManager.riftLevel(p.server);
            return manager(p).instances().isEmpty() && entry(p) == null
                    && rift.getBlockState(lastStart.below()).isAir()
                    && rift.getEntitiesOfClass(RiftEntity.class, new net.minecraft.world.phys.AABB(lastStart).inflate(20)).isEmpty();
        }, RiftScenario::state);
        r.expect("временный воин исчез вместе с разломом", 5, p -> {
            ServerLevel rift = RiftManager.riftLevel(p.server);
            return rift.getEntity(tempWarrior) == null;
        }, p -> "воин " + RiftManager.riftLevel(p.server).getEntity(tempWarrior));

        // Повторный вход и закрытие командой: слот снова первый
        r.server("быстрый отсчёт, новая трещина", p -> {
            MoonDarkConfig.RIFT_COUNTDOWN_TICKS.set(40);
            p.teleportTo(p.serverLevel(), 0.5, -60, 0.5, -90, 0);
            command(p, "md rift spawn castellan crack 1");
            entryId = rifts(p).stream().findFirst().map(RiftEntity::getUUID).orElse(null);
            entry(p).use(p);
        });
        r.expect("снова в разломе, тот же слот", 100, p -> RiftManager.isRiftLevel(p.level())
                && manager(p).instanceOf(p.getUUID()) != null && manager(p).instanceOf(p.getUUID()).start().equals(lastStart),
                RiftScenario::state);
        r.server("/md rift closeall", p -> command(p, "md rift closeall"));
        r.expect("closeall: игрок дома, разломов нет", 20, p -> p.level().dimension() == Level.OVERWORLD
                && manager(p).instances().isEmpty(), RiftScenario::state);
        r.server("вернуть отсчёт", p -> MoonDarkConfig.RIFT_COUNTDOWN_TICKS.set(200));

        // Жизнь нетронутой трещины
        r.server("старая трещина", p -> {
            command(p, "md rift spawn castellan scratch 1");
            entryId = rifts(p).stream().findFirst().map(RiftEntity::getUUID).orElse(null);
            entry(p).setAge(MoonDarkConfig.RIFT_LIFETIME_TICKS.get() - 5);
        });
        r.expect("нетронутая трещина исчезает по истечении жизни", 20, p -> entry(p) == null, RiftScenario::state);

        // Естественное появление
        r.server("кровать рядом", p -> {
            clearRifts(p);
            p.setRespawnPosition(Level.OVERWORLD, new BlockPos(0, -60, 0), 0, true, false);
            for (int i = 0; i < 30; i++) RiftSpawner.trySpawnNear(p);
        });
        r.expect("у кровати (ближе 100) разломы не появляются", 5, p -> rifts(p).isEmpty(),
                p -> "разломов=" + rifts(p).size());
        r.server("кровать далеко", p -> {
            p.setRespawnPosition(Level.OVERWORLD, new BlockPos(2000, -60, 2000), 0, true, false);
            for (int i = 0; i < 40; i++) RiftSpawner.trySpawnNear(p);
        });
        r.expect("появились: не больше 3, на 24–64 блока от игрока, друг от друга не ближе 96", 5, p -> {
            List<RiftEntity> list = rifts(p);
            if (list.isEmpty() || list.size() > 3) return false;
            for (RiftEntity a : list) {
                double d = Math.sqrt(a.distanceToSqr(p.getX(), a.getY(), p.getZ()));
                if (d < 23 || d > 65) return false;
                if (a.stage().ordinal() < RiftStage.CRACK.ordinal() || a.stage().ordinal() > RiftStage.CLEFT.ordinal() || a.theme() != RiftTheme.CASTELLAN) return false;
                for (RiftEntity b : list) if (a != b && a.distanceTo(b) < 95) return false;
            }
            return true;
        }, p -> rifts(p).stream().map(a -> String.format("(%.0f,%.0f %s %s %d)", a.getX(), a.getZ(), a.stage().id(), a.theme().id(), a.depth()))
                .collect(Collectors.joining(" ")));
        r.server("без класса — не появляются", p -> {
            clearRifts(p);
            PlayerClasses.reset(p);
            for (int i = 0; i < 20; i++) RiftSpawner.trySpawnNear(p);
        });
        r.expect("без класса разломов нет", 5, p -> rifts(p).isEmpty(), p -> "разломов=" + rifts(p).size());
        // Как у автора: Монарх 100 уровня, воины на поле в обычном мире, вход в разлом и выход
        r.server("Монарх 100, два воина коллекции и временный на поле", p -> {
            PlayerClasses.assign(p, PlayerClass.MONARCH);
            MonarchManager.setLevel(p, 100);
            MoonDarkConfig.RIFT_COUNTDOWN_TICKS.set(40);
            p.teleportTo(p.server.overworld(), 0.5, -60, 0.5, -90, 0);
            var army = ArmyManager.getArmy(p);
            army.clearCollection();
            for (int i = 0; i < 2; i++) {
                Mob zombie = EntityType.ZOMBIE.create(p.level());
                zombie.moveTo(2 + i, -60, 3, 0, 0);
                Mob w = ShadowConversion.convert(zombie, p);
                zombie.discard();
                army.addTemporaryWarrior(w);
                army.saveToCollection(w);
                w.discard();
            }
            army.summonAllEliteAtPlayer(p);
            Mob zombie = EntityType.ZOMBIE.create(p.level());
            zombie.moveTo(-3, -60, 3, 0, 0);
            Mob temp = ShadowConversion.convert(zombie, p);
            zombie.discard();
            army.addTemporaryWarrior(temp);
            command(p, "md rift spawn castellan chasm 1");
            entryId = rifts(p).stream().findFirst().map(RiftEntity::getUUID).orElse(null);
        });
        r.waitTicks(20);
        r.server("вступить", p -> entry(p).use(p));
        r.expect("Монарх 100 в разломе", 100, p -> RiftManager.isRiftLevel(p.level()), RiftScenario::state);
        r.server("призвать всех в разломе", p -> ArmyManager.getArmy(p).summonAllEliteAtPlayer(p));
        r.expect("воины из обычного мира призываются в разлом", 20, p -> ArmyManager.getArmy(p).getEliteWarriors().stream()
                        .filter(m -> m.isAlive() && m.level() == p.level()).count() == 2,
                p -> ArmyManager.getArmy(p).getEliteWarriors().stream().map(m -> m.level().dimension().location()
                        + (m.isRemoved() ? "(убран)" : "")).toList().toString());
        r.expect("трещина выхода видна", 100, p -> !p.level().getEntitiesOfClass(RiftEntity.class, p.getBoundingBox().inflate(10), RiftEntity::isExit).isEmpty(), RiftScenario::state);
        r.server("выход через трещину", p -> p.level().getEntitiesOfClass(RiftEntity.class, p.getBoundingBox().inflate(10), RiftEntity::isExit)
                .forEach(e -> e.use(p)));
        r.waitTicks(60);
        r.expect("после выхода сервер не тормозит, игрок на земле", 5, p -> p.level().dimension() == Level.OVERWORLD
                        && p.getY() > -62 && p.server.getAverageTickTimeNanos() < 100_000_000L,
                p -> String.format("мир=%s y=%.1f такт=%.0f мс", p.level().dimension().location(), p.getY(),
                        p.server.getAverageTickTimeNanos() / 1e6));
        r.expect("воины после выхода — с игроком в обычном мире", 60, p -> ArmyManager.getArmy(p).getEliteWarriors().stream()
                        .filter(m -> m.isAlive() && m.level() == p.level()).count() == 2,
                p -> ArmyManager.getArmy(p).getEliteWarriors().stream().map(m -> m.level().dimension().location()
                        + (m.isRemoved() ? "(убран)" : "")).toList().toString());
        // Упасть с площадки в пустоту: игрока возвращает в начало разлома (не бесконечное падение)
        r.server("ещё раз в разлом", p -> {
            command(p, "md rift spawn castellan chasm 1");
            entryId = rifts(p).stream().filter(e -> e.state() == RiftEntity.State.WAITING).findFirst().map(RiftEntity::getUUID).orElse(null);
            entry(p).use(p);
        });
        r.expect("снова в разломе", 100, p -> RiftManager.isRiftLevel(p.level()), RiftScenario::state);
        r.server("шаг в пустоту", p -> p.teleportTo(p.getX() + 30, 20, p.getZ()));
        r.expect("из пустоты возвращает на площадку разлома", 400, p -> p.isAlive() && RiftManager.isRiftLevel(p.level())
                        && p.getY() > 60 && p.fallDistance == 0,
                p -> String.format("y=%.1f здоровье=%.1f", p.getY(), p.getHealth()));
        r.server("/kill", p -> command(p, "kill @s"));
        r.expect("/kill работает в разломе", 20, p -> !p.isAlive() || p.isDeadOrDying(),
                p -> String.format("здоровье=%.1f", p.getHealth()));
        r.client("возрождение", mc -> mc.player.respawn());
        r.waitTicks(20);
        r.server("закрыть всё", p -> command(p, "md rift closeall"));
        r.expect("дома", 40, p -> p.level().dimension() == Level.OVERWORLD, RiftScenario::state);

        dungeon(r);

        r.server("уборка", p -> {
            MoonDarkConfig.RIFT_COUNTDOWN_TICKS.set(200);
            PlayerClasses.assign(p, PlayerClass.MONARCH);
            clearRifts(p);
            MoonDarkConfig.RIFT_NATURAL.set(true);
        });
    }
}
