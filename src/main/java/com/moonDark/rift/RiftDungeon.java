package com.moonDark.rift;

import com.moonDark.MoonDark;
import com.moonDark.army.Warriors;
import com.moonDark.config.MoonDarkConfig;
import com.moonDark.item.Items;
import com.moonDark.playerclass.PlayerClasses;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Container;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Временные комнаты разлома (этап 4.2, до наполнения тем в 4.3): подземелье строится кодом.
 * <p>
 * Цепочка вдоль +Z от площадки начала: коридор → комната → … → зал босса. Комнат с мобами
 * {@code roomsMinimum + 1,5 × глубина}; ворота выхода комнаты открываются, когда в ней не осталось мобов.
 * Мобы появляются, когда участник входит в комнату; сила — по стадии и числу игроков на старте.
 * После смерти босса: общий сундук (лут-таблица по стадии, сундуков больше с глубиной),
 * Жемчужины Пустоты каждому Монарху лично, трещина выхода в зале и таймер до схлопывания.
 * Мобы — пока ванильные заместители тем; свои мобы и боссы — этапы 4.3–4.4.
 */
public final class RiftDungeon {

    static final int ROOM_HALF = 7;
    static final int BOSS_HALF = 10;
    static final int CORRIDOR = 5;
    static final int ROOM_HEIGHT = 7;
    static final int BOSS_HEIGHT = 10;
    /** Метка моба разлома: номер экземпляра. */
    public static final String TAG_RIFT = "MoonDarkRift";
    /** Множитель урона моба разлома (применяется в {@link RiftEvents}). */
    public static final String TAG_DAMAGE = "MoonDarkRiftDamage";

