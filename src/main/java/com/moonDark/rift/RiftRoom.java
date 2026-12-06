package com.moonDark.rift;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Помещение подземелья разлома: кусок Jigsaw-сборки (этап 4.2) или комната старой линейной
 * раскладки. Хранится в экземпляре разлома, переживает перезапуск.
 */
public final class RiftRoom {

    public enum Kind {
        /** Начало: трещина выхода, без мобов. */
        START,
        /** Коридор, переход: без мобов. */
        PASSAGE,
        /** Боевая комната: при входе мобы, выходы закрыты до зачистки. */
        COMBAT,
        /** Тупик-сокровищница: мобы-стражи, после зачистки — сундуки. */
        VAULT,
        BOSS;

        boolean fights() {
            return this == COMBAT || this == VAULT || this == BOSS;
        }
    }

    public static final int IDLE = 0, ACTIVE = 1, CLEARED = 2;

    /** Проход 3 × 4: {@code base} — середина на уровне ног в плоскости стены, {@code facing} — наружу. */
    public record Gate(BlockPos base, Direction facing) {
        public List<BlockPos> opening() {
            List<BlockPos> out = new ArrayList<>(12);
            Direction side = facing.getClockWise();
            for (int s = -1; s <= 1; s++)
                for (int y = 0; y < 4; y++) out.add(base.relative(side, s).above(y));
            return out;
        }
    }

    final int index;
    final Kind kind;
    final BoundingBox box;
    /** Выходы дальше вглубь: закрыты, пока комната не зачищена. */
    final List<Gate> gates = new ArrayList<>();
    final List<BlockPos> spawns = new ArrayList<>();
    final List<BlockPos> chests = new ArrayList<>();
    @Nullable
    BlockPos bossSpot, exitSpot;
    int state = IDLE;
    final Set<UUID> mobs = new LinkedHashSet<>();
    /** Имя шаблона (для отладки и снимков), пусто у линейной раскладки. */
    String template = "";

    RiftRoom(int index, Kind kind, BoundingBox box) {
        this.index = index;
        this.kind = kind;
        this.box = box;
    }

    public int index() {
        return index;
    }

    public Kind kind() {
        return kind;
    }

    public boolean boss() {
        return kind == Kind.BOSS;
    }

    public int state() {
        return state;
    }

    public BoundingBox box() {
        return box;
    }

    public List<Gate> gates() {
        return gates;
    }

    public Set<UUID> mobs() {
        return mobs;
    }

    public String template() {
        return template;
    }

    public List<BlockPos> spawns() {
        return spawns;
    }

    /** Точка на уровне пола посередине. */
    public BlockPos center() {
        return new BlockPos((box.minX() + box.maxX()) / 2, box.minY() + 1, (box.minZ() + box.maxZ()) / 2);
    }

    /** Внутренность без стен: здесь участник «вошёл в комнату». */
    public AABB inside() {
        return new AABB(box.minX() + 1, box.minY(), box.minZ() + 1, box.maxX(), box.maxY(), box.maxZ());
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Index", index);
        tag.putString("Kind", kind.name());
        tag.putIntArray("Box", new int[]{box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()});
        ListTag gateList = new ListTag();
        for (Gate g : gates) {
            CompoundTag gt = new CompoundTag();
            gt.put("Pos", NbtUtils.writeBlockPos(g.base()));
            gt.putInt("Facing", g.facing().get3DDataValue());
            gateList.add(gt);
        }
        tag.put("Gates", gateList);
        tag.put("Spawns", positions(spawns));
        tag.put("Chests", positions(chests));
        if (bossSpot != null) tag.put("BossSpot", NbtUtils.writeBlockPos(bossSpot));
        if (exitSpot != null) tag.put("ExitSpot", NbtUtils.writeBlockPos(exitSpot));
        tag.putInt("State", state);
        tag.putString("Template", template);
        ListTag mobList = new ListTag();
        for (UUID uuid : mobs) mobList.add(NbtUtils.createUUID(uuid));
        tag.put("Mobs", mobList);
        return tag;
    }

    static RiftRoom load(CompoundTag tag) {
        int[] b = tag.getIntArray("Box");
        RiftRoom room = new RiftRoom(tag.getInt("Index"), Kind.valueOf(tag.getString("Kind")),
                new BoundingBox(b[0], b[1], b[2], b[3], b[4], b[5]));
        for (Tag t : tag.getList("Gates", Tag.TAG_COMPOUND)) {
            CompoundTag gt = (CompoundTag) t;
            NbtUtils.readBlockPos(gt, "Pos").ifPresent(pos -> room.gates.add(new Gate(pos, Direction.from3DDataValue(gt.getInt("Facing")))));
        }
        readPositions(tag.getList("Spawns", Tag.TAG_INT_ARRAY), room.spawns);
        readPositions(tag.getList("Chests", Tag.TAG_INT_ARRAY), room.chests);
        room.bossSpot = NbtUtils.readBlockPos(tag, "BossSpot").orElse(null);
        room.exitSpot = NbtUtils.readBlockPos(tag, "ExitSpot").orElse(null);
        room.state = tag.getInt("State");
        room.template = tag.getString("Template");
        for (Tag t : tag.getList("Mobs", Tag.TAG_INT_ARRAY)) room.mobs.add(NbtUtils.loadUUID(t));
        return room;
    }

    private static ListTag positions(List<BlockPos> list) {
        ListTag out = new ListTag();
        for (BlockPos pos : list) out.add(new IntArrayTag(new int[]{pos.getX(), pos.getY(), pos.getZ()}));
        return out;
    }

    private static void readPositions(ListTag list, List<BlockPos> out) {
        for (Tag t : list) {
            int[] p = ((IntArrayTag) t).getAsIntArray();
            if (p.length == 3) out.add(new BlockPos(p[0], p[1], p[2]));
        }
    }
}
