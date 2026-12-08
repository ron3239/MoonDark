package com.moonDark.rift;

import com.moonDark.MoonDark;
import com.moonDark.army.Warriors;
import com.moonDark.config.MoonDarkConfig;
import com.moonDark.stats.ArmyManager;
import com.moonDark.world.ModDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Идущие разломы (В36): одно пустое измерение {@code moon_dark:rift}, экземпляры в сетке слотов
 * через {@code rifts.slotSpacing} блоков; после закрытия слот очищается и переиспользуется.
 * <p>
 * Жизнь экземпляра: вход группы → игра (смерть — возрождение в начале разлома) → выход
 * или победа над боссом (этап 4.2) → когда внутри никого не осталось, разлом закрывается.
 * Отключившегося участника ждут {@code rifts.offlineWaitTicks} (В38).
 */
public final class RiftManager extends SavedData {

    private static final String FILE_NAME = "moon_dark_rifts";
    /** Полуразмер стартовой площадки; комнаты идут от неё на юг (RiftDungeon). */
    static final int PLATFORM_RADIUS = 5;
    static final int FLOOR_Y = 64;

    private final Map<Integer, RiftInstance> instances = new LinkedHashMap<>();
    private int nextId = 1;
    /** Отключившиеся, чей разлом закрылся без них: куда вернуть при входе (измерение и точка у трещины). */
    private final Map<UUID, CompoundTag> pendingReturns = new LinkedHashMap<>();
    /** Жемчужины участников, отключившихся к смерти босса: выдаются при входе, если игрок — Монарх. */
    private final Map<UUID, Integer> pendingPearls = new LinkedHashMap<>();
    /** Осколки Печати тем тем, кого не было в сети при победе над боссом. */
    private final Map<UUID, List<RiftTheme>> pendingShards = new LinkedHashMap<>();

