package com.moonDark.client.domain;

import com.moonDark.client.gui.UiTheme;
import com.moonDark.client.domain.DomainScreen.Hit;
import com.moonDark.domain.Building;
import com.moonDark.domain.BuildingDefs;
import com.moonDark.domain.BuildingType;
import com.moonDark.domain.DomainManager;
import com.moonDark.domain.DomainResource;
import com.moonDark.domain.ForgeRecipes;
import com.moonDark.domain.Production;
import com.moonDark.domain.Transmutation;
import com.moonDark.item.ShadowGear;
import com.moonDark.network.ServerboundDomainActionPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Заказы Кузни и Трансмутатора (правки 4): сверху — что делается сейчас и почему стоит, в середине —
 * список, снизу — выбранный предмет, число штук, цена и время всего заказа. Число вводится цифрами,
 * кнопками или колесом; «∞» — работать, пока не остановят.
 */
final class OrderPanel {

    static final int W = 168;
    private static final int CELL = 23, COLS = 7, FOOTER = 66;

    private final DomainScreen screen;
    private String draft = "";
    private int draftBuilding = -1;
    private int count = 1;
    /** Число только что выбрано: первая цифра заменяет его, а не дописывается. */
    private boolean fresh = true;
    private int scroll;
    private int footerTop = Integer.MAX_VALUE;
    /** Для сценария: где на экране предметы и кнопка запуска. */
    final Map<String, int[]> cells = new HashMap<>();
    int[] startButton = {0, 0};

    OrderPanel(DomainScreen screen) {
        this.screen = screen;
    }

    private record Row(Component header, List<Item> items) {
    }

    private List<Row> rows(Building b) {
        List<Row> rows = new ArrayList<>();
        if (b.type == BuildingType.FORGE) {
            Map<ShadowGear.Grade, List<Item>> grades = new LinkedHashMap<>();
            for (ForgeRecipes.Recipe r : ForgeRecipes.all()) grades.computeIfAbsent(r.grade(), k -> new ArrayList<>()).add(r.item());
            grades.forEach((grade, items) -> {
                rows.add(new Row(Component.translatable("gui.moon_dark.domain.grade." + grade.id), null));
                rows.add(new Row(null, items));
            });
            return rows;
        }
        List<Item> targets = Transmutation.targets(true);
        for (int i = 0; i < targets.size(); i += COLS) rows.add(new Row(null, targets.subList(i, Math.min(targets.size(), i + COLS))));
        return rows;
    }

