package com.moonDark.structure;

import com.moonDark.MoonDark;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Работа Конструктора с большими структурами без подвисаний: мир читается и меняется порциями — не
 * дольше {@link #BUDGET_NANOS} за такт, файлы пишутся и читаются в стороннем потоке. Работы идут по
 * очереди, две сразу мир не трогают. Перед загрузкой запоминается то, что было на месте, — загрузку
 * можно отменить. Если сервер закрывают посреди расстановки, она доводится до конца.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID)
public final class StructureJobs {

    /** Предел стороны и объёма (у ванили — 48 на сторону, до 110 тысяч клеток). */
    public static final int MAX_SIDE = 512;
    public static final long MAX_VOLUME = 512L * 128 * 512;
    private static final long BUDGET_NANOS = 20_000_000;
    /** Без обновления соседей и без выпадения предметов: структура встаёт ровно такой, какой сохранена. */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    private static final Deque<Job> QUEUE = new ArrayDeque<>();
    @Nullable
    private static Undo lastUndo;

    private StructureJobs() {
    }

    // ===== Просьбы Конструктора =====

    public static void save(@Nullable ServerPlayer player, StructureConstructorBlockEntity be, ResourceLocation id) {
        start(player, new Capture((ServerLevel) be.getLevel(), be, id(player), id));
    }

    public static void load(@Nullable ServerPlayer player, StructureConstructorBlockEntity be, ResourceLocation id) {
        start(player, new Place((ServerLevel) be.getLevel(), be, id(player), id));
    }

    public static void undo(@Nullable ServerPlayer player, StructureConstructorBlockEntity be) {
        GlobalPos at = GlobalPos.of(be.getLevel().dimension(), be.getBlockPos());
        if (lastUndo == null || !lastUndo.at.equals(at)) {
            be.status(Component.translatable("gui.moon_dark.constructor.nothing_to_undo"), 0);
            return;
        }
        Undo undo = lastUndo;
        lastUndo = null;
        start(player, new Place((ServerLevel) be.getLevel(), be, id(player), undo));
    }

    /** Работу можно запустить и без игрока (проверки, команды). */
    @Nullable
    private static UUID id(@Nullable ServerPlayer player) {
        return player == null ? null : player.getUUID();
    }

    public static boolean canUndo(ServerLevel level, BlockPos pos) {
        return lastUndo != null && lastUndo.at.equals(GlobalPos.of(level.dimension(), pos));
    }

    private static void start(@Nullable ServerPlayer player, Job job) {
        for (Job other : QUEUE) {
            if (other.level == job.level && other.at.equals(job.at)) {
                if (player != null) player.displayClientMessage(Component.translatable("gui.moon_dark.constructor.busy"), true);
                return;
            }
        }
        QUEUE.add(job);
        job.report(Component.translatable("gui.moon_dark.constructor.queued"), 1);
    }

    public static boolean busy() {
        return !QUEUE.isEmpty();
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        Job job = QUEUE.peek();
        if (job == null) return;
        if (step(job, System.nanoTime() + BUDGET_NANOS)) QUEUE.poll();
        else if (event.getServer().getTickCount() % 10 == 0) job.report(job.title(), job.percent());
    }

    private static boolean step(Job job, long deadline) {
        try {
            return job.step(deadline);
        } catch (Exception e) {
            MoonDark.LOGGER.error("[Конструктор] Работа со структурой прервана", e);
            job.report(Component.translatable("gui.moon_dark.constructor.failed", String.valueOf(e.getMessage())), 0);
            return true;
        }
    }

