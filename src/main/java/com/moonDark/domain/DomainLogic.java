package com.moonDark.domain;

import com.moonDark.MoonDark;
import com.moonDark.entity.ShadowRole;
import com.moonDark.player.MonarchManager;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import com.moonDark.stats.ShadowRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Хозяйство владений на сервере (правки 7): постановка зданий, стройка и улучшения руками теней,
 * рабочие, производство. Всё меняется только здесь, на серверном потоке; клиент присылает просьбы
 * ({@link com.moonDark.network.ServerboundDomainActionPacket}) и получает итог пакетом состояния.
 * <p>
 * Стройка: стоимость списывается со склада сразу, работа идёт, только пока на стройке есть рабочие.
 * Ремесленник работает в 2,5 раза быстрее обычного воина. Блоки уровня встают по мере работы
 * снизу вверх, поэтому здание видно растущим. Улучшение здания выше уровня Замка невозможно,
 * Замок растёт с уровнем Монарха (10 уровней Монарха на уровень Замка).
 */
public final class DomainLogic {

    /** Зазор между зданиями, блоки. */
    public static final int GAP = 2;
    /** Перезаряд на дальность: поставленные блоки текущей стройки (не сохраняются, считаются от работы). */
    private static final Map<Integer, Integer> PLACED = new HashMap<>();
    private static final Map<String, List<Map.Entry<BlockPos, net.minecraft.world.level.block.state.BlockState>>> ORDERS = new HashMap<>();

    private DomainLogic() {
    }

    // ===== Первый вход =====

    /** Насыпать остров и поставить Замок 1 уровня (первый вход). */
    static void setup(ServerLevel level, DomainManager.Plot plot) {
        if (plot.castle() == null) {
            Building castle = new Building(plot.nextBuildingId(), BuildingType.CASTLE, 0, 0, 0);
            castle.level = 1;
            plot.buildings.put(castle.id, castle);
            // Стартовая материя: оплатить первые передачи, пока нет Шахты
            plot.storage.add(DomainResource.DARK_MATTER, DomainTransfer.STARTER_DARK_MATTER, Long.MAX_VALUE);
        }
        DomainBuilder.island(level, plot, plot.radius(false));
        syncBlocks(level, plot);
    }

    /** Сверить блоки зданий с данными (при входе: стройки могли идти без загруженных чанков). */
    static void syncBlocks(ServerLevel level, DomainManager.Plot plot) {
        if (plot.islandRadius != plot.radius(false)) DomainBuilder.island(level, plot, plot.radius(false));
        BlockPos c = plot.center();
        for (Building b : plot.buildings.values()) {
            if (b.level > 0 && b.type == BuildingType.MINE) clearFloatingRock(level, b, c);
            if (b.level > 0) DomainBuilder.place(level, b.origin(c), BuildingBlueprints.get(b.type, b.level, b.rotation));
            PLACED.remove(key(plot, b));
            if (b.constructing()) advanceBlocks(level, plot, b);
        }
    }

