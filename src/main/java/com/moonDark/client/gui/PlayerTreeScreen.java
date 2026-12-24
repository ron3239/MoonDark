package com.moonDark.client.gui;

import com.mojang.math.Axis;
import com.moonDark.config.MoonDarkConfig;
import com.moonDark.network.ServerboundPlayerTreePacket;
import com.moonDark.player.MonarchStats;
import com.moonDark.player.tree.PlayerTree;
import com.moonDark.player.tree.PlayerTreeNode;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Развитие Монарха (правки 4): большое дерево вокруг «Ауры». Слева — игрок и его характеристики, справа —
 * полотно: тащить мышью — двигать, колесо — масштаб, «К ауре» — вернуться в центр. Один узел — одно
 * изучение; название, действие, цена и условия — во всплывающей подсказке.
 * <p>
 * Пока «Аура» спит, связи — простые серые линии. После пробуждения изученные связи светятся цветом
 * ветви, и по ним от центра бегут импульсы: видно, откуда растёт дерево. Изучение проверяет сервер.
 */
public class PlayerTreeScreen extends Screen {

    private static final int W = 300;
    private static final int H = 168;
    private static final double WIDTH_SHARE = 0.8;

    private static final float INFO_X = 6, INFO_W = 76;
    /** Полотно дерева в пикселях холста. */
    private static final float VIEW_X0 = 87, VIEW_Y0 = 17, VIEW_X1 = W - 3, VIEW_Y1 = H - 18;
    private static final float BTN_Y = H - 14, BTN_H = 10;

    private static final float TITLE_TEXT = 0.5F;
    private static final float BODY_TEXT = 0.4F;
    private static final float INFO_TEXT = 0.42F;

    /** Сторона узла в единицах дерева: прибавка, способность, центр. */
    private static final float NODE = 13, ABILITY = 18, CORE = 24;
    private static final float ZOOM_MIN = 0.25F, ZOOM_MAX = 2.2F, ZOOM_START = 0.8F;

    private static final int COLOR_LOCKED = 0xFF5C5762;
    private static final int COLOR_OPEN = UiTheme.FRAME;
    private static final int COLOR_LEARNED = 0xFFF0C860;

    private PixelLayout layout;
    private MonarchStats stats = new MonarchStats();
    private CompoundTag loaded;
    private int resetArmedUntil = -1;
    private int ticks;

    /** Точка дерева в середине полотна и масштаб; живут, пока открыто окно. */
    private float camX, camY, zoom = ZOOM_START;
    private boolean dragging;
    private double dragged;

    public PlayerTreeScreen() {
        super(Component.translatable("gui.moon_dark.tree.title"));
    }

    @Override
    protected void init() {
        super.init();
        layout = PixelLayout.fit(W, H, 8, WIDTH_SHARE);
        reload();
    }

    /** Копия данных Монарха перечитывается, только когда сервер прислал новые. */
    private void reload() {
        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        MonarchStats before = loaded == null ? null : stats;
        loaded = player.getPersistentData().getCompound("MonarchStats");
        stats = new MonarchStats();
        stats.load(loaded);
        if (before == null) return;
        // Вспышка — когда изучение подтвердил сервер, а не просто по щелчку
        for (PlayerTreeNode node : PlayerTreeNode.values()) {
            if (stats.hasNode(node) && !before.hasNode(node)) learnedAt.put(node, Util.getMillis());
        }
    }

    @Override
    public void tick() {
        super.tick();
        ticks++;
        Player player = Minecraft.getInstance().player;
        if (player != null && player.getPersistentData().getCompound("MonarchStats") != loaded) reload();
    }

    /** Поставить узел в середину полотна (кнопка «К ауре» и сценарии проверки). */
    public void focus(PlayerTreeNode node, float zoom) {
        this.camX = node.x();
        this.camY = node.y();
        this.zoom = Mth.clamp(zoom, ZOOM_MIN, ZOOM_MAX);
    }

    /** Показать дерево целиком. */
    public void overview() {
        float x0 = 0, x1 = 0, y0 = 0, y1 = 0;
        for (PlayerTreeNode node : PlayerTreeNode.values()) {
            x0 = Math.min(x0, node.x());
            x1 = Math.max(x1, node.x());
            y0 = Math.min(y0, node.y());
            y1 = Math.max(y1, node.y());
        }
        // Поля в пикселях холста — под сами узлы и названия ветвей
        float fit = Math.min((VIEW_X1 - VIEW_X0 - 44) / (x1 - x0), (VIEW_Y1 - VIEW_Y0 - 22) / (y1 - y0));
        focus(PlayerTreeNode.AURA, fit);
        camX = (x0 + x1) / 2;
        camY = (y0 + y1) / 2;
    }

    /** Центр узла в координатах интерфейса (для сценариев: навести мышь, нажать). */
    public double[] nodeCenter(PlayerTreeNode node) {
        return new double[]{layout.x(sx(node.x())), layout.y(sy(node.y()))};
    }

    public MonarchStats stats() {
        return stats;
    }

    // ===== Полотно: единицы дерева → пиксели холста =====

    private float sx(float x) {
        return (VIEW_X0 + VIEW_X1) / 2 + (x - camX) * zoom;
    }

    private float sy(float y) {
        return (VIEW_Y0 + VIEW_Y1) / 2 + (y - camY) * zoom;
    }

    private static float size(PlayerTreeNode node) {
        return node == PlayerTreeNode.AURA ? CORE : node.ability() ? ABILITY : NODE;
    }