    void render(GuiGraphics g, DomainManager.Plot plot, Building b) {
        Font font = screen.font();
        if (draftBuilding != b.id) {
            draftBuilding = b.id;
            draft = "";
            scroll = 0;
        }
        cells.clear();
        int x = screen.width - W - 4, y = DomainScreen.BAR_H + 18, bottom = screen.height - 6;
        List<Row> rows = rows(b);

        // Состояние
        List<FormattedCharSequence> state = new ArrayList<>();
        boolean active = !b.transmuteTarget.isEmpty();
        Component problem = Production.problem(plot, b, DomainScreen.day(), true);
        if (!active) state.addAll(font.split(Component.translatable("gui.moon_dark.domain.order_none").withStyle(ChatFormatting.GRAY), W - 12));
        else if (problem != null) state.addAll(font.split(problem.copy().withStyle(ChatFormatting.RED), W - 12));
        int stateH = (active ? 26 : 0) + state.size() * 9 + (b.type == BuildingType.TRANSMUTER ? 10 : 0);
        int gridTop = y + 18 + stateH + 4;
        int footer = draft.isEmpty() ? 0 : FOOTER;
        int need = 0;
        for (Row r : rows) need += r.items == null ? 10 : CELL;
        int h = Math.min(gridTop - y + need + footer + 4, bottom - y);
        UiTheme.glass(g, x, y, W, h);
        UiTheme.title(g, font, b.type.displayName(), x + 1, y + 1, W - 2, 0);

        int sy = y + 18;
        if (active) {
            Item item = item(b.transmuteTarget);
            g.renderItem(new ItemStack(item), x + 5, sy);
            String name = font.plainSubstrByWidth(item.getDescription().getString(), W - 50);
            g.drawString(font, name, x + 25, sy, problem == null ? 0xFFA0FFA0 : UiTheme.TEXT);
            String left = b.orderLeft < 0 ? Component.translatable("gui.moon_dark.domain.order_endless").getString()
                    : Component.translatable("gui.moon_dark.domain.order_left", b.orderTotal - b.orderLeft, b.orderTotal).getString();
            g.drawString(font, left, x + 25, sy + 9, 0xFFB8A8D0);
            screen.textButton(g, x + W - 19, sy, x + W - 5, sy + 14, "✕", () -> DomainScreen.send(ServerboundDomainActionPacket.of("transmute")
                    .with("Id", b.id).with("Item", "")), List.of(Component.translatable("gui.moon_dark.domain.order_stop")));
            g.fill(x + 6, sy + 20, x + W - 6, sy + 23, UiTheme.DEEP);
            g.fill(x + 6, sy + 20, x + 6 + (int) ((W - 12) * Production.progress(b, true)), sy + 23, problem == null ? 0xFFB080FF : 0xFF804050);
            sy += 26;
        }
        for (FormattedCharSequence line : state) {
            g.drawString(font, line, x + 6, sy, 0xFFFFFFFF);
            sy += 9;
        }
        if (b.type == BuildingType.TRANSMUTER) {
            BuildingDefs.Level def = BuildingDefs.level(b.type, Math.max(1, b.level), true);
            long used = b.day == DomainScreen.day() ? b.dayUsed : 0;
            if (def != null) g.drawString(font, Component.translatable("gui.moon_dark.domain.daily", used, (long) def.stat("daily_limit")), x + 6, sy, UiTheme.DIM);
        }

        // Список
        int gridBottom = y + h - footer - 3;
        int maxScroll = 0;
        for (int i = rows.size() - 1, left = gridBottom - gridTop; i >= 0; i--) {
            left -= rows.get(i).items == null ? 10 : CELL;
            if (left < 0) {
                maxScroll = i + 1;
                break;
            }
        }
        scroll = Mth.clamp(scroll, 0, maxScroll);
        int cy = gridTop;
        for (int i = scroll; i < rows.size(); i++) {
            Row row = rows.get(i);
            int rh = row.items == null ? 10 : CELL;
            if (cy + rh > gridBottom + 1) break;
            if (row.items == null) {
                g.drawString(font, font.plainSubstrByWidth(row.header.getString(), W - 12), x + 6, cy + 1, 0xFF8A7A9A);
            } else {
                for (int c = 0; c < row.items.size(); c++) cell(g, font, plot, b, row.items.get(c), x + 4 + c * CELL, cy);
            }
            cy += rh;
        }
        if (maxScroll > 0) {
            int track = gridBottom - gridTop, bar = Math.max(8, track * (rows.size() - maxScroll) / rows.size());
            int by = gridTop + (track - bar) * scroll / maxScroll;
            g.fill(x + W - 3, by, x + W - 1, by + bar, UiTheme.FRAME);
        }

        footerTop = footer == 0 ? Integer.MAX_VALUE : y + h - footer;
        if (footer > 0) footer(g, font, plot, b, x, footerTop);
        screen.hits.add(new Hit(x, y, x + W, y + h, DomainScreen.NOTHING, List.of()));
    }

