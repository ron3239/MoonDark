package com.moonDark.structure;

import com.moonDark.MoonDark;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagTypes;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Структура в памяти: плотная сетка номеров палитры — два байта на клетку, поэтому и десятки миллионов
 * блоков помещаются свободно. Файл — обычный ванильный {@code .nbt} (его читают блок структуры, пазлы и
 * датапаки), но пишется и читается потоком, без дерева тегов на каждый блок: на больших постройках
 * такое дерево занимало бы гигабайты.
 */
public final class StructureVolume {

    /** Клетка, которую структура не трогает. */
    public static final char VOID = 0xFFFF;

    public record EntityInfo(Vec3 pos, BlockPos blockPos, CompoundTag nbt) {
    }

    public final int sx, sy, sz;
    public final char[] cells;
    public final List<BlockState> palette = new ArrayList<>();
    public final Int2ObjectMap<CompoundTag> nbt = new Int2ObjectOpenHashMap<>();
    public final List<EntityInfo> entities = new ArrayList<>();
    /** Блоков из отсутствующих модов: вместо них загрузится воздух. */
    public int unknown;
    private final Object2IntOpenHashMap<BlockState> ids = new Object2IntOpenHashMap<>();

    public StructureVolume(int sx, int sy, int sz) {
        if (sx < 1 || sy < 1 || sz < 1 || (long) sx * sy * sz > StructureJobs.MAX_VOLUME) {
            throw new IllegalArgumentException("Размер структуры " + sx + "×" + sy + "×" + sz);
        }
        this.sx = sx;
        this.sy = sy;
        this.sz = sz;
        this.cells = new char[sx * sy * sz];
        java.util.Arrays.fill(cells, VOID);
        ids.defaultReturnValue(-1);
    }

    public Vec3i size() {
        return new Vec3i(sx, sy, sz);
    }

    public int index(int x, int y, int z) {
        return x + sx * (z + sz * y);
    }

    public void set(int index, BlockState state, @Nullable CompoundTag tag) {
        int id = ids.getInt(state);
        if (id < 0) {
            id = palette.size();
            if (id >= VOID) throw new IllegalStateException("Слишком много разных состояний блоков");
            palette.add(state);
            ids.put(state, id);
        }
        cells[index] = (char) id;
        if (tag != null) nbt.put(index, tag);
    }

    public int count() {
        int n = 0;
        for (char c : cells) if (c != VOID) n++;
        return n;
    }

    // ===== Запись =====

