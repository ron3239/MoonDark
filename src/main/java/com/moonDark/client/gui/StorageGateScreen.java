package com.moonDark.client.gui;

import com.moonDark.block.StorageGateBlockEntity;
import com.moonDark.block.StorageGateStructure;
import com.moonDark.block.TransmitterStructure;
import com.moonDark.client.TransmitterGhost;
import com.moonDark.client.tool.ToolUi;
import com.moonDark.client.tool.ToolUi.Btn;
import com.moonDark.domain.DomainClientState;
import com.moonDark.domain.DomainManager;
import com.moonDark.domain.DomainResource;
import com.moonDark.domain.DomainTransfer;
import com.moonDark.network.ServerboundBlockEditPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Окно Врат Склада. Арка собрана — содержимое склада владений: щелчок забирает стопку, с Shift —
 * сколько поместится, правой кнопкой — одну штуку, средней — назначает выход для воронки под ядром. Не собрана — список недостающих блоков, схема
 * спереди и кнопка призрака в мире.
 */
public class StorageGateScreen extends Screen {

    private static final int W = 194, H = 198, COLS = 8, CELL = 22, ROWS = 5;

    private final BlockPos pos;
    private EditBox search;
    private String query = "";
    private int scroll, x, y;
    private Boolean wasFormed;

    public StorageGateScreen(BlockPos pos) {
        super(Component.translatable("block.moon_dark.storage_gate"));
        this.pos = pos;
    }

    private record Entry(Item item, long count) {
    }

    private StorageGateBlockEntity gate() {
        return minecraft.level != null && minecraft.level.getBlockEntity(pos) instanceof StorageGateBlockEntity be ? be : null;
    }

    @Override
    protected void init() {
        x = (width - W) / 2;
        y = (height - H) / 2;
        StorageGateBlockEntity be = gate();
        wasFormed = be != null && be.formed();
        if (wasFormed) {
            search = addRenderableWidget(new EditBox(font, x + 8, y + 19, W - 16, 15, Component.translatable("gui.moon_dark.storage_gate.search")));
            search.setHint(Component.translatable("gui.moon_dark.storage_gate.search").withStyle(ChatFormatting.DARK_GRAY));
            search.setValue(query);
            search.setResponder(s -> {
                query = s;
                scroll = 0;
            });
        } else {
            addRenderableWidget(new Btn(x + 8, y + H - 24, W - 16, 17, Component.translatable("gui.moon_dark.storage_gate.ghost"),
                    () -> TransmitterGhost.shownFor(pos), () -> TransmitterGhost.toggle(pos)));
        }
    }

    @Override
    public void tick() {
        StorageGateBlockEntity be = gate();
        if (be == null || minecraft.player.distanceToSqr(pos.getCenter()) > 100) {
            onClose();
            return;
        }
        if (be.formed() != wasFormed) rebuildWidgets();
    }

    private List<Entry> entries() {
        List<Entry> out = new ArrayList<>();
        DomainManager.Plot plot = DomainClientState.plot();
        if (plot == null) return out;
        for (DomainResource r : DomainResource.values()) {
            if (r.transferable() && plot.storage.get(r) > 0) out.add(new Entry(r.item(), plot.storage.get(r)));
        }
        plot.storage.goods().forEach((id, n) -> {
            if (n > 0) out.add(new Entry(BuiltInRegistries.ITEM.get(id), n));
        });
        String q = query.trim().toLowerCase(java.util.Locale.ROOT);
        if (!q.isEmpty()) {
            out.removeIf(e -> !e.item.getDescription().getString().toLowerCase(java.util.Locale.ROOT).contains(q)
                    && !BuiltInRegistries.ITEM.getKey(e.item).toString().contains(q));
        }
        return out;
    }

    private int cellAt(double mx, double my) {
        int cx = (int) Math.floor((mx - x - 9) / CELL), cy = (int) Math.floor((my - y - 40) / CELL);
        return cx < 0 || cx >= COLS || cy < 0 || cy >= ROWS ? -1 : cx + (cy + scroll) * COLS;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        ToolUi.panel(g, x, y, W, H);
        UiTheme.title(g, font, title, x + 2, y + 2, W - 4, 0);
        if (wasFormed) renderStorage(g, mx, my);
        else renderAssembly(g);
    }

