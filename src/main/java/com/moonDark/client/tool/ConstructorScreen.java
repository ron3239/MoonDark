package com.moonDark.client.tool;

import com.moonDark.client.gui.UiTheme;
import com.moonDark.client.tool.ToolUi.Btn;
import com.moonDark.client.tool.ToolUi.IntBox;
import com.moonDark.network.ServerboundBlockEditPacket;
import com.moonDark.structure.StructureConstructorBlockEntity;
import com.moonDark.structure.StructureJobs;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;

/**
 * Окно Конструктора: режим, имя, угол и размер области, что сохранять, ход работы. Углы можно не
 * считать — встать в нужное место и нажать «по мне». Настройки уходят на сервер при любом действии и
 * при закрытии, рамка в мире сразу показывает результат.
 */
public class ConstructorScreen extends Screen {

    private static final int W = 252, H = 186;

    private final StructureConstructorBlockEntity be;
    private boolean load;
    private int rotation, mirror;
    private boolean entities, air, markers, box;
    private String name;
    private final int[] offset, size;
    private NameBox nameBox;
    private final IntBox[] offsetBoxes = new IntBox[3], sizeBoxes = new IntBox[3];
    private Btn run, undo;
    private int x, y;

    public ConstructorScreen(StructureConstructorBlockEntity be) {
        super(be.getBlockState().getBlock().getName());
        this.be = be;
        load = be.loadMode;
        rotation = be.rotation.ordinal();
        mirror = be.mirror.ordinal();
        entities = be.entities;
        air = be.air;
        markers = be.markers;
        box = be.showBox;
        name = be.name;
        offset = new int[]{be.offset.getX(), be.offset.getY(), be.offset.getZ()};
        size = new int[]{be.size.getX(), be.size.getY(), be.size.getZ()};
        NameBox.request(be.getBlockPos(), "structures");
    }

    @Override
    protected void init() {
        x = (width - W) / 2;
        y = (height - H) / 2;
        String[] axes = {"X", "Y", "Z"};
        addRenderableWidget(new Btn(x + 8, y + 18, 116, 15, tr("mode_save"), () -> !load, () -> mode(false)));
        addRenderableWidget(new Btn(x + 128, y + 18, 116, 15, tr("mode_load"), () -> load, () -> mode(true)));
        nameBox = addRenderableWidget(new NameBox(x + 8, y + 38, W - 16, name, tr("name"), () -> NameBox.names("structures"), n -> ""));
        nameBox.setResponder(s -> name = s);
        for (int i = 0; i < 3; i++) {
            int axis = i;
            offsetBoxes[i] = addRenderableWidget(new IntBox(x + 62 + i * 41, y + 60, 38, offset[i],
                    -StructureConstructorBlockEntity.MAX_OFFSET, StructureConstructorBlockEntity.MAX_OFFSET, Component.translatable("gui.moon_dark.constructor.offset_axis", axes[i])));
            offsetBoxes[i].setResponder(s -> offset[axis] = offsetBoxes[axis].value());
        }
        addRenderableWidget(new Btn(x + 187, y + 60, 57, 16, tr("here"), () -> false, this::cornerHere).tip("gui.moon_dark.constructor.here_tip"));
        if (load) {
            for (int i = 0; i < 4; i++) {
                int r = i;
                addRenderableWidget(new Btn(x + 62 + i * 31, y + 80, 29, 16, Component.literal(i * 90 + "°"), () -> rotation == r, () -> {
                    rotation = r;
                    push("");
                }));
            }
            addRenderableWidget(new Btn(x + 187, y + 80, 57, 16, tr("mirror" + mirror), () -> mirror != 0, () -> {
                mirror = (mirror + 1) % 3;
                push("");
                rebuildWidgets();
            }).tip("gui.moon_dark.constructor.mirror_tip"));
        } else {
            for (int i = 0; i < 3; i++) {
                int axis = i;
                sizeBoxes[i] = addRenderableWidget(new IntBox(x + 62 + i * 41, y + 80, 38, size[i], 1, StructureJobs.MAX_SIDE,
                        Component.translatable("gui.moon_dark.constructor.size_axis", axes[i], StructureJobs.MAX_SIDE)));
                sizeBoxes[i].setResponder(s -> size[axis] = sizeBoxes[axis].value());
            }
            addRenderableWidget(new Btn(x + 187, y + 80, 57, 16, tr("to_me"), () -> false, this::cornerToMe).tip("gui.moon_dark.constructor.to_me_tip"));
        }
        toggle(0, "entities", () -> entities, () -> entities = !entities);
        if (!load) {
            toggle(1, "air", () -> air, () -> air = !air);
            toggle(2, "markers", () -> markers, () -> markers = !markers);
        }
        toggle(3, "box", () -> box, () -> box = !box);
        run = addRenderableWidget(new Btn(x + 8, y + H - 24, 116, 17, tr(load ? "do_load" : "do_save"), () -> true, () -> push(load ? "load" : "save")));
        undo = addRenderableWidget(new Btn(x + 128, y + H - 24, 116, 17, tr("undo"), () -> false, () -> push("undo")).tip("gui.moon_dark.constructor.undo_tip"));
    }