    private void cell(GuiGraphics g, Font font, DomainManager.Plot plot, Building b, Item item, int cx, int cy) {
        String id = BuiltInRegistries.ITEM.getKey(item).toString();
        int s = CELL - 2;
        ForgeRecipes.Recipe r = b.type == BuildingType.FORGE ? ForgeRecipes.byId(id) : null;
        boolean open = r == null || b.level >= r.level();
        boolean making = id.equals(b.transmuteTarget), chosen = id.equals(draft);
        g.fill(cx, cy, cx + s, cy + s, making ? 0xFF5A3A90 : UiTheme.DEEP);
        if (chosen) g.renderOutline(cx, cy, s, s, UiTheme.HOVER);
        ItemStack stack = new ItemStack(item);
        g.renderItem(stack, cx + 2, cy + 2);
        if (screen.hover(cx, cy, cx + s, cy + s)) screen.hoveredItem = stack;
        if (!open) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            // Закрытый рецепт: предмет виден серым, в углу — нужный уровень Кузни
            g.fill(cx, cy, cx + s, cy + s, 0xA82E2A34);
            String level = Integer.toString(r.level());
            g.fill(cx + s - 8, cy + s - 8, cx + s, cy + s, 0xE0100818);
            g.pose().translate(cx + s - 4, cy + s - 6.5F, 1);
            g.pose().scale(0.75F, 0.75F, 1);
            g.drawString(font, level, -font.width(level) / 2, 0, UiTheme.BAD, false);
            g.pose().popPose();
        }
        List<Component> tip = new ArrayList<>();
        tip.add(item.getDescription().copy().withStyle(ChatFormatting.LIGHT_PURPLE));
        tip.add(DomainScreen.costLine(plot, cost(b, id, 1)));
        tip.add(Component.translatable("gui.moon_dark.domain.time", DomainScreen.duration((int) Math.ceil(Production.secondsPerItem(b, id, true)))).withStyle(ChatFormatting.GRAY));
        tip.add(open ? Component.translatable("gui.moon_dark.domain.order_pick").withStyle(ChatFormatting.DARK_GRAY)
                : Component.translatable("gui.moon_dark.domain.forge_needs", r.level()).withStyle(ChatFormatting.RED));
        cells.put(id, new int[]{cx + s / 2, cy + s / 2});
        screen.hits.add(new Hit(cx, cy, cx + s, cy + s, open ? () -> {
            draft = id.equals(draft) ? "" : id;
            count = 1;
            fresh = true;
        } : DomainScreen.NOTHING, tip));
    }

    private void footer(GuiGraphics g, Font font, DomainManager.Plot plot, Building b, int x, int y) {
        g.fill(x + 1, y, x + W - 1, y + FOOTER - 1, 0xFF181024);
        g.fill(x + 1, y, x + W - 1, y + 1, UiTheme.FRAME_DARK);
        Item item = item(draft);
        g.renderItem(new ItemStack(item), x + 5, y + 4);
        g.drawString(font, font.plainSubstrByWidth(item.getDescription().getString(), W - 32), x + 25, y + 8, UiTheme.HOVER);

        // − число + ∞
        int by = y + 23, ph = 13;
        List<Component> stepTip = List.of(Component.translatable("gui.moon_dark.domain.order_step"));
        screen.textButton(g, x + 5, by, x + 19, by + ph, "−", () -> step(-1), stepTip);
        boolean endless = count < 0;
        g.fill(x + 21, by, x + 65, by + ph, 0xFF0A0610);
        g.renderOutline(x + 21, by, 44, ph, 0xFF9A7AC0);
        String value = endless ? "∞" : Integer.toString(count);
        g.drawCenteredString(font, value, x + 43, by + 3, fresh ? UiTheme.ACCENT : 0xFFFFFFFF);
        screen.hits.add(new Hit(x + 21, by, x + 65, by + ph, () -> fresh = true, List.of(Component.translatable("gui.moon_dark.domain.order_type"))));
        screen.textButton(g, x + 67, by, x + 81, by + ph, "+", () -> step(1), stepTip);
        screen.textButton(g, x + 84, by, x + 98, by + ph, "∞", () -> count = endless ? 1 : Production.ENDLESS,
                List.of(Component.translatable("gui.moon_dark.domain.order_endless_tip")));
        screen.textButton(g, x + 101, by, x + W - 5, by + ph, Component.translatable("gui.moon_dark.domain.order_start").getString(), () -> start(b),
                List.of(Component.translatable("gui.moon_dark.domain.order_start_tip")));
        startButton = new int[]{x + (101 + W - 5) / 2, by + ph / 2};

        // Цена и время всего заказа
        int n = Math.max(1, count), cx = x + 5;
        for (Map.Entry<DomainResource, Integer> e : cost(b, draft, n).entrySet()) {
            boolean enough = plot.storage.get(e.getKey()) >= e.getValue();
            String num = DomainScreen.compact(e.getValue());
            screen.renderItemScaled(g, e.getKey().icon(), cx, y + 39, 0.7F);
            g.drawString(font, num, cx + 12, y + 41, enough ? 0xFFA0FFA0 : UiTheme.BAD);
            int w = 14 + font.width(num) + 4;
            screen.hits.add(new Hit(cx, y + 38, cx + w, y + 51, DomainScreen.NOTHING, List.of(e.getKey().displayName(),
                    Component.translatable("gui.moon_dark.domain.order_have", plot.storage.get(e.getKey()), e.getValue()).withStyle(enough ? ChatFormatting.GREEN : ChatFormatting.RED))));
            cx += w;
        }
        String time = b.workers.isEmpty() ? Component.translatable("gui.moon_dark.domain.stop.workers").getString()
                : Component.translatable("gui.moon_dark.domain.time", DomainScreen.duration((int) Math.min(Integer.MAX_VALUE, Math.ceil(Production.secondsPerItem(b, draft, true) * n)))).getString();
        g.drawString(font, font.plainSubstrByWidth(time, W - 10), x + 5, y + 54, b.workers.isEmpty() ? UiTheme.BAD : UiTheme.DIM);
    }

    private static Map<DomainResource, Integer> cost(Building b, String id, int n) {
        Map<DomainResource, Integer> out = new LinkedHashMap<>();
        if (b.type == BuildingType.FORGE) {
            ForgeRecipes.Recipe r = ForgeRecipes.byId(id);
            if (r != null) r.cost().forEach((k, v) -> out.put(k, v * n));
        } else {
            out.put(DomainResource.DARK_MATTER, (int) Math.min(Integer.MAX_VALUE, (long) Transmutation.rate(id, true) * n));
        }
        return out;
    }

    private static Item item(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key == null ? net.minecraft.world.item.Items.AIR : BuiltInRegistries.ITEM.get(key);
    }

    private void start(Building b) {
        if (draft.isEmpty() || count == 0) return;
        DomainScreen.send(ServerboundDomainActionPacket.of("transmute").with("Id", b.id).with("Item", draft).with("Count", count));
        draft = "";
    }

    private void step(int dir) {
        if (count < 0) count = 1;
        count = Mth.clamp(count + dir * (Screen.hasShiftDown() ? 16 : 1), 1, Production.MAX_ORDER);
        fresh = true;
    }

    void scroll(int dir, double mx, double my) {
        if (my >= footerTop) step(dir);
        else scroll = Math.max(0, scroll - dir);
    }

    void typed(char c) {
        if (draft.isEmpty() || c < '0' || c > '9') return;
        long next = fresh || count < 0 ? c - '0' : count * 10L + (c - '0');
        count = (int) Math.min(Production.MAX_ORDER, next);
        fresh = false;
    }

    boolean key(int key) {
        if (draft.isEmpty()) return false;
        if (key == GLFW.GLFW_KEY_BACKSPACE) {
            count = count < 0 ? 0 : count / 10;
            fresh = false;
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            var plot = com.moonDark.domain.DomainClientState.plot();
            Building b = plot == null ? null : plot.buildings.get(draftBuilding);
            if (b != null) start(b);
            return true;
        }
        return false;
    }
}