    private boolean inView(double mouseX, double mouseY) {
        return layout.inside(mouseX, mouseY, VIEW_X0, VIEW_Y0, VIEW_X1, VIEW_Y1);
    }

    @Nullable
    private PlayerTreeNode nodeAt(double mouseX, double mouseY) {
        if (!inView(mouseX, mouseY)) return null;
        for (PlayerTreeNode node : PlayerTreeNode.values()) {
            if (!PlayerTree.visible(stats, node)) continue;
            float h = size(node) * zoom / 2, x = sx(node.x()), y = sy(node.y());
            if (layout.inside(mouseX, mouseY, x - h, y - h, x + h, y + h)) return node;
        }
        return null;
    }

    // ===== Отрисовка =====

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        layout.panel(graphics, 0, 0, W, H);
        layout.fill(graphics, 2, 2, W - 2, 15, UiTheme.TITLE_BAR);
        layout.fill(graphics, 2, 2, 4, 15, UiTheme.ACCENT);
        layout.fill(graphics, 2, 15, W - 2, 16, UiTheme.FRAME);
        layout.fill(graphics, 85, 16, 86, H - 2, UiTheme.FRAME);
        layout.text(graphics, font, "§l" + tr("title"), 7, 5F, TITLE_TEXT, 76, UiTheme.TITLE);
        layout.text(graphics, font, tr("controls"), VIEW_X0 + 2, 6, BODY_TEXT, W - 12 - VIEW_X0, UiTheme.DIM);

        renderInfo(graphics, player, mouseX, mouseY);

        PlayerTreeNode hovered = dragging && dragged > DRAG_THRESHOLD ? null : nodeAt(mouseX, mouseY);
        layout.fill(graphics, VIEW_X0 - 1, VIEW_Y0 - 1, VIEW_X1 + 1, VIEW_Y1 + 1, 0xFF0B0710);
        graphics.enableScissor(layout.ix(VIEW_X0), layout.iy(VIEW_Y0), layout.ix(VIEW_X1), layout.iy(VIEW_Y1));
        renderSky(graphics);
        boolean awake = stats.hasNode(PlayerTreeNode.AURA);
        for (PlayerTreeNode node : PlayerTreeNode.values()) {
            if (!PlayerTree.visible(stats, node)) continue;
            if (node.root()) link(graphics, PlayerTreeNode.AURA, node);
            for (PlayerTreeNode parent : node.parents()) link(graphics, parent, node);
        }
        if (!awake) emptyCore(graphics, sx(0), sy(0), CORE * zoom / 2);
        for (PlayerTreeNode node : PlayerTreeNode.values()) if (PlayerTree.visible(stats, node)) node(graphics, node, node == hovered);
        branchNames(graphics);
        graphics.disableScissor();

        String reset = resetArmedUntil > ticks ? tr("reset_confirm") : tr("reset");
        layout.button(graphics, font, reset, 89, BTN_Y, 139, BTN_Y + BTN_H, mouseX, mouseY, stats.getTreeSpent() > 0, UiTheme.BAD);
        layout.button(graphics, font, tr("center"), 143, BTN_Y, 193, BTN_Y + BTN_H, mouseX, mouseY, true, UiTheme.TITLE);
        layout.button(graphics, font, tr("overview"), 197, BTN_Y, 243, BTN_Y + BTN_H, mouseX, mouseY, true, UiTheme.TITLE);
        layout.button(graphics, font, tr("close"), W - 6 - 46, BTN_Y, W - 6, BTN_Y + BTN_H, mouseX, mouseY, true, 0xFFFFFFFF);

