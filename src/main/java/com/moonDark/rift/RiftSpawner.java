package com.moonDark.rift;

import com.moonDark.config.MoonDarkConfig;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.world.ModDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;

/**
 * Естественное появление разломов (геймкарта, «Сущность разлома»; В37).
 * <ul>
 *     <li>Рядом с игроками с классом (разломы открываются с первым классом), в загруженных чанках,
 *     на поверхности миров с небом и без потолка.</li>
 *     <li>Не ближе {@code rifts.bedDistance} к точке возрождения (кровати) любого игрока этого мира.</li>
 *     <li>Не ближе {@code natural.separation} к другому разлому; вокруг игрока не больше {@code natural.maxNearPlayer}.</li>
 *     <li>Стадия — стадия игрока; изредка на ступень выше. Чем глубже, тем реже.</li>
 * </ul>
 */
public final class RiftSpawner {

    /** Веса глубины I–V: глубокие разломы редки. TODO(balance) */
    private static final int[] DEPTH_WEIGHTS = {40, 27, 17, 10, 6};
    /** Шанс, что стадия на ступень выше стадии игрока (редкая находка). TODO(balance) */
    private static final double STAGE_UP_CHANCE = 0.1;
    private static final int NEAR_RADIUS = 128;

    private RiftSpawner() {
    }

    static void tick(MinecraftServer server, int tick) {
        if (!MoonDarkConfig.RIFT_NATURAL.get() || tick % MoonDarkConfig.RIFT_SPAWN_INTERVAL_TICKS.get() != 0) return;
        for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
            if (player.getRandom().nextDouble() < MoonDarkConfig.RIFT_SPAWN_CHANCE.get()) trySpawnNear(player);
        }
    }

    /** Одна попытка рядом с игроком. @return трещина или null (условия не выполнены, нет места) */
    @Nullable
    public static RiftEntity trySpawnNear(ServerPlayer player) {
        if (player.isSpectator() || !PlayerClasses.hasClass(player)) return null;
        if (!(player.level() instanceof ServerLevel level) || !allowedLevel(level)) return null;
        if (RiftManager.get(player.server).instanceOf(player.getUUID()) != null) return null;
        int near = level.getEntitiesOfClass(RiftEntity.class, player.getBoundingBox().inflate(NEAR_RADIUS), r -> !r.isExit()).size();
        if (near >= MoonDarkConfig.RIFT_MAX_NEAR_PLAYER.get()) return null;

        RandomSource random = player.getRandom();
        int min = MoonDarkConfig.RIFT_SPAWN_MIN_DISTANCE.get();
        int max = Math.max(min + 1, MoonDarkConfig.RIFT_SPAWN_MAX_DISTANCE.get());
        for (int attempt = 0; attempt < 12; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double dist = min + random.nextDouble() * (max - min);
            int x = (int) Math.floor(player.getX() + Math.cos(angle) * dist);
            int z = (int) Math.floor(player.getZ() + Math.sin(angle) * dist);
            BlockPos pos = surface(level, x, z);
            if (pos == null || !farFromBeds(level, pos) || !farFromRifts(level, pos)) continue;

            RiftStage stage = RiftStage.forLevel(RiftEntity.playerLevel(player));
            if (stage.ordinal() < RiftStage.values().length - 1 && random.nextDouble() < STAGE_UP_CHANCE) {
                stage = RiftStage.byIndex(stage.ordinal() + 1);
            }
            List<RiftTheme> themes = Arrays.stream(RiftTheme.values()).filter(RiftTheme::natural).toList();
            if (themes.isEmpty()) return null;
            RiftEntity rift = RiftEntity.create(level, themes.get(random.nextInt(themes.size())), stage, rollDepth(random));
            rift.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, random.nextFloat() * 360, 0);
            rift.setSpawnedFor(player.getUUID());
            level.addFreshEntity(rift);
            player.displayClientMessage(Component.translatable("message.moon_dark.rift.appeared"), true);
            return rift;
        }
        return null;
    }

    /** Миры с небом и без потолка (Верхний мир, Энд, миры других модов), кроме измерений мода. */
    static boolean allowedLevel(ServerLevel level) {
        if (level.dimension() == ModDimensions.RIFT_LEVEL || level.dimension() == ModDimensions.DUNGEON_LEVEL) return false;
        return level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling();
    }

    /** Поверхность: твёрдый блок снизу, три блока воздуха, без жидкости; чанк загружен. */
    @Nullable
    private static BlockPos surface(ServerLevel level, int x, int z) {
        if (!level.hasChunkAt(new BlockPos(x, 0, z))) return null;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (y <= level.getMinBuildHeight() + 1) return null; // пустота (острова Энда)
        BlockPos pos = new BlockPos(x, y, z);
        BlockPos below = pos.below();
        if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) return null;
        for (int dy = 0; dy < 3; dy++) {
            BlockPos p = pos.above(dy);
            if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty() || !level.getFluidState(p).isEmpty()) return null;
        }
        return pos;
    }

    /** В37: не ближе заданного к кровати (точке возрождения) любого игрока этого мира. */
    static boolean farFromBeds(ServerLevel level, BlockPos pos) {
        int distance = MoonDarkConfig.RIFT_BED_DISTANCE.get();
        long sq = (long) distance * distance;
        for (ServerPlayer other : level.getServer().getPlayerList().getPlayers()) {
            BlockPos bed = other.getRespawnPosition();
            if (bed == null || other.getRespawnDimension() != level.dimension()) continue;
            long dx = bed.getX() - pos.getX(), dz = bed.getZ() - pos.getZ();
            if (dx * dx + dz * dz < sq) return false;
        }
        return true;
    }

    private static boolean farFromRifts(ServerLevel level, BlockPos pos) {
        int separation = MoonDarkConfig.RIFT_SPAWN_SEPARATION.get();
        return level.getEntitiesOfClass(RiftEntity.class, new AABB(pos).inflate(separation), r -> !r.isExit()).isEmpty();
    }

    private static int rollDepth(RandomSource random) {
        int total = Arrays.stream(DEPTH_WEIGHTS).sum();
        int roll = random.nextInt(total);
        for (int i = 0; i < DEPTH_WEIGHTS.length; i++) {
            roll -= DEPTH_WEIGHTS[i];
            if (roll < 0) return i + 1;
        }
        return 1;
    }
}
