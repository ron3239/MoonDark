package com.moonDark.effects;

import com.moonDark.MoonDark;
import com.moonDark.domain.Building;
import com.moonDark.domain.BuildingBlueprints;
import com.moonDark.rift.RiftRoom;
import com.moonDark.rift.RiftTheme;
import com.moonDark.rift.castellan.CastellanConstruct;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * Эффекты событий мода (документ «Эффекты_места»). Правило: эффект подтверждает событие, а не
 * украшает фон; на событие — не больше одного громкого звука. Только картинка и звук: на игровую
 * логику ничего здесь не влияет. Эффекты длиннее одного такта ставятся в очередь {@link #play}.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID)
public final class MoonEffects {

    private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(1.0F, 0.15F, 0.12F), 3.5F);

    /** Растянутый эффект: {@code step} получает номер такта от 0 до {@code ticks − 1}. */
    private static final class Job {
        final ServerLevel level;
        final int ticks;
        final IntConsumer step;
        int t;

        Job(ServerLevel level, int ticks, IntConsumer step) {
            this.level = level;
            this.ticks = ticks;
            this.step = step;
        }
    }

    private static final List<Job> JOBS = new ArrayList<>();

    private MoonEffects() {
    }

    private static void play(ServerLevel level, int ticks, IntConsumer step) {
        JOBS.add(new Job(level, ticks, step));
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (JOBS.isEmpty() || !(event.getLevel() instanceof ServerLevel level)) return;
        JOBS.removeIf(job -> {
            if (job.level != level) return false;
            job.step.accept(job.t);
            return ++job.t >= job.ticks;
        });
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        JOBS.clear();
    }

    /** Одна частица со своей скоростью. */
    private static void one(ServerLevel level, ParticleOptions type, double x, double y, double z, double vx, double vy, double vz) {
        level.sendParticles(type, x, y, z, 0, vx, vy, vz, 1);
    }

    /** Частицы владений видны и с высоты камеры (обычные не рисуются дальше 32 блоков). */
    private static void far(ServerLevel level, ParticleOptions type, double x, double y, double z, int count, double dx, double dy, double dz, double speed) {
        for (ServerPlayer player : level.players()) level.sendParticles(player, type, true, x, y, z, count, dx, dy, dz, speed);
    }

    // ===== Монарх и тени =====

    /** Подъём тени: столб Пустоты снизу вверх за 0,6 с и души по кругу. */
    public static void rise(Entity body, boolean sound) {
        if (!(body.level() instanceof ServerLevel level)) return;
        Vec3 at = body.position();
        double w = Math.max(0.8, body.getBbWidth()), h = Math.max(1.6, body.getBbHeight()) * 1.5;
        if (sound) level.playSound(null, at.x, at.y, at.z, SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.3F, 1.7F);
        play(level, 12, t -> {
            double y = at.y + h * t / 12;
            for (int i = 0; i < 7; i++) {
                double a = level.random.nextDouble() * Math.PI * 2, r = w * 0.45 * Math.sqrt(level.random.nextDouble());
                one(level, ParticleTypes.REVERSE_PORTAL, at.x + Math.cos(a) * r, y + level.random.nextDouble() * h / 12, at.z + Math.sin(a) * r, 0, 0.05, 0);
            }
            for (int i = 0; i < 2; i++) {
                double a = (t / 12.0 + i / 2.0) * Math.PI * 2;
                one(level, ParticleTypes.SOUL, at.x + Math.cos(a) * w, at.y + 0.15, at.z + Math.sin(a) * w, 0, 0.04, 0);
            }
        });
    }

    /** Призыв: под воином за 10 тактов растекается лужа тени. */
    public static void summon(Entity warrior) {
        if (!(warrior.level() instanceof ServerLevel level)) return;
        Vec3 at = warrior.position();
        double w = Math.max(0.8, warrior.getBbWidth());
        play(level, 10, t -> puddle(level, at, w * (0.25 + 1.0 * t / 9), 0.02));
    }

    /** Отзыв — призыв наоборот: лужа стягивается, тень уходит вниз. */
    public static void recall(Entity warrior) {
        if (!(warrior.level() instanceof ServerLevel level) || warrior.isRemoved()) return;
        Vec3 at = warrior.position();
        double w = Math.max(0.8, warrior.getBbWidth()), h = Math.max(1, warrior.getBbHeight());
        play(level, 10, t -> {
            puddle(level, at, w * (1.25 - 1.0 * t / 9), -0.02);
            // Частица портала летит из точки «начало + скорость» к началу: отсюда — сверху вниз
            for (int i = 0; i < 4; i++) {
                one(level, ParticleTypes.PORTAL, at.x + (level.random.nextDouble() - 0.5) * w, at.y - 0.6,
                        at.z + (level.random.nextDouble() - 0.5) * w, 0, h * (1 - t / 14.0), 0);
            }
        });
    }

    private static void puddle(ServerLevel level, Vec3 at, double r, double outward) {
        int n = Mth.clamp((int) (r * 9), 5, 18);
        double turn = level.random.nextDouble();
        for (int i = 0; i < n; i++) {
            double a = (i + turn) / n * Math.PI * 2;
            one(level, ParticleTypes.SQUID_INK, at.x + Math.cos(a) * r, at.y + 0.08, at.z + Math.sin(a) * r, Math.cos(a) * outward, 0, Math.sin(a) * outward);
        }
    }

    /** Веха: уровень 10, 20, … — кольцо света расходится от пояса. */
    public static void milestone(Player player) {
        if (!(player.level() instanceof ServerLevel level)) return;
        ring(level, player, ParticleTypes.END_ROD, 40, 0.22);
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 0.8F);
    }

    /** Изучена способность дерева: короткое кольцо чар вокруг игрока. Звук играет окно дерева. */
    public static void abilityLearned(Player player) {
        if (!(player.level() instanceof ServerLevel level)) return;
        Vec3 at = player.position();
        play(level, 6, t -> {
            for (int i = 0; i < 12; i++) {
                double a = (i + t / 6.0) / 12 * Math.PI * 2;
                level.sendParticles(ParticleTypes.WITCH, at.x + Math.cos(a) * 1.1, at.y + 0.3 + t * 0.25, at.z + Math.sin(a) * 1.1, 1, 0, 0, 0, 0);
            }
        });
    }

    private static void ring(ServerLevel level, Entity around, ParticleOptions type, int n, double speed) {
        double y = around.getY() + around.getBbHeight() * 0.5;
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            one(level, type, around.getX() + Math.cos(a) * 0.5, y, around.getZ() + Math.sin(a) * 0.5, Math.cos(a) * speed, 0, Math.sin(a) * speed);
        }
    }

    // ===== Владения =====

    /** Встал блок стройки: пыль того же блока; звук — раз в 10 блоков. */
    public static void blockBuilt(ServerLevel level, BlockPos pos, BlockState state, int index) {
        far(level, new BlockParticleOption(ParticleTypes.BLOCK, state), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 3, 0.35, 0.35, 0.35, 0.02);
        if (index % 10 == 0) {
            level.playSound(null, pos, state.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.5F, 0.8F + level.random.nextFloat() * 0.3F);
        }
    }

    /** Уровень здания готов: зелёные искры по четырём углам и тихий удар по наковальне. */
    public static void buildingDone(ServerLevel level, BlockPos origin, Building b) {
        double hw = b.halfWidth() + 0.5, hd = b.halfDepth() + 0.5;
        for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) {
            double x = origin.getX() + 0.5 + sx * hw, z = origin.getZ() + 0.5 + sz * hd;
            for (int y = 0; y < 5; y++) far(level, ParticleTypes.HAPPY_VILLAGER, x, origin.getY() + 0.5 + y, z, 3, 0.25, 0.4, 0.25, 0);
        }
        level.playSound(null, origin, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.4F, 1.0F);
    }

    /** Блок здания в мире по чертежу его уровня или null. */
    @javax.annotation.Nullable
    private static BlockPos find(ServerLevel level, BlockPos origin, Building b, Block... wanted) {
        if (!level.isLoaded(origin)) return null;
        var blocks = BuildingBlueprints.get(b.type, b.level, b.rotation).blocks();
        for (Block block : wanted) {
            List<BlockPos> at = new ArrayList<>();
            for (var e : blocks.entrySet()) if (e.getValue().is(block)) at.add(e.getKey());
            if (!at.isEmpty()) return origin.offset(at.get(level.random.nextInt(at.size())));
        }
        return null;
    }

    /** Кузня выковала предмет: три искры над наковальней. */
    public static void forged(ServerLevel level, BlockPos origin, Building b) {
        BlockPos anvil = find(level, origin, b, Blocks.ANVIL, Blocks.CHIPPED_ANVIL, Blocks.DAMAGED_ANVIL, Blocks.SMITHING_TABLE);
        if (anvil == null) return;
        far(level, ParticleTypes.LAVA, anvil.getX() + 0.5, anvil.getY() + 1.05, anvil.getZ() + 0.5, 3, 0.15, 0, 0.15, 0);
        level.playSound(null, anvil, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.7F, 1.0F);
    }

    /** Шахта добыла материю: по одной частице из штольни на единицу, без звука. */
    public static void mined(ServerLevel level, BlockPos origin, Building b, long units) {
        for (int i = 0; i < Math.min(3, units); i++) {
            BlockPos rail = find(level, origin, b, Blocks.RAIL, Blocks.POWERED_RAIL);
            if (rail == null) return;
            far(level, ParticleTypes.PORTAL, rail.getX() + 0.5, rail.getY() + 0.8, rail.getZ() + 0.5, 1, 0.2, 0.2, 0.2, 0.3);
        }
    }

    /** Ресурс упёрся в ёмкость: красный знак над Замком (склад — в нём), пока место не освободится. */
    public static void storageFull(ServerLevel level, BlockPos origin, Building castle) {
        if (!level.isLoaded(origin)) return;
        int top = 0;
        for (BlockPos p : BuildingBlueprints.get(castle.type, castle.level, castle.rotation).blocks().keySet()) top = Math.max(top, p.getY());
        far(level, RED, origin.getX() + 0.5, origin.getY() + top + 5, origin.getZ() + 0.5, 12, 0.9, 0.7, 0.9, 0); // выше подписи «Замок»
    }

    // ===== Разломы =====

    /** Комната очищена: свет по контуру каждого открывшегося прохода. Звук двери уже есть. */
    public static void passageOpened(ServerLevel level, RiftRoom.Gate gate) {
        Direction side = gate.facing().getClockWise();
        Vec3 base = Vec3.atBottomCenterOf(gate.base());
        for (double y = 0.1; y <= 4; y += 0.4) for (int s = -1; s <= 1; s += 2) contour(level, base, side, s * 1.4, y);
        for (double s = -1.2; s <= 1.21; s += 0.4) contour(level, base, side, s, 3.9);
    }

    private static void contour(ServerLevel level, Vec3 base, Direction side, double s, double y) {
        level.sendParticles(ParticleTypes.END_ROD, base.x + side.getStepX() * s, base.y + y, base.z + side.getStepZ() * s, 1, 0, 0, 0, 0.004);
    }

    /** Босс повержен: вспышка и столб частиц темы. */
    public static void bossFallen(ServerLevel level, Vec3 at, RiftTheme theme) {
        level.sendParticles(ParticleTypes.FLASH, at.x, at.y + 1.5, at.z, 1, 0, 0, 0, 0);
        ParticleOptions main = switch (theme) {
            case CASTELLAN -> CastellanConstruct.BLUE;
            case ASKADAR -> ParticleTypes.FLAME;
            case MALKHOR -> ParticleTypes.REVERSE_PORTAL;
        };
        ParticleOptions second = switch (theme) {
            case CASTELLAN -> ParticleTypes.ELECTRIC_SPARK;
            case ASKADAR -> ParticleTypes.WAX_OFF;
            case MALKHOR -> ParticleTypes.LARGE_SMOKE;
        };
        play(level, 20, t -> {
            double y = at.y + t * 0.4;
            level.sendParticles(main, at.x, y, at.z, 14, 0.5, 0.3, 0.5, 0.01);
            level.sendParticles(second, at.x, y, at.z, 5, 0.7, 0.3, 0.7, 0.02);
        });
    }

    // ===== Мобы Цитадели =====

    /** Строй клинковиков: тонкая линия искр между соседями. Искра живёт 2–3 такта, поэтому линия держится полсекунды. */
    public static void formationLink(ServerLevel level, Entity a, Entity b) {
        play(level, 10, t -> {
            if (t % 2 != 0 || a.isRemoved() || b.isRemoved()) return;
            Vec3 from = a.position().add(0, a.getBbHeight() * 0.6, 0), to = b.position().add(0, b.getBbHeight() * 0.6, 0);
            int n = Math.max(2, (int) (from.distanceTo(to) / 0.35));
            for (int i = 1; i < n; i++) {
                Vec3 p = from.lerp(to, i / (double) n);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 1, 0, 0, 0, 0);
            }
        });
    }

    /** Конструкт стал тенью: фиолетовая волна проходит по схемам снизу вверх за полсекунды. */
    public static void circuitWave(Entity construct) {
        if (!(construct.level() instanceof ServerLevel level)) return;
        double r = construct.getBbWidth() * 0.62, h = construct.getBbHeight();
        play(level, 10, t -> {
            int n = Mth.clamp((int) (r * 22), 12, 40);
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n;
                level.sendParticles(CastellanConstruct.VIOLET, construct.getX() + Math.cos(a) * r, construct.getY() + h * (t + 0.5) / 10,
                        construct.getZ() + Math.sin(a) * r, 1, 0, 0.03, 0, 0);
            }
        });
    }
}