    private static final ResourceLocation HEALTH_ID = ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "rift_health");
    /** Полосы здоровья боссов: по номеру экземпляра, не сохраняются (пересоздаются). */
    private static final Map<Integer, ServerBossEvent> BOSS_BARS = new HashMap<>();

    private RiftDungeon() {
    }

    // ===== Оформление тем =====

    record Palette(BlockState floor, BlockState wall, BlockState pillar, BlockState accent, BlockState light, BlockState gate) {
    }

    static Palette palette(RiftTheme theme) {
        return switch (theme) {
            case CASTELLAN -> new Palette(Blocks.POLISHED_DEEPSLATE.defaultBlockState(), Blocks.DEEPSLATE_BRICKS.defaultBlockState(),
                    Blocks.CHISELED_DEEPSLATE.defaultBlockState(), Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState(),
                    Blocks.SEA_LANTERN.defaultBlockState(), grate(theme));
            case ASKADAR -> new Palette(Blocks.SMOOTH_SANDSTONE.defaultBlockState(), Blocks.CUT_SANDSTONE.defaultBlockState(),
                    Blocks.CHISELED_SANDSTONE.defaultBlockState(), Blocks.GOLD_BLOCK.defaultBlockState(),
                    Blocks.SHROOMLIGHT.defaultBlockState(), grate(theme));
            case MALKHOR -> new Palette(Blocks.POLISHED_BLACKSTONE.defaultBlockState(), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(),
                    Blocks.CRYING_OBSIDIAN.defaultBlockState(), Blocks.AMETHYST_BLOCK.defaultBlockState(),
                    Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState(), grate(theme));
        };
    }

    /** Рядовые мобы темы; состав отряда — {@link #squad}. */
    static List<EntityType<? extends Mob>> mobs(RiftTheme theme) {
        return switch (theme) {
            case CASTELLAN -> List.of(com.moonDark.entity.ModEntities.KLINKOVIK.get(), com.moonDark.entity.ModEntities.TOPORNIK.get());
            case ASKADAR -> List.of(com.moonDark.entity.ModEntities.DRAKE_OHOTNIK.get(), com.moonDark.entity.ModEntities.ZVEZDNY_ZMEY.get());
            case MALKHOR -> List.of(com.moonDark.entity.ModEntities.OSKOLOK_PESHKA.get(), com.moonDark.entity.ModEntities.SLEPOY_SLON.get());
        };
    }

    /**
     * Состав отряда комнаты. Кастелан (геймкарта, «Мобы Кастелана»): мобы собираются в связки —
     * клинковики и топорники давят числом (их на 3 больше обычного счёта: поодиночке слабые),
     * снайпер с 4 мобов (второй с 8), тяжёлый — ремонтный автомат или таран — с 5 мобов, чаще на
     * глубине, второй тяжёлый с 9. Аскадар: стая дрейков, змеи с 3 мобов, страж с 5. Малхор: пешки,
     * слоны с 3, ладья с 5. TODO(balance)
     */
    public static List<EntityType<? extends Mob>> squad(RiftTheme theme, int count, int depth, RandomSource random) {
        List<EntityType<? extends Mob>> out = new ArrayList<>();
        if (theme != RiftTheme.CASTELLAN) {
            boolean dragons = theme == RiftTheme.ASKADAR;
            EntityType<? extends Mob> heavy = dragons ? com.moonDark.entity.ModEntities.DRAKON_STRAZH.get() : com.moonDark.entity.ModEntities.PUSTAYA_LADYA.get();
            EntityType<? extends Mob> special = dragons ? com.moonDark.entity.ModEntities.ZVEZDNY_ZMEY.get() : com.moonDark.entity.ModEntities.SLEPOY_SLON.get();
            if (count >= 5 && random.nextFloat() < 0.35F + 0.08F * depth) out.add(heavy);
            if (count >= 9 && random.nextFloat() < 0.4F) out.add(heavy);
            int specials = count >= 8 ? 2 : count >= 3 ? 1 : 0;
            for (int i = 0; i < specials; i++) out.add(special);
            while (out.size() < count + 1) out.add(mobs(theme).getFirst());
            return out;
        }
        int total = count + 3;
        if (count >= 5 && random.nextFloat() < 0.35F + 0.08F * depth) {
            boolean ram = random.nextBoolean();
            out.add(ram ? com.moonDark.entity.ModEntities.PORSHNEVOY_TARAN.get() : com.moonDark.entity.ModEntities.REMONTNY_AVTOMAT.get());
            if (count >= 9 && random.nextFloat() < 0.4F) {
                out.add(ram ? com.moonDark.entity.ModEntities.REMONTNY_AVTOMAT.get() : com.moonDark.entity.ModEntities.PORSHNEVOY_TARAN.get());
            }
        }
        int snipers = count >= 8 ? 2 : count >= 4 ? 1 : 0;
        for (int i = 0; i < snipers; i++) out.add(com.moonDark.entity.ModEntities.SNAYPER.get());
        int rest = Math.max(0, total - out.size());
        int axes = Math.round(rest * 0.3F);
        for (int i = 0; i < axes; i++) out.add(com.moonDark.entity.ModEntities.TOPORNIK.get());
        while (out.size() < total) out.add(com.moonDark.entity.ModEntities.KLINKOVIK.get());
        return out;
    }

    /** Босс темы: у Кастелана — Командор-автомат или Страж Цитадели наугад (геймкарта); у Аскадара — Звёздный Старейшина, у Малхора — Безымянный ферзь (заглушка). */
    static EntityType<? extends Mob> boss(RiftTheme theme, RandomSource random) {
        return switch (theme) {
            case CASTELLAN -> random.nextBoolean() ? com.moonDark.entity.ModEntities.KOMANDOR_AVTOMAT.get()
                    : com.moonDark.entity.ModEntities.STRAZH_CITADELI.get();
            case ASKADAR -> com.moonDark.entity.ModEntities.ZVEZDNY_STAREJSHINA.get();
            case MALKHOR -> com.moonDark.entity.ModEntities.BEZYMYANNY_FERZ.get();
        };
    }

    // ===== Раскладка =====

    /** Боевых комнат до зала босса: основа из настроек и ещё по полторы на глубину. */
    public static int roomCount(int depth) {
        return MoonDarkConfig.RIFT_ROOMS_BASE.get() + (3 * depth + 1) / 2;
    }

    /** Помещения экземпляра по порядку постройки (сохраняются вместе с ним). */
    public static List<RiftRoom> layout(RiftInstance instance) {
        return instance.layout;
    }

    /** Боевые комнаты (с мобами), без зала босса. */
    public static List<RiftRoom> combatRooms(RiftInstance instance) {
        List<RiftRoom> out = new ArrayList<>();
        for (RiftRoom room : instance.layout) if (room.kind == RiftRoom.Kind.COMBAT || room.kind == RiftRoom.Kind.VAULT) out.add(room);
        return out;
    }

    @org.jetbrains.annotations.Nullable
    public static RiftRoom bossRoom(RiftInstance instance) {
        for (RiftRoom room : instance.layout) if (room.boss()) return room;
        return null;
    }

    /**
     * Линейная раскладка (темы без комнат-шаблонов и запасной вариант): площадка, коридор,
     * комната, …, зал босса — по прямой на юг.
     */
    static List<RiftRoom> linearLayout(RiftInstance instance) {
        List<RiftRoom> list = new ArrayList<>();
        BlockPos c = instance.start;
        int r = RiftManager.PLATFORM_RADIUS;
        RiftRoom start = new RiftRoom(0, RiftRoom.Kind.START, new BoundingBox(c.getX() - r, c.getY() - 1, c.getZ() - r,
                c.getX() + r, c.getY() + 1, c.getZ() + r));
        start.exitSpot = c.offset(0, 0, -r + 1);
        list.add(start);
        int z = c.getZ() + r + 1;
        for (int i = 0; i <= instance.rooms; i++) {
            boolean boss = i == instance.rooms;
            int half = boss ? BOSS_HALF : ROOM_HALF, height = boss ? BOSS_HEIGHT : ROOM_HEIGHT;
            int center = z + CORRIDOR + half;
            list.add(new RiftRoom(list.size(), RiftRoom.Kind.PASSAGE, new BoundingBox(c.getX() - 2, c.getY() - 1, z,
                    c.getX() + 2, c.getY() + 4, z + CORRIDOR - 1)));
            RiftRoom room = new RiftRoom(list.size(), boss ? RiftRoom.Kind.BOSS : RiftRoom.Kind.COMBAT,
                    new BoundingBox(c.getX() - half, c.getY() - 1, center - half, c.getX() + half, c.getY() + height, center + half));
            if (boss) {
                room.bossSpot = new BlockPos(c.getX(), c.getY(), center + 3);
                room.exitSpot = new BlockPos(c.getX(), c.getY(), center + half - 4);
            } else {
                room.gates.add(new RiftRoom.Gate(new BlockPos(c.getX(), c.getY(), center + half), Direction.SOUTH));
            }
            list.add(room);
            z = center + half + 1;
        }
        return list;
    }

    // ===== Постройка и очистка =====

    /** Подземелье: Jigsaw-сборка из комнат темы, если они есть, иначе линейная раскладка; выходы комнат закрыты. */
    static void build(ServerLevel level, RiftInstance instance) {
        int target = roomCount(instance.depth);
        instance.layout.clear();
        Palette p = palette(instance.theme);
        RiftJigsaw.Result result = RiftJigsaw.supports(level, instance.theme) ? RiftJigsaw.build(level, instance, instance.start, target) : null;
        if (result != null) {
            instance.layout.addAll(result.rooms());
            instance.startYaw = result.startYaw();
            instance.rooms = result.combat();
        } else {
            instance.rooms = target;
            instance.layout.addAll(linearLayout(instance));
            clear(level, instance);
            platform(level, instance, p);
            int z = instance.start.getZ() + RiftManager.PLATFORM_RADIUS + 1;
            for (RiftRoom room : instance.layout) {
                if (!room.kind.fights()) continue;
                int half = (room.box.maxX() - room.box.minX()) / 2;
                corridor(level, room.center().getX(), instance.start.getY(), z, z + CORRIDOR - 1, p);
                room(level, room.center().atY(instance.start.getY()), half, room.box.maxY() - instance.start.getY(), room.boss(), p);
                z = room.center().getZ() + half + 1;
            }
            instance.startYaw = 0;
        }
        for (RiftRoom room : instance.layout) {
            if (room.kind.fights() && !room.boss()) gates(level, room, p, true);
            if (room.kind == RiftRoom.Kind.START && room.exitSpot != null) {
                RiftEntity exit = RiftEntity.exit(level, instance);
                exit.moveTo(room.exitSpot.getX() + 0.5, room.exitSpot.getY(), room.exitSpot.getZ() + 0.5, instance.startYaw, 0);
                level.addFreshEntity(exit);
            }
        }
    }

    /** Для сценария проверок: собрать подземелье темы в точке, без участников; вернуть помещения. */
    public static List<RiftRoom> debugBuild(ServerLevel level, RiftTheme theme, int depth, BlockPos start, int id) {
        RiftInstance instance = new RiftInstance(id, 0, theme, RiftStage.values()[0], depth, 1, level.dimension(),
                net.minecraft.world.phys.Vec3.ZERO, UUID.randomUUID(), start);
        build(level, instance);
        return instance.layout;
    }

    /** Для витрины: все комнаты темы — начало, зал босса, комнаты и коридоры. */
    public static List<String> debugRooms(RiftTheme theme) {
        List<String> out = new ArrayList<>();
        for (String pool : new String[]{"start", "boss", "rooms", "corridors"}) {
            try (java.io.InputStream in = RiftDungeon.class.getResourceAsStream("/data/" + MoonDark.MOD_ID + "/worldgen/template_pool/rift/" + theme.id() + "/" + pool + ".json")) {
                var json = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                for (var e : json.getAsJsonArray("elements")) {
                    String id = e.getAsJsonObject().getAsJsonObject("element").get("location").getAsString();
                    out.add(id.substring(id.lastIndexOf('/') + 1));
                }
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }
        return out;
    }

    /** Для витрины: одна комната углом в точке — так же, как её ставит сборка. */
    public static BoundingBox debugRoom(ServerLevel level, RiftTheme theme, String name, BlockPos at) {
        var templates = level.getStructureManager();
        var element = net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement.single(MoonDark.MOD_ID + ":rift/" + theme.id() + "/" + name)
                .apply(net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool.Projection.RIGID);
        BoundingBox box = element.getBoundingBox(templates, at, net.minecraft.world.level.block.Rotation.NONE);
        element.place(templates, level, level.structureManager(), level.getChunkSource().getGenerator(), at, at, net.minecraft.world.level.block.Rotation.NONE,
                BoundingBox.infinite(), level.random, net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings.IGNORE_WATERLOGGING, false);
        // Убранство — как в настоящей сборке: проходы и точки мобов берутся из чертежа
        RiftRoom room = new RiftRoom(0, RiftRoom.Kind.COMBAT, box);
        room.template = name;
        boolean combat = false;
        if (element instanceof net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement single) {
            for (var info : single.getDataMarkers(templates, at, net.minecraft.world.level.block.Rotation.NONE, true)) {
                String meta = info.nbt() == null ? "" : info.nbt().getString("metadata");
                if (meta.equals("mob")) room.spawns.add(info.pos());
                if (meta.equals("kind:combat")) combat = true;
            }
        }
        List<RiftRoom.Gate> doors = new ArrayList<>();
        for (var info : element.getShuffledJigsawBlocks(templates, at, net.minecraft.world.level.block.Rotation.NONE, level.random)) {
            if (info.nbt() != null && info.nbt().getString("name").endsWith(":door")) doors.add(new RiftRoom.Gate(info.pos(), net.minecraft.world.level.block.JigsawBlock.getFrontFacing(info.state())));
        }
        if (combat) RiftDecor.decorate(level, theme, room, doors, true, level.random);
        for (BlockPos chest : room.chests) level.setBlock(chest, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, RiftDecor.awayFromWall(level, chest)), Block.UPDATE_ALL);
        return box;
    }

    /** Для сценария проверок: убрать собранное {@link #debugBuild}. */
    public static void debugClear(ServerLevel level, List<RiftRoom> rooms, BlockPos start) {
        RiftInstance instance = new RiftInstance(-1, 0, RiftTheme.CASTELLAN, RiftStage.values()[0], 1, 1, level.dimension(),
                net.minecraft.world.phys.Vec3.ZERO, UUID.randomUUID(), start);
        instance.layout.addAll(rooms);
        clear(level, instance);
        for (Entity e : level.getEntitiesOfClass(RiftEntity.class, new AABB(start).inflate(200))) e.discard();
    }

    private static void platform(ServerLevel level, RiftInstance instance, Palette p) {
        BlockPos c = instance.start;
        int r = RiftManager.PLATFORM_RADIUS;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                boolean border = Math.abs(dx) == r || Math.abs(dz) == r;
                set(level, c.offset(dx, -1, dz), border ? p.wall() : p.floor());
            }
        }
        for (int[] corner : new int[][]{{-r, -r}, {r, -r}, {-r, r}, {r, r}}) {
            set(level, c.offset(corner[0], 0, corner[1]), Blocks.SOUL_LANTERN.defaultBlockState());
        }
    }

    private static void corridor(ServerLevel level, int x, int y, int z0, int z1, Palette p) {
        for (int z = z0; z <= z1; z++) {
            for (int dx = -2; dx <= 2; dx++) {
                boolean side = Math.abs(dx) == 2;
                set(level, new BlockPos(x + dx, y - 1, z), side ? p.wall() : p.floor());
                for (int dy = 0; dy <= 3; dy++) set(level, new BlockPos(x + dx, y + dy, z), side ? p.wall() : Blocks.AIR.defaultBlockState());
                set(level, new BlockPos(x + dx, y + 4, z), dx == 0 && z == (z0 + z1) / 2 ? p.light() : p.wall());
            }
        }
    }

    private static void room(ServerLevel level, BlockPos c, int h, int height, boolean boss, Palette p) {
        for (int dx = -h; dx <= h; dx++) {
            for (int dz = -h; dz <= h; dz++) {
                boolean wall = Math.abs(dx) == h || Math.abs(dz) == h;
                boolean corner = Math.abs(dx) == h && Math.abs(dz) == h;
                set(level, c.offset(dx, -1, dz), (dx + dz) % 4 == 0 && !wall ? p.pillar() : p.floor());
                for (int dy = 0; dy < height; dy++) {
                    BlockState state;
                    if (corner || (wall && (Math.abs(dx) % 4 == 0 && Math.abs(dz) == h || Math.abs(dz) % 4 == 0 && Math.abs(dx) == h))) {
                        state = p.pillar();
                    } else if (wall) {
                        state = dy == 2 ? p.accent() : p.wall();
                    } else {
                        state = Blocks.AIR.defaultBlockState();
                    }
                    set(level, c.offset(dx, dy, dz), state);
                }
                boolean lamp = !wall && Math.abs(dx) % 5 == 2 && Math.abs(dz) % 5 == 2;
                set(level, c.offset(dx, height, dz), lamp ? p.light() : p.wall());
            }
        }
        // Колонны внутри: укрытие от стрел
        int col = boss ? 6 : 3;
        for (int[] at : new int[][]{{-col, -col}, {col, -col}, {-col, col}, {col, col}}) {
            for (int dy = 0; dy < height; dy++) set(level, c.offset(at[0], dy, at[1]), p.pillar());
        }
        // Проёмы: вход с севера всегда открыт, выход на юг (кроме зала босса) — ворота
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = 0; dy <= 2; dy++) {
                set(level, c.offset(dx, dy, -h), Blocks.AIR.defaultBlockState());
                if (!boss) set(level, c.offset(dx, dy, h), Blocks.AIR.defaultBlockState());
            }
        }
    }

    /** Решётка ворот темы. */
    private static BlockState grate(RiftTheme theme) {
        return com.moonDark.block.ThemeBlocks.get(switch (theme) {
            case CASTELLAN -> com.moonDark.block.ThemeBlocks.Theme.CITADEL;
            case ASKADAR -> com.moonDark.block.ThemeBlocks.Theme.STAR;
            case MALKHOR -> com.moonDark.block.ThemeBlocks.Theme.VOID;
        }, com.moonDark.block.ThemeBlocks.Form.GRATE).defaultBlockState();
    }

    /** Выходы комнаты вглубь: закрыть (решётка) или открыть (воздух). */
    static void gates(ServerLevel level, RiftRoom room, Palette p, boolean closed) {
        for (RiftRoom.Gate gate : room.gates) {
            for (BlockPos pos : gate.opening()) {
                // Решётка сразу соединяется с рамой и соседними прутьями
                level.setBlock(pos, closed ? Block.updateFromNeighbourShapes(p.gate(), level, pos) : Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
    }

    /** Убрать всё построенное (и содержимое сундуков — чтобы не высыпалось на пол). */
    static void clear(ServerLevel level, RiftInstance instance) {
        List<RiftRoom> rooms = instance.layout.isEmpty() ? linearLayout(instance) : instance.layout;
        for (RiftRoom room : rooms) {
            BoundingBox b = room.box;
            for (BlockPos pos : BlockPos.betweenClosed(b.minX() - 1, b.minY() - 1, b.minZ() - 1, b.maxX() + 1, b.maxY() + 1, b.maxZ() + 1)) {
                if (level.getBlockState(pos).isAir()) continue;
                BlockEntity be = level.getBlockEntity(pos);
                if (be instanceof Container container) container.clearContent();
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    private static void set(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
    }

    // ===== Ход подземелья (раз в секунду) =====

    static void tick(MinecraftServer server, ServerLevel level, RiftManager manager, RiftInstance instance, long now) {
        if (instance.rooms <= 0) return; // разлом, начатый до появления комнат
        if (instance.layout.isEmpty()) migrate(instance);
        Palette p = palette(instance.theme);
        for (RiftRoom room : instance.layout) {
            if (!room.kind.fights()) continue;
            if (room.state == RiftRoom.ACTIVE) {
                // Пока чанки комнаты не загружены, мобов не видно, но они живы: ход комнаты ждёт
                if (!loaded(level, room)) continue;
                room.mobs.removeIf(uuid -> {
                    Entity e = level.getEntity(uuid);
                    return e == null || !e.isAlive() || Warriors.owner(e) != null;
                });
                if (room.boss()) {
                    Entity boss = instance.boss == null ? null : level.getEntity(instance.boss);
                    if (boss != null) instance.bossPos = boss.position();
                    if (!instance.bossDefeated && (boss == null || !boss.isAlive() || Warriors.owner(boss) != null)) {
                        defeatBoss(server, level, manager, instance, room, now);
                    }
                } else if (room.mobs.isEmpty()) {
                    room.state = RiftRoom.CLEARED;
                    instance.cleared++;
                    gates(level, room, p, false);
                    for (RiftRoom.Gate gate : room.gates) com.moonDark.effects.MoonEffects.passageOpened(level, gate);
                    if (level.getDifficulty() != Difficulty.PEACEFUL) roomChests(level, instance, room);
                    BlockPos at = room.gates.isEmpty() ? room.center() : room.gates.get(0).base();
                    level.playSound(null, at, SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 1.0F, 0.6F);
                    tell(server, instance, Component.translatable("message.moon_dark.rift.room_cleared"));
                }
                manager.setDirty();
            } else if (room.state == RiftRoom.IDLE && !instance.bossDefeated) {
                // Участник вошёл — появляются мобы, выходы закрыты
                for (UUID uuid : instance.participants) {
                    ServerPlayer player = server.getPlayerList().getPlayer(uuid);
                    if (player != null && player.level() == level && player.isAlive() && room.inside().contains(player.position())) {
                        activate(server, level, instance, room);
                        manager.setDirty();
                        break;
                    }
                }
            }
        }
        // После босса: таймер до схлопывания
        if (instance.closeAt > 0) {
            long left = instance.closeAt - now;
            if (left <= 0) {
                manager.close(server, instance);
            } else if (left % 200 < 20 || left <= 200) {
                for (UUID uuid : instance.participants) {
                    ServerPlayer player = server.getPlayerList().getPlayer(uuid);
                    if (player != null) player.displayClientMessage(
                            Component.translatable("message.moon_dark.rift.closing", (left + 19) / 20), true);
                }
            }
        }
    }

    /** Все чанки комнаты активны и их сущности загружены: ненайденный моб действительно погиб. */
    private static boolean loaded(ServerLevel level, RiftRoom room) {
        BoundingBox b = room.box;
        for (int x = b.minX() >> 4; x <= b.maxX() >> 4; x++) {
            for (int z = b.minZ() >> 4; z <= b.maxZ() >> 4; z++) {
                net.minecraft.world.level.ChunkPos chunk = new net.minecraft.world.level.ChunkPos(x, z);
                if (!level.areEntitiesLoaded(chunk.toLong()) || !level.isPositionEntityTicking(chunk.getWorldPosition())) return false;
            }
        }
        return true;
    }

    /** Разлом из сохранения до правок 7: восстановить линейную раскладку и ход по номерам комнат. */
    private static void migrate(RiftInstance instance) {
        instance.layout.addAll(linearLayout(instance));
        int n = 0;
        for (RiftRoom room : instance.layout) {
            if (!room.kind.fights()) continue;
            if (n < instance.cleared) room.state = RiftRoom.CLEARED;
            else if (n == instance.activated) {
                room.state = RiftRoom.ACTIVE;
                room.mobs.addAll(instance.roomMobs);
            }
            n++;
        }
        instance.roomMobs.clear();
    }

    /** Множитель здоровья мобов: стадия и игроки группы на старте (один раз). */
    public static double healthMultiplier(RiftInstance instance, boolean boss) {
        double mult = 1 + MoonDarkConfig.RIFT_HEALTH_PER_STAGE.get() * instance.stage.ordinal()
                + MoonDarkConfig.RIFT_HEALTH_PER_PLAYER.get() * Math.max(0, instance.startPlayers - 1);
        return boss ? mult * MoonDarkConfig.RIFT_BOSS_HEALTH.get() : mult;
    }

    public static double damageMultiplier(RiftInstance instance) {
        return 1 + MoonDarkConfig.RIFT_DAMAGE_PER_STAGE.get() * instance.stage.ordinal();
    }

    static void activate(MinecraftServer server, ServerLevel level, RiftInstance instance, RiftRoom room) {
        instance.activated = room.index();
        room.state = RiftRoom.ACTIVE;
        room.mobs.clear();
        RandomSource random = level.random;
        int players = Math.max(1, instance.startPlayers);
        List<EntityType<? extends Mob>> types = mobs(instance.theme);
        // Точки появления из шаблона, вперемешку; не хватает — по кругу
        List<BlockPos> spots = new ArrayList<>(room.spawns);
        java.util.Collections.shuffle(spots, new java.util.Random(random.nextLong()));
        if (room.boss()) {
            BlockPos at = room.bossSpot != null ? room.bossSpot : room.center().offset(0, 0, 3);
            Mob boss = spawn(level, instance, boss(instance.theme, random), at, true);
            if (boss != null) {
                // Босс Цитадели воюет с залом: границы и метки появления — его арена
                if (boss instanceof com.moonDark.rift.RiftBoss castellan) castellan.setArena(room.box, room.spawns);
                instance.boss = boss.getUUID();
                room.mobs.add(boss.getUUID());
                boss.setCustomName(Component.translatable("rift.moon_dark.boss", boss.getType().getDescription()));
            }
            int minions = 1 + players;
            for (int i = 0; i < minions; i++) spawnInRoom(level, instance, room, spots, i, types.get(random.nextInt(types.size())), random);
            tell(server, instance, Component.translatable("message.moon_dark.rift.boss_room"));
        } else {
            int count = MoonDarkConfig.RIFT_MOBS_PER_ROOM.get() + instance.depth / 2 + 2 * (players - 1);
            // Большой зал — на пару мобов больше
            if (room.spawns.size() >= 10) count += 2;
            List<EntityType<? extends Mob>> squad = squad(instance.theme, count, instance.depth, random);
            for (int i = 0; i < squad.size(); i++) spawnInRoom(level, instance, room, spots, i, squad.get(i), random);
            tell(server, instance, Component.translatable("message.moon_dark.rift.room", instance.cleared + 1, instance.rooms));
        }
        if (level.getDifficulty() == Difficulty.PEACEFUL) tell(server, instance, Component.translatable("message.moon_dark.rift.peaceful"));
    }

    private static void spawnInRoom(ServerLevel level, RiftInstance instance, RiftRoom room, List<BlockPos> spots, int n,
                                    EntityType<? extends Mob> type, RandomSource random) {
        if (!spots.isEmpty()) {
            BlockPos at = spots.get(n % spots.size());
            // Повтор точки — со сдвигом на клетку, чтобы не стоять друг в друге
            if (n >= spots.size()) at = at.offset(random.nextInt(3) - 1, 0, random.nextInt(3) - 1);
            if (!level.getBlockState(at).isAir() || !level.getBlockState(at.above()).isAir()) at = spots.get(n % spots.size());
            Mob mob = spawn(level, instance, type, at, false);
            if (mob != null) room.mobs.add(mob.getUUID());
            return;
        }
        BoundingBox b = room.box;
        int y = room.center().getY();
        for (int attempt = 0; attempt < 10; attempt++) {
            // Дальние две трети комнаты: не прямо у входа (линейная раскладка — вход с севера)
            int w = b.maxX() - b.minX() - 3, d = (b.maxZ() - b.minZ()) * 2 / 3 - 2;
            BlockPos pos = new BlockPos(b.minX() + 2 + random.nextInt(Math.max(1, w)), y, b.maxZ() - 2 - random.nextInt(Math.max(1, d)));
            if (level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()) {
                Mob mob = spawn(level, instance, type, pos, false);
                if (mob != null) room.mobs.add(mob.getUUID());
                return;
            }
        }
    }

    private static Mob spawn(ServerLevel level, RiftInstance instance, EntityType<? extends Mob> type, BlockPos pos, boolean boss) {
        Mob mob = type.create(level);
        if (mob == null) return null;
        mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 180, 0);
        // Оружие скелетам и иллагерам; без наездников и прочих побочных сущностей
        if (mob instanceof AbstractSkeleton || mob instanceof AbstractIllager) {
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null);
        }
        mob.setPersistenceRequired();
        AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
        // Боссы Цитадели со своим здоровьем — без множителя заместителей (только стадия и группа)
        double mult = healthMultiplier(instance, boss && !(mob instanceof com.moonDark.rift.RiftBoss));
        if (health != null && mult > 1) {
            health.addPermanentModifier(new AttributeModifier(HEALTH_ID, mult - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        mob.setHealth(mob.getMaxHealth());
        AttributeInstance follow = mob.getAttribute(Attributes.FOLLOW_RANGE);
        if (follow != null) follow.setBaseValue(Math.max(follow.getBaseValue(), 40));
        mob.getPersistentData().putInt(TAG_RIFT, instance.id);
        mob.getPersistentData().putDouble(TAG_DAMAGE, damageMultiplier(instance));
        if (!level.addFreshEntity(mob)) return null;
        return mob;
    }

    // ===== Победа =====

    private static void defeatBoss(MinecraftServer server, ServerLevel level, RiftManager manager, RiftInstance instance, RiftRoom room, long now) {
        instance.bossDefeated = true;
        room.state = RiftRoom.CLEARED;
        instance.cleared = instance.rooms + 1;
        instance.closeAt = now + MoonDarkConfig.RIFT_CLOSE_AFTER_BOSS_TICKS.get();
        ServerBossEvent bar = BOSS_BARS.remove(instance.id);
        if (bar != null) bar.removeAllPlayers();
        int seconds = MoonDarkConfig.RIFT_CLOSE_AFTER_BOSS_TICKS.get() / 20;
        tell(server, instance, Component.translatable("message.moon_dark.rift.boss_defeated", seconds));
        // Без отдельного звука: у босса есть свой звук смерти
        com.moonDark.effects.MoonEffects.bossFallen(level, instance.bossPos != null ? instance.bossPos
                : net.minecraft.world.phys.Vec3.atBottomCenterOf(room.bossSpot != null ? room.bossSpot : room.center()), instance.theme);
        // Трещина выхода в зале: забрать воина и лут и уйти, не дожидаясь таймера
        BlockPos at = room.exitSpot != null ? room.exitSpot : room.center();
        RiftEntity exit = RiftEntity.exit(level, instance);
        exit.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        level.addFreshEntity(exit);
        // В мирном режиме мобов нет — и награды нет
        if (level.getDifficulty() == Difficulty.PEACEFUL) return;
        placeChests(level, instance, room);
        for (UUID uuid : instance.participants) {
            int pearls = rollPearls(instance, level.random);
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null) {
                manager.addPendingPearls(uuid, pearls); // при входе — если Монарх
                manager.addPendingShard(uuid, instance.theme);
            } else {
                givePearls(player, pearls);
                giveShard(player, instance.theme);
            }
        }
    }

    /** Чем набит сундук: у каждого вида своя лут-таблица на каждую стадию, у клада темы — ещё и на каждую тему. */
    public enum Loot {
        SUPPLIES, ARMS, ARCANE, RICHES, THEME;

        /** Таблица вида для стадии {@code tier} (0…4). */
        public ResourceKey<net.minecraft.world.level.storage.loot.LootTable> table(RiftTheme theme, int tier) {
            String stage = RiftStage.byIndex(tier).id();
            String name = this == THEME ? theme.id() : name().toLowerCase(java.util.Locale.ROOT);
            return ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "chests/rift/" + stage + "/" + name));
        }
    }

    /**
     * Ступень добычи: стадия разлома, а каждая ступень глубины сверх первой даёт ещё 15% на содержимое
     * следующей стадии. TODO(balance)
     */
    static int lootTier(RiftStage stage, int depth, RandomSource random) {
        return Math.min(RiftStage.values().length - 1, stage.ordinal() + (random.nextFloat() < 0.15F * (depth - 1) ? 1 : 0));
    }

    private static void chest(ServerLevel level, RiftInstance instance, BlockPos pos, Direction facing, Loot loot) {
        level.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            chest.setLootTable(loot.table(instance.theme, lootTier(instance.stage, instance.depth, level.random)), level.random.nextLong());
        }
    }

    /** Виды сундуков вперемешку: рядом стоящие не повторяются. */
    private static List<Loot> shuffledLoot(RandomSource random) {
        List<Loot> kinds = new ArrayList<>(List.of(Loot.values()));
        java.util.Collections.shuffle(kinds, new java.util.Random(random.nextLong()));
        return kinds;
    }

    /** Общий лут босса: сундуков 1 + (глубина − 1) / 2; первый — всегда клад темы. */
    private static void placeChests(ServerLevel level, RiftInstance instance, RiftRoom room) {
        int chests = 1 + (instance.depth - 1) / 2;
        List<Loot> kinds = shuffledLoot(level.random);
        kinds.remove(Loot.THEME);
        kinds.addFirst(Loot.THEME);
        if (!room.chests.isEmpty()) {
            for (int i = 0; i < Math.min(chests, room.chests.size()); i++) chest(level, instance, room.chests.get(i), Direction.SOUTH, kinds.get(i % kinds.size()));
            return;
        }
        for (int i = 0; i < chests; i++) {
            chest(level, instance, room.center().offset((i - (chests - 1) / 2) * 2 - ((chests - 1) % 2), 0, -1), Direction.NORTH, kinds.get(i % kinds.size()));
        }
    }

    /** Комната зачищена: по сундуку на каждую метку — в сокровищнице их два, в боевых комнатах бывает один. */
    private static void roomChests(ServerLevel level, RiftInstance instance, RiftRoom room) {
        List<Loot> kinds = shuffledLoot(level.random);
        for (int i = 0; i < room.chests.size(); i++) {
            BlockPos pos = room.chests.get(i);
            if (!level.getBlockState(pos).isAir()) continue;
            chest(level, instance, pos, RiftDecor.awayFromWall(level, pos), kinds.get(i % kinds.size()));
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 20, 0.4, 0.4, 0.4, 0.3);
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0F, 0.8F);
        }
    }

    /** Бросков — глубина, шанс растёт со стадией; минимум одна. */
    static int rollPearls(RiftInstance instance, RandomSource random) {
        double chance = MoonDarkConfig.RIFT_PEARL_CHANCE_BASE.get() + MoonDarkConfig.RIFT_PEARL_CHANCE_PER_STAGE.get() * instance.stage.ordinal();
        int count = 0;
        for (int i = 0; i < instance.depth; i++) if (random.nextDouble() < chance) count++;
        return Math.max(1, count);
    }

    /** Жемчужины Пустоты — только Монарху (геймкарта: «выпадают только Монарху»). */
    public static void givePearls(ServerPlayer player, int count) {
        if (count <= 0 || !PlayerClasses.isMonarch(player)) return;
        ItemStack stack = new ItemStack(Items.VOID_PEARL.get(), count);
        if (!player.getInventory().add(stack)) player.drop(stack, false);
        player.sendSystemMessage(Component.translatable("message.moon_dark.rift.pearls", count));
    }

    /** Осколок Печати темы — лично каждому участнику, не в общий лут (геймкарта). */
    public static void giveShard(ServerPlayer player, RiftTheme theme) {
        ItemStack stack = new ItemStack(Items.sealShard(theme));
        if (!player.getInventory().add(stack)) player.drop(stack, false);
        player.sendSystemMessage(Component.translatable("message.moon_dark.rift.seal_shard",
                Component.translatable("item.moon_dark.seal_shard_" + theme.id())));
    }

    // ===== Полоса здоровья босса =====

    static void tickBossBars(MinecraftServer server, RiftManager manager) {
        ServerLevel level = RiftManager.riftLevel(server);
        if (level == null) return;
        for (RiftInstance instance : manager.instances()) {
            Entity entity = instance.boss == null || instance.bossDefeated ? null : level.getEntity(instance.boss);
            ServerBossEvent bar = BOSS_BARS.get(instance.id);
            if (!(entity instanceof LivingEntity boss) || !boss.isAlive()) {
                if (bar != null) {
                    bar.removeAllPlayers();
                    BOSS_BARS.remove(instance.id);
                }
                continue;
            }
            if (bar == null) {
                bar = new ServerBossEvent(boss.getDisplayName(), bossColor(instance.theme), BossEvent.BossBarOverlay.NOTCHED_10);
                BOSS_BARS.put(instance.id, bar);
            }
            bar.setProgress(boss.getHealth() / boss.getMaxHealth());
            if (boss instanceof com.moonDark.rift.RiftBoss castellan) {
                bar.setName(Component.translatable("rift.moon_dark.boss_phase", boss.getDisplayName(), castellan.phase() + 1));
            }
            for (UUID uuid : instance.participants) {
                ServerPlayer player = server.getPlayerList().getPlayer(uuid);
                if (player == null) continue;
                if (player.level() == level) bar.addPlayer(player);
                else bar.removePlayer(player);
            }
        }
        BOSS_BARS.keySet().removeIf(id -> {
            if (manager.get(id) != null) return false;
            BOSS_BARS.get(id).removeAllPlayers();
            return true;
        });
    }

    private static BossEvent.BossBarColor bossColor(RiftTheme theme) {
        return switch (theme) {
            case CASTELLAN -> BossEvent.BossBarColor.BLUE;
            case ASKADAR -> BossEvent.BossBarColor.YELLOW;
            case MALKHOR -> BossEvent.BossBarColor.PURPLE;
        };
    }

    private static void tell(MinecraftServer server, RiftInstance instance, Component message) {
        for (UUID uuid : instance.participants) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player != null) player.displayClientMessage(message, true);
        }
    }
}
