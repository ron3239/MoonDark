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
 * {@code roomsBase + глубина}; ворота выхода комнаты открываются, когда в ней не осталось мобов.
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
                    Blocks.SEA_LANTERN.defaultBlockState(), Blocks.IRON_BARS.defaultBlockState());
            case ASKADAR -> new Palette(Blocks.SMOOTH_SANDSTONE.defaultBlockState(), Blocks.CUT_SANDSTONE.defaultBlockState(),
                    Blocks.CHISELED_SANDSTONE.defaultBlockState(), Blocks.GOLD_BLOCK.defaultBlockState(),
                    Blocks.SHROOMLIGHT.defaultBlockState(), Blocks.IRON_BARS.defaultBlockState());
            case MALKHOR -> new Palette(Blocks.POLISHED_BLACKSTONE.defaultBlockState(), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(),
                    Blocks.CRYING_OBSIDIAN.defaultBlockState(), Blocks.AMETHYST_BLOCK.defaultBlockState(),
                    Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState(), Blocks.IRON_BARS.defaultBlockState());
        };
    }

    /** Рядовые мобы темы (ванильные заместители до этапа 4.3). */
    static List<EntityType<? extends Mob>> mobs(RiftTheme theme) {
        return switch (theme) {
            case CASTELLAN -> List.of(EntityType.ZOMBIE, EntityType.SKELETON, EntityType.VINDICATOR);
            case ASKADAR -> List.of(EntityType.HUSK, EntityType.BLAZE, EntityType.PILLAGER);
            case MALKHOR -> List.of(EntityType.SPIDER, EntityType.ENDERMITE, EntityType.WITCH);
        };
    }

    /** Босс темы (заместитель до этапа 4.4). */
    static EntityType<? extends Mob> boss(RiftTheme theme) {
        return switch (theme) {
            case CASTELLAN -> EntityType.WITHER_SKELETON;
            case ASKADAR -> EntityType.RAVAGER;
            case MALKHOR -> EntityType.EVOKER;
        };
    }

    // ===== Раскладка =====

    /** Комната: {@code center} — центр на уровне ног (пол ниже на 1). */
    public record Room(int index, BlockPos center, int half, int height, boolean boss) {
        /** Внутренность без стен: здесь участник «вошёл в комнату». */
        public AABB inside() {
            return new AABB(center.getX() - half + 1, center.getY(), center.getZ() - half + 1,
                    center.getX() + half, center.getY() + height, center.getZ() + half);
        }
    }

    public static int roomCount(int depth) {
        return MoonDarkConfig.RIFT_ROOMS_BASE.get() + depth;
    }

    /** Комнаты экземпляра по порядку; последняя — зал босса. */
    public static List<Room> layout(RiftInstance instance) {
        List<Room> list = new ArrayList<>();
        int z = instance.start.getZ() + RiftManager.PLATFORM_RADIUS + 1; // начало первого коридора
        for (int i = 0; i <= instance.rooms; i++) {
            boolean boss = i == instance.rooms;
            int half = boss ? BOSS_HALF : ROOM_HALF;
            int center = z + CORRIDOR + half;
            list.add(new Room(i, new BlockPos(instance.start.getX(), instance.start.getY(), center), half,
                    boss ? BOSS_HEIGHT : ROOM_HEIGHT, boss));
            z = center + half + 1;
        }
        return list;
    }

    // ===== Постройка и очистка =====

    /** Площадка начала, коридоры, комнаты, зал босса; ворота комнат закрыты. */
    static void build(ServerLevel level, RiftInstance instance) {
        instance.rooms = roomCount(instance.depth);
        clear(level, instance);
        Palette p = palette(instance.theme);
        platform(level, instance, p);
        int z = instance.start.getZ() + RiftManager.PLATFORM_RADIUS + 1;
        for (Room room : layout(instance)) {
            corridor(level, room.center().getX(), room.center().getY(), z, z + CORRIDOR - 1, p);
            room(level, room, p);
            if (!room.boss()) gate(level, room, p, true);
            z = room.center().getZ() + room.half() + 1;
        }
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
        RiftEntity exit = RiftEntity.exit(level, instance);
        exit.moveTo(c.getX() + 0.5, c.getY(), c.getZ() - r + 1.5, 0, 0);
        level.addFreshEntity(exit);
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

    private static void room(ServerLevel level, Room room, Palette p) {
        BlockPos c = room.center();
        int h = room.half(), height = room.height();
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
        int col = room.boss() ? 6 : 3;
        for (int[] at : new int[][]{{-col, -col}, {col, -col}, {-col, col}, {col, col}}) {
            for (int dy = 0; dy < height; dy++) set(level, c.offset(at[0], dy, at[1]), p.pillar());
        }
        // Проёмы: вход с севера всегда открыт, выход на юг (кроме зала босса) — ворота
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = 0; dy <= 2; dy++) {
                set(level, c.offset(dx, dy, -h), Blocks.AIR.defaultBlockState());
                if (!room.boss()) set(level, c.offset(dx, dy, h), Blocks.AIR.defaultBlockState());
            }
        }
    }

    /** Ворота выхода комнаты: закрыть (решётка) или открыть (воздух). */
    static void gate(ServerLevel level, Room room, Palette p, boolean closed) {
        BlockPos c = room.center();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = 0; dy <= 2; dy++) {
                level.setBlock(c.offset(dx, dy, room.half()), closed ? p.gate() : Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
    }

    /** Убрать всё построенное (и содержимое сундуков — чтобы не высыпалось на пол). */
    static void clear(ServerLevel level, RiftInstance instance) {
        BlockPos c = instance.start;
        List<Room> rooms = layout(instance);
        Room last = rooms.get(rooms.size() - 1);
        int r = Math.max(BOSS_HALF, RiftManager.PLATFORM_RADIUS) + 2;
        int maxZ = last.center().getZ() + last.half() + 2;
        for (BlockPos pos : BlockPos.betweenClosed(c.getX() - r, c.getY() - 2, c.getZ() - RiftManager.PLATFORM_RADIUS - 2,
                c.getX() + r, c.getY() + BOSS_HEIGHT + 2, maxZ)) {
            if (level.getBlockState(pos).isAir()) continue;
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof Container container) container.clearContent();
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private static void set(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
    }

    // ===== Ход подземелья (раз в секунду) =====

    static void tick(MinecraftServer server, ServerLevel level, RiftManager manager, RiftInstance instance, long now) {
        if (instance.rooms <= 0) return; // разлом, начатый до появления комнат
        List<Room> rooms = layout(instance);
        // Текущая комната: все её мобы мертвы — ворота открываются; в зале босса — смерть босса
        if (instance.activated >= 0 && instance.activated == instance.cleared && !instance.bossDefeated) {
            Room room = rooms.get(instance.activated);
            instance.roomMobs.removeIf(uuid -> {
                Entity e = level.getEntity(uuid);
                return e == null || !e.isAlive() || Warriors.owner(e) != null;
            });
            if (room.boss()) {
                Entity boss = instance.boss == null ? null : level.getEntity(instance.boss);
                if (boss == null || !boss.isAlive() || Warriors.owner(boss) != null) defeatBoss(server, level, manager, instance, room, now);
            } else if (instance.roomMobs.isEmpty()) {
                instance.cleared++;
                gate(level, room, palette(instance.theme), false);
                level.playSound(null, room.center().offset(0, 1, room.half()), SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 1.0F, 0.6F);
                tell(server, instance, Component.translatable("message.moon_dark.rift.room_cleared"));
            }
            manager.setDirty();
        }
        // Следующая комната: участник вошёл — появляются мобы
        if (instance.activated < instance.cleared && instance.cleared <= instance.rooms) {
            Room next = rooms.get(instance.cleared);
            for (UUID uuid : instance.participants) {
                ServerPlayer player = server.getPlayerList().getPlayer(uuid);
                if (player != null && player.level() == level && player.isAlive() && next.inside().contains(player.position())) {
                    activate(server, level, instance, next);
                    manager.setDirty();
                    break;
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

    /** Множитель здоровья мобов: стадия и игроки группы на старте (один раз). */
    public static double healthMultiplier(RiftInstance instance, boolean boss) {
        double mult = 1 + MoonDarkConfig.RIFT_HEALTH_PER_STAGE.get() * instance.stage.ordinal()
                + MoonDarkConfig.RIFT_HEALTH_PER_PLAYER.get() * Math.max(0, instance.startPlayers - 1);
        return boss ? mult * MoonDarkConfig.RIFT_BOSS_HEALTH.get() : mult;
    }

    public static double damageMultiplier(RiftInstance instance) {
        return 1 + MoonDarkConfig.RIFT_DAMAGE_PER_STAGE.get() * instance.stage.ordinal();
    }

    static void activate(MinecraftServer server, ServerLevel level, RiftInstance instance, Room room) {
        instance.activated = room.index();
        instance.roomMobs.clear();
        RandomSource random = level.random;
        int players = Math.max(1, instance.startPlayers);
        if (room.boss()) {
            Mob boss = spawn(level, instance, boss(instance.theme), room.center().offset(0, 0, 3), true);
            if (boss != null) {
                instance.boss = boss.getUUID();
                boss.setCustomName(Component.translatable("rift.moon_dark.boss", boss.getType().getDescription()));
            }
            int minions = 1 + players;
            List<EntityType<? extends Mob>> types = mobs(instance.theme);
            for (int i = 0; i < minions; i++) spawnInRoom(level, instance, room, types.get(random.nextInt(types.size())), random);
            tell(server, instance, Component.translatable("message.moon_dark.rift.boss_room"));
        } else {
            int count = MoonDarkConfig.RIFT_MOBS_PER_ROOM.get() + instance.depth / 2 + 2 * (players - 1);
            List<EntityType<? extends Mob>> types = mobs(instance.theme);
            for (int i = 0; i < count; i++) spawnInRoom(level, instance, room, types.get(random.nextInt(types.size())), random);
            tell(server, instance, Component.translatable("message.moon_dark.rift.room", room.index() + 1, instance.rooms));
        }
        if (level.getDifficulty() == Difficulty.PEACEFUL) tell(server, instance, Component.translatable("message.moon_dark.rift.peaceful"));
    }

    private static void spawnInRoom(ServerLevel level, RiftInstance instance, Room room, EntityType<? extends Mob> type, RandomSource random) {
        int h = room.half();
        for (int attempt = 0; attempt < 10; attempt++) {
            // Дальние две трети комнаты: не прямо у входа
            BlockPos pos = room.center().offset(random.nextInt(2 * h - 3) - h + 2, 0, random.nextInt(h + 1) - h / 3);
            if (level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()) {
                spawn(level, instance, type, pos, false);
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
        double mult = healthMultiplier(instance, boss);
        if (health != null && mult > 1) {
            health.addPermanentModifier(new AttributeModifier(HEALTH_ID, mult - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        mob.setHealth(mob.getMaxHealth());
        AttributeInstance follow = mob.getAttribute(Attributes.FOLLOW_RANGE);
        if (follow != null) follow.setBaseValue(Math.max(follow.getBaseValue(), 40));
        mob.getPersistentData().putInt(TAG_RIFT, instance.id);
        mob.getPersistentData().putDouble(TAG_DAMAGE, damageMultiplier(instance));
        if (!level.addFreshEntity(mob)) return null;
        instance.roomMobs.add(mob.getUUID());
        return mob;
    }

    // ===== Победа =====

    private static void defeatBoss(MinecraftServer server, ServerLevel level, RiftManager manager, RiftInstance instance, Room room, long now) {
        instance.bossDefeated = true;
        instance.cleared = instance.rooms + 1;
        instance.closeAt = now + MoonDarkConfig.RIFT_CLOSE_AFTER_BOSS_TICKS.get();
        ServerBossEvent bar = BOSS_BARS.remove(instance.id);
        if (bar != null) bar.removeAllPlayers();
        int seconds = MoonDarkConfig.RIFT_CLOSE_AFTER_BOSS_TICKS.get() / 20;
        tell(server, instance, Component.translatable("message.moon_dark.rift.boss_defeated", seconds));
        level.playSound(null, room.center(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
        // Трещина выхода в зале: забрать воина и лут и уйти, не дожидаясь таймера
        RiftEntity exit = RiftEntity.exit(level, instance);
        exit.moveTo(room.center().getX() + 0.5, room.center().getY(), room.center().getZ() + room.half() - 3.5, 0, 0);
        level.addFreshEntity(exit);
        // В мирном режиме мобов нет — и награды нет
        if (level.getDifficulty() == Difficulty.PEACEFUL) return;
        placeChests(level, instance, room);
        for (UUID uuid : instance.participants) {
            int pearls = rollPearls(instance, level.random);
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null) {
                manager.addPendingPearls(uuid, pearls); // при входе — если Монарх
            } else {
                givePearls(player, pearls);
            }
        }
    }

    /** Общий лут: сундуков 1 + (глубина − 1) / 2, содержимое — лут-таблица стадии из датапака. */
    private static void placeChests(ServerLevel level, RiftInstance instance, Room room) {
        int chests = 1 + (instance.depth - 1) / 2;
        ResourceKey<net.minecraft.world.level.storage.loot.LootTable> table = ResourceKey.create(Registries.LOOT_TABLE,
                ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "chests/rift/" + instance.stage.id()));
        for (int i = 0; i < chests; i++) {
            BlockPos pos = room.center().offset((i - (chests - 1) / 2) * 2 - ((chests - 1) % 2), 0, -1);
            level.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
            if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) chest.setLootTable(table, level.random.nextLong());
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