    public static RiftManager get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(new Factory<>(RiftManager::new, RiftManager::load), FILE_NAME);
    }

    @Nullable
    public static ServerLevel riftLevel(MinecraftServer server) {
        return server.getLevel(ModDimensions.RIFT_LEVEL);
    }

    public static boolean isRiftLevel(Level level) {
        return level.dimension() == ModDimensions.RIFT_LEVEL;
    }

    public Collection<RiftInstance> instances() {
        return instances.values();
    }

    @Nullable
    public RiftInstance get(int id) {
        return instances.get(id);
    }

    @Nullable
    public RiftInstance instanceOf(UUID player) {
        for (RiftInstance instance : instances.values()) {
            if (instance.participants.contains(player)) return instance;
        }
        return null;
    }

    // ===== Запуск =====

    /**
     * Группа входит в разлом: занять слот, построить начало, перенести игроков.
     *
     * @return экземпляр или null (нет измерения разломов)
     */
    @Nullable
    public RiftInstance start(RiftEntity entry, List<ServerPlayer> party) {
        MinecraftServer server = entry.getServer();
        ServerLevel rift = server == null ? null : riftLevel(server);
        if (rift == null || party.isEmpty()) {
            MoonDark.LOGGER.error("Измерение разломов недоступно — вход отменён");
            return null;
        }
        int slot = freeSlot();
        BlockPos start = new BlockPos(slot * MoonDarkConfig.RIFT_SLOT_SPACING.get(), FLOOR_Y, 0);
        RiftInstance instance = new RiftInstance(nextId++, slot, entry.theme(), entry.stage(), entry.depth(), party.size(),
                entry.level().dimension(), entry.position(), entry.getUUID(), start);
        instances.put(instance.id, instance);
        RiftDungeon.build(rift, instance);
        for (int i = 0; i < party.size(); i++) {
            ServerPlayer player = party.get(i);
            instance.participants.add(player.getUUID());
            double angle = Math.PI * 2 * i / party.size();
            double r = party.size() > 1 ? 1.5 : 0;
            // Лицом к проходу вглубь, трещина выхода за спиной
            player.teleportTo(rift, start.getX() + 0.5 + Math.cos(angle) * r, start.getY(), start.getZ() + 0.5 + Math.sin(angle) * r,
                    instance.startYaw, 0);
            player.sendSystemMessage(Component.translatable("message.moon_dark.rift.entered",
                    Component.translatable("rift.moon_dark.theme." + instance.theme.id()),
                    Component.translatable("rift.moon_dark.stage." + instance.stage.id()), instance.depth));
        }
        setDirty();
        return instance;
    }

    private int freeSlot() {
        Set<Integer> used = new HashSet<>();
        for (RiftInstance instance : instances.values()) used.add(instance.slot);
        int slot = 1; // слот 0 — у начала координат, его не занимаем
        while (used.contains(slot)) slot++;
        return slot;
    }

    // ===== Выход, смерть, закрытие =====

    /** Участник выходит (трещина выхода, отключение сверх ожидания): назад к трещине входа. */
    public void leave(ServerPlayer player, boolean teleport) {
        RiftInstance instance = instanceOf(player.getUUID());
        if (instance == null) return;
        instance.participants.remove(player.getUUID());
        instance.offlineSince.remove(player.getUUID());
        // Сначала переход: живые воины коллекции уходят за владельцем (ShadowArmy.followOwner),
        // затем убираются оставшиеся (временные, или все, если игрок не переносится)
        if (teleport) sendBack(player, instance);
        recallWarriors(player, instance);
        player.sendSystemMessage(Component.translatable("message.moon_dark.rift.left"));
        if (instance.participants.isEmpty()) close(player.server, instance);
        setDirty();
    }

    static void sendBack(ServerPlayer player, RiftInstance instance) {
        ServerLevel level = player.server.getLevel(instance.returnLevel);
        if (level == null) level = player.server.overworld();
        Vec3 pos = instance.returnPos;
        // Рядом с трещиной, а не в ней: иначе ПКМ сразу снова по ней
        com.moonDark.utils.SafeSpot.teleport(player, level, new Vec3(pos.x + 2, pos.y, pos.z + 2), player.getYRot(), 0);
    }

    /** Воины игрока, оставшиеся в разломе: коллекционные — в коллекцию, временные исчезают. */
    private static void recallWarriors(ServerPlayer player, RiftInstance instance) {
        ServerLevel rift = riftLevel(player.server);
        if (rift == null) return;
        for (Mob mob : rift.getEntitiesOfClass(Mob.class, bounds(instance),
                m -> player.getUUID().equals(Warriors.owner(m)))) {
            if (Warriors.recordId(mob) != null) ArmyManager.getArmy(player).returnEliteToCollection(mob);
            else mob.discard(); // временные воины исчезают вместе с разломом
        }
    }

    /** Закрыть: убрать всё из слота (временные воины исчезают), освободить слот, трещину входа — тоже. */
    public void close(MinecraftServer server, RiftInstance instance) {
        instances.remove(instance.id);
        // Кто ещё внутри: в сети — к трещине входа сейчас, не в сети — при входе в игру
        for (UUID uuid : new ArrayList<>(instance.participants)) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null) {
                remember(uuid, instance);
            } else if (isRiftLevel(player.level())) {
                sendBack(player, instance);
                recallWarriors(player, instance);
            }
        }
        instance.participants.clear();
        ServerLevel rift = riftLevel(server);
        if (rift != null) {
            for (Entity entity : rift.getEntitiesOfClass(Entity.class, bounds(instance), e -> !(e instanceof Player))) {
                Player owner = Warriors.ownerPlayer(entity);
                if (owner != null && entity instanceof Mob mob && Warriors.recordId(mob) != null) {
                    ArmyManager.getArmy(owner).returnEliteToCollection(mob);
                } else {
                    entity.discard();
                }
            }
            RiftDungeon.clear(rift, instance); // площадка, комнаты, сундуки
        }
        ServerLevel origin = server.getLevel(instance.returnLevel);
        Entity entry = origin == null ? null : origin.getEntity(instance.entryEntity);
        if (entry != null) entry.discard(); // если чанк не загружен — трещина уйдёт сама при загрузке
        setDirty();
        MoonDark.LOGGER.debug("Разлом {} закрыт, слот {} свободен", instance.id, instance.slot);
    }

    /** Запомнить, куда вернуть отключившегося участника при входе в игру. */
    private void remember(UUID uuid, RiftInstance instance) {
        CompoundTag back = new CompoundTag();
        back.putString("Level", instance.returnLevel.location().toString());
        back.putDouble("X", instance.returnPos.x);
        back.putDouble("Y", instance.returnPos.y);
        back.putDouble("Z", instance.returnPos.z);
        pendingReturns.put(uuid, back);
    }

    static AABB bounds(RiftInstance instance) {
        int half = MoonDarkConfig.RIFT_SLOT_SPACING.get() / 2 - 1;
        BlockPos c = instance.start;
        return new AABB(c.getX() - half, -64, c.getZ() - half, c.getX() + half, 320, c.getZ() + half);
    }

    /** Где возродится участник, погибший в разломе: в начале разлома. Иначе null. */
    @Nullable
    public Vec3 respawnPoint(ServerPlayer player) {
        RiftInstance instance = instanceOf(player.getUUID());
        if (instance == null) return null;
        return Vec3.atBottomCenterOf(instance.start);
    }

    // ===== Каждую секунду =====

    public void tick(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        int wait = MoonDarkConfig.RIFT_OFFLINE_WAIT_TICKS.get();
        ServerLevel riftLevel = riftLevel(server);
        for (RiftInstance instance : new ArrayList<>(instances.values())) {
            if (riftLevel != null) RiftDungeon.tick(server, riftLevel, this, instance, now);
            if (!instances.containsKey(instance.id)) continue; // схлопнулся по таймеру после босса
            for (UUID uuid : new ArrayList<>(instance.participants)) {
                ServerPlayer player = server.getPlayerList().getPlayer(uuid);
                if (player == null) {
                    long since = instance.offlineSince.computeIfAbsent(uuid, u -> now);
                    if (now - since > wait) {
                        instance.participants.remove(uuid);
                        remember(uuid, instance);
                    }
                } else {
                    instance.offlineSince.remove(uuid);
                    // Покинул измерение разломов иначе, чем через выход (команда, мод): больше не участник
                    if (!isRiftLevel(player.level())) {
                        instance.participants.remove(uuid);
                        recallWarriors(player, instance);
                    }
                }
            }
            if (instance.participants.isEmpty()) close(server, instance);
        }
        setDirty();
    }

    void addPendingPearls(UUID player, int count) {
        pendingPearls.merge(player, count, Integer::sum);
        setDirty();
    }

    void addPendingShard(UUID player, RiftTheme theme) {
        pendingShards.computeIfAbsent(player, k -> new ArrayList<>()).add(theme);
        setDirty();
    }

    /** Вход в игру: разлом закрылся без игрока — он у трещины входа (или в точке появления мира). */
    public void onLogin(ServerPlayer player) {
        Integer pearls = pendingPearls.remove(player.getUUID());
        if (pearls != null) {
            RiftDungeon.givePearls(player, pearls);
            setDirty();
        }
        List<RiftTheme> shards = pendingShards.remove(player.getUUID());
        if (shards != null) {
            for (RiftTheme theme : shards) RiftDungeon.giveShard(player, theme);
            setDirty();
        }
        if (!isRiftLevel(player.level())) return;
        RiftInstance instance = instanceOf(player.getUUID());
        if (instance != null) {
            instance.offlineSince.remove(player.getUUID());
            return;
        }
        CompoundTag back = pendingReturns.remove(player.getUUID());
        ServerLevel target = back == null ? null : player.server.getLevel(net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.DIMENSION, net.minecraft.resources.ResourceLocation.parse(back.getString("Level"))));
        if (target != null) {
            com.moonDark.utils.SafeSpot.teleport(player, target, new Vec3(back.getDouble("X") + 2, back.getDouble("Y"), back.getDouble("Z") + 2), 0, 0);
        } else {
            ServerLevel overworld = player.server.overworld();
            BlockPos spawn = overworld.getSharedSpawnPos();
            com.moonDark.utils.SafeSpot.teleport(player, overworld, net.minecraft.world.phys.Vec3.atBottomCenterOf(spawn), 0, 0);
        }
        setDirty();
        player.sendSystemMessage(Component.translatable("message.moon_dark.rift.closed_while_away"));
    }

    // ===== Сохранение =====

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("NextId", nextId);
        ListTag list = new ListTag();
        for (RiftInstance instance : instances.values()) list.add(instance.save());
        tag.put("Instances", list);
        CompoundTag returns = new CompoundTag();
        pendingReturns.forEach((uuid, back) -> returns.put(uuid.toString(), back));
        tag.put("PendingReturns", returns);
        CompoundTag pearls = new CompoundTag();
        pendingPearls.forEach((uuid, count) -> pearls.putInt(uuid.toString(), count));
        tag.put("PendingPearls", pearls);
        CompoundTag shards = new CompoundTag();
        pendingShards.forEach((uuid, owed) -> {
            ListTag themes = new ListTag();
            for (RiftTheme theme : owed) themes.add(net.minecraft.nbt.StringTag.valueOf(theme.id()));
            shards.put(uuid.toString(), themes);
        });
        tag.put("PendingShards", shards);
        return tag;
    }

    private static RiftManager load(CompoundTag tag, HolderLookup.Provider registries) {
        RiftManager manager = new RiftManager();
        manager.nextId = Math.max(1, tag.getInt("NextId"));
        for (Tag t : tag.getList("Instances", Tag.TAG_COMPOUND)) {
            RiftInstance instance = RiftInstance.load((CompoundTag) t);
            manager.instances.put(instance.id, instance);
        }
        CompoundTag returns = tag.getCompound("PendingReturns");
        for (String key : returns.getAllKeys()) manager.pendingReturns.put(UUID.fromString(key), returns.getCompound(key));
        CompoundTag pearls = tag.getCompound("PendingPearls");
        for (String key : pearls.getAllKeys()) manager.pendingPearls.put(UUID.fromString(key), pearls.getInt(key));
        CompoundTag shards = tag.getCompound("PendingShards");
        for (String key : shards.getAllKeys()) {
            List<RiftTheme> list = new ArrayList<>();
            for (Tag t : shards.getList(key, Tag.TAG_STRING)) list.add(RiftTheme.byId(t.getAsString()));
            if (!list.isEmpty()) manager.pendingShards.put(UUID.fromString(key), list);
        }
        return manager;
    }
}