        if (hovered != null) graphics.renderTooltip(font, tooltip(hovered), mouseX, mouseY);
    }

    /** Звёзды на полотне: сдвигаются медленнее дерева — видно, что оно «над» пустотой. */
    private void renderSky(GuiGraphics graphics) {
        long seed = 91;
        float w = VIEW_X1 - VIEW_X0, h = VIEW_Y1 - VIEW_Y0;
        for (int i = 0; i < 70; i++) {
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            float depth = 0.15F + 0.25F * ((seed >>> 20 & 0xFF) / 255F);
            float x = VIEW_X0 + Mth.positiveModulo((seed >>> 30 & 0x3FF) - camX * depth * zoom, w);
            float y = VIEW_Y0 + Mth.positiveModulo((seed >>> 42 & 0x3FF) - camY * depth * zoom, h);
            int a = 0x30 + (int) (0x50 * depth / 0.4F);
            layout.fill(graphics, x, y, x + 0.6F, y + 0.6F, a << 24 | (i % 3 == 0 ? 0xB48CFF : 0x8C86A0));
        }
    }

    /** Наклонный отрезок толщиной {@code width} единиц дерева со сдвигом начала и конца по длине. */
    private void line(GuiGraphics graphics, PlayerTreeNode from, PlayerTreeNode to, float start, float end, float width, int color) {
        float x0 = layout.x(sx(from.x())), y0 = layout.y(sy(from.y()));
        float unit = zoom * layout.scale(); // единица дерева в единицах интерфейса
        graphics.pose().pushPose();
        graphics.pose().translate(x0, y0, 0);
        graphics.pose().mulPose(Axis.ZP.rotation((float) Math.atan2(to.y() - from.y(), to.x() - from.x())));
        // Прямоугольник рисуется целыми единицами: мелкий шаг — через масштаб
        graphics.pose().scale(unit / 16F, unit / 16F, 1);
        graphics.fill(Math.round(start * 16), Math.round(-width * 8), Math.round(end * 16), Math.max(Math.round(width * 8), Math.round(-width * 8) + 1), color);
        graphics.pose().popPose();
    }

    private static int alpha(int color, float alpha) {
        return (int) (Mth.clamp(alpha, 0, 1) * 255) << 24 | color & 0xFFFFFF;
    }

    /** Импульс проходит столько единиц дерева в секунду; между импульсами — PERIOD единиц. */
    private static final float PULSE_SPEED = 46, PULSE_PERIOD = 92, PULSE_LENGTH = 12;

    /** Связь; начало ветви соединено с центром ({@code parent} — «Аура»), даже пока центр пуст. */
    private void link(GuiGraphics graphics, PlayerTreeNode parent, PlayerTreeNode node) {
        float length = Mth.sqrt(Mth.square(node.x() - parent.x()) + Mth.square(node.y() - parent.y()));
        float start = size(parent) / 2, end = length - size(node) / 2;
        boolean parentLearned = parent == PlayerTreeNode.AURA || stats.hasNode(parent), learned = parentLearned && stats.hasNode(node);
        int branch = node.branch().color();
        if (learned) {
            line(graphics, parent, node, start, end, 6.5F, alpha(branch, 0.10F));
            line(graphics, parent, node, start, end, 4.2F, alpha(branch, 0.20F));
            line(graphics, parent, node, start, end, 2.0F, branch);
            line(graphics, parent, node, start, end, 0.7F, 0xFFFFF4FF);
        } else if (parentLearned) {
            line(graphics, parent, node, start, end, 3.2F, alpha(branch, 0.16F));
            line(graphics, parent, node, start, end, 1.3F, alpha(branch, 0.65F));
        } else {
            // Путь ещё закрыт: пунктир
            for (float d = start; d < end; d += 4) line(graphics, parent, node, d, Math.min(end, d + 2), 1.1F, 0xFF3C3546);
            return;
        }
        // Импульсы от центра: расстояние считается от центра, поэтому волна идёт по дереву единым фронтом
        float from = distance(parent);
        float phase = (Util.getMillis() % 1_000_000L) / 1000F * PULSE_SPEED % PULSE_PERIOD;
        for (float at = phase - PULSE_PERIOD - from % PULSE_PERIOD; at < length; at += PULSE_PERIOD) {
            float a = Math.max(start, at), b = Math.min(end, at + PULSE_LENGTH);
            if (b <= a) continue;
            line(graphics, parent, node, a, b, learned ? 4.6F : 2.4F, alpha(branch, learned ? 0.45F : 0.35F));
            line(graphics, parent, node, Math.max(a, b - PULSE_LENGTH / 2), b, learned ? 2.4F : 1.2F, alpha(0xFFFFFF, learned ? 0.95F : 0.55F));
        }
    }

    /** Когда узел изучен при открытом окне: вспышка и, у последнего в цепочке, свет по рамке. */
    private final Map<PlayerTreeNode, Long> learnedAt = new HashMap<>();
    private static final int FLASH_MS = 160, RUN_MS = 800;

    /** Последний узел своей цепочки: дальше такой прибавки нет. */
    private static boolean lastInChain(PlayerTreeNode node) {
        if (node.number() <= 0) return node.ability();
        String id = node.id();
        return PlayerTreeNode.byId(id.substring(0, id.lastIndexOf('_') + 1) + (node.number() + 1)) == null;
    }

    /** Идёт ли анимация изучения (для сценариев). */
    public boolean celebrating() {
        return learnedAt.values().stream().anyMatch(at -> Util.getMillis() - at < RUN_MS);
    }

    private void celebrate(GuiGraphics graphics, PlayerTreeNode node, float x, float y, float h, float px) {
        Long at = learnedAt.get(node);
        if (at == null) return;
        long passed = Util.getMillis() - at;
        if (passed >= RUN_MS) {
            learnedAt.remove(node);
            return;
        }
        if (passed < FLASH_MS) {
            layout.fill(graphics, x - h, y - h, x + h, y + h, alpha(0xFFFFFF, 1 - passed / (float) FLASH_MS * 0.6F));
        }
        if (!lastInChain(node)) return;
        // Огонёк с хвостом один раз обходит рамку по часовой стрелке от верхнего левого угла
        float head = passed / (float) RUN_MS * 4, r = 1.3F * px;
        for (int i = 0; i < 14; i++) {
            float s = head - i * 0.07F;
            if (s < 0) break;
            float along = (s % 1) * 2 - 1, cx, cy;
            switch ((int) s % 4) {
                case 0 -> { cx = along; cy = -1; }
                case 1 -> { cx = 1; cy = along; }
                case 2 -> { cx = -along; cy = 1; }
                default -> { cx = -1; cy = -along; }
            }
            float q = r * (1 - i / 18F);
            layout.fill(graphics, x + cx * h - q, y + cy * h - q, x + cx * h + q, y + cy * h + q, alpha(0xFFFFE9, 1 - i / 14F));
        }
    }

    private static final Map<PlayerTreeNode, Float> DISTANCE = new HashMap<>();

    /** Длина пути по связям от центра до узла. */
    private static float distance(PlayerTreeNode node) {
        Float known = DISTANCE.get(node);
        if (known != null) return known;
        float best = node.root() ? Mth.sqrt(Mth.square(node.x()) + Mth.square(node.y())) : node.parents().isEmpty() ? 0 : Float.MAX_VALUE;
        for (PlayerTreeNode p : node.parents()) {
            best = Math.min(best, distance(p) + Mth.sqrt(Mth.square(node.x() - p.x()) + Mth.square(node.y() - p.y())));
        }
        DISTANCE.put(node, best);
        return best;
    }

    private void node(GuiGraphics graphics, PlayerTreeNode node, boolean hover) {
        float x = sx(node.x()), y = sy(node.y()), h = size(node) * zoom / 2;
        if (x + h < VIEW_X0 - 20 || x - h > VIEW_X1 + 20 || y + h < VIEW_Y0 - 20 || y - h > VIEW_Y1 + 20) return;
        PlayerTree.State state = PlayerTree.state(stats, node);
        boolean learned = state == PlayerTree.State.LEARNED;
        int branch = node.branch().color();
        float pulse = 0.5F + 0.5F * Mth.sin((Util.getMillis() % 100_000L) / 1000F * Mth.TWO_PI / 1.5F);
        if (node == PlayerTreeNode.AURA) {
            core(graphics, x, y, h, pulse);
            return;
        }
        float px = Math.max(zoom, 0.5F); // толщина рамки
        if (learned) {
            for (int i = 3; i >= 1; i--) layout.fill(graphics, x - h - i * px, y - h - i * px, x + h + i * px, y + h + i * px, alpha(branch, 0.10F));
        } else if (state == PlayerTree.State.AVAILABLE) {
            // Доступен сейчас: рамка цвета ветви пульсирует (период 1,5 с)
            float o = h + (1.2F + 0.8F * pulse) * px;
            layout.fill(graphics, x - o - px, y - o - px, x + o + px, y + o + px, alpha(branch, 0.12F + 0.14F * pulse));
            frame(graphics, x, y, o, 0.9F * px, alpha(branch, 0.35F + 0.65F * pulse));
        }
        int border = switch (state) {
            case LEARNED -> branch;
            case AVAILABLE -> hover ? 0xFFFFFFFF : alpha(branch, 1);
            case NO_POINTS -> COLOR_OPEN;
            case LEVEL, LOCKED -> COLOR_LOCKED;
        };
        layout.fill(graphics, x - h, y - h, x + h, y + h, 0xFF0A060E);
        layout.fill(graphics, x - h + 0.5F * px, y - h + 0.5F * px, x + h - 0.5F * px, y + h - 0.5F * px, border);
        int inside = learned ? mix(0xFF1A1022, branch, 0.28F) : state == PlayerTree.State.LOCKED ? 0xFF141018 : 0xFF241A2E;
        layout.fill(graphics, x - h + 1.5F * px, y - h + 1.5F * px, x + h - 1.5F * px, y + h - 1.5F * px, inside);
        if (node.ability()) {
            // Способность: вторая рамка и уголки
            float o = h - 2.4F * px;
            int inner = learned ? COLOR_LEARNED : state == PlayerTree.State.LOCKED ? 0xFF3A3440 : border;
            frame(graphics, x, y, o, 0.6F * px, inner);
            for (int cx = -1; cx <= 1; cx += 2) for (int cy = -1; cy <= 1; cy += 2) {
                float qx = x + cx * h, qy = y + cy * h, q = 1.6F * px;
                layout.fill(graphics, qx - q, qy - q, qx + q, qy + q, 0xFF0A060E);
                layout.fill(graphics, qx - q + 0.5F * px, qy - q + 0.5F * px, qx + q - 0.5F * px, qy + q - 0.5F * px, learned ? COLOR_LEARNED : border);
            }
        }
        float icon = h * 2 - (node.ability() ? 7 : 4.5F) * px;
        layout.item(graphics, icon(node), x - icon / 2, y - icon / 2, icon);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 250); // поверх иконки предмета
        if (!learned && state != PlayerTree.State.AVAILABLE) {
            layout.fill(graphics, x - h + 1.5F * px, y - h + 1.5F * px, x + h - 1.5F * px, y + h - 1.5F * px,
                    state == PlayerTree.State.LOCKED ? 0xB0101010 : 0x60101010);
        }
        // Под узлом — номер в цепочке, у дорогих — цена
        if (zoom >= 0.6F) {
            String label = node.number() > 0 ? node.roman() : "";
            if (node.cost() > 1 && !learned) label = "§b◆" + node.cost();
            if (!label.isEmpty()) {
                float size = 0.33F * Math.min(1.4F, zoom), half = layout.textWidth(font, label, size) / 2 + 1, top = y + h + 1.4F;
                // Подложка: линия связи не проходит сквозь цифры
                layout.fill(graphics, x - half, top - 0.8F, x + half, top + layout.textHeight(size) + 0.4F, 0xF00A060E);
                layout.centered(graphics, font, label, x, top, size, learned ? 0xFFFFE9B0 : state == PlayerTree.State.AVAILABLE ? 0xFFFFFFFF : 0xFFA49CAE);
            }
        }
        if ((state == PlayerTree.State.LOCKED || state == PlayerTree.State.LEVEL) && zoom >= 0.45F) lock(graphics, x + h - 1.2F * px, y + h - 1.2F * px, 0.85F * px);
        celebrate(graphics, node, x, y, h, px);
        graphics.pose().popPose();
    }

    /** Замок 5 × 5 точек; {@code x}, {@code y} — правый нижний угол. */
    private void lock(GuiGraphics graphics, float x, float y, float dot) {
        float x0 = x - 5 * dot, y0 = y - 5 * dot;
        layout.fill(graphics, x0 - 0.6F * dot, y0 - 0.6F * dot, x + 0.6F * dot, y + 0.6F * dot, 0xE00A060E);
        layout.fill(graphics, x0 + dot, y0, x - dot, y0 + dot, 0xFFC8C0D0);
        layout.fill(graphics, x0 + dot, y0 + dot, x0 + 2 * dot, y0 + 2 * dot, 0xFFC8C0D0);
        layout.fill(graphics, x - 2 * dot, y0 + dot, x - dot, y0 + 2 * dot, 0xFFC8C0D0);
        layout.fill(graphics, x0, y0 + 2 * dot, x, y, 0xFF9A92A6);
        layout.fill(graphics, x0 + 2 * dot, y0 + 3 * dot, x0 + 3 * dot, y0 + 4 * dot, 0xFF2A2430);
    }

    private void frame(GuiGraphics graphics, float x, float y, float half, float t, int color) {
        layout.fill(graphics, x - half, y - half, x + half, y - half + t, color);
        layout.fill(graphics, x - half, y + half - t, x + half, y + half, color);
        layout.fill(graphics, x - half, y - half, x - half + t, y + half, color);
        layout.fill(graphics, x + half - t, y - half, x + half, y + half, color);
    }

    /** Центр с пробуждённой «Аурой»: сияющее ядро с вращающимися гранями. */
    private void core(GuiGraphics graphics, float x, float y, float h, float pulse) {
        float time = (Util.getMillis() % 1_000_000L) / 1000F;
        int violet = PlayerTreeNode.Branch.CORE.color();
        for (int i = 4; i >= 1; i--) diamond(graphics, x, y, h * (1.05F + 0.22F * i + 0.05F * pulse), 0, alpha(0x8A3CFF, 0.10F));
        diamond(graphics, x, y, h * 1.32F, time * 0.5F, alpha(0xA060FF, 0.35F));
        diamond(graphics, x, y, h * 1.32F, -time * 0.35F + 0.7F, alpha(0xC9A6FF, 0.22F));
        diamond(graphics, x, y, h * 1.18F, 0, 0xFFF0E0FF);
        diamond(graphics, x, y, h * 1.06F, 0, 0xFF7A2CE8);
        diamond(graphics, x, y, h * 0.92F, 0, mix(0xFF2A0F52, violet, 0.12F + 0.12F * pulse));
        float icon = h * 1.0F;
        layout.item(graphics, icon(PlayerTreeNode.AURA), x - icon / 2, y - icon / 2, icon);
    }

    /** Пустой центр: оправа без узла, от неё расходятся ветви. Не нажимается и ничего не подсказывает. */
    private void emptyCore(GuiGraphics graphics, float x, float y, float h) {
        diamond(graphics, x, y, h * 1.18F, 0, 0xFF6A5A80);
        diamond(graphics, x, y, h * 1.06F, 0, 0xFF1C1426);
        diamond(graphics, x, y, h * 0.62F, 0, 0xFF3A2E4A);
        diamond(graphics, x, y, h * 0.54F, 0, 0xFF0B0710);
    }

    /** Квадрат, повёрнутый на 45° (+{@code turn} радиан); {@code r} — от центра до угла. */
    private void diamond(GuiGraphics graphics, float x, float y, float r, float turn, int color) {
        graphics.pose().pushPose();
        graphics.pose().translate(layout.x(x), layout.y(y), 0);
        graphics.pose().mulPose(Axis.ZP.rotation(Mth.PI / 4 + turn));
        float half = r * layout.scale() * 0.7071F;
        graphics.pose().scale(half / 64F, half / 64F, 1);
        graphics.fill(-64, -64, 64, 64, color);
        graphics.pose().popPose();
    }

    private static int mix(int a, int b, float t) {
        int r = (int) Mth.lerp(t, a >> 16 & 0xFF, b >> 16 & 0xFF), g = (int) Mth.lerp(t, a >> 8 & 0xFF, b >> 8 & 0xFF),
                bl = (int) Mth.lerp(t, a & 0xFF, b & 0xFF);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    /** Название ветви — за её последним узлом. */
    private void branchNames(GuiGraphics graphics) {
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 260);
        for (PlayerTreeNode node : List.of(PlayerTreeNode.SLASHES, PlayerTreeNode.SOUL_HARVEST, PlayerTreeNode.DISSOLVE, PlayerTreeNode.AMULET,
                PlayerTreeNode.CASTLING, PlayerTreeNode.DOMAIN)) {
            double a = node.branch().angle();
            String name = "§l" + Component.translatable("tree.moon_dark.branch." + node.branch().id()).getString();
            float size = Math.max(0.42F, 0.5F * Math.min(1.4F, zoom)), gap = ABILITY * zoom * 0.7F + 1.5F, text = layout.textHeight(size);
            float x = sx(node.x()) + (float) Math.cos(a) * (gap + layout.textWidth(font, name, size) / 2);
            float y = sy(node.y()) + (float) Math.sin(a) * (gap + text / 2);
            layout.centered(graphics, font, name, x, y - text / 2, size, node.branch().color());
        }
        graphics.pose().popPose();
    }

    private void renderInfo(GuiGraphics graphics, Player player, int mouseX, int mouseY) {
        // Главное — крупно: уровень и свободные очки
        int free = PlayerTree.freePoints(stats);
        headline(graphics, Integer.toString(stats.getLevel()), tr("level_short"), INFO_X, 0xFFC090FF);
        headline(graphics, Integer.toString(free), tr("points_short"), INFO_X + INFO_W / 2 + 1, free > 0 ? UiTheme.GOOD : UiTheme.DIM);

        float top = 32, bottom = 58;
        layout.fill(graphics, INFO_X - 1, top, INFO_X + INFO_W + 1, bottom, UiTheme.DEEP);
        // Игрок поворачивает голову и тело к курсору, как в инвентаре
        int scale = Math.max(1, Math.round(22 * layout.scale() / 1.8F));
        net.minecraft.client.gui.screens.inventory.InventoryScreen.renderEntityInInventoryFollowsMouse(graphics,
                layout.ix(INFO_X - 1), layout.iy(top), layout.ix(INFO_X + INFO_W + 1), layout.iy(bottom),
                scale, 0.0625F, mouseX, mouseY, player);

        // Шаг строк — по оставшемуся месту: на любом размере экрана список помещается целиком
        float line = Math.min(layout.textHeight(INFO_TEXT) + 1.4F, (H - 4 - 60) / 18.6F);
        float y = 60;
        y = group(graphics, "group_monarch", y, line);
        info(graphics, "§7" + tr("spent_line", "§f" + stats.getTreeSpent() + "§7", "§f" + PlayerTree.totalPoints(stats) + "§7"), y);
        y += line;
        info(graphics, "§7" + tr("learned_line", "§f" + stats.getTreeCount() + "§7", "§f" + visibleNodes() + "§7"), y);
        y += line;

        // Текущие значения атрибутов: подпись слева, значение справа (с прибавкой дерева в скобках)
        final PlayerTreeNode.Effect E = null;
        stat(graphics, "health", "§c" + fmt(player.getMaxHealth()), PlayerTreeNode.Effect.MAX_HEALTH, y);
        y += line;
        stat(graphics, "damage", "§6" + fmt(player.getAttributeValue(Attributes.ATTACK_DAMAGE)), PlayerTreeNode.Effect.MELEE_DAMAGE, y);
        y += line;
        stat(graphics, "attack_speed", "§e" + fmt(player.getAttributeValue(Attributes.ATTACK_SPEED)), PlayerTreeNode.Effect.ATTACK_SPEED, y);
        y += line;
        stat(graphics, "toughness", "§f" + fmt(player.getAttributeValue(Attributes.ARMOR)) + "/"
                + fmt(player.getAttributeValue(Attributes.ARMOR_TOUGHNESS)), PlayerTreeNode.Effect.TOUGHNESS, y);
        y += line;
        stat(graphics, "knockback", "§f" + Math.round(player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) * 100) + "%",
                PlayerTreeNode.Effect.KNOCKBACK, y);
        y += line;
        stat(graphics, "speed", "§b" + String.format("%.3f", player.getAttributeValue(Attributes.MOVEMENT_SPEED)), PlayerTreeNode.Effect.MOVE_SPEED, y);
        y += line;
        if (stats.hasNode(PlayerTreeNode.AURA)) {
            stat(graphics, "aura", "§d" + fmt(player.getMaxAbsorption()), PlayerTreeNode.Effect.AURA, y);
            y += line;
        }
        stat(graphics, "lifesteal", "§a" + effectText(PlayerTreeNode.Effect.LIFESTEAL, PlayerTree.sum(stats, PlayerTreeNode.Effect.LIFESTEAL)), E, y);
        y += line;
        stat(graphics, "xp", "§a" + effectText(PlayerTreeNode.Effect.XP, PlayerTree.sum(stats, PlayerTreeNode.Effect.XP)), E, y);
        y += line;
        stat(graphics, "execution", "§a" + effectText(PlayerTreeNode.Effect.EXECUTION, PlayerTree.sum(stats, PlayerTreeNode.Effect.EXECUTION)), E, y);
        y += line;
        stat(graphics, "hack", "§d" + String.format("%.1f%%", stats.getHackChance() * 100), PlayerTreeNode.Effect.HACK, y);
        y += line;
        y = group(graphics, "group_warriors", y + 0.6F * line - 1, line);
        stat(graphics, "army_cooldown", "§a" + effectText(PlayerTreeNode.Effect.COOLDOWN, PlayerTree.sum(stats, PlayerTreeNode.Effect.COOLDOWN)), E, y);
        y += line;
        stat(graphics, "warriors", "§c❤+" + Math.round(stats.getHealthBonus() * 100) + "% §6⚔+"
                + Math.round(stats.getDamageBonus() * 100) + "%", E, y);
        y += line;
        stat(graphics, "collection", "§f" + stats.getArmyLimit() + " §7+ §6" + stats.getBossLimit() + "♛", E, y);
    }

    private int visibleNodes() {
        int n = 0;
        for (PlayerTreeNode node : PlayerTreeNode.values()) if (node != PlayerTreeNode.AURA && PlayerTree.visible(stats, node)) n++;
        return n;
    }

    private static boolean auraShown() {
        return com.moonDark.config.MoonDarkClientConfig.get(com.moonDark.config.MoonDarkClientConfig.SHOW_AURA_LAYER);
    }

    /** Крупное число с подписью под ним — половина ширины панели. */
    private void headline(GuiGraphics graphics, String value, String caption, float x, int color) {
        float w = INFO_W / 2 - 1;
        layout.fill(graphics, x - 1, 17.5F, x + w, 31, UiTheme.DEEP);
        layout.centered(graphics, font, "§l" + value, x + w / 2, 18.5F, 0.85F, color);
        layout.centered(graphics, font, caption, x + w / 2, 30.4F - layout.textHeight(0.36F), 0.36F, UiTheme.DIM);
    }

    /** Заголовок группы характеристик с чертой до края; возвращает место следующей строки. */
    private float group(GuiGraphics graphics, String key, float y, float line) {
        String text = "§l" + tr(key);
        layout.text(graphics, font, text, INFO_X, y, INFO_TEXT, INFO_W, UiTheme.ACCENT);
        float x0 = INFO_X + layout.textWidth(font, text, INFO_TEXT) + 2, mid = y + layout.textHeight(INFO_TEXT) / 2;
        if (x0 < INFO_X + INFO_W) layout.fill(graphics, x0, mid - 0.3F, INFO_X + INFO_W, mid + 0.3F, UiTheme.FRAME_DARK);
        return y + line;
    }

    /** Строка характеристики: подпись слева, значение справа; обе части сжимаются, но не залезают друг на друга. */
    private void stat(GuiGraphics graphics, String key, String value, @Nullable PlayerTreeNode.Effect effect, float y) {
        if (effect != null) {
            double v = PlayerTree.sum(stats, effect);
            if (v > 0) value += " §d(" + effectText(effect, v) + ")";
        }
        String label = "§7" + tr("stat." + key);
        float valueW = Math.min(INFO_W * 0.62F, layout.textWidth(font, value, INFO_TEXT));
        layout.text(graphics, font, label, INFO_X, y, INFO_TEXT, INFO_W - valueW - 2, 0xFFFFFFFF);
        layout.text(graphics, font, value, INFO_X + INFO_W - valueW, y, INFO_TEXT, valueW, 0xFFFFFFFF);
    }

    private static String fmt(double value) {
        if (Math.abs(value - Math.rint(value)) < 1e-4) return String.valueOf(Math.round(value));
        boolean tenths = Math.abs(value * 10 - Math.rint(value * 10)) < 1e-3;
        return String.format(tenths ? "%.1f" : "%.2f", value);
    }

    private void info(GuiGraphics graphics, String text, float y) {
        layout.text(graphics, font, text, INFO_X, y, INFO_TEXT, INFO_W, 0xFFFFFFFF);
    }

    private static final Map<String, ItemStack> ICONS = new HashMap<>();

    private static ItemStack icon(PlayerTreeNode node) {
        return ICONS.computeIfAbsent(node.icon(), id -> new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id))));
    }

    /** Прибавка коротко: «+6%», «+0,25», «−24%». */
    static String effectText(PlayerTreeNode.Effect effect, double value) {
        if (effect == PlayerTreeNode.Effect.COOLDOWN) return "−" + Math.round(Math.min(value, 0.75) * 100) + "%";
        return "+" + (effect.percent() ? fmt(value * 100) + "%" : fmt(value));
    }

    static MutableComponent name(PlayerTreeNode node) {
        MutableComponent name = Component.translatable(node.translationKey());
        return node.number() > 0 ? name.append(" " + node.roman()) : name;
    }

    private List<FormattedCharSequence> tooltip(PlayerTreeNode node) {
        List<Component> lines = new ArrayList<>();
        PlayerTree.State state = PlayerTree.state(stats, node);
        boolean learned = state == PlayerTree.State.LEARNED;
        lines.add(name(node).withStyle(s -> s.withBold(node.ability()).withColor(learned ? COLOR_LEARNED & 0xFFFFFF : 0xE8D8FF)));
        lines.add(Component.translatable("tree.moon_dark.branch." + node.branch().id()).withStyle(s -> s.withColor(node.branch().color() & 0xFFFFFF)));
        UiTheme.gap(lines);
        if (node.ability()) {
            // «Амулет» работает и без ауры: пока её нет, описание её не упоминает
            String key = node == PlayerTreeNode.AMULET && !stats.hasNode(PlayerTreeNode.AURA) ? ".desc_plain" : ".desc";
            lines.add(Component.translatable(node.translationKey() + key, abilityArgs(node)).withStyle(ChatFormatting.GRAY));
        }
        node.effects().forEach((effect, value) ->
                lines.add(Component.translatable("tree.moon_dark.effect." + effect.id(), effectText(effect, value)).withStyle(ChatFormatting.GRAY)));
        UiTheme.gap(lines);
        if (learned) {
            // Вся прибавка дерева с этим узлом — видно, что дала цепочка
            node.effects().keySet().forEach(effect -> lines.add(Component.translatable("gui.moon_dark.tree.total",
                    effectText(effect, stats.treeSum(effect))).withStyle(ChatFormatting.GREEN)));
            lines.add(Component.translatable("gui.moon_dark.tree.learned").withStyle(ChatFormatting.GOLD));
            if (node == PlayerTreeNode.AURA) lines.add(Component.translatable("gui.moon_dark.tree.aura_look." + (auraShown() ? "on" : "off")).withStyle(ChatFormatting.YELLOW));
            return wrap(lines);
        }
        int free = PlayerTree.freePoints(stats);
        lines.add(Component.translatable("gui.moon_dark.tree.cost", node.cost(), free)
                .withStyle(free >= node.cost() ? ChatFormatting.AQUA : ChatFormatting.RED));
        if (node.level() > 1) {
            lines.add(Component.translatable("gui.moon_dark.tree.need_level", node.level(), stats.getLevel())
                    .withStyle(stats.getLevel() >= node.level() ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
        UiTheme.gap(lines);
        if (!node.parents().isEmpty()) {
            lines.add(Component.translatable("gui.moon_dark.tree.requires_all").withStyle(ChatFormatting.GRAY));
            for (PlayerTreeNode parent : node.parents()) {
                boolean done = stats.hasNode(parent);
                lines.add(Component.literal(done ? " ✔ " : " ✘ ").append(name(parent)).withStyle(done ? ChatFormatting.GREEN : ChatFormatting.RED));
            }
        }
        UiTheme.gap(lines);
        if (state == PlayerTree.State.AVAILABLE) lines.add(Component.translatable("gui.moon_dark.tree.click").withStyle(ChatFormatting.YELLOW));
        if (state == PlayerTree.State.NO_POINTS) lines.add(Component.translatable("gui.moon_dark.tree.no_points").withStyle(ChatFormatting.DARK_GRAY));
        return wrap(lines);
    }

    /** Числа в описании способности — из конфига, чтобы текст не расходился с игрой. */
    private static Object[] abilityArgs(PlayerTreeNode node) {
        if (node == PlayerTreeNode.AURA) return new Object[]{fmt(cfg(MoonDarkConfig.AURA_BASE)), fmt(cfg(MoonDarkConfig.AURA_REGEN_PER_SECOND))};
        if (node == PlayerTreeNode.SLASHES) return new Object[]{fmt(cfg(MoonDarkConfig.SLASH_DISTANCE)), fmt(cfg(MoonDarkConfig.SLASH_DAMAGE) * 100) + "%"};
        if (node == PlayerTreeNode.SOUL_HARVEST) return new Object[]{fmt(cfg(MoonDarkConfig.SOUL_HARVEST_AURA)), fmt(cfg(MoonDarkConfig.SOUL_HARVEST_COOLDOWN_CUT) / 20.0)};
        if (node == PlayerTreeNode.DISSOLVE) return new Object[]{fmt(cfg(MoonDarkConfig.DISSOLVE_TICKS) / 20.0)};
        if (node == PlayerTreeNode.AMULET) return new Object[]{fmt(cfg(MoonDarkConfig.AMULET_PAY_FRACTION) * 100) + "%"};
        return new Object[0];
    }

    private static <T> T cfg(ModConfigSpec.ConfigValue<T> value) {
        try {
            return value.get();
        } catch (IllegalStateException notLoaded) {
            return value.getDefault();
        }
    }

    /** Ширина подсказки — по экрану: на крупном масштабе интерфейса строки переносятся. */
    private List<FormattedCharSequence> wrap(List<Component> lines) {
        int wrap = Math.max(120, Math.min(220, width / 3));
        return UiTheme.wrap(font, lines, wrap);
    }

    // ===== Ввод =====

    /** Сдвиг мыши (единицы интерфейса), после которого нажатие — перетаскивание, а не выбор узла. */
    private static final double DRAG_THRESHOLD = 3;

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (inView(mouseX, mouseY) && button <= 2) {
            dragging = true;
            dragged = button == 0 ? 0 : DRAG_THRESHOLD + 1; // правой и средней — только двигать
            return true;
        }
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        if (layout.inside(mouseX, mouseY, 89, BTN_Y, 139, BTN_Y + BTN_H) && stats.getTreeSpent() > 0) {
            if (resetArmedUntil > ticks) {
                PacketDistributor.sendToServer(ServerboundPlayerTreePacket.reset());
                resetArmedUntil = -1;
            } else {
                resetArmedUntil = ticks + 60;
            }
            return true;
        }
        if (layout.inside(mouseX, mouseY, 143, BTN_Y, 193, BTN_Y + BTN_H)) {
            focus(PlayerTreeNode.AURA, ZOOM_START);
            return true;
        }
        if (layout.inside(mouseX, mouseY, 197, BTN_Y, 243, BTN_Y + BTN_H)) {
            overview();
            return true;
        }
        if (layout.inside(mouseX, mouseY, W - 6 - 46, BTN_Y, W - 6, BTN_Y + BTN_H)) {
            onClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (!dragging) return super.mouseDragged(mouseX, mouseY, button, dx, dy);
        dragged += Math.abs(dx) + Math.abs(dy);
        if (dragged > DRAG_THRESHOLD) {
            float unit = zoom * layout.scale();
            move((float) (camX - dx / unit), (float) (camY - dy / unit));
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging) {
            dragging = false;
            if (button == 0 && dragged <= DRAG_THRESHOLD) {
                PlayerTreeNode node = nodeAt(mouseX, mouseY);
                if (node == PlayerTreeNode.AURA) com.moonDark.client.ClientHooks.toggleAuraLook();
                else if (node != null && PlayerTree.state(stats, node) == PlayerTree.State.AVAILABLE) learn(node);
            }
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    /** Масштаб колесом: точка под курсором остаётся на месте. */
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!inView(mouseX, mouseY) || scrollY == 0) return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        float vx = layout.canvasX(mouseX) - (VIEW_X0 + VIEW_X1) / 2, vy = layout.canvasY(mouseY) - (VIEW_Y0 + VIEW_Y1) / 2;
        float before = zoom;
        zoom = Mth.clamp(zoom * (float) Math.pow(1.15, scrollY), ZOOM_MIN, ZOOM_MAX);
        move(camX + vx / before - vx / zoom, camY + vy / before - vy / zoom);
        return true;
    }

    /** Полотно не уезжает дальше дерева. */
    private void move(float x, float y) {
        camX = Mth.clamp(x, -260, 260);
        camY = Mth.clamp(y, -200, 250);
    }

    /** Изучить узел (сервер проверит условия). Также для сценариев проверки. */
    public void learn(PlayerTreeNode node) {
        PacketDistributor.sendToServer(new ServerboundPlayerTreePacket(node.id()));
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                node.ability() ? net.minecraft.sounds.SoundEvents.BEACON_POWER_SELECT : net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, 1.1F));
    }

    private static String tr(String key, Object... args) {
        return Component.translatable("gui.moon_dark.tree." + key, args).getString();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