    public void write(OutputStream raw) throws IOException {
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(raw, 1 << 16), 1 << 16))) {
            out.writeByte(Tag.TAG_COMPOUND);
            out.writeUTF("");
            out.writeByte(Tag.TAG_INT);
            out.writeUTF("DataVersion");
            out.writeInt(SharedConstants.getCurrentVersion().getDataVersion().getVersion());
            ints(out, "size", sx, sy, sz);
            list(out, "palette", palette.size());
            for (BlockState state : palette) NbtUtils.writeBlockState(state).write(out);
            list(out, "blocks", count());
            for (int y = 0, i = 0; y < sy; y++)
                for (int z = 0; z < sz; z++)
                    for (int x = 0; x < sx; x++, i++) {
                        if (cells[i] == VOID) continue;
                        ints(out, "pos", x, y, z);
                        out.writeByte(Tag.TAG_INT);
                        out.writeUTF("state");
                        out.writeInt(cells[i]);
                        CompoundTag tag = nbt.get(i);
                        if (tag != null) {
                            out.writeByte(Tag.TAG_COMPOUND);
                            out.writeUTF("nbt");
                            tag.write(out);
                        }
                        out.writeByte(Tag.TAG_END);
                    }
            list(out, "entities", entities.size());
            for (EntityInfo e : entities) {
                out.writeByte(Tag.TAG_LIST);
                out.writeUTF("pos");
                out.writeByte(Tag.TAG_DOUBLE);
                out.writeInt(3);
                out.writeDouble(e.pos.x);
                out.writeDouble(e.pos.y);
                out.writeDouble(e.pos.z);
                ints(out, "blockPos", e.blockPos.getX(), e.blockPos.getY(), e.blockPos.getZ());
                out.writeByte(Tag.TAG_COMPOUND);
                out.writeUTF("nbt");
                e.nbt.write(out);
                out.writeByte(Tag.TAG_END);
            }
            out.writeByte(Tag.TAG_END);
        }
    }

    private static void ints(DataOutputStream out, String name, int a, int b, int c) throws IOException {
        out.writeByte(Tag.TAG_LIST);
        out.writeUTF(name);
        out.writeByte(Tag.TAG_INT);
        out.writeInt(3);
        out.writeInt(a);
        out.writeInt(b);
        out.writeInt(c);
    }

    private static void list(DataOutputStream out, String name, int count) throws IOException {
        out.writeByte(Tag.TAG_LIST);
        out.writeUTF(name);
        out.writeByte(count == 0 ? Tag.TAG_END : Tag.TAG_COMPOUND);
        out.writeInt(count);
    }

    // ===== Чтение =====

    public static StructureVolume read(InputStream raw) throws IOException {
        byte[] file = raw.readAllBytes();
        Raw data = parse(new GZIPInputStream(new ByteArrayInputStream(file), 1 << 16));
        int current = SharedConstants.getCurrentVersion().getDataVersion().getVersion();
        if (data.version < current) {
            // Файл старой версии игры: обновление умеет только целое дерево — как у ванили
            CompoundTag tag = NbtIo.readCompressed(new ByteArrayInputStream(file), NbtAccounter.unlimitedHeap());
            tag = DataFixTypes.STRUCTURE.updateToCurrentVersion(net.minecraft.util.datafix.DataFixers.getDataFixer(), tag, data.version);
            tag.putInt("DataVersion", current);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            NbtIo.write(tag, new DataOutputStream(bytes));
            data = parse(new ByteArrayInputStream(bytes.toByteArray()));
        }
        return data.build();
    }

    /** Содержимое файла до сборки: поля в NBT идут в любом порядке, размер может оказаться после блоков. */
    private static final class Raw {
        int version = 500;
        ListTag size = new ListTag(), palette = new ListTag(), entities = new ListTag();
        final IntArrayList pos = new IntArrayList(), state = new IntArrayList();
        final Int2ObjectMap<CompoundTag> nbt = new Int2ObjectOpenHashMap<>();

        StructureVolume build() throws IOException {
            if (size.size() != 3) throw new IOException("В файле нет размера структуры");
            StructureVolume v;
            try {
                v = new StructureVolume(size.getInt(0), size.getInt(1), size.getInt(2));
            } catch (IllegalArgumentException e) {
                throw new IOException(e.getMessage());
            }
            int[] map = new int[palette.size()];
            List<BlockState> states = new ArrayList<>();
            boolean[] missing = new boolean[map.length];
            for (int i = 0; i < map.length; i++) {
                CompoundTag tag = palette.getCompound(i);
                net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.tryParse(tag.getString("Name"));
                missing[i] = id == null || !BuiltInRegistries.BLOCK.containsKey(id);
                states.add(NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag));
            }
            for (int i = 0; i < pos.size(); i++) {
                int p = pos.getInt(i), s = state.getInt(i);
                int x = p & 1023, y = p >> 10 & 1023, z = p >> 20 & 1023;
                if (x >= v.sx || y >= v.sy || z >= v.sz || s < 0 || s >= map.length) continue;
                if (missing[s]) v.unknown++;
                v.set(v.index(x, y, z), states.get(s), missing[s] ? null : nbt.get(i));
            }
            for (int i = 0; i < entities.size(); i++) {
                CompoundTag e = entities.getCompound(i);
                ListTag p = e.getList("pos", Tag.TAG_DOUBLE), b = e.getList("blockPos", Tag.TAG_INT);
                v.entities.add(new EntityInfo(new Vec3(p.getDouble(0), p.getDouble(1), p.getDouble(2)),
                        new BlockPos(b.getInt(0), b.getInt(1), b.getInt(2)), e.getCompound("nbt")));
            }
            return v;
        }
    }

    private static Raw parse(InputStream stream) throws IOException {
        Raw raw = new Raw();
        NbtAccounter free = NbtAccounter.unlimitedHeap();
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(stream, 1 << 16))) {
            if (in.readByte() != Tag.TAG_COMPOUND) throw new IOException("Это не файл структуры");
            in.readUTF();
            for (byte type = in.readByte(); type != Tag.TAG_END; type = in.readByte()) {
                String name = in.readUTF();
                if (name.equals("blocks") && type == Tag.TAG_LIST) {
                    blocks(in, raw, free);
                    continue;
                }
                Tag tag = TagTypes.getType(type).load(in, free);
                switch (name) {
                    case "DataVersion" -> raw.version = tag instanceof net.minecraft.nbt.NumericTag n ? n.getAsInt() : raw.version;
                    case "size" -> raw.size = (ListTag) tag;
                    case "palette" -> raw.palette = (ListTag) tag;
                    case "palettes" -> raw.palette = ((ListTag) tag).getList(0); // случайные палитры (корабли): берём первую
                    case "entities" -> raw.entities = (ListTag) tag;
                    default -> {
                    }
                }
            }
        } catch (ClassCastException | net.minecraft.nbt.NbtFormatException e) {
            MoonDark.LOGGER.warn("[Конструктор] Повреждённый файл структуры", e);
            throw new IOException("Файл структуры повреждён");
        }
        return raw;
    }

    private static void blocks(DataInputStream in, Raw raw, NbtAccounter free) throws IOException {
        byte type = in.readByte();
        int count = in.readInt();
        if (count > 0 && type != Tag.TAG_COMPOUND) throw new IOException("Файл структуры повреждён");
        for (int i = 0; i < count; i++) {
            int pos = 0, state = -1;
            for (byte t = in.readByte(); t != Tag.TAG_END; t = in.readByte()) {
                String name = in.readUTF();
                if (name.equals("pos") && t == Tag.TAG_LIST) {
                    in.readByte();
                    if (in.readInt() != 3) throw new IOException("Файл структуры повреждён");
                    pos = in.readInt() & 1023 | (in.readInt() & 1023) << 10 | (in.readInt() & 1023) << 20;
                } else if (name.equals("state") && t == Tag.TAG_INT) {
                    state = in.readInt();
                } else {
                    Tag tag = TagTypes.getType(t).load(in, free);
                    if (name.equals("nbt") && tag instanceof CompoundTag c) raw.nbt.put(i, c);
                }
            }
            raw.pos.add(pos);
            raw.state.add(state);
        }
    }
}
