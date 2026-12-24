package com.moonDark.client.domain;

import com.moonDark.client.gui.UiTheme;
import com.mojang.blaze3d.platform.InputConstants;
import com.moonDark.MoonDark;
import com.moonDark.bind.KeyBindings;
import com.moonDark.domain.Blueprint;
import com.moonDark.domain.Building;
import com.moonDark.domain.BuildingBlueprints;
import com.moonDark.domain.BuildingDefs;
import com.moonDark.domain.BuildingType;
import com.moonDark.domain.DomainClientState;
import com.moonDark.domain.DomainLogic;
import com.moonDark.domain.DomainManager;
import com.moonDark.domain.DomainResource;
import com.moonDark.domain.Transmutation;
import com.moonDark.network.ServerboundDomainActionPacket;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import com.moonDark.stats.ShadowRecord;
import net.minecraft.ChatFormatting;
import com.moonDark.army.WarriorSkill;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Окно владений в режиме камеры (правки 7). Сверху — склад и выход; слева внизу — постройки;
 * над выбранным зданием — иконки действий (улучшить, рабочие, сведения, склад, трансмутация,
 * отменить/снести); снизу — карточка здания; справа — воины для раздачи по зданиям.
 * <p>
 * Раздача воинов: открыть «Рабочие» у здания и щёлкнуть воина в списке — он идёт туда работать;
 * или взять воина из списка и щёлкнуть по зданию на карте. Работающих нельзя призвать в бою.
 */
public class DomainScreen extends Screen {

    private enum Panel { NONE, WORKERS, STORAGE, TRANSMUTE, FORGE, RESEARCH }

    static final int BAR_H = 18;
    private static final int ICON = 22;
    private static final int ROSTER_W = 150;
    private static final int CARD_W = 262, CARD_H = 74;
    /** Высота карточки на последнем кадре — она переменная (строки эффекта, ряды рабочих). */
    private int cardH = CARD_H;
    private int cardRight, cardY;
    /** Панель построек внизу слева: кнопка 22 + зазор 3, отступ 6. */
    private static final int PALETTE_SIZE = 22, PALETTE_STEP = 25;
    /** На сколько поднять чат над нижним краем, чтобы не лез под панели. */
    static int chatLift;

    /** Фон панели: только не пропускает клик в мир. Клик сначала ищет кнопки, потом фон. */
    static final Runnable NOTHING = () -> {
    };

    private final OrderPanel orders = new OrderPanel(this);
    private final ResearchPanel research = new ResearchPanel(this);

    /** Модели воинов для мест рабочих. */
    private final com.moonDark.client.gui.WarriorPreview previews = new com.moonDark.client.gui.WarriorPreview();
    /** Подсказка управления: первые 30 секунд во владениях, дальше — по F1. */
    private static final long HINT_MS = 30_000;
    private static long hintUntil;

    /** Вход во владения: подсказка снова видна. */
    static void entered() {
        hintUntil = net.minecraft.Util.getMillis() + HINT_MS;
    }

    /** Прямоугольник с действием и подсказкой — пересобирается каждый кадр. */
    record Hit(int x0, int y0, int x1, int y1, Runnable action, List<Component> tip) {
        boolean inside(double x, double y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }
    }

    final List<Hit> hits = new ArrayList<>();
    /** Панели прошлого кадра: подписи зданий под ними не рисуются (панели полупрозрачные). */
    private final List<Hit> lastHits = new ArrayList<>();
    @Nullable
    private BuildingType placing;
    private int rotation;
    private int selectedId = -1;
    @Nullable
    private String carried;
    private Panel panel = Panel.NONE;
    private int rosterScroll;
    private int listScroll;
    private boolean rotatingDrag;
    double mouseGx, mouseGy;
    @Nullable
    private Component placeError;
    private int placeX, placeZ;