    /** Закрытие мира: начатая расстановка доводится до конца, иначе в мире останется половина постройки. */
    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent event) {
        for (Job job : QUEUE) {
            while (job.mustFinish() && !step(job, Long.MAX_VALUE)) Thread.onSpinWait();
        }
        QUEUE.clear();
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        QUEUE.clear();
        lastUndo = null;
    }

    private record Undo(GlobalPos at, BlockPos min, StructureVolume volume, List<UUID> spawned) {
    }

    // ===== Обход =====

    /** Обход сетки колонками 16 × 16 снизу вверх: чанк не перечитывается, у песка под собой уже есть опора. */
    private static final class Walker {
        final int sx, sy, sz;
        int tx, tz, x, y, z;
        long done;

        Walker(int sx, int sy, int sz) {
            this.sx = sx;
            this.sy = sy;
            this.sz = sz;
        }

        boolean next() {
            done++;
            if (++y < sy) return true;
            y = 0;
            if (++x < Math.min(sx, tx + 16)) return true;
            x = tx;
            if (++z < Math.min(sz, tz + 16)) return true;
            tx += 16;
            if (tx >= sx) {
                tx = 0;
                tz += 16;
            }
            x = tx;
            z = tz;
            return tz < sz;
        }
    }

    private abstract static class Job {
        final ServerLevel level;
        final BlockPos at;
        @Nullable
        final UUID player;

        Job(ServerLevel level, BlockPos at, UUID player) {
            this.level = level;
            this.at = at;
            this.player = player;
        }

        abstract boolean step(long deadline) throws Exception;

        abstract Component title();

        abstract int percent();

        boolean mustFinish() {
            return false;
        }

        void report(Component text, int percent) {
            if (level.isLoaded(at) && level.getBlockEntity(at) instanceof StructureConstructorBlockEntity be) be.status(text, percent);
            ServerPlayer p = player == null ? null : level.getServer().getPlayerList().getPlayer(player);
            if (p != null) p.displayClientMessage(percent > 0 ? text.copy().append(" " + percent + "%") : text, true);
        }
    }

    // ===== Сохранение =====

    private static final class Capture extends Job {
        private final BlockPos min;
        private final ResourceLocation id;
        private final boolean air, entities, markers;
        private final StructureVolume volume;
        private final Walker walker;
        @Nullable
        private CompletableFuture<Void> writing;

        Capture(ServerLevel level, StructureConstructorBlockEntity be, UUID player, ResourceLocation id) {
            super(level, be.getBlockPos(), player);
            this.min = be.regionMin();
            this.id = id;
            this.air = be.air;
            this.entities = be.entities;
            this.markers = be.markers;
            Vec3i s = be.size;
            this.volume = new StructureVolume(s.getX(), s.getY(), s.getZ());
            this.walker = new Walker(s.getX(), s.getY(), s.getZ());
        }

        @Override
        Component title() {
            return Component.translatable("gui.moon_dark.constructor.saving");
        }

        @Override
        int percent() {
            return (int) Math.max(1, Math.min(99, walker.done * 95 / volume.cells.length));
        }

        @Override
        boolean mustFinish() {
            return true; // файл уже могли попросить — пусть допишется
        }

        @Override
        boolean step(long deadline) throws Exception {
            if (writing != null) {
                if (!writing.isDone()) return false;
                writing.join();
                level.getStructureManager().remove(id); // в кэше могла остаться прежняя версия
                report(Component.translatable("gui.moon_dark.constructor.saved", id.toString(), volume.count()), 0);
                return true;
            }
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            int n = 0;
            do {
                pos.set(min.getX() + walker.x, min.getY() + walker.y, min.getZ() + walker.z);
                capture(pos);
                if ((++n & 255) == 0 && System.nanoTime() > deadline) return !walker.next() && finish();
            } while (walker.next());
            return finish();
        }

        private void capture(BlockPos pos) {
            if (level.isOutsideBuildHeight(pos)) return;
            BlockState state = level.getChunk(pos).getBlockState(pos);
            if (state.is(Blocks.STRUCTURE_VOID) || state.getBlock() instanceof StructureConstructorBlock || state.isAir() && !air) return;
            int index = volume.index(walker.x, walker.y, walker.z);
            BlockEntity be = state.hasBlockEntity() ? level.getBlockEntity(pos) : null;
            if (markers && be instanceof StructureMarker marker) {
                volume.set(index, marker.result(level), marker.resultNbt(level));
                Vec3 local = new Vec3(walker.x + 0.5, walker.y + marker.mobHeight(level), walker.z + 0.5);
                for (CompoundTag tag : marker.resultEntities(level)) {
                    volume.entities.add(new StructureVolume.EntityInfo(local, BlockPos.containing(local), tag));
                }
                return;
            }
            volume.set(index, state, be == null ? null : be.saveWithId(level.registryAccess()));
        }

        private boolean finish() {
            if (entities) {
                AABB box = new AABB(Vec3.atLowerCornerOf(min), Vec3.atLowerCornerOf(min.offset(volume.size())));
                for (Entity e : level.getEntities((Entity) null, box, e -> !(e instanceof Player) && !e.isPassenger()
                        && !(e instanceof net.minecraft.world.entity.OwnableEntity pet && pet.getOwnerUUID() != null))) {
                    CompoundTag tag = new CompoundTag();
                    if (!e.save(tag)) continue;
                    BlockPos cell = e instanceof net.minecraft.world.entity.decoration.Painting painting ? painting.getPos() : e.blockPosition();
                    volume.entities.add(new StructureVolume.EntityInfo(e.position().subtract(Vec3.atLowerCornerOf(min)), cell.subtract(min), tag));
                }
            }
            Path file = level.getStructureManager().createAndValidatePathToGeneratedStructure(id, ".nbt");
            writing = CompletableFuture.runAsync(() -> {
                try {
                    // Сначала во временный файл: оборванная запись не испортит прежнюю версию структуры
                    Files.createDirectories(file.getParent());
                    Path temp = file.resolveSibling(file.getFileName() + ".tmp");
                    try (OutputStream out = Files.newOutputStream(temp)) {
                        volume.write(out);
                    }
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                } catch (java.io.IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }, Util.ioPool());
            return false;
        }
    }

    // ===== Загрузка =====

    @Nullable
    public static InputStream open(MinecraftServer server, ResourceLocation id) throws java.io.IOException {
        Path file = server.getStructureManager().createAndValidatePathToGeneratedStructure(id, ".nbt");
        if (Files.exists(file)) return Files.newInputStream(file);
        var resource = server.getResourceManager().getResource(id.withPath(p -> "structure/" + p + ".nbt"));
        return resource.isPresent() ? resource.get().open() : null;
    }

    private static final class Place extends Job {
        private final CompletableFuture<StructureVolume> reading;
        private final Mirror mirror;
        private final Rotation rotation;
        private final boolean entities;
        private final BlockPos corner;
        private final boolean undoing;
        private final List<UUID> toRemove;

        private StructureVolume volume;
        private Walker walker;
        private BlockPos zero, destMin;
        private BlockState[] states;
        private byte[] passes;
        private int pass;
        private int outside, placed;
        private Undo undo;

        Place(ServerLevel level, StructureConstructorBlockEntity be, UUID player, ResourceLocation id) {
            super(level, be.getBlockPos(), player);
            this.mirror = be.mirror;
            this.rotation = be.rotation;
            this.entities = be.entities;
            this.corner = be.regionMin();
            this.undoing = false;
            this.toRemove = List.of();
            this.reading = CompletableFuture.supplyAsync(() -> {
                try (InputStream in = open(level.getServer(), id)) {
                    if (in == null) throw new java.io.IOException("Нет структуры " + id);
                    return StructureVolume.read(in);
                } catch (java.io.IOException e) {
                    throw new java.io.UncheckedIOException(e.getMessage(), e);
                }
            }, Util.ioPool());
        }

        Place(ServerLevel level, StructureConstructorBlockEntity be, UUID player, Undo undo) {
            super(level, be.getBlockPos(), player);
            this.mirror = Mirror.NONE;
            this.rotation = Rotation.NONE;
            this.entities = false;
            this.corner = undo.min;
            this.undoing = true;
            this.toRemove = undo.spawned;
            this.reading = CompletableFuture.completedFuture(undo.volume);
        }

        @Override
        Component title() {
            return Component.translatable(volume == null ? "gui.moon_dark.constructor.reading"
                    : undoing ? "gui.moon_dark.constructor.undoing" : "gui.moon_dark.constructor.loading");
        }

        @Override
        int percent() {
            if (volume == null) return 1;
            return (int) Math.max(1, Math.min(99, (pass * (long) volume.cells.length + walker.done) * 100 / (3L * volume.cells.length)));
        }

        @Override
        boolean mustFinish() {
            return volume != null;
        }

        @Override
        boolean step(long deadline) {
            if (volume == null) {
                if (!reading.isDone()) return false;
                try {
                    prepare(reading.join());
                } catch (java.util.concurrent.CompletionException e) {
                    report(Component.translatable("gui.moon_dark.constructor.failed", String.valueOf(e.getCause().getMessage())), 0);
                    return true;
                }
            }
            int n = 0;
            for (; pass < 3; pass++, walker = new Walker(volume.sx, volume.sy, volume.sz)) {
                do {
                    char c = volume.cells[volume.index(walker.x, walker.y, walker.z)];
                    if (c != StructureVolume.VOID && passes[c] == pass) place(c);
                    if ((++n & 63) == 0 && System.nanoTime() > deadline) {
                        if (walker.next()) return false;
                        pass++;
                        walker = new Walker(volume.sx, volume.sy, volume.sz);
                        return pass >= 3 && finish();
                    }
                } while (walker.next());
            }
            return finish();
        }

        private void prepare(StructureVolume read) {
            boolean turned = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
            // Угол области не гуляет при повороте: постройка всегда встаёт в показанную рамку
            destMin = corner;
            zero = StructureTemplate.getZeroPositionWithTransform(corner, mirror, rotation, read.sx, read.sz);
            states = new BlockState[read.palette.size()];
            passes = new byte[states.length];
            for (int i = 0; i < states.length; i++) {
                BlockState s = read.palette.get(i).mirror(mirror).rotate(rotation);
                states[i] = s;
                // Сначала воздух и полные блоки, потом всё, что на них держится, последними — вода и песок:
                // иначе за время расстановки вода утечёт, а факелы посыплются
                passes[i] = (byte) (!s.getFluidState().isEmpty() || s.getBlock() instanceof Fallable ? 2
                        : s.isAir() || s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) && !s.isSignalSource() ? 0 : 1);
            }
            if (!undoing) {
                undo = new Undo(GlobalPos.of(level.dimension(), at), destMin, turned ? new StructureVolume(read.sz, read.sy, read.sx)
                        : new StructureVolume(read.sx, read.sy, read.sz), new ArrayList<>());
                lastUndo = null;
            }
            walker = new Walker(read.sx, read.sy, read.sz);
            volume = read;
            if (undoing) {
                for (UUID id : toRemove) {
                    Entity e = level.getEntity(id);
                    if (e != null) e.discard();
                }
            }
        }

        private void place(char cell) {
            BlockPos pos = StructureTemplate.transform(new BlockPos(walker.x, walker.y, walker.z), mirror, rotation, BlockPos.ZERO).offset(zero);
            if (level.isOutsideBuildHeight(pos)) {
                outside++;
                return;
            }
            if (pos.equals(at)) return; // сам Конструктор остаётся на месте
            BlockState state = states[cell];
            BlockState old = level.getBlockState(pos);
            CompoundTag tag = volume.nbt.get(volume.index(walker.x, walker.y, walker.z));
            BlockEntity oldBe = old.hasBlockEntity() ? level.getBlockEntity(pos) : null;
            if (undo != null) {
                BlockPos d = pos.subtract(destMin);
                undo.volume.set(undo.volume.index(d.getX(), d.getY(), d.getZ()), old, oldBe == null ? null : oldBe.saveWithId(level.registryAccess()));
            }
            if (old == state && oldBe == null && tag == null) return;
            if (oldBe != null) {
                // Содержимое старого сундука запомнено для отмены и не должно ни выпасть, ни перейти в новый
                Clearable.tryClear(oldBe);
                level.setBlock(pos, Blocks.BARRIER.defaultBlockState(), Block.UPDATE_INVISIBLE | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
            }
            level.setBlock(pos, state, FLAGS);
            placed++;
            if (tag == null) return;
            BlockEntity be = level.getBlockEntity(pos);
            if (be == null) return;
            CompoundTag copy = tag.copy();
            // Своё зерно у каждого сундука: одинаковые комнаты не дают одинаковую добычу
            if (!undoing && copy.contains("LootTable")) copy.putLong("LootTableSeed", level.random.nextLong());
            be.loadWithComponents(copy, level.registryAccess());
            be.setChanged();
        }

        private boolean finish() {
            if (entities) {
                for (StructureVolume.EntityInfo info : volume.entities) spawn(info);
            }
            if (undo != null) lastUndo = undo;
            Component text = undoing ? Component.translatable("gui.moon_dark.constructor.undone")
                    : outside > 0 ? Component.translatable("gui.moon_dark.constructor.loaded_outside", placed, outside)
                    : volume.unknown > 0 ? Component.translatable("gui.moon_dark.constructor.loaded_unknown", placed, volume.unknown)
                    : Component.translatable("gui.moon_dark.constructor.loaded", placed);
            report(text, 0);
            return true;
        }

        private void spawn(StructureVolume.EntityInfo info) {
            Vec3 pos = StructureTemplate.transform(info.pos(), mirror, rotation, BlockPos.ZERO).add(Vec3.atLowerCornerOf(zero));
            CompoundTag tag = info.nbt().copy();
            net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
            for (double d : new double[]{pos.x, pos.y, pos.z}) list.add(net.minecraft.nbt.DoubleTag.valueOf(d));
            tag.put("Pos", list);
            stripIds(tag);
            Entity e;
            try {
                e = EntityType.create(tag, level).orElse(null);
            } catch (Exception ex) {
                MoonDark.LOGGER.warn("[Конструктор] Не удалось создать сущность {}", tag.getString("id"), ex);
                return;
            }
            if (e == null) return;
            float yaw = e.rotate(rotation);
            yaw += e.mirror(mirror) - e.getYRot();
            e.moveTo(pos.x, pos.y, pos.z, yaw, e.getXRot());
            level.addFreshEntityWithPassengers(e);
            e.getSelfAndPassengers().forEach(p -> undo.spawned.add(p.getUUID()));
        }

        private static void stripIds(CompoundTag tag) {
            tag.remove("UUID");
            net.minecraft.nbt.ListTag passengers = tag.getList("Passengers", net.minecraft.nbt.Tag.TAG_COMPOUND);
            for (int i = 0; i < passengers.size(); i++) stripIds(passengers.getCompound(i));
        }
    }
}
