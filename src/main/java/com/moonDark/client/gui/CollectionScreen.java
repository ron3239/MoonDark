package com.moonDark.client.gui;

import com.moonDark.MoonDark;
import com.moonDark.network.ServerboundCollectionEditPacket;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import com.moonDark.stats.ShadowRecord;
import com.moonDark.utils.StatsCalculator;
import com.moonDark.utils.XPCalculator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Коллекция теневых воинов: список (справа), модель и имя (в центре), характеристики (слева).
 * Из неё открываются окна развития и снаряжения выбранного воина.
 * <p>
 * Раскладка — в пикселях текстуры окна (223×118) через {@link PixelLayout}: окно чёткое
 * при любом масштабе интерфейса.
 */
public class CollectionScreen extends Screen {

    private static final Component TITLE = Component.translatable("gui.moon_dark.collection");

    private static final ResourceLocation TEXTURE =
            ResourceLocation.parse(MoonDark.MOD_ID + ":textures/gui/collection_gui.png");

    private static final int IMAGE_WIDTH = 223;
    private static final int IMAGE_HEIGHT = 118;

    // Левая панель (характеристики)
    private static final float LEFT_X = 5, LEFT_W = 56, LEFT_BODY_Y = 19;
    // Поле имени, центральная рамка с моделью и кнопки под ней
    private static final float NAME_X = 74, NAME_Y = 3, NAME_W = 76, NAME_H = 11;
    private static final float FRAME_X0 = 72, FRAME_Y0 = 20, FRAME_X1 = 151, FRAME_Y1 = 96;
    private static final float MODEL_X = 111.5F, MODEL_FEET_Y = 80, MODEL_HEIGHT = 40;
    // Кнопки — одним рядом под рамкой модели, по её ширине (шаблон button.png)
    private static final float BTN_Y = 99.5F, BTN_H = 11, EQUIP_X1 = 110.5F, RELEASE_X0 = 112.5F;
    // Правая панель (список)
    private static final float RIGHT_X = 158, RIGHT_W = 61, ROW_Y = 18, ROW_H = 10, ROW_TEXT_X = 170;
    private static final float PAGE_Y = 102, PAGE_H = 10;
    /** Высота списка до кнопок страниц и строки-заголовка класса. */
    private static final float LIST_H = 83, HEADER_H = 6.5F;

    // Размер текста в долях пикселя холста
    private static final float TITLE_TEXT = 0.45F;
    private static final float BODY_TEXT = 0.45F;
    private static final float LIST_TEXT = 0.4F;
    private static final float SMALL_TEXT = 0.32F;
    private static final float NAME_TEXT = 0.6F;

    private PixelLayout layout;
    private final WarriorPreview previews = new WarriorPreview();

    List<ShadowRecord> records = new ArrayList<>();
    private int selectedIndex = -1;
    @Nullable
    private String pendingSelect;
    /** Тег коллекции, из которого построен список: новый тег — пришла синхронизация. */
    private CompoundTag loadedArmy;
    private int normalLimit;
    private int bossLimit;
    private EditBox renameField;
    private int currentPage = 0;
    /** «Отпустить» нужно нажать дважды: до этого тика ждём подтверждения. */
    private int releaseArmedUntil = -1;
    private int ticks;

    public CollectionScreen() {
        super(TITLE);
    }

    /** Открыть с выбранным воином (возврат из окон развития и снаряжения). */
    public CollectionScreen(@Nullable String selectRecordId) {
        this();
        this.pendingSelect = selectRecordId;
    }