    /** Парящая глыба над Шахтой из прежнего чертежа (правки 4): в новом её нет, в старых мирах убрать. */
    private static void clearFloatingRock(ServerLevel level, Building b, BlockPos c) {
        Blueprint bp = BuildingBlueprints.get(b.type, b.level, b.rotation);
        BlockPos o = b.origin(c);
        for (int x = -b.halfWidth(); x <= b.halfWidth(); x++)
            for (int z = -b.halfDepth(); z <= b.halfDepth(); z++)
                for (int y = 6; y <= 11; y++) {
                    BlockPos rel = new BlockPos(x, y, z);
                    if (!bp.blocks().containsKey(rel) && level.getBlockState(o.offset(rel)).is(Blocks.BLACKSTONE)) {
                        level.setBlock(o.offset(rel), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
    }

    // ===== Просьбы игрока =====

    /** Почему нельзя поставить здание, или null. Проверяется и на клиенте для подсветки призрака. */
    @Nullable
    public static Component placeError(DomainManager.Plot plot, BuildingType type, int x, int z, int rotation, boolean client) {
        if (type == BuildingType.CASTLE) return Component.translatable("message.moon_dark.domain.castle_unique");
        if (plot.castleLevel() < type.unlock()) return Component.translatable("message.moon_dark.domain.need_castle", type.unlock());
        if (type.limit() > 0 && plot.count(type) >= type.limit()) return Component.translatable("message.moon_dark.domain.limit");
        int hw = type.width(rotation) / 2, hd = type.depth(rotation) / 2;
        int radius = plot.radius(client);
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2) {
                int cx = x + sx * hw, cz = z + sz * hd;
                if (cx * cx + cz * cz > (radius - 1.5) * (radius - 1.5)) return Component.translatable("message.moon_dark.domain.outside");
            }
        for (Building b : plot.buildings.values()) {
            if (b.overlaps(x, z, hw, hd, GAP)) return Component.translatable("message.moon_dark.domain.occupied");
        }
        BuildingDefs.Level def = BuildingDefs.level(type, 1, client);
        if (def == null) return Component.translatable("message.moon_dark.domain.no_data");
        if (!plot.storage.has(def.cost())) return Component.translatable("message.moon_dark.domain.no_resources");
        return null;
    }

    public static Component place(ServerPlayer player, BuildingType type, int x, int z, int rotation) {
        DomainManager.Plot plot = DomainManager.get(player.server).existing(player.getUUID());
        if (plot == null || type == null) return Component.translatable("message.moon_dark.domain.no_plot");
        Component error = placeError(plot, type, x, z, rotation, false);
        if (error != null) return error;
        BuildingDefs.Level def = BuildingDefs.server(type, 1);
        plot.storage.take(def.cost());
        Building b = new Building(plot.nextBuildingId(), type, x, z, rotation);
        b.targetLevel = 1;
        plot.buildings.put(b.id, b);
        changed(player.server, plot);
        ServerLevel level = DomainManager.domainLevel(player.server);
        if (level != null) {
            BlockPos o = b.origin(plot.center());
            level.playSound(null, o, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 1F, 0.7F);
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, o.getX() + 0.5, o.getY() + 0.5, o.getZ() + 0.5, 60,
                    b.halfWidth() * 0.5, 0.4, b.halfDepth() * 0.5, 0.02);
        }
        return null;
    }

    /** Почему нельзя улучшить, или null. */
    @Nullable
    public static Component upgradeError(Player owner, DomainManager.Plot plot, Building b, boolean client) {
        if (b.constructing()) return Component.translatable("message.moon_dark.domain.busy");
        if (b.level >= BuildingType.MAX_LEVEL) return Component.translatable("message.moon_dark.domain.max_level");
        int next = b.level + 1;
        BuildingDefs.Level def = BuildingDefs.level(b.type, next, client);
        if (def == null) return Component.translatable("message.moon_dark.domain.no_data");
        if (b.type == BuildingType.CASTLE) {
            int monarch = client ? MonarchManager.getClientStats(owner).getLevel() : MonarchManager.get(owner).getLevel();
            if (monarch < def.monarch()) return Component.translatable("message.moon_dark.domain.need_monarch", def.monarch());
        } else if (next > plot.castleLevel()) {
            return Component.translatable("message.moon_dark.domain.need_castle", next);
        }
        if (!plot.storage.has(def.cost())) return Component.translatable("message.moon_dark.domain.no_resources");
        return null;
    }

    public static Component upgrade(ServerPlayer player, int id) {
        DomainManager.Plot plot = DomainManager.get(player.server).existing(player.getUUID());
        Building b = plot == null ? null : plot.buildings.get(id);
        if (b == null) return Component.translatable("message.moon_dark.domain.no_building");
        Component error = upgradeError(player, plot, b, false);
        if (error != null) return error;
        plot.storage.take(BuildingDefs.server(b.type, b.level + 1).cost());
        b.targetLevel = b.level + 1;
        b.progress = 0;
        changed(player.server, plot);
        return null;
    }

    /** Отменить стройку: ресурсы возвращаются, недостроенное первое здание исчезает. */
    public static Component cancel(ServerPlayer player, int id) {
        DomainManager.Plot plot = DomainManager.get(player.server).existing(player.getUUID());
        Building b = plot == null ? null : plot.buildings.get(id);
        if (b == null || !b.constructing()) return Component.translatable("message.moon_dark.domain.no_building");
        BuildingDefs.Level def = BuildingDefs.server(b.type, b.targetLevel);
        if (def != null) plot.storage.refund(def.cost());
        ServerLevel level = DomainManager.domainLevel(player.server);
        int from = b.level;
        b.targetLevel = 0;
        b.progress = 0;
        PLACED.remove(key(plot, b));
        if (level != null) {
            // Вернуть блоки прежнего уровня (или пол, если здания ещё не было)
            restore(level, plot, b, from == 0 ? null : BuildingBlueprints.get(b.type, from, b.rotation),
                    BuildingBlueprints.get(b.type, from + 1, b.rotation));
        }
        if (from == 0) removeBuilding(player, plot, b);
        changed(player.server, plot);
        return null;
    }

    /** Снести здание (не Замок): рабочие свободны, пол восстановлен, половина стоимости уровня вернулась. */
    public static Component demolish(ServerPlayer player, int id) {
        DomainManager.Plot plot = DomainManager.get(player.server).existing(player.getUUID());
        Building b = plot == null ? null : plot.buildings.get(id);
        if (b == null || b.type == BuildingType.CASTLE) return Component.translatable("message.moon_dark.domain.no_building");
        if (b.constructing()) return cancel(player, id);
        BuildingDefs.Level def = BuildingDefs.server(b.type, b.level);
        if (def != null) {
            Map<DomainResource, Integer> half = new java.util.EnumMap<>(DomainResource.class);
            def.cost().forEach((r, n) -> half.put(r, n / 2));
            plot.storage.refund(half);
        }
        Production.stop(plot, b);
        ServerLevel level = DomainManager.domainLevel(player.server);
        if (level != null) restore(level, plot, b, null, BuildingBlueprints.get(b.type, b.level, b.rotation));
        removeBuilding(player, plot, b);
        changed(player.server, plot);
        return null;
    }

    private static void removeBuilding(ServerPlayer player, DomainManager.Plot plot, Building b) {
        ShadowArmy army = ArmyManager.getArmy(player);
        for (Building.Worker w : b.workers) {
            ShadowRecord r = army.getFromCollection(w.recordId());
            if (r != null) r.setWorking(false);
        }
        b.workers.clear();
        plot.buildings.remove(b.id);
        army.markDirty();
    }

    /** Убрать блоки чертежа {@code remove}, которых нет в {@code keep}; пол острова вернуть. */
    private static void restore(ServerLevel level, DomainManager.Plot plot, Building b, @Nullable Blueprint keep, Blueprint remove) {
        BlockPos c = plot.center(), o = b.origin(c);
        for (BlockPos rel : remove.blocks().keySet()) {
            BlockState want = keep == null ? null : keep.blocks().get(rel);
            if (want == null) {
                BlockPos pos = o.offset(rel);
                BlockState floor = pos.getY() == c.getY() - 1
                        ? DomainBuilder.floor(pos.getX() - c.getX(), pos.getZ() - c.getZ(), plot.islandRadius) : null;
                level.setBlock(pos, floor == null ? Blocks.AIR.defaultBlockState() : floor, Block.UPDATE_ALL);
            } else {
                level.setBlock(o.offset(rel), want, Block.UPDATE_ALL);
            }
        }
    }

    /** Назначить воина коллекции в здание. Воин на поле возвращается в коллекцию. */
    public static Component assign(ServerPlayer player, String recordId, int buildingId) {
        DomainManager.Plot plot = DomainManager.get(player.server).existing(player.getUUID());
        Building b = plot == null ? null : plot.buildings.get(buildingId);
        if (b == null) return Component.translatable("message.moon_dark.domain.no_building");
        ShadowArmy army = ArmyManager.getArmy(player);
        ShadowRecord record = army.getFromCollection(recordId);
        if (record == null) return Component.translatable("message.moon_dark.domain.no_warrior");
        Building current = plot.workplaceOf(recordId);
        if (current == b) return null;
        int slots = workerSlots(b, false);
        if (b.workers.size() >= slots) return Component.translatable("message.moon_dark.domain.no_slots", slots);
        if (current == null && plot.workerCount() >= plot.slots(false)) {
            return Component.translatable("message.moon_dark.domain.castle_full", plot.slots(false));
        }
        if (current != null) current.workers.removeIf(w -> w.recordId().equals(recordId));
        // Воин на поле уходит работать
        for (Mob m : List.copyOf(army.getEliteWarriors())) {
            if (recordId.equals(com.moonDark.army.Warriors.recordId(m))) army.returnEliteToCollection(m);
        }
        b.workers.add(new Building.Worker(recordId, record.getRole()));
        record.setWorking(true);
        army.markDirty();
        changed(player.server, plot);
        return null;
    }

    public static Component unassign(ServerPlayer player, String recordId) {
        DomainManager.Plot plot = DomainManager.get(player.server).existing(player.getUUID());
        if (plot == null) return Component.translatable("message.moon_dark.domain.no_plot");
        Building b = plot.workplaceOf(recordId);
        if (b != null) b.workers.removeIf(w -> w.recordId().equals(recordId));
        ShadowArmy army = ArmyManager.getArmy(player);
        ShadowRecord record = army.getFromCollection(recordId);
        if (record != null) record.setWorking(false);
        army.markDirty();
        changed(player.server, plot);
        return null;
    }

    /** Трансмутатор: что превращать из Тёмной материи (пусто — остановить). */
    public static Component setTransmute(ServerPlayer player, int buildingId, String itemId) {
        return setTransmute(player, buildingId, itemId, Production.ENDLESS);
    }

    /** Заказ Кузне или Трансмутатору: предмет и число штук (0 и меньше — без числа). */
    public static Component setTransmute(ServerPlayer player, int buildingId, String itemId, int count) {
        DomainManager.Plot plot = DomainManager.get(player.server).existing(player.getUUID());
        Building b = plot == null ? null : plot.buildings.get(buildingId);
        if (b == null || (b.type != BuildingType.TRANSMUTER && b.type != BuildingType.FORGE)) return Component.translatable("message.moon_dark.domain.no_building");
        if (b.type == BuildingType.FORGE) {
            // Кузня: заказ — предмет снаряжения, открытый уровнем Кузни (правки 8)
            ForgeRecipes.Recipe r = itemId.isEmpty() ? null : ForgeRecipes.byId(itemId);
            if (!itemId.isEmpty() && (r == null || b.level < r.level())) return Component.translatable("message.moon_dark.domain.transmute_bad");
            Production.order(plot, b, itemId, count);
            changed(player.server, plot);
            return null;
        }
        if (!itemId.isEmpty() && Transmutation.rate(itemId, false) <= 0) return Component.translatable("message.moon_dark.domain.transmute_bad");
        Production.order(plot, b, itemId, count);
        changed(player.server, plot);
        return null;
    }

    /** Рабочих мест в здании: по текущему уровню, у стройки первого уровня — по первому. */
    public static int workerSlots(Building b, boolean client) {
        BuildingDefs.Level def = BuildingDefs.level(b.type, Math.max(1, b.level), client);
        return def == null ? 1 : def.workers();
    }

    /** Свести данные после входа владельца: записи, которых нет, — не работают; флаг «работает» — по зданиям. */
    public static void reconcile(ServerPlayer player, DomainManager.Plot plot) {
        ShadowArmy army = ArmyManager.getArmy(player);
        for (Building b : plot.buildings.values()) b.workers.removeIf(w -> army.getFromCollection(w.recordId()) == null);
        for (ShadowRecord r : army.getAllRecords()) r.setWorking(plot.workplaceOf(r.getId()) != null);
        army.markDirty();
    }

    // ===== Такт =====

    /** Раз в секунду: стройки, производство. */
    public static void tick(MinecraftServer server) {
        DomainManager manager = DomainManager.get(server);
        ServerLevel level = DomainManager.domainLevel(server);
        for (DomainManager.Plot plot : manager.plots()) {
            boolean dirty = false;
            Scriptorium.syncOwner(server, plot);
            for (Building b : List.copyOf(plot.buildings.values())) {
                b.quickHands = plot.quickHands;
                if (b.constructing()) {
                    dirty |= construct(level, plot, b, server);
                } else if (b.level > 0 && !b.workers.isEmpty()) {
                    dirty |= produce(server, plot, b);
                }
            }
            if (dirty) changed(server, plot);
            if (level != null && server.getTickCount() % 40 < 20) fullSign(level, plot);
        }
    }

    /** Хоть один ресурс упёрся в ёмкость — знак над Замком. */
    private static void fullSign(ServerLevel level, DomainManager.Plot plot) {
        long capacity = plot.capacity(false);
        boolean full = false;
        for (DomainResource r : DomainResource.values()) full |= plot.storage.get(r) >= capacity;
        if (!full) return;
        for (Building b : plot.buildings.values()) {
            if (b.type == BuildingType.CASTLE && b.level > 0) com.moonDark.effects.MoonEffects.storageFull(level, b.origin(plot.center()), b);
        }
    }

    /** Ускорение стройки и производства для отладки ({@code /md domain speed}); не сохраняется. */
    public static double debugSpeed = 1.0;

    /** Завершить все стройки участка сразу ({@code /md domain finish}). Возвращает число зданий. */
    public static int finishAll(MinecraftServer server, DomainManager.Plot plot) {
        ServerLevel level = DomainManager.domainLevel(server);
        int n = 0;
        for (Building b : List.copyOf(plot.buildings.values())) {
            if (!b.constructing()) continue;
            BuildingDefs.Level def = BuildingDefs.server(b.type, b.targetLevel);
            if (def != null) b.progress = def.time();
            if (level != null) advanceBlocks(level, plot, b); // убрать лишнее прежнего уровня
            complete(level, plot, b, server);
            n++;
        }
        if (n > 0) changed(server, plot);
        return n;
    }

    private static boolean construct(@Nullable ServerLevel level, DomainManager.Plot plot, Building b, MinecraftServer server) {
        double speed = b.workSpeed() * debugSpeed;
        if (speed <= 0) return false;
        BuildingDefs.Level def = BuildingDefs.server(b.type, b.targetLevel);
        if (def == null) return false;
        b.progress = Math.min(def.time(), b.progress + speed);
        if (level != null) advanceBlocks(level, plot, b);
        if (b.progress >= def.time()) complete(level, plot, b, server);
        return true;
    }

    /** Поставить блоки стройки, сколько положено по работе (только в загруженных чанках). */
    private static void advanceBlocks(ServerLevel level, DomainManager.Plot plot, Building b) {
        BuildingDefs.Level def = BuildingDefs.server(b.type, b.targetLevel);
        if (def == null) return;
        BlockPos o = b.origin(plot.center());
        if (!level.isLoaded(o)) return;
        Blueprint from = b.level == 0 ? null : BuildingBlueprints.get(b.type, b.level, b.rotation);
        Blueprint to = BuildingBlueprints.get(b.type, b.targetLevel, b.rotation);
        // Порядок стройки один на пару «уровень → уровень»: не пересчитывать и не сортировать каждую секунду
        var order = ORDERS.computeIfAbsent(b.type.id() + ":" + b.level + ">" + b.targetLevel + ":" + (b.rotation & 3),
                k -> Blueprint.buildOrder(diff(from, to)));
        int want = (int) Math.floor(order.size() * Math.min(1.0, b.progress / Math.max(1, def.time())));
        int done = PLACED.getOrDefault(key(plot, b), 0);
        if (done == 0 && from != null) {
            // Начало улучшения: лишнее с прежнего уровня убирается сразу
            for (BlockPos rel : from.blocks().keySet()) {
                if (!to.blocks().containsKey(rel)) level.setBlock(o.offset(rel), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        for (int i = done; i < want; i++) {
            var e = order.get(i);
            BlockPos pos = o.offset(e.getKey());
            level.setBlock(pos, e.getValue(), Block.UPDATE_ALL);
            // При ускоренной стройке за такт встают сотни блоков: пыль — не больше чем у сорока
            if (want - done <= 40 || i % ((want - done) / 40 + 1) == 0) com.moonDark.effects.MoonEffects.blockBuilt(level, pos, e.getValue(), i);
        }
        if (want > done) {
            PLACED.put(key(plot, b), want);
        }
    }

    /** Блоки, которые нужно поставить для перехода между уровнями. */
    static Map<BlockPos, BlockState> diff(@Nullable Blueprint from, Blueprint to) {
        if (from == null) return to.blocks();
        Map<BlockPos, BlockState> out = new java.util.LinkedHashMap<>();
        to.blocks().forEach((pos, state) -> {
            if (!state.equals(from.blocks().get(pos))) out.put(pos, state);
        });
        return out;
    }

    private static void complete(@Nullable ServerLevel level, DomainManager.Plot plot, Building b, MinecraftServer server) {
        b.level = b.targetLevel;
        b.targetLevel = 0;
        b.progress = 0;
        PLACED.remove(key(plot, b));
        if (level != null && level.isLoaded(b.origin(plot.center()))) {
            DomainBuilder.place(level, b.origin(plot.center()), BuildingBlueprints.get(b.type, b.level, b.rotation));
            BlockPos o = b.origin(plot.center());
            com.moonDark.effects.MoonEffects.buildingDone(level, o, b);
        }
        if (b.type == BuildingType.CASTLE && level != null) DomainBuilder.island(level, plot, plot.radius(false));
        ServerPlayer owner = server.getPlayerList().getPlayer(plot.owner());
        if (owner != null) {
            owner.displayClientMessage(Component.translatable("message.moon_dark.domain.built", b.type.displayName(), b.level), false);
        }
    }

    static boolean produce(MinecraftServer server, DomainManager.Plot plot, Building b) {
        BuildingDefs.Level def = BuildingDefs.server(b.type, b.level);
        if (def == null) return false;
        switch (b.type) {
            case MINE -> {
                // Тёмная материя в минуту на рабочего; ремесленник добывает больше
                b.buffer += def.stat("dark_matter_per_min") * b.workSpeed() * debugSpeed / 60.0;
                long whole = (long) b.buffer;
                if (whole > 0) {
                    b.buffer -= whole;
                    long put = plot.storage.add(DomainResource.DARK_MATTER, whole, plot.capacity(false));
                    ServerLevel level = DomainManager.domainLevel(server);
                    if (put > 0 && level != null) com.moonDark.effects.MoonEffects.mined(level, b.origin(plot.center()), b, put);
                    return true;
                }
            }
            case TRANSMUTER -> {
                return Transmutation.tick(server, plot, b, def);
            }
            case FORGE -> {
                return ForgeRecipes.tick(server, plot, b);
            }
            case SCRIPTORIUM -> {
                return Scriptorium.tick(server, plot, b);
            }
            case BARRACKS -> {
                ServerPlayer owner = server.getPlayerList().getPlayer(plot.owner());
                if (owner == null) return false;
                b.buffer += def.stat("xp_per_min") / 60.0;
                int whole = (int) b.buffer;
                if (whole > 0) {
                    b.buffer -= whole;
                    ShadowArmy army = ArmyManager.getArmy(owner);
                    for (ShadowRecord r : army.getAllRecords()) {
                        // Опыт получают отдыхающие в коллекции, не работающие и не на поле
                        if (!r.isWorking() && !onField(army, r.getId())) r.addTrainingXp(whole);
                    }
                    army.markDirty();
                }
            }
            default -> {
            }
        }
        return false;
    }

    private static boolean onField(ShadowArmy army, String id) {
        for (Mob m : army.getEliteWarriors()) {
            if (id.equals(com.moonDark.army.Warriors.recordId(m))) return true;
        }
        return false;
    }

    // ===== Эффекты зданий для остальной игры =====

    @Nullable
    private static Building working(@Nullable DomainManager.Plot plot, BuildingType type) {
        if (plot == null) return null;
        for (Building b : plot.buildings.values()) {
            if (b.type == type && b.level > 0 && !b.workers.isEmpty()) return b;
        }
        return null;
    }

    @Nullable
    private static DomainManager.Plot plotOf(Player player) {
        if (player.level().isClientSide || player.getServer() == null) return DomainClientState.plot();
        return DomainManager.get(player.getServer()).existing(player.getUUID());
    }

    private static double stat(Player player, BuildingType type, String key, @Nullable ShadowRole needed) {
        Building b = working(plotOf(player), type);
        if (b == null || (needed != null && !b.hasRole(needed))) return 0;
        BuildingDefs.Level def = BuildingDefs.level(b.type, b.level, player.level().isClientSide);
        return def == null ? 0 : def.stat(key);
    }

    /** Доля силы Алтаря Возврата, когда среди рабочих нет мага. TODO(balance) */
    public static final double ALTAR_WITHOUT_MAGE = 0.5;

    /** Алтарь Возврата: доля, на которую короче перезарядка воинов. Работает с любым воином, с магом — вдвое сильнее. */
    public static double altarReduction(Player player) {
        Building b = working(plotOf(player), BuildingType.ALTAR);
        return stat(player, BuildingType.ALTAR, "cooldown_reduction", null) * (b != null && b.hasRole(ShadowRole.MAGE) ? 1 : ALTAR_WITHOUT_MAGE);
    }

    /** Кузня: прибавка брони воинов (доля). */
    public static double forgeArmor(Player player) {
        return stat(player, BuildingType.FORGE, "armor_bonus", null);
    }

    /** Кузня: прибавка урона воинов (доля). */
    public static double forgeDamage(Player player) {
        return stat(player, BuildingType.FORGE, "damage_bonus", null);
    }

    /** Скрипторий: прибавка к опыту воинов (доля). */
    public static double scriptoriumXp(Player player) {
        return stat(player, BuildingType.SCRIPTORIUM, "xp_bonus", null);
    }

    // ===== Служебное =====

    private static int key(DomainManager.Plot plot, Building b) {
        return plot.index() * 10007 + b.id;
    }

    /** Данные участка изменились: сохранить и разослать владельцу. */
    public static void changed(MinecraftServer server, DomainManager.Plot plot) {
        DomainManager.get(server).setDirty();
        ServerPlayer owner = server.getPlayerList().getPlayer(plot.owner());
        if (owner != null) DomainSync.send(owner, plot);
    }

    static void log(String msg, Object... args) {
        MoonDark.LOGGER.debug("[Владения] " + msg, args);
    }
}
