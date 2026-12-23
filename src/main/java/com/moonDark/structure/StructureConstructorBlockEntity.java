package com.moonDark.structure;

import com.moonDark.block.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Настройки Конструктора структур и ход текущей работы; сама работа — {@link StructureJobs}. */
public class StructureConstructorBlockEntity extends ToolBlockEntity {

    /** Насколько далеко от Конструктора может лежать область. */
    public static final int MAX_OFFSET = 256;

    public String name = "";
    public boolean loadMode;
    public BlockPos offset = new BlockPos(1, 0, 1);
    public Vec3i size = new Vec3i(16, 16, 16);
    public Rotation rotation = Rotation.NONE;
    public Mirror mirror = Mirror.NONE;
    /** Сохранять и загружать мобов и рамки. */
    public boolean entities = true;
    /** Записывать воздух: структура расчистит место под себя. */
    public boolean air = true;
    /** Служебные блоки данжа (сундук, точка моба) превращать при сохранении. */
    public boolean markers = true;
    public boolean showBox = true;
    /** Размер структуры из файла {@link #name} (0 — не найдена): рамка режима загрузки. */
    public Vec3i fileSize = Vec3i.ZERO;

    private Component status = Component.empty();
    private int percent;
    public boolean canUndo;

    public StructureConstructorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.STRUCTURE_CONSTRUCTOR.get(), pos, state);
    }

    public BlockPos regionMin() {
        return worldPosition.offset(offset);
    }

    /** Размер рамки: при загрузке — структуры из файла с учётом поворота. */
    public Vec3i boxSize() {
        if (!loadMode) return size;
        boolean turned = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
        return turned ? new Vec3i(fileSize.getZ(), fileSize.getY(), fileSize.getX()) : fileSize;
    }

    public Component statusText() {
        return status;
    }

    public int percent() {
        return percent;
    }

    void status(Component text, int percent) {
        this.status = text;
        this.percent = percent;
        if (level instanceof ServerLevel server) canUndo = percent == 0 && StructureJobs.canUndo(server, worldPosition);
        if (percent == 0) readFileSize();
        sync();
    }

    @Nullable
    public static ResourceLocation parseName(String name) {
        String n = name.trim().toLowerCase(java.util.Locale.ROOT).replace(' ', '_');
        if (n.isEmpty() || n.endsWith("/") || n.endsWith(":")) return null;
        ResourceLocation id = ResourceLocation.tryParse(n.contains(":") ? n : "minecraft:" + n);
        // «..» в пути вышло бы за папку структур
        return id == null || id.getPath().isEmpty() || id.getPath().contains("..") || id.getPath().startsWith("/") ? null : id;
    }

    @Override
    public void edit(ServerPlayer player, CompoundTag tag) {
        readSettings(tag);
        String action = tag.getString("Action");
        ResourceLocation id = parseName(name);
        switch (action) {
            case "save", "load" -> {
                if (id == null) {
                    status(Component.translatable("gui.moon_dark.constructor.bad_name"), 0);
                    return;
                }
                if (action.equals("save")) {
                    if (volume(size) > StructureJobs.MAX_VOLUME) {
                        status(Component.translatable("gui.moon_dark.constructor.too_big"), 0);
                        return;
                    }
                    StructureJobs.save(player, this, id);
                } else {
                    StructureJobs.load(player, this, id);
                }
            }
            case "undo" -> StructureJobs.undo(player, this);
            default -> {
                readFileSize();
                sync();
            }
        }
    }

    public static long volume(Vec3i s) {
        return (long) s.getX() * s.getY() * s.getZ();
    }

    /** Размер структуры — из начала файла; ошибка чтения не мешает настройке. */
    private void readFileSize() {
        ResourceLocation id = parseName(name);
        if (!(level instanceof ServerLevel server) || id == null || !loadMode) return;
        fileSize = StructureHeader.size(server.getServer(), id);
    }

    private void readSettings(CompoundTag tag) {
        name = tag.getString("Name");
        loadMode = tag.getBoolean("Load");
        offset = new BlockPos(clampOffset(tag.getInt("OX")), clampOffset(tag.getInt("OY")), clampOffset(tag.getInt("OZ")));
        size = new Vec3i(clampSize(tag.getInt("SX")), clampSize(tag.getInt("SY")), clampSize(tag.getInt("SZ")));
        rotation = Rotation.values()[Mth.clamp(tag.getInt("Rotation"), 0, 3)];
        mirror = Mirror.values()[Mth.clamp(tag.getInt("Mirror"), 0, 2)];
        entities = tag.getBoolean("Entities");
        air = tag.getBoolean("Air");
        markers = tag.getBoolean("Markers");
        showBox = tag.getBoolean("ShowBox");
    }

    public CompoundTag writeSettings(CompoundTag tag) {
        tag.putString("Name", name);
        tag.putBoolean("Load", loadMode);
        tag.putInt("OX", offset.getX());
        tag.putInt("OY", offset.getY());
        tag.putInt("OZ", offset.getZ());
        tag.putInt("SX", size.getX());
        tag.putInt("SY", size.getY());
        tag.putInt("SZ", size.getZ());
        tag.putInt("Rotation", rotation.ordinal());
        tag.putInt("Mirror", mirror.ordinal());
        tag.putBoolean("Entities", entities);
        tag.putBoolean("Air", air);
        tag.putBoolean("Markers", markers);
        tag.putBoolean("ShowBox", showBox);
        return tag;
    }

    private static int clampOffset(int v) {
        return Mth.clamp(v, -MAX_OFFSET, MAX_OFFSET);
    }

    private static int clampSize(int v) {
        return Mth.clamp(v, 1, StructureJobs.MAX_SIDE);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writeSettings(tag);
        tag.putInt("FX", fileSize.getX());
        tag.putInt("FY", fileSize.getY());
        tag.putInt("FZ", fileSize.getZ());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("SX")) readSettings(tag);
        fileSize = new Vec3i(tag.getInt("FX"), tag.getInt("FY"), tag.getInt("FZ"));
        if (tag.contains("Status")) {
            Component text = Component.Serializer.fromJson(tag.getString("Status"), registries);
            status = text == null ? Component.empty() : text;
        }
        percent = tag.getInt("Percent");
        canUndo = tag.getBoolean("CanUndo");
    }

    /** Ход работы нужен только открытому окну — в файл мира он не пишется. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putString("Status", Component.Serializer.toJson(status, registries));
        tag.putInt("Percent", percent);
        tag.putBoolean("CanUndo", canUndo);
        return tag;
    }
}