    private static Component tr(String key) {
        return Component.translatable("gui.moon_dark.constructor." + key);
    }

    private void toggle(int i, String key, java.util.function.BooleanSupplier on, Runnable flip) {
        addRenderableWidget(new Btn(x + 8 + i * 60, y + 102, 56, 15, tr(key), on, () -> {
            flip.run();
            push("");
        }).tip("gui.moon_dark.constructor." + key + "_tip"));
    }

    private void mode(boolean load) {
        this.load = load;
        push("");
        rebuildWidgets();
    }

    /** Угол области — клетка, где стоит игрок. */
    private void cornerHere() {
        BlockPos d = minecraft.player.blockPosition().subtract(be.getBlockPos());
        offsetBoxes[0].set(d.getX());
        offsetBoxes[1].set(d.getY());
        offsetBoxes[2].set(d.getZ());
        push("");
    }

    /** Противоположный угол — клетка, где стоит игрок; меньший из двух становится началом. */
    private void cornerToMe() {
        BlockPos d = minecraft.player.blockPosition().subtract(be.getBlockPos());
        int[] to = {d.getX(), d.getY(), d.getZ()};
        for (int i = 0; i < 3; i++) {
            int a = Math.min(offset[i], to[i]), b = Math.max(offset[i], to[i]);
            offsetBoxes[i].set(a);
            sizeBoxes[i].set(b - a + 1);
        }
        push("");
    }

    private void push(String action) {
        be.name = name.trim();
        be.loadMode = load;
        be.offset = new BlockPos(offset[0], offset[1], offset[2]);
        be.size = new Vec3i(size[0], size[1], size[2]);
        be.rotation = Rotation.values()[rotation];
        be.mirror = Mirror.values()[mirror];
        be.entities = entities;
        be.air = air;
        be.markers = markers;
        be.showBox = box;
        CompoundTag tag = be.writeSettings(new CompoundTag());
        tag.putString("Action", action);
        ServerboundBlockEditPacket.send(be.getBlockPos(), tag);
    }

    @Override
    public void removed() {
        push("");
    }

    @Override
    public void tick() {
        if (be.isRemoved()) {
            // Блок пришёл заново вместе с чанком или сломан
            minecraft.setScreen(null);
            return;
        }
        boolean busy = be.percent() > 0;
        run.active = !busy && !name.isBlank() && (load || StructureConstructorBlockEntity.volume(new Vec3i(size[0], size[1], size[2])) <= StructureJobs.MAX_VOLUME);
        undo.active = !busy && be.canUndo;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        ToolUi.panel(g, x, y, W, H);
        UiTheme.title(g, font, title, x + 2, y + 2, W - 4, 0);
        g.drawString(font, tr("corner"), x + 8, y + 64, ToolUi.DIM, false);
        g.drawString(font, tr(load ? "turn" : "size"), x + 8, y + 84, ToolUi.DIM, false);
        // Итог: размер и объём
        Vec3i s = load ? be.fileSize : new Vec3i(size[0], size[1], size[2]);
        long volume = StructureConstructorBlockEntity.volume(s);
        Component info = load && volume == 0 ? tr("not_found")
                : Component.translatable("gui.moon_dark.constructor.info", s.getX(), s.getY(), s.getZ(), String.format("%,d", volume));
        boolean bad = load ? volume == 0 : volume > StructureJobs.MAX_VOLUME;
        g.drawString(font, volume > StructureJobs.MAX_VOLUME ? tr("too_big") : info, x + 8, y + 123, bad ? UiTheme.BAD : ToolUi.TEXT, false);
        // Ход работы
        g.fill(x + 8, y + 135, x + W - 8, y + 139, 0xFF140C1C);
        if (be.percent() > 0) g.fill(x + 8, y + 135, x + 8 + (W - 16) * be.percent() / 100, y + 139, 0xFFB080FF);
        int ly = y + 142;
        for (var line : font.split(be.statusText(), W - 16)) {
            if (ly > y + H - 34) break;
            g.drawString(font, line, x + 8, ly, 0xFFC9B8E0, false);
            ly += 9;
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        nameBox.renderList(g, mx, my);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        return nameBox.clickList(mx, my) || super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        return nameBox.scrollList(mx, my, dy) || super.mouseScrolled(mx, my, dx, dy);
    }

    @Override
    public boolean isPauseScreen() {
        return false; // на паузе сохранение не шло бы
    }
}