    public DomainScreen() {
        super(Component.translatable("gui.moon_dark.domain.title"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(@NotNull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Мир за окном виден целиком
    }

    /** Данные пришли: выбранное здание могло исчезнуть. */
    void onState() {
        DomainManager.Plot plot = DomainClientState.plot();
        if (plot == null || !plot.buildings.containsKey(selectedId)) {
            selectedId = -1;
            if (panel != Panel.STORAGE) panel = Panel.NONE;
        }
    }

    @Nullable
    private Building selected() {
        DomainManager.Plot plot = DomainClientState.plot();
        return plot == null ? null : plot.buildings.get(selectedId);
    }

    // ===== Камера: каждый кадр =====

    void frame(float dt) {
        Minecraft mc = Minecraft.getInstance();
        long window = mc.getWindow().getWindow();
        float speed = DomainRts.zoom * 0.9F * dt;
        double fx = 0, fz = 0;
        if (down(window, mc.options.keyUp.getKey()) || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_UP)) fz += 1;
        if (down(window, mc.options.keyDown.getKey()) || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_DOWN)) fz -= 1;
        if (down(window, mc.options.keyLeft.getKey()) || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT)) fx -= 1;
        if (down(window, mc.options.keyRight.getKey()) || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT)) fx += 1;
        // Край экрана
        double mx = mc.mouseHandler.xpos(), my = mc.mouseHandler.ypos();
        int ww = mc.getWindow().getScreenWidth(), wh = mc.getWindow().getScreenHeight();
        if (mc.isWindowActive() && ww > 0) {
            int edge = 3;
            if (mx <= edge) fx -= 1;
            if (mx >= ww - edge - 1) fx += 1;
            if (my <= edge) fz += 1;
            if (my >= wh - edge - 1) fz -= 1;
        }
        if (fx != 0 || fz != 0) {
            float y = DomainRts.yaw * Mth.DEG_TO_RAD;
            // Вперёд — по взгляду камеры на полу, вправо — перпендикулярно
            double ax = -Mth.sin(y), az = Mth.cos(y);
            double rx = -Mth.cos(y), rz = -Mth.sin(y);
            double len = Math.sqrt(fx * fx + fz * fz);
            DomainRts.focusX += (ax * fz + rx * fx) / len * speed;
            DomainRts.focusZ += (az * fz + rz * fx) / len * speed;
        }
        if (InputConstants.isKeyDown(window, GLFW.GLFW_KEY_Q)) DomainRts.yaw -= 90 * dt;
        if (InputConstants.isKeyDown(window, GLFW.GLFW_KEY_E)) DomainRts.yaw += 90 * dt;
    }

    private static boolean down(long window, InputConstants.Key key) {
        return key.getType() == InputConstants.Type.KEYSYM && key.getValue() != InputConstants.UNKNOWN.getValue()
                && InputConstants.isKeyDown(window, key.getValue());
    }

    // ===== Отрисовка =====

    @Override
    public void render(@NotNull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        lastHits.clear();
        lastHits.addAll(hits);
        hits.clear();
        hoveredItem = ItemStack.EMPTY;
        mouseGx = mouseX;
        mouseGy = mouseY;
        Minecraft mc = Minecraft.getInstance();
        DomainManager.Plot plot = DomainClientState.plot();
        if (plot == null || mc.player == null) return;
        updateWorldState(plot, mouseX, mouseY);
        List<Component> tip = null;

        renderLabels(g, plot);
        renderTopBar(g, plot);
        renderPalette(g, plot);
        Building sel = selected();
        // Чат (рисуется под окном) — выше панели построек и карточки здания
        chatLift = 16 + (sel != null ? cardH + 8 : 0);
        renderFeed(g, sel); // под значками действий: они важнее
        if (sel != null) {
            renderActionIcons(g, plot, sel);
            renderCard(g, plot, sel);
        }
        if (panel == Panel.WORKERS || carried != null) renderRoster(g, plot, sel);
        if (panel == Panel.STORAGE) renderStorage(g, plot);
        if ((panel == Panel.TRANSMUTE || panel == Panel.FORGE) && sel != null) orders.render(g, plot, sel);
        if (panel == Panel.RESEARCH && sel != null) research.render(g, plot, sel);
        renderHint(g);

        if (placing != null && placeError != null && !overUi(mouseX, mouseY)) {
            g.renderTooltip(font, List.of(placeError.copy().withStyle(ChatFormatting.RED)), java.util.Optional.empty(), mouseX, mouseY + 14);
        }
        if (carried != null) {
            ShadowRecord r = ArmyManager.getClientArmy(mc.player).getFromCollection(carried);
            if (r != null) g.drawString(font, "§d⚒ " + r.displayName().getString(), mouseX + 10, mouseY + 4, 0xFFFFFFFF);
        }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.inside(mouseX, mouseY) && !h.tip().isEmpty()) {
                tip = h.tip();
                break;
            }
        }
        float black = DomainAppear.blackout();
        if (black > 0) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);
            g.fill(0, 0, width, height, ((int) (black * 255) << 24));
            g.pose().popPose();
        }
        if (tip != null) {
            g.renderTooltip(font, UiTheme.wrap(font, tip, 220), mouseX, mouseY);
        }
    }

    /** Призрак, наведение, граница острова — для отрисовки в мире. */
    private void updateWorldState(DomainManager.Plot plot, int mouseX, int mouseY) {
        BlockPos c = DomainClientState.center();
        DomainWorldRender.GHOST.blueprint = null;
        DomainWorldRender.hovered = null;
        DomainWorldRender.selected = selected();
        DomainWorldRender.showBoundary = placing != null;
        if (overUi(mouseX, mouseY)) return;
        if (placing != null) {
            Vec3 hit = DomainRts.floorHit(mouseX, mouseY, 0);
            if (hit == null) return;
            placeX = Mth.floor(hit.x) - c.getX();
            placeZ = Mth.floor(hit.z) - c.getZ();
            placeError = DomainLogic.placeError(plot, placing, placeX, placeZ, rotation, true);
            Blueprint bp = BuildingBlueprints.get(placing, 1, rotation);
            DomainWorldRender.GHOST.blueprint = bp;
            DomainWorldRender.GHOST.origin = c.offset(placeX, 0, placeZ);
            DomainWorldRender.GHOST.valid = placeError == null;
            DomainWorldRender.GHOST.halfW = placing.width(rotation) / 2;
            DomainWorldRender.GHOST.halfD = placing.depth(rotation) / 2;
        } else {
            DomainWorldRender.hovered = buildingUnder(plot, mouseX, mouseY);
        }
    }

    @Nullable
    private Building buildingUnder(DomainManager.Plot plot, double mouseX, double mouseY) {
        Minecraft mc = Minecraft.getInstance();
        BlockPos c = DomainClientState.center();
        Vec3 from = DomainRts.cameraPos();
        Vec3 to = from.add(DomainRts.ray(mouseX, mouseY).scale(250));
        BlockHitResult hit = mc.level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
        if (hit.getType() == HitResult.Type.BLOCK) {
            BlockPos p = hit.getBlockPos();
            Building b = plot.buildingAt(p.getX() - c.getX(), p.getZ() - c.getZ());
            if (b != null) return b;
        }
        Vec3 floor = DomainRts.floorHit(mouseX, mouseY, 0);
        return floor == null ? null : plot.buildingAt(Mth.floor(floor.x) - c.getX(), Mth.floor(floor.z) - c.getZ());
    }

    /** Над каждым зданием — имя и уровень, у стройки — полоса работы. */
    private void renderLabels(GuiGraphics g, DomainManager.Plot plot) {
        BlockPos c = DomainClientState.center();
        for (Building b : plot.buildings.values()) {
            if (b.id == selectedId) continue;
            double[] p = DomainRts.project(Vec3.atBottomCenterOf(b.origin(c)).add(0, labelHeight(b), 0));
            if (p == null) continue;
            int x = (int) p[0], y = (int) p[1];
            String text = b.type.displayName().getString() + (b.level > 0 ? " · " + b.level : "");
            int w = font.width(text) + 6;
            if (underPanel(x - w / 2, y - 10, x + w / 2, y + 5)) continue;
            g.fill(x - w / 2, y - 10, x + w / 2, y, 0xA0100818);
            g.drawCenteredString(font, text, x, y - 9, b.level > 0 ? UiTheme.TEXT : 0xFFB0A0C0);
            if (b.constructing()) progressBar(g, x - w / 2, y + 1, w, b);
            if (b.workers.isEmpty() && b.level > 0 && b.type != BuildingType.CASTLE) {
                g.drawString(font, "§c!", x + w / 2 + 2, y - 9, 0xFFFFFFFF);
            }
        }
    }

    private static double labelHeight(Building b) {
        Blueprint bp = BuildingBlueprints.get(b.type, Math.max(1, Math.max(b.level, b.targetLevel)), b.rotation);
        int top = 2;
        for (BlockPos p : bp.blocks().keySet()) top = Math.max(top, p.getY());
        return top + 2.5;
    }

    private void progressBar(GuiGraphics g, int x, int y, int w, Building b) {
        BuildingDefs.Level def = BuildingDefs.level(b.type, b.targetLevel, true);
        double f = def == null ? 0 : Math.min(1, b.progress / Math.max(1, def.time()));
        g.fill(x, y, x + w, y + 4, 0xC0000000);
        g.fill(x + 1, y + 1, x + 1 + (int) ((w - 2) * f), y + 3, b.workers.isEmpty() ? 0xFFB05050 : 0xFF70E090);
    }

    private void renderTopBar(GuiGraphics g, DomainManager.Plot plot) {
        g.fill(0, 0, width, BAR_H, 0xC0100818);
        g.fill(0, BAR_H, width, BAR_H + 1, UiTheme.FRAME);
        String title = Component.translatable("gui.moon_dark.domain.bar", plot.castleLevel()).getString();
        g.drawString(font, "§l" + title, 6, 5, UiTheme.TEXT);
        int x = 12 + font.width("§l" + title);
        long cap = plot.capacity(true);
        for (DomainResource r : DomainResource.values()) {
            long n = plot.storage.get(r);
            if (n <= 0 && r != DomainResource.DARK_MATTER) continue;
            String text = compact(n);
            int w = 14 + font.width(text) + 6;
            if (x + w > width - 88) break; // дальше кнопка склада
            renderItemScaled(g, r.icon(), x, 1, 0.9F);
            g.drawString(font, text, x + 15, 5, n >= cap ? UiTheme.BAD : 0xFFFFFFFF);
            hits.add(new Hit(x, 0, x + w, BAR_H, () -> {
            }, List.of(r.displayName(), Component.translatable("gui.moon_dark.domain.capacity", n, cap).withStyle(ChatFormatting.GRAY))));
            x += w;
        }
        // Склад и выход
        int bx = width - 64;
        framedButton(g, bx - 22, 1, 16, icon("storage"), () -> panel = panel == Panel.STORAGE ? Panel.NONE : Panel.STORAGE,
                List.of(Component.translatable("gui.moon_dark.domain.storage")));
        String leave = Component.translatable("gui.moon_dark.domain.leave").getString();
        int lw = font.width(leave) + 10;
        textButton(g, width - lw - 4, 2, width - 4, 16, leave, this::leave,
                List.of(Component.translatable("gui.moon_dark.domain.leave_tip", KeyBindings.DOMAIN.getTranslatedKeyMessage())));
    }

    private void renderPalette(GuiGraphics g, DomainManager.Plot plot) {
        int size = PALETTE_SIZE;
        int x0 = 6, y0 = height - size - 6;
        g.drawString(font, Component.translatable("gui.moon_dark.domain.build"), x0, y0 - 11, UiTheme.TEXT);
        int x = x0;
        for (BuildingType type : BuildingType.values()) {
            if (type == BuildingType.CASTLE) continue;
            boolean locked = plot.castleLevel() < type.unlock();
            boolean limit = type.limit() > 0 && plot.count(type) >= type.limit();
            boolean active = placing == type;
            int bx = x;
            g.fill(bx, y0, bx + size, y0 + size, active ? 0xFF7A5AB0 : 0xD0181020);
            g.renderOutline(bx, y0, size, size, active ? UiTheme.HOVER : UiTheme.FRAME);
            buildingIcon(g, type, bx + 1, y0 + 1, size - 2);
            if (locked || limit) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 200);
                g.fill(bx + 1, y0 + 1, bx + size - 1, y0 + size - 1, 0xA0000000);
                g.blit(icon("lock"), bx + 11, y0 + 11, 0, 0, 10, 10, 10, 10);
                g.pose().popPose();
            }
            List<Component> tip = new ArrayList<>();
            tip.add(type.displayName().copy().withStyle(ChatFormatting.LIGHT_PURPLE));
            tip.add(type.description().copy().withStyle(ChatFormatting.GRAY));
            tip.add(Component.translatable("gui.moon_dark.domain.size", type.width(), type.depth()).withStyle(ChatFormatting.DARK_GRAY));
            UiTheme.gap(tip);
            BuildingDefs.Level def = BuildingDefs.level(type, 1, true);
            if (def != null) {
                tip.add(costLine(plot, def.cost()));
                tip.add(Component.translatable("gui.moon_dark.domain.time", duration(def.time())).withStyle(ChatFormatting.GRAY));
            }
            UiTheme.gap(tip);
            if (locked) tip.add(Component.translatable("message.moon_dark.domain.need_castle", type.unlock()).withStyle(ChatFormatting.RED));
            else if (limit) tip.add(Component.translatable("message.moon_dark.domain.limit").withStyle(ChatFormatting.RED));
            else tip.add(Component.translatable("gui.moon_dark.domain.place_tip").withStyle(ChatFormatting.DARK_GRAY));
            hits.add(new Hit(bx, y0, bx + size, y0 + size, () -> {
                if (locked || limit) return;
                placing = placing == type ? null : type;
                selectedId = -1;
                panel = panel == Panel.STORAGE ? Panel.STORAGE : Panel.NONE;
            }, tip));
            x += PALETTE_STEP;
        }
    }

    /** Иконки действий над выбранным зданием. */
    private void renderActionIcons(GuiGraphics g, DomainManager.Plot plot, Building b) {
        BlockPos c = DomainClientState.center();
        double[] p = DomainRts.project(Vec3.atBottomCenterOf(b.origin(c)).add(0, labelHeight(b), 0));
        if (p == null) return;
        List<Object[]> icons = new ArrayList<>();
        Minecraft mc = Minecraft.getInstance();
        if (!b.constructing() && b.level < BuildingType.MAX_LEVEL) {
            Component err = DomainLogic.upgradeError(mc.player, plot, b, true);
            List<Component> tip = new ArrayList<>();
            tip.add(Component.translatable("gui.moon_dark.domain.upgrade", b.level + 1).withStyle(ChatFormatting.GREEN));
            BuildingDefs.Level next = BuildingDefs.level(b.type, b.level + 1, true);
            if (next != null) {
                tip.add(costLine(plot, next.cost()));
                tip.add(Component.translatable("gui.moon_dark.domain.time", duration(next.time())).withStyle(ChatFormatting.GRAY));
                UiTheme.gap(tip);
                tip.addAll(compareLines(b.level > 0 ? BuildingDefs.level(b.type, b.level, true) : null, next));
            }
            if (err != null) UiTheme.gap(tip);
            if (err != null) tip.add(err.copy().withStyle(ChatFormatting.RED));
            icons.add(new Object[]{"upgrade", (Runnable) () -> send(ServerboundDomainActionPacket.of("upgrade").with("Id", b.id)), tip, err == null});
        }
        icons.add(new Object[]{"workers", (Runnable) () -> panel = panel == Panel.WORKERS ? Panel.NONE : Panel.WORKERS,
                List.of(Component.translatable("gui.moon_dark.domain.workers", b.workers.size(), DomainLogic.workerSlots(b, true))), true});
        if (b.type == BuildingType.CASTLE) {
            icons.add(new Object[]{"storage", (Runnable) () -> panel = panel == Panel.STORAGE ? Panel.NONE : Panel.STORAGE,
                    List.of(Component.translatable("gui.moon_dark.domain.storage")), true});
        }
        if (b.type == BuildingType.TRANSMUTER && b.level > 0) {
            icons.add(new Object[]{"transmute", (Runnable) () -> panel = panel == Panel.TRANSMUTE ? Panel.NONE : Panel.TRANSMUTE,
                    List.of(Component.translatable("gui.moon_dark.domain.transmute")), true});
        }
        if (b.type == BuildingType.SCRIPTORIUM && b.level > 0) {
            icons.add(new Object[]{"research", (Runnable) () -> panel = panel == Panel.RESEARCH ? Panel.NONE : Panel.RESEARCH,
                    List.of(Component.translatable("research.moon_dark.title")), true});
        }
        if (b.type == BuildingType.FORGE && b.level > 0) {
            icons.add(new Object[]{"forge", (Runnable) () -> panel = panel == Panel.FORGE ? Panel.NONE : Panel.FORGE,
                    List.of(Component.translatable("gui.moon_dark.domain.forge")), true});
        }
        if (b.constructing()) {
            icons.add(new Object[]{"cancel", (Runnable) () -> send(ServerboundDomainActionPacket.of("cancel").with("Id", b.id)),
                    List.of(Component.translatable("gui.moon_dark.domain.cancel").withStyle(ChatFormatting.YELLOW)), true});
        } else if (b.type != BuildingType.CASTLE) {
            icons.add(new Object[]{"demolish", (Runnable) this::armDemolish,
                    List.of(Component.translatable(demolishArmed ? "gui.moon_dark.domain.demolish_confirm" : "gui.moon_dark.domain.demolish")
                            .withStyle(ChatFormatting.RED)), true});
        }
        int total = icons.size() * (ICON + 3) - 3;
        int x = (int) p[0] - total / 2, y = (int) p[1] - ICON - 6;
        String title = b.type.displayName().getString() + " · " + (b.level > 0 ? b.level : "—");
        g.drawCenteredString(font, "§l" + title, (int) p[0], y - 11, UiTheme.HOVER);
        for (Object[] ic : icons) {
            boolean enabled = (Boolean) ic[3];
            @SuppressWarnings("unchecked") List<Component> tip = (List<Component>) ic[2];
            framedButton(g, x, y, ICON, icon((String) ic[0]), enabled ? (Runnable) ic[1] : () -> {
            }, tip);
            if (!enabled) g.fill(x + 1, y + 1, x + ICON - 1, y + ICON - 1, 0x90000000);
            x += ICON + 3;
        }
    }

    private boolean demolishArmed;
    private long demolishArmedAt;

    private void armDemolish() {
        long now = System.currentTimeMillis();
        if (demolishArmed && now - demolishArmedAt < 3000) {
            send(ServerboundDomainActionPacket.of("demolish").with("Id", selectedId));
            demolishArmed = false;
        } else {
            demolishArmed = true;
            demolishArmedAt = now;
        }
    }

    /** Карточка выбранного здания внизу по центру. Высота — по содержимому, слоты рабочих переносятся по рядам. */
    private void renderCard(GuiGraphics g, DomainManager.Plot plot, Building b) {
        final int slot = 17, step = 19, pad = 6, lineH = 10;
        // Открыта панель справа — карточка уже, чтобы не уходить под неё
        final int CARD_W = Math.max(190, Math.min(DomainScreen.CARD_W, width - side() - 10));
        Component workersLabel = Component.translatable("gui.moon_dark.domain.workers_short");
        int slots = DomainLogic.workerSlots(b, true);
        int slotsX0 = pad + font.width(workersLabel) + 4;
        int perRow = Math.max(1, (CARD_W - slotsX0 - pad + (step - slot)) / step);
        int rows = Math.max(1, (slots + perRow - 1) / perRow);

        // Текст тела: строки переносятся по ширине карточки
        List<net.minecraft.util.FormattedCharSequence> body = new ArrayList<>();
        BuildingDefs.Level cur = BuildingDefs.level(b.type, Math.max(1, b.level), true);
        if (!b.constructing() && cur != null && b.level > 0) {
            for (Component line : effectLines(b.type, cur, ChatFormatting.WHITE)) body.addAll(font.split(line, CARD_W - pad * 2));
            Component stop = com.moonDark.domain.Production.problem(plot, b, day(), true);
            if (stop != null) body.addAll(font.split(stop.copy().withStyle(ChatFormatting.RED), CARD_W - pad * 2));
        }
        int bodyH = b.constructing() ? 20 : body.size() * lineH;
        int h = 22 + bodyH + 4 + rows * step + 3;
        cardH = h;

        // Справа от панели построек, если влезает по ширине; иначе — над ней (не перекрывать кнопки)
        int paletteRight = 6 + (BuildingType.values().length - 1) * PALETTE_STEP;
        int x, y;
        int edge = width - side() - 4;
        if (paletteRight + 8 + CARD_W <= edge) {
            x = Math.max(paletteRight + 8, Math.min(edge - CARD_W, (width - CARD_W) / 2));
            y = height - h - 4;
        } else {
            x = 6;
            y = height - PALETTE_SIZE - 6 - 11 - h - 4;
        }
        cardRight = x + CARD_W;
        cardY = y;
        UiTheme.glass(g, x, y, CARD_W, h);
        g.fill(x + 1, y + 1, x + CARD_W - 1, y + 19, UiTheme.TITLE_BAR);
        g.fill(x + 1, y + 1, x + 3, y + 19, UiTheme.ACCENT);
        buildingIcon(g, b.type, x + 5, y + 1, 18);
        String lvl = b.level > 0 ? Component.translatable("gui.moon_dark.domain.level", b.level).getString()
                : Component.translatable("gui.moon_dark.domain.foundation").getString();
        int lvlW = font.width(lvl);
        String title = font.plainSubstrByWidth("§l" + b.type.displayName().getString(), CARD_W - 27 - lvlW - 12);
        g.drawString(font, title, x + 27, y + 6, UiTheme.TEXT);
        g.drawString(font, lvl, x + CARD_W - pad - lvlW, y + 6, UiTheme.ACCENT);
        g.fill(x + 1, y + 19, x + CARD_W - 1, y + 20, UiTheme.FRAME);
        int ty = y + 23;
        if (b.constructing()) {
            BuildingDefs.Level def = BuildingDefs.level(b.type, b.targetLevel, true);
            double speed = b.workSpeed();
            String state = b.workers.isEmpty() ? Component.translatable("gui.moon_dark.domain.no_builders").getString()
                    : Component.translatable("gui.moon_dark.domain.building", b.targetLevel,
                    duration(def == null ? 0 : (int) Math.ceil((def.time() - b.progress) / Math.max(0.01, speed)))).getString();
            g.drawString(font, font.plainSubstrByWidth(state, CARD_W - pad * 2), x + pad, ty, b.workers.isEmpty() ? UiTheme.BAD : 0xFFA0FFA0);
            progressBar(g, x + pad, ty + 10, CARD_W - pad * 2, b);
        } else {
            for (net.minecraft.util.FormattedCharSequence line : body) {
                g.drawString(font, line, x + pad, ty, 0xFFFFFFFF);
                ty += lineH;
            }
        }
        // Рабочие: место — квадрат; занятое — голова воина в рамке цвета класса, имя при наведении
        int wy0 = y + 22 + bodyH + 4;
        g.fill(x + 4, wy0 - 3, x + CARD_W - 4, wy0 - 2, 0x605A3A78);
        g.drawString(font, workersLabel, x + pad, wy0 + 5, 0xFFB8A8D0);
        Minecraft mc = Minecraft.getInstance();
        ShadowArmy army = ArmyManager.getClientArmy(mc.player);
        for (int i = 0; i < slots; i++) {
            int sx = x + slotsX0 + (i % perRow) * step;
            int wy = wy0 + (i / perRow) * step;
            g.fill(sx, wy, sx + slot, wy + slot, UiTheme.DEEP);
            g.renderOutline(sx, wy, slot, slot, UiTheme.FRAME_DARK);
            if (i < b.workers.size()) {
                Building.Worker w = b.workers.get(i);
                ShadowRecord r = army.getFromCollection(w.recordId());
                var preview = r == null ? null : previews.get(r);
                if (preview != null) g.fill(sx + 1, wy + 1, sx + slot - 1, wy + slot - 1, 0xFF6A5684); // тень тёмная — фон светлее
                if (preview != null) com.moonDark.client.gui.WarriorPreview.renderHead(g, preview, sx + 1, wy + 1, slot - 2);
                else g.drawCenteredString(font, UiTheme.roleGlyph(w.role()), sx + 9, wy + 5, UiTheme.TITLE);
                g.renderOutline(sx, wy, slot, slot, UiTheme.role(w.role()));
                String name = r == null ? "?" : r.displayName().getString();
                int fx = sx, fy = wy;
                hits.add(new Hit(fx, fy, fx + slot, fy + slot, () -> send(ServerboundDomainActionPacket.of("unassign").with("Record", w.recordId())),
                        List.of(Component.literal(name).withStyle(ChatFormatting.LIGHT_PURPLE), w.role().displayName().copy().withStyle(ChatFormatting.GRAY),
                                Component.translatable("gui.moon_dark.domain.unassign").withStyle(ChatFormatting.DARK_GRAY))));
            } else {
                hits.add(new Hit(sx, wy, sx + slot, wy + slot, () -> panel = Panel.WORKERS,
                        List.of(Component.translatable("gui.moon_dark.domain.free_slot").withStyle(ChatFormatting.GRAY))));
            }
        }
        if (b.type == BuildingType.ALTAR && !b.hasRole(com.moonDark.entity.ShadowRole.MAGE)) {
            int nx = x + slotsX0 + Math.min(slots, perRow) * step + 4;
            String need = Component.translatable("gui.moon_dark.domain.need_mage").getString();
            g.drawString(font, font.plainSubstrByWidth(need, x + CARD_W - pad - nx), nx, wy0 + 5, UiTheme.WARN);
        }
        hits.add(new Hit(x, y, x + CARD_W, y + h, NOTHING, List.of()));
    }

    private static String statValue(String key, double v) {
        // Доли — процентами, плоские прибавки — «+N», сокращение — с минусом; количества — просто числом
        if (key.equals("cooldown_reduction")) return UiTheme.percent(-v);
        if (key.equals("armor_bonus")) return UiTheme.flat(v);
        return key.endsWith("_bonus") ? UiTheme.percent(v) : UiTheme.number(v);
    }

    /** Сравнение уровней: «Характеристика: сейчас → станет», изменившееся — зелёным. */
    static List<Component> compareLines(@org.jetbrains.annotations.Nullable BuildingDefs.Level cur, BuildingDefs.Level next) {
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable("gui.moon_dark.domain.compare_header").withStyle(ChatFormatting.GRAY));
        for (Map.Entry<String, Double> e : next.stats().entrySet()) {
            Double was = cur == null ? null : cur.stats().get(e.getKey());
            String now = was == null ? "—" : statValue(e.getKey(), was);
            String then = statValue(e.getKey(), e.getValue());
            boolean changed = was == null || Math.abs(was - e.getValue()) > 1e-9;
            Component value = Component.literal(now + " → ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(then).withStyle(changed ? ChatFormatting.GREEN : ChatFormatting.WHITE));
            out.add(Component.translatable("building_stat.moon_dark." + e.getKey(), value).withStyle(ChatFormatting.WHITE));
        }
        int was = cur == null ? 0 : cur.workers();
        out.add(Component.translatable("gui.moon_dark.domain.slots", Component.literal(was + " → ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(Integer.toString(next.workers())).withStyle(was != next.workers() ? ChatFormatting.GREEN : ChatFormatting.WHITE)))
                .withStyle(ChatFormatting.WHITE));
        return out;
    }

    /** Строки эффекта уровня по характеристикам здания. */
    static List<Component> effectLines(BuildingType type, BuildingDefs.Level def, ChatFormatting color) {
        List<Component> out = new ArrayList<>();
        if (type == BuildingType.SCRIPTORIUM)
            out.add(Component.translatable("research.moon_dark.hint").withStyle(color));
        for (Map.Entry<String, Double> e : def.stats().entrySet()) {
            String value = statValue(e.getKey(), e.getValue());
            out.add(Component.translatable("building_stat.moon_dark." + e.getKey(), value).withStyle(color));
        }
        out.add(Component.translatable("gui.moon_dark.domain.slots", def.workers()).withStyle(ChatFormatting.GRAY));
        return out;
    }

    /** Список воинов коллекции для раздачи по зданиям. */
    private void renderRoster(GuiGraphics g, DomainManager.Plot plot, @Nullable Building target) {
        Minecraft mc = Minecraft.getInstance();
        int x = width - ROSTER_W - 4, y = BAR_H + 18; // ниже строки подсказок
        int h = height - y - 6;
        UiTheme.glass(g, x, y, ROSTER_W, h);
        UiTheme.title(g, font, Component.translatable("gui.moon_dark.domain.roster"), x + 1, y + 1, ROSTER_W - 2, 30);
        String count = plot.workerCount() + "/" + plot.slots(true);
        g.drawString(font, count, x + ROSTER_W - 6 - font.width(count), y + 3, plot.workerCount() >= plot.slots(true) ? UiTheme.BAD : 0xFFB8A8D0);
        hits.add(new Hit(x, y, x + ROSTER_W, y + h, NOTHING, List.of(Component.translatable("gui.moon_dark.domain.castle_slots", plot.slots(true)).withStyle(ChatFormatting.GRAY))));
        String hint = target != null ? Component.translatable("gui.moon_dark.domain.roster_to", target.type.displayName()).getString()
                : Component.translatable("gui.moon_dark.domain.roster_pick").getString();
        int ty = y + 16;
        for (FormattedCharSequence line : font.split(Component.literal(hint), ROSTER_W - 12)) {
            g.drawString(font, line, x + 6, ty, UiTheme.DIM);
            ty += 9;
        }
        ty += 2;
        List<ShadowRecord> records = new ArrayList<>(ArmyManager.getClientArmy(mc.player).getRecordsAsList());
        int row = 22;
        int visible = Math.max(1, (y + h - ty - 4) / row);
        rosterScroll = Mth.clamp(rosterScroll, 0, Math.max(0, records.size() - visible));
        for (int i = rosterScroll; i < records.size() && i < rosterScroll + visible; i++) {
            ShadowRecord r = records.get(i);
            int ry = ty + (i - rosterScroll) * row;
            Building at = plot.workplaceOf(r.getId());
            boolean onField = ArmyManager.getClientArmy(mc.player).getEliteWarriors().stream()
                    .anyMatch(m -> r.getId().equals(com.moonDark.army.Warriors.recordId(m)));
            boolean hover = mouseGx >= x + 3 && mouseGx < x + ROSTER_W - 3 && mouseGy >= ry && mouseGy < ry + row - 2;
            g.fill(x + 3, ry, x + ROSTER_W - 3, ry + row - 2, r.getId().equals(carried) ? 0xFF5A3A90 : hover ? 0xFF3A2A50 : UiTheme.DEEP);
            g.drawString(font, UiTheme.roleGlyph(r.getRole()), x + 7, ry + 6, UiTheme.role(r.getRole()));
            String name = r.displayName().getString();
            int nameW = ROSTER_W - 26;
            if (font.width(name) > nameW) name = font.plainSubstrByWidth(name, nameW - font.width("…")) + "…";
            g.drawString(font, name, x + 18, ry + 2, 0xFFFFFFFF);
            String status = at != null ? at.type.displayName().getString()
                    : onField ? Component.translatable("gui.moon_dark.domain.on_field").getString()
                    : Component.translatable("gui.moon_dark.domain.free").getString();
            g.pose().pushPose();
            g.pose().translate(x + 18, ry + 11.5F, 0);
            g.pose().scale(0.75F, 0.75F, 1);
            g.drawString(font, status, 0, 0, at != null ? UiTheme.ACCENT : onField ? 0xFFFFC080 : 0xFF90E0A0);
            g.pose().popPose();
            List<Component> tip = new ArrayList<>();
            tip.add(r.displayName().copy().withStyle(ChatFormatting.LIGHT_PURPLE));
            tip.add(r.getRole().displayName().copy().withStyle(ChatFormatting.GRAY));
            if (r.getRole() == com.moonDark.entity.ShadowRole.CRAFTSMAN) tip.add(Component.translatable("gui.moon_dark.domain.craftsman_fast").withStyle(ChatFormatting.GREEN));
            tip.add(Component.translatable(at != null ? "gui.moon_dark.domain.roster_tip_working" : "gui.moon_dark.domain.roster_tip").withStyle(ChatFormatting.DARK_GRAY));
            hits.add(new Hit(x + 3, ry, x + ROSTER_W - 3, ry + row - 2, () -> clickRecord(r, target), tip));
        }
    }

    private void clickRecord(ShadowRecord r, @Nullable Building target) {
        DomainManager.Plot plot = DomainClientState.plot();
        if (plot != null && plot.workplaceOf(r.getId()) != null && (target == null || plot.workplaceOf(r.getId()) == target)) {
            send(ServerboundDomainActionPacket.of("unassign").with("Record", r.getId()));
            return;
        }
        if (target != null && panel == Panel.WORKERS) {
            send(ServerboundDomainActionPacket.of("assign").with("Record", r.getId()).with("Id", target.id));
        } else {
            carried = r.getId().equals(carried) ? null : r.getId();
        }
    }

    private void renderStorage(GuiGraphics g, DomainManager.Plot plot) {
        // Справа, как список воинов: не перекрывает карточку здания и панель построек
        List<Object[]> items = new ArrayList<>();
        for (DomainResource r : DomainResource.values()) items.add(new Object[]{r.icon(), plot.storage.get(r), r.transferable(), r.displayName()});
        for (Map.Entry<ResourceLocation, Long> e : plot.storage.goods().entrySet()) {
            Item item = BuiltInRegistries.ITEM.get(e.getKey());
            items.add(new Object[]{new ItemStack(item), e.getValue(), true, item.getDescription()});
        }
        int w = ROSTER_W, cols = 6, cell = 23;
        String cap = Component.translatable("gui.moon_dark.domain.capacity_short", compact(plot.capacity(true))).getString();
        List<FormattedCharSequence> tipLines = font.split(Component.translatable("gui.moon_dark.domain.withdraw_tip"), w - 12);
        int x = width - w - 4, y = BAR_H + 18;
        int need = 27 + tipLines.size() * 9 + 4 + ((items.size() + cols - 1) / cols) * cell + 16;
        int h = Math.min(need, height - y - 6);
        UiTheme.glass(g, x, y, w, h);
        UiTheme.title(g, font, Component.translatable("gui.moon_dark.domain.storage"), x + 1, y + 1, w - 2, 0);
        g.drawString(font, cap, x + 6, y + 17, UiTheme.DIM);
        int ty = y + 27;
        for (FormattedCharSequence line : tipLines) {
            g.drawString(font, line, x + 6, ty, UiTheme.DIM);
            ty += 9;
        }
        int gx = x + (w - cols * cell) / 2, gy = ty + 4;
        int rows = Math.max(1, (h - (gy - y) - 16) / cell);
        int maxScroll = Math.max(0, (items.size() + cols - 1) / cols - rows);
        listScroll = Mth.clamp(listScroll, 0, maxScroll);
        for (int i = listScroll * cols; i < items.size() && i < (listScroll + rows) * cols; i++) {
            Object[] it = items.get(i);
            int cx = gx + (i % cols) * cell, cy = gy + (i / cols - listScroll) * cell;
            g.fill(cx, cy, cx + cell - 2, cy + cell - 2, UiTheme.DEEP);
            ItemStack stack = (ItemStack) it[0];
            long n = (Long) it[1];
            g.renderItem(stack, cx + 3, cy);
            // Заполненность: доля от ёмкости склада, от 90% — красная
            if (i < DomainResource.values().length && DomainResource.values()[i] != DomainResource.VOID_PEARL) {
                double full = Math.min(1, n / (double) Math.max(1, plot.capacity(true)));
                g.fill(cx + 1, cy + cell - 4, cx + cell - 3, cy + cell - 2, UiTheme.EDGE);
                int fw = n > 0 ? Math.max(1, (int) Math.round((cell - 4) * full)) : 0;
                g.fill(cx + 1, cy + cell - 4, cx + 1 + fw, cy + cell - 2, full >= 0.9 ? 0xFFFF5060 : 0xFF9A6AE0);
            }
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            String num = compact(n);
            g.pose().translate(cx + cell - 3, cy + 13, 0);
            g.pose().scale(0.7F, 0.7F, 1);
            g.drawString(font, num, -font.width(num), 0, n > 0 ? 0xFFFFFFFF : 0xFF6A6078);
            g.pose().popPose();
            boolean canSend = (Boolean) it[2] && n > 0;
            if (hover(cx, cy, cx + cell - 2, cy + cell - 2)) hoveredItem = stack;
            List<Component> tip = new ArrayList<>();
            tip.add(((Component) it[3]).copy().withStyle(ChatFormatting.LIGHT_PURPLE));
            tip.add(Component.literal(Long.toString(n)).withStyle(ChatFormatting.WHITE));
            tip.add(Component.translatable(canSend ? "gui.moon_dark.domain.withdraw" : "gui.moon_dark.domain.no_withdraw").withStyle(ChatFormatting.DARK_GRAY));
            String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            hits.add(new Hit(cx, cy, cx + cell - 2, cy + cell - 2, () -> {
                if (!canSend) return;
                int count = hasShiftDown() ? 64 * 9 : 64;
                send(ServerboundDomainActionPacket.of("withdraw").with("Item", id).with("Count", count));
            }, tip));
        }
        String tx = Component.translatable("gui.moon_dark.domain.transmitters", plot.transmitters.size(), com.moonDark.domain.DomainTransfer.MAX_TRANSMITTERS).getString();
        g.drawString(font, tx, x + 6, y + h - 12, plot.transmitters.isEmpty() ? UiTheme.BAD : UiTheme.DIM);
        hits.add(new Hit(x, y, x + w, y + h, NOTHING, List.of()));
    }

    /** Ширина открытой справа панели. */
    private int side() {
        if (panel == Panel.NONE && carried == null) return 0;
        return (panel == Panel.WORKERS || panel == Panel.STORAGE || carried != null ? ROSTER_W : OrderPanel.W) + 4;
    }

    private void renderHint(GuiGraphics g) {
        String key = placing != null ? "gui.moon_dark.domain.hint_place" : carried != null ? "gui.moon_dark.domain.hint_carry"
                : "gui.moon_dark.domain.hint";
        // Общая подсказка прячется; при постановке и переносе — нужна, пока идёт действие
        long left = hintUntil - net.minecraft.Util.getMillis();
        boolean general = placing == null && carried == null;
        if (general && left <= 0) return;
        Component hint = Component.translatable(key);
        if (general) hint = hint.copy().append(Component.translatable("gui.moon_dark.domain.hint_f1"));
        // Не влезает — в две строки; открыта панель справа — по центру свободного места
        int free = width - side();
        List<FormattedCharSequence> lines = font.split(hint, free - 24);
        int w = 0, y = BAR_H + 4;
        for (FormattedCharSequence line : lines) w = Math.max(w, font.width(line));
        g.fill(free / 2 - w / 2 - 4, y - 2, free / 2 + w / 2 + 4, y + lines.size() * 10, 0x80000000);
        for (FormattedCharSequence line : lines) {
            g.drawCenteredString(font, line, free / 2, y, 0xFFB8A8D0);
            y += 10;
        }
    }

    // ===== Лента событий владений =====

    private record News(Component text, long at) {
    }

    private static final int FEED_LINES = 3, FEED_MS = 6000, FEED_FADE_MS = 1000;
    private static final List<News> FEED = new ArrayList<>();

    /** Событие владений — в ленту, а не в чат. Важное ({@code false}) остаётся в чате. */
    static boolean news(Component message) {
        if (!(message.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents text)) return false;
        if (!text.getKey().equals("message.moon_dark.domain.built") && !text.getKey().equals("message.moon_dark.domain.order_done")) return false;
        FEED.add(new News(message, net.minecraft.Util.getMillis()));
        while (FEED.size() > FEED_LINES) FEED.remove(0);
        return true;
    }

    /** Лента для сценариев проверки: сколько событий на экране. */
    public static int feedSize() {
        return FEED.size();
    }

    private void renderFeed(GuiGraphics g, @Nullable Building sel) {
        long now = net.minecraft.Util.getMillis();
        FEED.removeIf(n -> now - n.at() > FEED_MS);
        if (FEED.isEmpty()) return;
        // Внизу между постройками и панелью справа: там нет ни чата, ни значков, ни карточки.
        // Под карточкой помещается не всё — видно самое новое
        int palette = 6 + (BuildingType.values().length - 1) * PALETTE_STEP;
        int right = width - side() - 4, w = Math.min(190, right - palette - 4);
        int bottom = height - 6, top = sel != null && right - w < cardRight ? cardY + cardH + 2 : BAR_H;
        if (w < 80) { // совсем узкое окно — над постройками или карточкой
            w = Math.min(190, right - 8);
            bottom = sel != null ? cardY - 4 : height - PALETTE_SIZE - 6 - 11 - 4;
            top = BAR_H;
        }
        for (int i = FEED.size() - 1; i >= 0; i--) {
            News n = FEED.get(i);
            float a = Mth.clamp((FEED_MS - (now - n.at())) / (float) FEED_FADE_MS, 0, 1);
            if (a < 0.05F) continue;
            float k = 1;
            List<FormattedCharSequence> lines = font.split(n.text(), w - 12);
            if (lines.size() * 9 + 5 > bottom - top) {
                if (i < FEED.size() - 1) break;
                k = 0.75F; // самое новое видно всегда, хоть и мельче
                lines = font.split(n.text(), (int) ((w - 12) / k));
            }
            int h = Mth.ceil(lines.size() * 9 * k) + 5, y = bottom - h;
            g.fill(right - w, y, right, bottom, (int) (a * 0xC8) << 24 | 0x100818);
            g.fill(right - w, y, right - w + 2, bottom, UiTheme.alpha(UiTheme.ACCENT, a));
            g.pose().pushPose();
            g.pose().translate(right - w + 7, y + 3, 0);
            g.pose().scale(k, k, 1);
            for (int l = 0; l < lines.size(); l++) g.drawString(font, lines.get(l), 0, l * 9, UiTheme.alpha(UiTheme.TEXT, a));
            g.pose().popPose();
            bottom = y - 2;
        }
    }

    // ===== Элементы =====

    /** Предмет под курсором на последнем кадре: по нему клавиши JEI показывают рецепты. */
    ItemStack hoveredItem = ItemStack.EMPTY;

    net.minecraft.client.gui.Font font() {
        return font;
    }

    static long day() {
        var level = Minecraft.getInstance().level;
        return level == null ? 0 : com.moonDark.domain.Production.day(level);
    }

    boolean hover(int x0, int y0, int x1, int y1) {
        return mouseGx >= x0 && mouseGx < x1 && mouseGy >= y0 && mouseGy < y1;
    }

    /** Значок здания: свой рисунок, если он есть, иначе предмет. */
    private void buildingIcon(GuiGraphics g, BuildingType type, int x, int y, int size) {
        String name = switch (type) {
            case FORGE -> "forge";
            case SCRIPTORIUM -> "research";
            case TRANSMUTER -> "transmute";
            default -> null;
        };
        if (name != null) g.blit(icon(name), x, y, size, size, 0, 0, 64, 64, 64, 64);
        else g.renderItem(type.icon(), x + (size - 16) / 2, y + (size - 16) / 2);
    }

    static ResourceLocation icon(String name) {
        return ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, "textures/gui/domain/" + name + ".png");
    }

    private void button(GuiGraphics g, int x0, int y0, int x1, int y1, ResourceLocation icon, Runnable action, List<Component> tip) {
        boolean hover = mouseGx >= x0 && mouseGx < x1 && mouseGy >= y0 && mouseGy < y1;
        g.fill(x0, y0, x1, y1, hover ? 0xFF5A3A90 : 0xE0181020);
        g.renderOutline(x0, y0, x1 - x0, y1 - y0, hover ? UiTheme.HOVER : UiTheme.FRAME);
        int s = Math.min(x1 - x0, y1 - y0) - 4;
        g.blit(icon, x0 + (x1 - x0 - s) / 2, y0 + (y1 - y0 - s) / 2, 0, 0, s, s, s, s);
        hits.add(new Hit(x0, y0, x1, y1, action, tip));
    }

    /** Кнопка с готовой иконкой в собственной рамке: без подложки, при наведении — золотой контур. */
    void framedButton(GuiGraphics g, int x, int y, int size, ResourceLocation icon, Runnable action, List<Component> tip) {
        boolean hover = mouseGx >= x && mouseGx < x + size && mouseGy >= y && mouseGy < y + size;
        g.blit(icon, x, y, 0, 0, size, size, size, size);
        if (hover) g.renderOutline(x - 1, y - 1, size + 2, size + 2, UiTheme.HOVER);
        hits.add(new Hit(x, y, x + size, y + size, action, tip));
    }

    void textButton(GuiGraphics g, int x0, int y0, int x1, int y1, String text, Runnable action, List<Component> tip) {
        boolean hover = mouseGx >= x0 && mouseGx < x1 && mouseGy >= y0 && mouseGy < y1;
        g.fill(x0, y0, x1, y1, hover ? 0xFF7A3A50 : 0xE0281018);
        g.renderOutline(x0, y0, x1 - x0, y1 - y0, hover ? 0xFFFFA0A0 : 0xFF925A6A);
        g.drawCenteredString(font, text, (x0 + x1) / 2, y0 + (y1 - y0 - 8) / 2, 0xFFFFFFFF);
        hits.add(new Hit(x0, y0, x1, y1, action, tip));
    }

    void renderItemScaled(GuiGraphics g, ItemStack stack, int x, int y, float scale) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
    }

    /** Стоимость одной строкой: зелёным — хватает, красным — нет. */
    static Component costLine(DomainManager.Plot plot, Map<DomainResource, Integer> cost) {
        if (cost.isEmpty()) return Component.translatable("gui.moon_dark.domain.free_cost").withStyle(ChatFormatting.GREEN);
        var line = Component.translatable("gui.moon_dark.domain.cost").copy().withStyle(ChatFormatting.GRAY);
        boolean first = true;
        for (Map.Entry<DomainResource, Integer> e : cost.entrySet()) {
            boolean enough = plot.storage.get(e.getKey()) >= e.getValue();
            line.append(Component.literal(first ? " " : ", ").withStyle(ChatFormatting.GRAY));
            line.append(Component.literal(e.getValue() + " ").withStyle(enough ? ChatFormatting.GREEN : ChatFormatting.RED));
            line.append(e.getKey().displayName().copy().withStyle(enough ? ChatFormatting.GREEN : ChatFormatting.RED));
            first = false;
        }
        return line;
    }

    static String duration(int seconds) {
        if (seconds >= 3600) return String.format("%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    static String compact(long n) {
        if (n >= 1_000_000) return String.format("%.1fM", n / 1_000_000.0);
        if (n >= 10_000) return String.format("%.1fk", n / 1000.0);
        return Long.toString(n);
    }

    private boolean underPanel(int x0, int y0, int x1, int y1) {
        if (y0 < BAR_H) return true;
        for (Hit h : lastHits) {
            if (x1 > h.x0() && x0 < h.x1() && y1 > h.y0() && y0 < h.y1()) return true;
        }
        return false;
    }

    private boolean overUi(double x, double y) {
        for (Hit h : hits) {
            if (h.inside(x, y)) return true;
        }
        return y < BAR_H;
    }

    static void send(ServerboundDomainActionPacket packet) {
        PacketDistributor.sendToServer(packet);
    }

    private void leave() {
        send(ServerboundDomainActionPacket.of("leave"));
    }

    // ===== Ввод =====

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 2) {
            rotatingDrag = true;
            return true;
        }
        if (button == 1) {
            // Правая кнопка — отмена: постановки, переноса воина, панели, выбора
            if (placing != null) placing = null;
            else if (carried != null) carried = null;
            else if (panel != Panel.NONE) panel = Panel.NONE;
            else selectedId = -1;
            return true;
        }
        // Фон добавляется после кнопок и лежит поверх них: раньше он забирал каждый клик по ячейкам
        // склада, Кузни, Трансмутатора и по рабочим в карточке
        for (int pass = 0; pass < 2; pass++) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if ((h.action() == NOTHING) == (pass == 1) && h.inside(mouseX, mouseY)) {
                    h.action().run();
                    return true;
                }
            }
        }
        DomainManager.Plot plot = DomainClientState.plot();
        if (plot == null) return true;
        if (placing != null) {
            if (placeError == null) {
                send(ServerboundDomainActionPacket.of("place").with("Type", placing.id()).with("X", placeX).with("Z", placeZ).with("Rot", rotation));
                if (!hasShiftDown()) placing = null;
            }
            return true;
        }
        Building b = buildingUnder(plot, mouseX, mouseY);
        if (carried != null) {
            if (b != null) send(ServerboundDomainActionPacket.of("assign").with("Record", carried).with("Id", b.id));
            carried = null;
            return true;
        }
        selectedId = b == null ? -1 : b.id;
        demolishArmed = false;
        if (b == null && panel != Panel.STORAGE) panel = Panel.NONE;
        if (b != null && panel == Panel.TRANSMUTE && b.type != BuildingType.TRANSMUTER) panel = Panel.NONE;
        if (b != null && panel == Panel.FORGE && b.type != BuildingType.FORGE) panel = Panel.NONE;
        if (b != null && panel == Panel.RESEARCH && b.type != BuildingType.SCRIPTORIUM) panel = Panel.NONE;
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 2) rotatingDrag = false;
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (rotatingDrag || button == 2) {
            DomainRts.yaw += (float) dragX * 0.6F;
            DomainRts.pitch = Mth.clamp(DomainRts.pitch + (float) dragY * 0.4F, 30F, 88F);
            return true;
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (panel == Panel.WORKERS || carried != null) {
            if (mouseX >= width - ROSTER_W - 4) {
                rosterScroll -= (int) Math.signum(scrollY);
                return true;
            }
        }
        if ((panel == Panel.TRANSMUTE || panel == Panel.FORGE) && overUi(mouseX, mouseY) && mouseY > BAR_H && mouseX >= width - OrderPanel.W - 4) {
            orders.scroll((int) Math.signum(scrollY), mouseX, mouseY);
            return true;
        }
        if (panel == Panel.STORAGE && overUi(mouseX, mouseY) && mouseY > BAR_H) {
            listScroll -= (int) Math.signum(scrollY);
            return true;
        }
        DomainRts.zoom = Mth.clamp(DomainRts.zoom * (float) Math.pow(0.88, scrollY), DomainRts.MIN_ZOOM, DomainRts.MAX_ZOOM);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        Minecraft mc = Minecraft.getInstance();
        if ((panel == Panel.TRANSMUTE || panel == Panel.FORGE) && orders.key(keyCode)) return true;
        ItemStack hovered = hoveredItem;
        if (!hovered.isEmpty() && com.moonDark.compat.jei.JeiBridge.key(hovered, keyCode, scanCode)) return true;
        if (KeyBindings.DOMAIN.matches(keyCode, scanCode)) {
            leave();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_F1) {
            long now = net.minecraft.Util.getMillis();
            hintUntil = hintUntil > now ? 0 : now + 3_600_000;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_R && placing != null) {
            rotation = (rotation + 1) & 3;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (placing != null || carried != null || panel != Panel.NONE || selectedId >= 0) {
                placing = null;
                carried = null;
                panel = Panel.NONE;
                selectedId = -1;
            } else {
                mc.setScreen(new PauseScreen(true));
            }
            return true;
        }
        if (mc.options.keyChat.matches(keyCode, scanCode)) {
            mc.setScreen(new net.minecraft.client.gui.screens.ChatScreen(""));
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_HOME) {
            BlockPos c = DomainClientState.center();
            DomainRts.focusX = c.getX() + 0.5;
            DomainRts.focusZ = c.getZ() + 0.5;
            return true;
        }
        return true;
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        if (panel == Panel.TRANSMUTE || panel == Panel.FORGE) orders.typed(c);
        return true;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    // ===== Для сценария проверок =====

    public void debugPlace(BuildingType type, int x, int z, int rot) {
        send(ServerboundDomainActionPacket.of("place").with("Type", type.id()).with("X", x).with("Z", z).with("Rot", rot));
    }

    public void debugSelect(int id, boolean workers) {
        selectedId = id;
        panel = workers ? Panel.WORKERS : Panel.NONE;
    }

    public void debugPlacing(@Nullable BuildingType type, int rot) {
        placing = type;
        rotation = rot;
    }

    public void debugResearch(int id) {
        selectedId = id;
        panel = Panel.RESEARCH;
    }

    /** Середина строки навыка в панели Скриптория. */
    @Nullable
    public int[] debugSkill(String skillId) {
        return research.rows.get(skillId);
    }

    public void debugForge(int id) {
        selectedId = id;
        panel = Panel.FORGE;
    }

    public void debugTransmute(int id) {
        selectedId = id;
        panel = Panel.TRANSMUTE;
    }

    /** Середина ячейки предмета в панели заказов (координаты окна) — чтобы сценарий щёлкал по-настоящему. */
    @Nullable
    public int[] debugCell(String itemId) {
        return orders.cells.get(itemId);
    }

    public int[] debugStartButton() {
        return orders.startButton;
    }

    public void debugStorage() {
        panel = Panel.STORAGE;
    }
}