    @Override
    protected void init() {
        super.init();
        layout = PixelLayout.fit(IMAGE_WIDTH, IMAGE_HEIGHT, 8);

        Player player = Minecraft.getInstance().player;
        reloadRecords(player, player.getPersistentData().getCompound("ShadowArmy"));
        if (pendingSelect != null) {
            for (int i = 0; i < records.size(); i++) {
                if (records.get(i).getId().equals(pendingSelect)) select(i);
            }
            pendingSelect = null;
        }

        int fieldX = layout.ix(NAME_X);
        int fieldY = layout.iy(NAME_Y);
        renameField = new EditBox(font, fieldX, fieldY, layout.ix(NAME_X + NAME_W) - fieldX, layout.iy(NAME_Y + NAME_H) - fieldY,
                Component.translatable("gui.moon_dark.collection.new_name")) {
            @Override
            public void setFocused(boolean focused) {
                boolean wasFocused = this.isFocused();
                super.setFocused(focused);
                if (wasFocused && !focused) saveNameFromField();
            }

            @Override
            public void onClick(double mouseX, double mouseY) {
                // Текст нарисован крупнее шрифта: точку клика переводим в пиксели шрифта
                float fontPx = layout.fontPixels(NAME_TEXT);
                double offset = (layout.canvasX(mouseX) - NAME_X) * layout.px / fontPx;
                super.onClick(this.getX() + offset, mouseY);
            }

            @Override
            public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                String value = this.getValue();
                boolean empty = value.isEmpty() && !this.isFocused();
                String shown = empty ? tr(selected() != null ? "new_name" : "pick_hint") : value;
                float textY = NAME_Y + (NAME_H - layout.textHeight(NAME_TEXT)) / 2;
                layout.text(graphics, font, shown, NAME_X, textY, NAME_TEXT, NAME_W, empty ? 0xFF888888 : 0xFFC090FF);
                if (this.isFocused() && (System.currentTimeMillis() / 500 % 2 == 0)) {
                    float cursorX = NAME_X + layout.textWidth(font, value.substring(0, this.getCursorPosition()), NAME_TEXT);
                    float width = layout.fontPixels(NAME_TEXT) / (float) layout.px;
                    layout.fill(graphics, cursorX, textY - 0.5F, cursorX + width, textY + layout.textHeight(NAME_TEXT) + 0.5F, 0xFFC090FF);
                }
            }
        };
        renameField.setMaxLength(ServerboundCollectionEditPacket.MAX_NAME);
        renameField.setBordered(false);
        if (selected() != null) renameField.setValue(displayName(selected()));
        renameField.setEditable(selected() != null);
        addRenderableWidget(renameField);
    }

    // ===== Отрисовка =====

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        this.renderBackground(graphics, mouseX, mouseY, partialTicks);
        layout.blit(graphics, TEXTURE, 0, 0, IMAGE_WIDTH, IMAGE_HEIGHT, 256, 256);
        renameField.setEditable(selected() != null);
        renameField.render(graphics, mouseX, mouseY, partialTicks);

        // Заголовки панелей — в шапках над разделителями
        layout.centered(graphics, font, "§7§l" + tr("stats_title"), 33, 6.5F, TITLE_TEXT, 0xFFFFFFFF);
        layout.centered(graphics, font, "§7§l" + tr("army_title"), RIGHT_X + RIGHT_W / 2, 3, TITLE_TEXT, 0xFFFFFFFF);
        long bosses = records.stream().filter(ShadowRecord::isBoss).count();
        layout.centered(graphics, font, Component.translatable("gui.moon_dark.collection.limits",
                        records.size() - bosses, normalLimit, bosses, bossLimit).getString(),
                RIGHT_X + RIGHT_W / 2, 9.5F, SMALL_TEXT, 0xFFB8A8D0);

        renderWarriorList(graphics, mouseX, mouseY);
        renderWarriorStatistics(graphics);
        renderWarriorCenter(graphics);
        renderButtons(graphics, mouseX, mouseY);
        renderListTooltip(graphics, mouseX, mouseY);
    }

    /** Строка списка: заголовок класса ({@code index} −1) или воин {@code records.get(index)}; {@code y} — на странице. */
    private record Row(com.moonDark.entity.ShadowRole role, int index, float y) {
        float height() {
            return index < 0 ? HEADER_H : ROW_H;
        }
    }

    /** Страницы списка: воины по классам, внутри класса — порядок коллекции. */
    private final List<List<Row>> pages = new ArrayList<>();

    private void buildPages() {
        pages.clear();
        List<Row> page = new ArrayList<>();
        float y = 0;
        for (com.moonDark.entity.ShadowRole role : com.moonDark.entity.ShadowRole.values()) {
            boolean header = true;
            for (int i = 0; i < records.size(); i++) {
                if (role(records.get(i)) != role) continue;
                // Не влезает — новая страница, заголовок класса повторяется
                if (y + (header ? HEADER_H : 0) + ROW_H > LIST_H) {
                    pages.add(page);
                    page = new ArrayList<>();
                    y = 0;
                    header = true;
                }
                if (header) {
                    page.add(new Row(role, -1, y));
                    y += HEADER_H;
                    header = false;
                }
                page.add(new Row(role, i, y));
                y += ROW_H;
            }
        }
        if (!page.isEmpty()) pages.add(page);
    }

    private static com.moonDark.entity.ShadowRole role(ShadowRecord record) {
        return record.getRole() == null ? com.moonDark.entity.ShadowRole.UNASSIGNED : record.getRole();
    }

    private List<Row> pageRows() {
        if (pages.isEmpty()) return List.of();
        currentPage = Math.max(0, Math.min(currentPage, getMaxPage()));
        return pages.get(currentPage);
    }

    /** Воин под указателем: место в коллекции или −1. */
    private int rowAt(double mouseX, double mouseY) {
        for (Row row : pageRows()) {
            float y = ROW_Y + row.y();
            if (row.index() >= 0 && layout.inside(mouseX, mouseY, RIGHT_X, y, RIGHT_X + RIGHT_W, y + ROW_H)) return row.index();
        }
        return -1;
    }

    /** Подсказка над строкой списка: всё, чем одна тень отличается от другой того же вида. */
    private void renderListTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        int at = rowAt(mouseX, mouseY);
        if (at >= 0) {
            ShadowRecord r = records.get(at);
            List<Component> tip = new java.util.ArrayList<>();
            tip.add(Component.literal(marks(r) + "§f" + listName(r)));
            tip.add(Component.literal("§d" + tr("tip_rank", r.getCurrentRank(), r.getCurrentXP(), r.getXPForNextRank())));
            if (r.getRole() != null) tip.add(Component.literal("§b").append(r.getRole().displayName()));
            UiTheme.gap(tip);
            tip.add(Component.literal("§7" + tr("tip_record", r.getKillsCount(), r.getSummonCount(), (long) r.getTotalDamage())));
            if (r.isWorking() || !r.isReady() || r.hasEquipment()) UiTheme.gap(tip);
            if (r.isWorking()) tip.add(Component.literal("§3" + tr("tip_working")));
            if (!r.isReady()) tip.add(Component.literal("§c" + tr("tip_cooldown", r.getCooldownSeconds())));
            if (r.hasEquipment()) tip.add(Component.literal("§6" + tr("tip_equipped")));
            graphics.renderComponentTooltip(font, tip, mouseX, mouseY);
        }
    }

    private void renderButtons(GuiGraphics graphics, int mouseX, int mouseY) {
        boolean has = selected() != null;
        layout.button(graphics, font, tr("equipment"), FRAME_X0, BTN_Y, EQUIP_X1, BTN_Y + BTN_H, mouseX, mouseY, has, UiTheme.TITLE);
        String release = releaseArmedUntil > ticks ? tr("release_confirm") : tr("release");
        layout.dangerButton(graphics, font, release, RELEASE_X0, BTN_Y, FRAME_X1, BTN_Y + BTN_H, mouseX, mouseY, has);

        if (getMaxPage() > 0) {
            layout.button(graphics, font, "<<", RIGHT_X + 1, PAGE_Y, RIGHT_X + 14, PAGE_Y + PAGE_H, mouseX, mouseY, currentPage > 0, 0xFFFFFFFF);
            layout.button(graphics, font, ">>", RIGHT_X + RIGHT_W - 14, PAGE_Y, RIGHT_X + RIGHT_W - 1, PAGE_Y + PAGE_H, mouseX, mouseY,
                    currentPage < getMaxPage(), 0xFFFFFFFF);
            layout.centered(graphics, font, (currentPage + 1) + " / " + (getMaxPage() + 1), RIGHT_X + RIGHT_W / 2,
                    PAGE_Y + (PAGE_H - layout.textHeight(LIST_TEXT)) / 2, LIST_TEXT, 0xFFAAAAAA);
        }
    }

    private void renderWarriorList(GuiGraphics graphics, int mouseX, int mouseY) {
        if (records.isEmpty()) {
            layout.centered(graphics, font, "§7" + tr("empty"), RIGHT_X + RIGHT_W / 2, ROW_Y + 4, LIST_TEXT, 0xFFAAAAAA);
            return;
        }
        Player player = Minecraft.getInstance().player;
        float lineGap = layout.textHeight(LIST_TEXT) + 1;

        for (Row row : pageRows()) {
            float rowY = ROW_Y + row.y();
            if (row.index() < 0) {
                groupHeader(graphics, row.role(), rowY);
                continue;
            }
            ShadowRecord record = records.get(row.index());

            if (row.index() == selectedIndex) {
                layout.fill(graphics, RIGHT_X, rowY, RIGHT_X + RIGHT_W, rowY + ROW_H, 0x509B30FF);
            } else if (layout.inside(mouseX, mouseY, RIGHT_X, rowY, RIGHT_X + RIGHT_W, rowY + ROW_H)) {
                layout.fill(graphics, RIGHT_X, rowY, RIGHT_X + RIGHT_W, rowY + ROW_H, 0x20FFFFFF);
            }

            LivingEntity preview = previews.get(record);
            if (preview != null) {
                graphics.enableScissor(layout.ix(RIGHT_X), layout.iy(rowY), layout.ix(ROW_TEXT_X - 1), layout.iy(rowY + ROW_H));
                WarriorPreview.render(graphics, preview, layout.x(RIGHT_X + 5.5F), layout.y(rowY + ROW_H - 0.7F),
                        8.5F * layout.scale(), 30);
                graphics.disableScissor();
            }

            float textTop = rowY + (ROW_H - lineGap - layout.textHeight(LIST_TEXT)) / 2;
            String status = record.isReady() ? "§a" : "§c";
            float maxW = RIGHT_X + RIGHT_W - ROW_TEXT_X - 1;
            layout.text(graphics, font, marks(record) + status + listName(record), ROW_TEXT_X, textTop, LIST_TEXT, maxW, 0xFFFFFFFF);
            String stats = "§b" + roleGlyph(record) + "§d" + tr("rank_short", record.getCurrentRank()) + " §c❤" + (int) StatsCalculator.calculateHealthForRecord(record, player)
                    + " §6⚔" + (int) (StatsCalculator.calculateDamageForRecord(record, player) + gear(record, Attributes.ATTACK_DAMAGE))
                    + (record.isReady() ? "" : " §7⏱" + tr("seconds", record.getCooldownSeconds()));
            layout.text(graphics, font, stats, ROW_TEXT_X, textTop + lineGap, LIST_TEXT, maxW, 0xFFFFFFFF);
        }
    }

    /** «Мечники 3/5»: готовы к призыву из всех воинов класса. */
    private void groupHeader(GuiGraphics graphics, com.moonDark.entity.ShadowRole role, float y) {
        int all = 0, ready = 0;
        for (ShadowRecord r : records) {
            if (role(r) != role) continue;
            all++;
            if (r.isReady() && !r.isWorking()) ready++;
        }
        int color = UiTheme.role(role);
        layout.fill(graphics, RIGHT_X, y, RIGHT_X + RIGHT_W, y + HEADER_H - 0.5F, 0x60100818);
        layout.fill(graphics, RIGHT_X, y, RIGHT_X + 1, y + HEADER_H - 0.5F, color);
        String count = ready + "/" + all;
        float w = layout.textWidth(font, count, LIST_TEXT), ty = y + (HEADER_H - 0.5F - layout.textHeight(LIST_TEXT)) / 2;
        layout.text(graphics, font, "§l" + Component.translatable("shadow_role.moon_dark." + role.id() + ".many").getString(),
                RIGHT_X + 2.5F, ty, LIST_TEXT, RIGHT_W - w - 5, color);
        layout.text(graphics, font, count, RIGHT_X + RIGHT_W - 1 - w, ty, LIST_TEXT, w + 1, UiTheme.TEXT);
    }

    private void renderWarriorStatistics(GuiGraphics graphics) {
        ShadowRecord selected = selected();
        if (selected == null) {
            layout.text(graphics, font, "§8" + tr("pick"), LEFT_X, LEFT_BODY_Y + 2, BODY_TEXT, LEFT_W, 0xFFFFFFFF);
            return;
        }
        Player player = Minecraft.getInstance().player;
        float line = layout.textHeight(BODY_TEXT) + 1.2F;
        float gap = 1.5F;
        float y = LEFT_BODY_Y + 1;

        layout.text(graphics, font, "§5§l" + displayName(selected), LEFT_X, y, TITLE_TEXT, LEFT_W, 0xFFFFFFFF);
        y += layout.textHeight(TITLE_TEXT) + gap + 1;

        // Ранг, опыт и очки развития
        line(graphics, "§7" + tr("rank") + " " + XPCalculator.rankComponent(selected.getCurrentRank()).getString(), y);
        y += line;
        int xpForNext = selected.getXPForNextRank();
        if (xpForNext != -1) {
            line(graphics, "§7" + tr("xp") + " §f" + selected.getCurrentXP() + "§7/§f" + xpForNext, y);
            y += line;
            layout.fill(graphics, LEFT_X, y - 0.5F, LEFT_X + LEFT_W, y + 0.7F, 0xFF333333);
            layout.fill(graphics, LEFT_X, y - 0.5F, LEFT_X + LEFT_W * selected.getRankProgress(), y + 0.7F, 0xFF9B30FF);
            y += 1.5F;
        } else {
            line(graphics, "§7" + tr("xp") + " §f" + selected.getCurrentXP() + " §6§l(MAX)", y);
            y += line;
        }
        y += gap;

        // Итоговые характеристики (та же формула, что у призванного воина)
        double finalHealth = StatsCalculator.calculateHealthForRecord(selected, player);
        // Снаряжение (меч, броня) добавляется поверх: у призванного воина его дают надетые вещи
        double gearDamage = gear(selected, Attributes.ATTACK_DAMAGE);
        // Броня Кузни владений — вместе со снаряжением в скобках
        double gearArmor = gear(selected, Attributes.ARMOR) + com.moonDark.domain.DomainLogic.forgeArmor(player);
        double finalDamage = StatsCalculator.calculateDamageForRecord(selected, player) + gearDamage;
        line(graphics, "§7" + tr("health") + " §c❤ " + String.format("%.1f", finalHealth), y);
        y += line;
        line(graphics, "§7" + tr("damage") + " §6⚔ " + String.format("%.1f", finalDamage)
                + (gearDamage > 0 ? " §b(+" + fmtGear(gearDamage) + ")" : ""), y);
        y += line;
        // Броня и скорость — отдельными строками: вместе с прибавкой снаряжения в ширину панели не влезали
        line(graphics, "§7" + tr("armor") + " §f" + fmtGear(selected.getArmor() + gearArmor)
                + (gearArmor > 0 ? " §b(+" + fmtGear(gearArmor) + ")" : ""), y);
        y += line;
        line(graphics, "§7" + tr("speed") + " §b" + String.format("%.2f", selected.getMovementSpeed()), y);
        y += line + gap;

        // Откуда бонусы
        MonarchStats monarch = MonarchManager.getClientStats(player);
        // Компактно: с деревом «Легион» бонус Монарха доходит до +230% и в прежнем виде не влезал
        line(graphics, "§7" + tr("rank") + " §a⚔+" + pct(selected.getBonusDamage()) + "% ❤+" + pct(selected.getBonusHealth()) + "%", y);
        y += line;
        if (pct(monarch.getDamageBonus()) == pct(monarch.getHealthBonus())) {
            line(graphics, "§7" + tr("monarch") + " §a⚔❤+" + pct(monarch.getDamageBonus()) + "%", y);
        } else {
            // «Легион» качает урон и здоровье по-разному: строкой на каждое, иначе не влезает
            line(graphics, "§7" + tr("monarch") + " §a⚔+" + pct(monarch.getDamageBonus()) + "%", y);
            y += line;
            line(graphics, "§7" + tr("monarch") + " §a❤+" + pct(monarch.getHealthBonus()) + "%", y);
        }
        y += line;
        line(graphics, "§8" + tr("base") + " ❤ " + (int) selected.getMaxHealth() + "  ⚔ " + String.format("%.1f", selected.getAttackDamage()), y);
        y += line + gap;

        // Статистика и состояние
        // Отдельными строками: по-русски «Убийств … Призывов …» в одну строку не влезали
        line(graphics, "§7" + tr("kills") + " §f" + selected.getTotalKills(), y);
        y += line;
        line(graphics, "§7" + tr("summons") + " §f" + selected.getSummonCount(), y);
        y += line;
        line(graphics, "§7" + tr("damage_dealt") + " §f" + selected.getTotalDamage(), y);
        y += line + gap;
        // Работает во владениях — в призыв не идёт, перезарядка не важна
        if (selected.isWorking()) {
            line(graphics, "§d§l" + tr("working"), y);
            return;
        }
        line(graphics, selected.isReady() ? "§a§l" + tr("ready")
                : "§c§l" + tr("cooldown") + " §f" + tr("seconds", selected.getCooldownSeconds()), y);
    }

    private void line(GuiGraphics graphics, String text, float y) {
        layout.text(graphics, font, text, LEFT_X, y, BODY_TEXT, LEFT_W, 0xFFFFFFFF);
    }

    /** Прибавка надетых вещей воина к атрибуту. */
    private static double gear(ShadowRecord record, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute) {
        var level = Minecraft.getInstance().level;
        return level == null ? 0 : com.moonDark.army.WarriorEquipment.bonus(record, attribute, level.registryAccess());
    }

    private static String fmtGear(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.format("%.1f", value);
    }

    private static int pct(double value) {
        return (int) Math.round(value * 100);
    }

    private void renderWarriorCenter(GuiGraphics graphics) {
        ShadowRecord selected = selected();
        if (selected == null) return;
        LivingEntity preview = previews.get(selected);
        if (preview == null) return;
        // Модель — только внутри центральной рамки, даже если модель мода больше своего хитбокса
        graphics.enableScissor(layout.ix(FRAME_X0), layout.iy(FRAME_Y0), layout.ix(FRAME_X1), layout.iy(FRAME_Y1));
        podium(graphics);
        WarriorPreview.render(graphics, preview, layout.x(MODEL_X), layout.y(MODEL_FEET_Y), MODEL_HEIGHT * layout.scale(), 45);
        graphics.disableScissor();
    }

    /** Светлый круг под ногами и фиолетовый ореол за моделью: тёмная тень не сливается с фоном. */
    private void podium(GuiGraphics graphics) {
        for (int i = 6; i >= 1; i--) ellipse(graphics, MODEL_X, MODEL_FEET_Y - 20, 9 + i * 4.5F, 10 + i * 4.5F, 0x129A5CF0);
        float y = MODEL_FEET_Y + 1;
        for (int i = 4; i >= 1; i--) ellipse(graphics, MODEL_X, y, 22 + i * 2.2F, 5 + i * 1.1F, 0x229A5CF0);
        ellipse(graphics, MODEL_X, y + 1.2F, 22, 5.2F, 0xFF4A3560);
        ellipse(graphics, MODEL_X, y, 22, 5, 0xFFB8A4D8);
        ellipse(graphics, MODEL_X, y, 20, 4.3F, 0xFFD8CCEC);
    }

    /** Эллипс полосками в полпикселя холста. */
    private void ellipse(GuiGraphics graphics, float cx, float cy, float rx, float ry, int color) {
        for (float y = -ry; y < ry; y += 0.5F) {
            float t = (y + 0.25F) / ry, half = rx * (float) Math.sqrt(Math.max(0, 1 - t * t));
            layout.fill(graphics, cx - half, cy + y, cx + half, cy + y + 0.5F, color);
        }
    }

    // ===== Данные =====

    private static String tr(String key, Object... args) {
        return Component.translatable("gui.moon_dark.collection." + key, args).getString();
    }

    /** Имя в списке: одинаковые тени получают порядковый номер «#2» — по порядку в коллекции. */
    private String listName(ShadowRecord record) {
        String name = displayName(record);
        int same = 0, ordinal = 0;
        for (ShadowRecord r : records) {
            if (!displayName(r).equals(name)) continue;
            same++;
            if (r == record) ordinal = same;
        }
        return same > 1 ? name + " §7#" + ordinal : name;
    }

    /** Пометки перед именем: избранный, командир, работает во владениях. */
    private static String marks(ShadowRecord record) {
        StringBuilder sb = new StringBuilder();
        if (record.isFavorite()) sb.append("§e★");
        if (record.isCommander()) sb.append("§6⚑");
        if (record.isWorking()) sb.append("§3⚒");
        return sb.isEmpty() ? "" : sb.append(' ').toString();
    }

    private static String roleGlyph(ShadowRecord record) {
        com.moonDark.entity.ShadowRole role = record.getRole();
        return role == null || role == com.moonDark.entity.ShadowRole.UNASSIGNED ? "" : UiTheme.roleGlyph(role) + " ";
    }

    static String displayName(ShadowRecord record) {
        return record.displayName().getString().replaceAll(".*\\.", "").replace("_", " ");
    }

    @Nullable
    private ShadowRecord selected() {
        return selectedIndex >= 0 && selectedIndex < records.size() ? records.get(selectedIndex) : null;
    }

    public int recordCount() {
        return records.size();
    }

    /** Выбрать воина (и для сценариев проверки). */
    public void select(int index) {
        if (index < 0 || index >= records.size()) return;
        if (renameField != null && selected() != null) saveNameFromField();
        selectedIndex = index;
        for (int p = 0; p < pages.size(); p++) {
            for (Row row : pages.get(p)) if (row.index() == index) currentPage = p;
        }
        releaseArmedUntil = -1;
        if (renameField != null) renameField.setValue(displayName(records.get(index)));
    }

    /** Переименование уходит на сервер: там хранится коллекция (клиентская копия — только для показа). */
    private void saveNameFromField() {
        ShadowRecord selected = selected();
        if (selected == null) return;
        String newName = renameField.getValue().strip();
        if (!newName.isEmpty() && !newName.equals(displayName(selected))) {
            selected.rename(newName); // сразу в окне, сервер подтвердит синхронизацией
            send(ServerboundCollectionEditPacket.Action.RENAME, selected.getId(), newName);
        }
    }

    private static void send(ServerboundCollectionEditPacket.Action action, String recordId, String arg) {
        PacketDistributor.sendToServer(new ServerboundCollectionEditPacket(action, recordId, arg));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (renameField.isFocused() && !renameField.isMouseOver(mouseX, mouseY)) renameField.setFocused(false);

        int at = rowAt(mouseX, mouseY);
        if (at >= 0) {
            select(at);
            return true;
        }
        if (getMaxPage() > 0) {
            if (layout.inside(mouseX, mouseY, RIGHT_X + 1, PAGE_Y, RIGHT_X + 14, PAGE_Y + PAGE_H) && currentPage > 0) {
                currentPage--;
                return true;
            }
            if (layout.inside(mouseX, mouseY, RIGHT_X + RIGHT_W - 14, PAGE_Y, RIGHT_X + RIGHT_W - 1, PAGE_Y + PAGE_H)
                    && currentPage < getMaxPage()) {
                currentPage++;
                return true;
            }
        }
        ShadowRecord selected = selected();
        if (selected == null) return false;
        if (layout.inside(mouseX, mouseY, FRAME_X0, BTN_Y, EQUIP_X1, BTN_Y + BTN_H)) {
            openEquipment();
            return true;
        }
        if (layout.inside(mouseX, mouseY, RELEASE_X0, BTN_Y, FRAME_X1, BTN_Y + BTN_H)) {
            if (releaseArmedUntil > ticks) {
                releaseWarrior();
            } else {
                releaseArmedUntil = ticks + 60; // второе нажатие в течение 3 секунд
            }
            return true;
        }
        return false;
    }

    /** Окно снаряжения выбранного воина: его открывает сервер (и для сценариев проверки). */
    public void openEquipment() {
        ShadowRecord selected = selected();
        if (selected == null) return;
        saveNameFromField();
        send(ServerboundCollectionEditPacket.Action.OPEN_EQUIPMENT, selected.getId(), "");
    }

    /** Отпустить воина навсегда: запись удаляет сервер (снаряжение вернётся игроку), окно обновится по синхронизации. */
    private void releaseWarrior() {
        ShadowRecord selected = selected();
        if (selected == null) return;
        send(ServerboundCollectionEditPacket.Action.RELEASE, selected.getId(), "");
        renameField.setValue("");
        selectedIndex = -1;
        releaseArmedUntil = -1;
    }

    /**
     * Перезарядка идёт и при открытом окне: между синхронизациями тикаем клиентскую копию,
     * а новая коллекция с сервера (КД, опыт, отпущенный воин) подхватывается сразу.
     */
    @Override
    public void tick() {
        super.tick();
        ticks++;
        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        CompoundTag tag = player.getPersistentData().getCompound("ShadowArmy");
        if (tag != loadedArmy) {
            reloadRecords(player, tag);
        } else {
            records.forEach(ShadowRecord::tickCooldown);
        }
    }

    private void reloadRecords(Player player, CompoundTag tag) {
        ShadowRecord was = selected();
        String selectedId = was != null ? was.getId() : null;
        ShadowArmy army = ArmyManager.getClientArmy(player);
        loadedArmy = tag;
        bossLimit = army.getMaxBossCollectionSize();
        normalLimit = army.getMaxCollectionSize();
        records = army.getRecordsAsList();
        buildPages();
        selectedIndex = -1;
        for (int i = 0; selectedId != null && i < records.size(); i++) {
            if (records.get(i).getId().equals(selectedId)) selectedIndex = i;
        }
        // Снаряжение могло смениться: модели пересоздаются
        previews.retain(id -> false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        saveNameFromField();
        super.onClose();
    }

    private int getMaxPage() {
        return Math.max(0, pages.size() - 1);
    }
}