    private void renderStorage(GuiGraphics g, int mx, int my) {
        List<Entry> list = entries();
        int rows = (list.size() + COLS - 1) / COLS;
        scroll = Math.max(0, Math.min(scroll, rows - ROWS));
        int hovered = cellAt(mx, my);
        for (int i = 0; i < COLS * ROWS; i++) {
            int cx = x + 9 + i % COLS * CELL, cy = y + 40 + i / COLS * CELL, n = i + scroll * COLS;
            g.fill(cx, cy, cx + CELL - 1, cy + CELL - 1, n == hovered && n < list.size() ? 0xFF5A3A90 : UiTheme.DEEP);
            if (n >= list.size()) continue;
            Entry e = list.get(n);
            g.renderItem(new ItemStack(e.item), cx + 2, cy + 1);
            String c = TransmitterScreen.compact(e.count);
            g.pose().pushPose();
            g.pose().translate(cx + CELL - 2, cy + CELL - 7, 200);
            g.pose().scale(0.65F, 0.65F, 1);
            g.drawString(font, c, -font.width(c), 0, 0xFFFFFFFF, true);
            g.pose().popPose();
        }
        if (rows > ROWS) {
            int h = ROWS * CELL - 1, bar = Math.max(8, h * ROWS / rows), by = y + 40 + (h - bar) * scroll / (rows - ROWS);
            g.fill(x + W - 7, y + 40, x + W - 5, y + 40 + h, UiTheme.DEEP);
            g.fill(x + W - 7, by, x + W - 5, by + bar, UiTheme.ACCENT);
        }
        DomainManager.Plot plot = DomainClientState.plot();
        if (plot == null) {
            g.drawCenteredString(font, Component.translatable("gui.moon_dark.transmitter.no_domain"), x + W / 2, y + 90, UiTheme.BAD);
        } else if (list.isEmpty()) {
            g.drawCenteredString(font, Component.translatable(query.isBlank() ? "gui.moon_dark.storage_gate.empty" : "gui.moon_dark.storage_gate.nothing"), x + W / 2, y + 90, ToolUi.DIM);
        }
        long fuel = plot == null ? 0 : plot.storage.get(DomainResource.DARK_MATTER);
        int fy = y + 154;
        g.renderItem(DomainResource.DARK_MATTER.icon(), x + 7, fy - 2);
        g.drawString(font, Component.translatable("gui.moon_dark.storage_gate.fuel", fuel, DomainTransfer.ITEMS_PER_FEE), x + 25, fy + 2, fuel > 0 ? ToolUi.TEXT : UiTheme.BAD, false);
        // Ячейка выхода: что ядро отдаёт воронке снизу
        Item out = gate() == null ? null : gate().exported();
        g.fill(x + W - 27, y + 152, x + W - 8, y + 171, out == null ? 0xFF3A2456 : 0xFFC9A6FF);
        g.fill(x + W - 26, y + 153, x + W - 9, y + 170, 0xFF1C1424);
        if (out != null) g.renderItem(new ItemStack(out), x + W - 26, y + 153);
        else g.drawCenteredString(font, "▼", x + W - 17, y + 158, ToolUi.DIM);
        int ty = y + 172;
        for (var line : font.split(Component.translatable("gui.moon_dark.storage_gate.hint"), W - 16)) {
            g.drawString(font, line, x + 8, ty, ToolUi.DIM, false);
            ty += 10;
        }
    }

    private void renderAssembly(GuiGraphics g) {
        StorageGateBlockEntity be = gate();
        if (be == null) return;
        var checks = StorageGateStructure.check(minecraft.level, pos, be.facing());
        Map<Block, int[]> need = new LinkedHashMap<>();
        for (var c : checks) {
            int[] n = need.computeIfAbsent(c.part().block(), k -> new int[2]);
            n[1]++;
            if (c.state() == TransmitterStructure.State.OK) n[0]++;
        }
        g.drawString(font, Component.translatable("gui.moon_dark.storage_gate.assembly"), x + 8, y + 20, ToolUi.DIM, false);
        // Схема спереди: каждая клетка — сам блок, готовое подсвечено зелёным, чужое — красным
        int gx = x + W - 8 - 5 * 18, gy = y + 34;
        for (int row = 0; row < 5; row++)
            for (int col = 0; col < 5; col++) g.fill(gx + col * 18, gy + row * 18, gx + col * 18 + 17, gy + row * 18 + 17, UiTheme.DEEP);
        for (var c : checks) {
            BlockPos o = c.part().offset();
            // Вид спереди: правая сторона ядра — слева от смотрящего
            cell(g, gx + (2 - o.getX()) * 18, gy + (4 - o.getY()) * 18, c.part().block(), switch (c.state()) {
                case OK -> 0xFF2E6A3A;
                case WRONG -> 0xFF8A2A2A;
                case MISSING -> 0xFF3A2456;
            });
        }
        cell(g, gx + 36, gy + 72, be.getBlockState().getBlock(), 0xFF2E6A3A);
        int ly = y + 36;
        for (var e : need.entrySet()) {
            boolean done = e.getValue()[0] >= e.getValue()[1];
            g.renderItem(new ItemStack(e.getKey()), x + 8, ly - 4);
            g.drawString(font, e.getValue()[0] + " / " + e.getValue()[1], x + 28, ly, done ? 0xFF70E080 : 0xFFFFC070, false);
            ly += 17;
        }
        int ty = y + 140;
        for (var line : font.split(Component.translatable("gui.moon_dark.storage_gate.about"), W - 16)) {
            if (ty > y + H - 34) break;
            g.drawString(font, line, x + 8, ty, ToolUi.DIM, false);
            ty += 9;
        }
    }

