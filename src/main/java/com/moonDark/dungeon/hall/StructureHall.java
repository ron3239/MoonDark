package com.moonDark.dungeon.hall;

import com.moonDark.MoonDark;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.*;

/**
 * Зал автора из NBT-структуры ({@code data/moon_dark/structure/hall/<имя>.nbt}).
 * <p>
 * Маркеры ставятся блоками структуры в режиме DATA на уровне ног игрока,
 * в поле «метаданные» пишется имя маркера из {@link HallMarkers}:
 * {@code spawn:-90}, {@code rune}, {@code door:a}, {@code plate:a}, {@code trap:b} и т.д.
 * Для двери и ловушки маркер ставится в каждую клетку. После постройки блоки
 * данных заменяются воздухом. Рунный маяк (основание, маяк, стекло) достраивается
 * стилем зала, двери и плиты тоже ставит стиль.
 * <p>
 * Пол под маркером, высота и форма комнат — целиком на авторе.
 */
public final class StructureHall implements TrialHall {

    private static final String DATA_MODE = "DATA";

    private final ResourceLocation structure;
    private final StructureTemplate template;
    private final HallStyle style;

    private StructureHall(ResourceLocation structure, StructureTemplate template, HallStyle style) {
        this.structure = structure;
        this.template = template;
        this.style = style;
    }

    /** Зал из структуры, если такая структура есть в ресурсах или датапаке. */
    public static Optional<StructureHall> find(ServerLevel level, ResourceLocation structure) {
        return level.getStructureManager().get(structure)
                .filter(t -> t.getSize().getX() > 0)
                .map(t -> new StructureHall(structure, t, HallStyle.PURGATORY));
    }

    @Override
    public String id() {
        return structure.toString();
    }

    @Override
    public HallLayout place(ServerLevel level, BlockPos origin) {
        StructurePlaceSettings settings = new StructurePlaceSettings()
                .setRotation(Rotation.NONE)
                .setMirror(Mirror.NONE)
                .setIgnoreEntities(true);
        template.placeInWorld(level, origin, origin, settings, level.random, Block.UPDATE_CLIENTS);

        Map<String, List<BlockPos>> markers = new LinkedHashMap<>();
        BlockPos spawn = null;
        float yaw = 0;
        for (StructureTemplate.StructureBlockInfo info : template.filterBlocks(origin, settings, Blocks.STRUCTURE_BLOCK)) {
            CompoundTag nbt = info.nbt();
            if (nbt == null || !DATA_MODE.equals(nbt.getString("mode"))) continue;
            String meta = nbt.getString("metadata").trim();
            level.setBlock(info.pos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            if (meta.isEmpty()) continue;

            if (meta.equals(HallMarkers.SPAWN) || meta.startsWith(HallMarkers.SPAWN + ":")) {
                spawn = info.pos();
                yaw = parseYaw(HallMarkers.linkId(meta));
                markers.computeIfAbsent(HallMarkers.SPAWN, k -> new ArrayList<>()).add(info.pos());
                continue;
            }
            markers.computeIfAbsent(meta, k -> new ArrayList<>()).add(info.pos());
        }
        if (spawn == null) {
            MoonDark.LOGGER.error("В структуре зала {} нет маркера spawn, игрок появится в начале структуры", structure);
            spawn = origin.above();
        }

        HallLayout layout = new HallLayout(spawn, yaw, markers, style);
        for (BlockPos rune : layout.markers(HallMarkers.RUNE)) {
            style.buildRuneBase(level, rune);
        }
        layout.resetState(level, 0);
        return layout;
    }

    private static float parseYaw(String value) {
        if (value.isEmpty()) return 0;
        try {
            return Float.parseFloat(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
