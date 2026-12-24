package com.moonDark.dungeon.trial;

import com.moonDark.dungeon.DungeonManager;
import com.moonDark.dungeon.hall.HallLayout;
import com.moonDark.dungeon.hall.HallMarkers;
import com.moonDark.item.Items;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Алтарь — конец данжа (геймкарта, раздел 5): игрок поднимается по ступеням, меч «Чёрная Луна»
 * опускается к нему в луче, колокол — и он просыпается Монархом. Смертей здесь нет.
 */
public final class AltarTrial {

    private static final AltarTrial INSTANCE = new AltarTrial();
    /** Подойти к постаменту на это расстояние, блоки. */
    private static final double REACH = 2.6;
    /** Сколько длится обряд, тики. */
    public static final int RITE_TICKS = 70;
    private static final float SCALE = 0.85F;
    /** Длина меча в мире: высота модели 60/16 блока. */
    private static final double LENGTH = 3.75 * SCALE;
    private static final String TAG = "moon_dark_altar_sword";

    private static final class Run {
        final BlockPos altar;
        final ResourceKey<Level> dimension;
        int ticks, rite;
        int swordId = -1;

        Run(BlockPos altar, ResourceKey<Level> dimension) {
            this.altar = altar;
            this.dimension = dimension;
        }
    }

    private final Map<UUID, Run> runs = new HashMap<>();

    private AltarTrial() {
    }

    public static AltarTrial getInstance() {
        return INSTANCE;
    }

    public boolean isRunning(ServerPlayer player) {
        return runs.containsKey(player.getUUID());
    }

    /** Меч виден с порога, ещё до начала обряда. */
    public void start(ServerPlayer player, HallLayout hall) {
        stop(player);
        BlockPos altar = hall.markers(HallMarkers.ALTAR).isEmpty() ? hall.spawn() : hall.markers(HallMarkers.ALTAR).getFirst();
        Run run = new Run(altar, player.level().dimension());
        runs.put(player.getUUID(), run);
        ServerLevel level = player.serverLevel();
        // Меч прошлого прохождения мог остаться после остановки сервера
        level.getEntities((Entity) null, new AABB(altar).inflate(4), e -> e.getTags().contains(TAG)).forEach(Entity::discard);
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:item_display");
        tag.put("item", new ItemStack(Items.MOONDARK_SWORD.get()).save(level.registryAccess()));
        tag.putString("item_display", "none"); // объёмная модель, а не иконка
        tag.putInt("teleport_duration", 2);
        CompoundTag bright = new CompoundTag();
        bright.putInt("sky", 15);
        bright.putInt("block", 15);
        tag.put("brightness", bright);
        tag.put("transformation", transformation());
        Entity sword = EntityType.loadEntityRecursive(tag, level, e -> e);
        if (sword == null) return;
        sword.addTag(TAG);
        sword.setPos(altar.getX() + 0.5, height(run), altar.getZ() + 0.5);
        level.addFreshEntity(sword);
        run.swordId = sword.getId();
    }

    /** Меч крупнее, чем в руке (виден с порога) и перевёрнут остриём вниз. */
    private static CompoundTag transformation() {
        CompoundTag t = new CompoundTag();
        t.put("translation", floats(0, 0, 0));
        t.put("scale", floats(SCALE, SCALE, SCALE));
        t.put("left_rotation", floats(1, 0, 0, 0));
        t.put("right_rotation", floats(0, 0, 0, 1));
        return t;
    }

    private static net.minecraft.nbt.ListTag floats(float... values) {
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        for (float v : values) list.add(net.minecraft.nbt.FloatTag.valueOf(v));
        return list;
    }

    public void stop(ServerPlayer player) {
        Run run = runs.remove(player.getUUID());
        if (run == null) return;
        ServerLevel level = player.server.getLevel(run.dimension);
        Entity sword = level == null || run.swordId < 0 ? null : level.getEntity(run.swordId);
        if (sword != null) sword.discard();
    }

    /** Ход обряда 0…1 для HUD. */
    public float progress(ServerPlayer player) {
        Run run = runs.get(player.getUUID());
        return run == null ? 0 : run.rite / (float) RITE_TICKS;
    }

    private static double height(Run run) {
        double t = run.rite / (double) RITE_TICKS;
        double tip = 0.8 + Math.sin(run.ticks * 0.06) * 0.12 * (1 - t) - t * 0.75; // остриё над постаментом
        return run.altar.getY() + tip + LENGTH;
    }

    public void tick(ServerPlayer player) {
        Run run = runs.get(player.getUUID());
        if (run == null || player.level().dimension() != run.dimension) return;
        ServerLevel level = player.serverLevel();
        run.ticks++;
        boolean near = ShadowTrial.horizontalDistance(player.position(), run.altar) <= REACH && Math.abs(player.getY() - run.altar.getY()) < 2;
        if (near) {
            if (run.rite++ == 0) {
                level.playSound(null, run.altar, SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 2.0F, 0.5F);
                level.playSound(null, run.altar, SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 1.5F, 0.6F);
            }
        } else if (run.rite > 0) run.rite--;

        Entity sword = run.swordId < 0 ? null : level.getEntity(run.swordId);
        if (sword != null) {
            sword.setPos(run.altar.getX() + 0.5, height(run), run.altar.getZ() + 0.5);
            sword.setYRot((run.ticks * (2F + 6F * run.rite / RITE_TICKS)) % 360);
        }
        if (run.rite > 0 && run.ticks % 2 == 0) {
            // Тёмные нити сходятся к мечу по кругу, который сжимается
            double t = run.rite / (double) RITE_TICKS, r = 3.5 * (1 - t) + 0.4;
            for (int i = 0; i < 4; i++) {
                double a = run.ticks * 0.25 + i * Math.PI / 2;
                level.sendParticles(ParticleTypes.REVERSE_PORTAL, run.altar.getX() + 0.5 + Math.cos(a) * r, run.altar.getY() + 0.4 + 2 * t,
                        run.altar.getZ() + 0.5 + Math.sin(a) * r, 1, 0, 0, 0, 0);
            }
        }
        if (run.rite == RITE_TICKS / 2 && near) level.playSound(null, run.altar, SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 2.0F, 0.6F);
        if (run.rite < RITE_TICKS) return;
        level.sendParticles(ParticleTypes.FLASH, run.altar.getX() + 0.5, run.altar.getY() + 2, run.altar.getZ() + 0.5, 1, 0, 0, 0, 0);
        DungeonManager.getInstance().complete(player);
        DungeonManager.title(player, Component.translatable("title.moon_dark.monarch"), Component.translatable("title.moon_dark.monarch.sub"));
    }
}