    private void cell(GuiGraphics g, int cx, int cy, Block block, int color) {
        g.fill(cx, cy, cx + 17, cy + 17, color);
        g.renderItem(new ItemStack(block), cx, cy);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        if (wasFormed) {
            if (overOutput(mx, my)) {
                Item out = gate() == null ? null : gate().exported();
                g.renderTooltip(font, font.split(out == null ? Component.translatable("gui.moon_dark.storage_gate.output_none")
                        : Component.translatable("gui.moon_dark.storage_gate.output", out.getDescription()), 170), mx, my);
                return;
            }
            List<Entry> list = entries();
            int i = cellAt(mx, my);
            if (i < 0 || i >= list.size()) return;
            Entry e = list.get(i);
            g.renderComponentTooltip(font, List.of(e.item.getDescription(), Component.translatable("gui.moon_dark.storage_gate.count", e.count).withStyle(ChatFormatting.GRAY)), mx, my);
        } else {
            int i = (int) Math.floor((my - y - 32) / 17);
            List<Block> blocks = StorageGateStructure.parts().stream().map(TransmitterStructure.Part::block).distinct().toList();
            if (mx >= x + 8 && mx < x + 60 && i >= 0 && i < blocks.size()) g.renderTooltip(font, blocks.get(i).getName(), mx, my);
        }
    }

    /** Предмет под указателем — для рецептов JEI. */
    public ItemStack hoveredItem(double mx, double my) {
        if (wasFormed == null || !wasFormed) return ItemStack.EMPTY;
        List<Entry> list = entries();
        int i = cellAt(mx, my);
        return i < 0 || i >= list.size() ? ItemStack.EMPTY : new ItemStack(list.get(i).item);
    }

    private boolean overOutput(double mx, double my) {
        return mx >= x + W - 27 && mx < x + W - 8 && my >= y + 152 && my < y + 171;
    }

    /** Назначить выход для воронки; пустая строка — закрыть. */
    private void export(String item) {
        CompoundTag tag = new CompoundTag();
        tag.putString("Export", item);
        ServerboundBlockEditPacket.send(pos, tag);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (wasFormed && overOutput(mx, my)) {
            export("");
            return true;
        }
        if (wasFormed && button == 2) {
            List<Entry> list = entries();
            int i = cellAt(mx, my);
            if (i >= 0 && i < list.size()) {
                boolean same = gate() != null && gate().exported() == list.get(i).item;
                export(same ? "" : BuiltInRegistries.ITEM.getKey(list.get(i).item).toString());
                return true;
            }
        }
        if (wasFormed) {
            List<Entry> list = entries();
            int i = cellAt(mx, my);
            if (i >= 0 && i < list.size() && button <= 1) {
                Item item = list.get(i).item;
                CompoundTag tag = new CompoundTag();
                tag.putString("Item", BuiltInRegistries.ITEM.getKey(item).toString());
                tag.putInt("Count", button == 1 ? 1 : hasShiftDown() ? 64 * 36 : item.getDefaultMaxStackSize());
                ServerboundBlockEditPacket.send(pos, tag);
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        scroll = Math.max(0, scroll - (int) Math.signum(dy));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (search == null || !search.isFocused()) {
            ItemStack hovered = hoveredItem(minecraft.mouseHandler.xpos() * width / minecraft.getWindow().getScreenWidth(),
                    minecraft.mouseHandler.ypos() * height / minecraft.getWindow().getScreenHeight());
            if (!hovered.isEmpty() && com.moonDark.compat.jei.JeiBridge.key(hovered, key, scan)) return true;
            if (minecraft.options.keyInventory.matches(key, scan)) {
                onClose();
                return true;
            }
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
