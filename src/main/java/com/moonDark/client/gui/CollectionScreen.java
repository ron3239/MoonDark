package com.moonDark.client.gui;

import com.moonDark.MoonDark;
import com.moonDark.entity.ModEntities;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.entity.ShadowEntityFactory;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import com.moonDark.stats.ShadowRecord;
import com.moonDark.utils.StatsCalculator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import com.moonDark.network.ServerboundCollectionEditPacket;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.resources.ResourceLocation;
import com.moonDark.hackvisual.ShadowMark;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;


public class CollectionScreen extends Screen {

    private static final Component TITLE = Component.translatable("gui.moon_dark.collection");

    private static final ResourceLocation TEXTURE =
            ResourceLocation.parse(MoonDark.MOD_ID + ":textures/gui/collection_gui.png");

    /*
     * Вся раскладка задана в пикселях текстуры (223×118) и умножается на общий масштаб окна.
     * Раньше рамка была растянута в 4,5 раза, а текст и кнопки стояли в экранных координатах
     * обычного размера: надписи выходили мелкими и наезжали на рамку, а при масштабе интерфейса
     * больше 1 окно не помещалось на экран.
     */
    private static final int IMAGE_WIDTH = 223;
    private static final int IMAGE_HEIGHT = 118;
    private static final float MAX_SCALE = 6.0F;

    // Левая панель (характеристики)
    private static final float LEFT_X = 5, LEFT_W = 56, LEFT_BODY_Y = 19;
    // Поле имени и центральная рамка с моделью
    private static final float NAME_X = 74, NAME_Y = 3, NAME_W = 76, NAME_H = 11;
    private static final int FRAME_X0 = 72, FRAME_Y0 = 20, FRAME_X1 = 151, FRAME_Y1 = 96;
    private static final float MODEL_X = 111.5F, MODEL_FEET_Y = 79, MODEL_SIZE = 22;
    // Правая панель (список)
    private static final float RIGHT_X = 158, RIGHT_W = 61, ROW_Y = 18, ROW_H = 10, ROW_TEXT_X = 170;
    private static final int ITEMS_PER_PAGE = 8;

    // Размер текста относительно масштаба окна
    private static final float TITLE_TEXT = 0.45F;
    private static final float BODY_TEXT = 0.45F;
    private static final float LIST_TEXT = 0.4F;
    private static final float SMALL_TEXT = 0.32F;

    private int leftPos;
    private int topPos;
    /** Экранных единиц на пиксель текстуры: подбирается под размер окна игры. */
    private float scale = 4.5F;

    List<ShadowRecord> records;
    private final Map<String, LivingEntity> entityCache = new HashMap<>();

    private int selectedIndex = -1;
    /** Тег коллекции, из которого построен список: новый тег — пришла синхронизация. */
    private net.minecraft.nbt.CompoundTag loadedArmy;
    private int normalLimit;
    private int bossLimit;
    private EditBox renameField;
    private CustomButton releaseButton;
    private CustomButton prevPageButton;
    private CustomButton nextPageButton;

    private int currentPage = 0;

    public CollectionScreen() {
        super(TITLE);
    }

    @Override
    protected void init() {
        super.init();

        float fit = Math.min((this.width - 8) / (float) IMAGE_WIDTH, (this.height - 8) / (float) IMAGE_HEIGHT);
        this.scale = Math.max(1.0F, Math.min(MAX_SCALE, (float) Math.floor(fit * 4) / 4));
        this.leftPos = (this.width - Math.round(IMAGE_WIDTH * scale)) / 2;
        this.topPos = (this.height - Math.round(IMAGE_HEIGHT * scale)) / 2;

        Player player = Minecraft.getInstance().player;
        if (this.records == null) this.records = new ArrayList<>();
        reloadRecords(player, player.getPersistentData().getCompound("ShadowArmy"));

        // ===== Поле для ввода имени =====
        float nameText = BODY_TEXT * scale;
        renameField = new EditBox(font, gx(NAME_X), gy(NAME_Y), size(NAME_W), size(NAME_H), Component.translatable("gui.moon_dark.collection.new_name")) {
            @Override
            public void setFocused(boolean focused) {
                boolean wasFocused = this.isFocused();
                super.setFocused(focused);
                if (wasFocused && !focused) {
                    saveNameFromField();
                }
            }

            @Override
            public void onClick(double mouseX, double mouseY) {
                // Текст нарисован крупнее шрифта: переводим точку клика в его масштаб
                super.onClick(this.getX() + (mouseX - this.getX()) / nameText, mouseY);
            }

            @Override
            public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                String value = this.getValue();
                boolean hasSelection = selected() != null;
                String shown = value.isEmpty() && !this.isFocused()
                        ? tr(hasSelection ? "new_name" : "pick_hint")
                        : value;
                int color = value.isEmpty() && !this.isFocused() ? 0x888888 : 0xB070FF;
                float textY = this.getY() + (this.getHeight() - 8 * nameText) / 2;
                drawScaled(graphics, shown, this.getX(), textY, nameText, color);

                if (this.isFocused() && (System.currentTimeMillis() / 500 % 2 == 0)) {
                    int cursorX = this.getX() + Math.round(font.width(value.substring(0, this.getCursorPosition())) * nameText);
                    graphics.fill(cursorX, Math.round(textY) - 1, cursorX + Math.max(1, Math.round(nameText)),
                            Math.round(textY + 8 * nameText), 0xFFB070FF);
                }
            }
        };
        renameField.setMaxLength(32);
        renameField.setBordered(false);
        renameField.setTextColor(0xB070FF);
        if (selected() != null) renameField.setValue(selected().getName()); // после смены размера окна
        addRenderableWidget(renameField);

        // ===== «Отпустить» — под центральной рамкой =====
        releaseButton = CustomButton.customBuilder(Component.literal("§c" + tr("release")), btn -> releaseWarrior())
                .bounds(gx(88), gy(100), size(47), size(13))
                .textureSize(32, 19)
                .build();
        releaseButton.setTextScale(BODY_TEXT * scale);
        addRenderableWidget(releaseButton);

        // ===== Страницы списка — внизу правой панели =====
        prevPageButton = CustomButton.customBuilder(Component.literal("<<"), btn -> {
                    if (currentPage > 0) currentPage--;
                })
                .bounds(gx(RIGHT_X + 1), gy(101), size(13), size(10))
                .textureSize(32, 19)
                .build();
        prevPageButton.setTextScale(LIST_TEXT * scale);
        addRenderableWidget(prevPageButton);

        nextPageButton = CustomButton.customBuilder(Component.literal(">>"), btn -> {
                    if (currentPage < getMaxPage()) currentPage++;
                })
                .bounds(gx(RIGHT_X + RIGHT_W - 14), gy(101), size(13), size(10))
                .textureSize(32, 19)
                .build();
        nextPageButton.setTextScale(LIST_TEXT * scale);
        addRenderableWidget(nextPageButton);
        updateWidgets();
    }

    // ===== Перевод из пикселей текстуры в экранные единицы =====

    private int gx(float texX) {
        return this.leftPos + Math.round(texX * scale);
    }

    private int gy(float texY) {
        return this.topPos + Math.round(texY * scale);
    }

    private int size(float tex) {
        return Math.round(tex * scale);
    }

    private void drawScaled(GuiGraphics graphics, String text, float x, float y, float textScale, int color) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(textScale, textScale, 1.0F);
        graphics.drawString(font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    /**
     * Строка в пикселях текстуры: не выходит за {@code maxWidth} — сначала чуть ужимается,
     * а если и так не влезает, обрезается многоточием.
     */
    private void text(GuiGraphics graphics, String text, float texX, float texY, float relScale, float maxWidth, int color) {
        float textScale = relScale * scale;
        float max = maxWidth * scale;
        int width = font.width(text);
        if (width * textScale > max) {
            textScale = Math.max(textScale * 0.8F, max / width);
            if (width * textScale > max) {
                text = font.plainSubstrByWidth(text, (int) (max / textScale) - font.width("…")) + "…";
            }
        }
        drawScaled(graphics, text, leftPos + texX * scale, topPos + texY * scale, textScale, color);
    }

    private void centered(GuiGraphics graphics, String text, float centerTexX, float texY, float relScale, int color) {
        float textScale = relScale * scale;
        drawScaled(graphics, text, leftPos + centerTexX * scale - font.width(text) * textScale / 2,
                topPos + texY * scale, textScale, color);
    }

    private static String tr(String key, Object... args) {
        return Component.translatable("gui.moon_dark.collection." + key, args).getString();
    }

    @Nullable
    private ShadowRecord selected() {
        return records != null && selectedIndex >= 0 && selectedIndex < records.size() ? records.get(selectedIndex) : null;
    }

    /** Кнопки и поле имени доступны только при выбранном воине / нужной странице. */
    private void updateWidgets() {
        boolean hasSelection = selected() != null;
        releaseButton.active = hasSelection;
        renameField.setEditable(hasSelection);
        prevPageButton.visible = nextPageButton.visible = getMaxPage() > 0;
        prevPageButton.active = currentPage > 0;
        nextPageButton.active = currentPage < getMaxPage();
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        this.renderBackground(graphics, mouseX, mouseY, partialTicks);
        updateWidgets();

        graphics.pose().pushPose();
        graphics.pose().translate(this.leftPos, this.topPos, 0);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.blit(TEXTURE, 0, 0, 0, 0, IMAGE_WIDTH, IMAGE_HEIGHT, 256, 256);
        graphics.pose().popPose();

        for (net.minecraft.client.gui.components.Renderable renderable : this.renderables) {
            renderable.render(graphics, mouseX, mouseY, partialTicks);
        }

        // Заголовки панелей — в шапках над разделителями
        centered(graphics, "§7§l" + tr("stats_title"), 33, 6.5F, TITLE_TEXT, 0xFFFFFF);
        centered(graphics, "§7§l" + tr("army_title"), RIGHT_X + RIGHT_W / 2, 3, TITLE_TEXT, 0xFFFFFF);
        // Лимиты коллекции: обычные воины и боссы отдельно (правки 2, п. 13)
        long bosses = records.stream().filter(ShadowRecord::isBoss).count();
        String limits = Component.translatable("gui.moon_dark.collection.limits",
                records.size() - bosses, normalLimit, bosses, bossLimit).getString();
        centered(graphics, limits, RIGHT_X + RIGHT_W / 2, 9.5F, SMALL_TEXT, 0xFFB8A8D0);

        renderWarriorList(graphics, mouseX, mouseY);
        renderWarriorStatistics(graphics);
        renderWarriorCenter(graphics);
        renderPagination(graphics);
    }

    private void renderWarriorList(GuiGraphics graphics, int mouseX, int mouseY) {
        if (records == null || records.isEmpty()) {
            centered(graphics, "§7" + tr("empty"), RIGHT_X + RIGHT_W / 2, ROW_Y + 4, LIST_TEXT, 0xAAAAAA);
            return;
        }

        List<ShadowRecord> pageRecords = getCurrentPageRecords();
        Player player = Minecraft.getInstance().player;
        float lineGap = 10 * LIST_TEXT;

        for (int i = 0; i < pageRecords.size(); i++) {
            ShadowRecord record = pageRecords.get(i);
            float rowY = ROW_Y + i * ROW_H;
            int x0 = gx(RIGHT_X), y0 = gy(rowY), x1 = gx(RIGHT_X + RIGHT_W), y1 = gy(rowY + ROW_H);

            // Подсветка выбранной строки и строки под курсором
            if (currentPage * ITEMS_PER_PAGE + i == selectedIndex) {
                graphics.fill(x0, y0, x1, y1, 0x509B30FF);
            } else if (mouseX >= x0 && mouseX < x1 && mouseY >= y0 && mouseY < y1) {
                graphics.fill(x0, y0, x1, y1, 0x20FFFFFF);
            }

            // Модель — в своей ячейке слева
            LivingEntity previewEntity = createEntityFromRecord(record);
            if (previewEntity != null) {
                graphics.enableScissor(x0, y0, gx(ROW_TEXT_X - 1), y1);
                InventoryScreen.renderEntityInInventory(
                        graphics,
                        gx(RIGHT_X + 5.5F),
                        gy(rowY + ROW_H - 0.7F),
                        fitScale(previewEntity, 4.7F * scale),
                        new Vector3f(0, 0, 0),
                        new Quaternionf().rotateY((float) Math.toRadians(30)).rotateX((float) Math.toRadians(180F)),
                        null,
                        previewEntity
                );
                graphics.disableScissor();
            }

            // Строка 1 — имя, строка 2 — здоровье, урон и перезарядка
            float textTop = rowY + (ROW_H - lineGap - 8 * LIST_TEXT) / 2;
            String status = record.isReady() ? "§a" : "§c";
            text(graphics, status + displayName(record), ROW_TEXT_X, textTop, LIST_TEXT, RIGHT_X + RIGHT_W - ROW_TEXT_X, 0xFFFFFF);

            double finalHealth = player != null ? StatsCalculator.calculateHealthForRecord(record, player) : record.getTotalHealth();
            double finalDamage = player != null ? StatsCalculator.calculateDamageForRecord(record, player)
                    : record.getAttackDamage() * (1 + record.getBonusDamage());
            String stats = "§c❤" + (int) finalHealth + " §6⚔" + (int) finalDamage
                    + (record.isReady() ? "" : " §7⏱" + tr("seconds", record.getCooldownSeconds()));
            text(graphics, stats, ROW_TEXT_X, textTop + lineGap, LIST_TEXT, RIGHT_X + RIGHT_W - ROW_TEXT_X, 0xFFFFFF);
        }
    }

    private static String displayName(ShadowRecord record) {
        return record.getName().replaceAll(".*\\.", "").replace("_", " ");
    }

    private void renderWarriorStatistics(GuiGraphics graphics) {
        ShadowRecord selected = selected();
        if (selected == null) {
            text(graphics, "§8" + tr("pick"), LEFT_X, LEFT_BODY_Y + 2, BODY_TEXT, LEFT_W, 0xFFFFFF);
            return;
        }
        Player player = Minecraft.getInstance().player;
        float line = 10 * BODY_TEXT;
        float gap = 2;
        float y = LEFT_BODY_Y + 1;

        text(graphics, "§5§l" + displayName(selected), LEFT_X, y, TITLE_TEXT, LEFT_W, 0xFFFFFF);
        y += 10 * TITLE_TEXT + gap;

        // Ранг и опыт
        text(graphics, "§7" + tr("rank") + " " + com.moonDark.utils.XPCalculator.rankComponent(selected.getCurrentRank()).getString(), LEFT_X, y, BODY_TEXT, LEFT_W, 0xFFFFFF);
        y += line;
        int xpForNext = selected.getXPForNextRank();
        if (xpForNext != -1) {
            text(graphics, "§7" + tr("xp") + " §f" + selected.getCurrentXP() + "§7/§f" + xpForNext, LEFT_X, y, BODY_TEXT, LEFT_W, 0xFFFFFF);
            y += line;
            int barX = gx(LEFT_X), barY = gy(y), barW = size(LEFT_W), barH = Math.max(2, size(1.2F));
            graphics.fill(barX, barY, barX + barW, barY + barH, 0xFF333333);
            graphics.fill(barX, barY, barX + (int) (barW * selected.getRankProgress()), barY + barH, 0xFF9B30FF);
            y += 2.2F;
        } else {
            text(graphics, "§7" + tr("xp") + " §f" + selected.getCurrentXP() + " §6§l(MAX)", LEFT_X, y, BODY_TEXT, LEFT_W, 0xFFFFFF);
            y += line;
        }
        y += gap;

        // Итоговые характеристики
        double warriorBonusDamage = selected.getBonusDamage();
        double warriorBonusHealth = selected.getBonusHealth();
        MonarchStats monarch = player != null ? MonarchManager.getClientStats(player) : null;
        double monarchBonusDamage = monarch != null ? monarch.getDamageBonus() : 0;
        double monarchBonusHealth = monarch != null ? monarch.getHealthBonus() : 0;
        double finalDamage = selected.getAttackDamage() * (1 + warriorBonusDamage) * (1 + monarchBonusDamage);
        double finalHealth = selected.getMaxHealth() * (1 + warriorBonusHealth) * (1 + monarchBonusHealth);
        double totalBonus = (1 + warriorBonusDamage) * (1 + monarchBonusDamage) - 1;

        text(graphics, "§7" + tr("health") + " §c❤ " + String.format("%.1f", finalHealth), LEFT_X, y, BODY_TEXT, LEFT_W, 0xFFFFFF);
        y += line;
        text(graphics, "§7" + tr("damage") + " §6⚔ " + String.format("%.1f", finalDamage), LEFT_X, y, BODY_TEXT, LEFT_W, 0xFFFFFF);
        y += line;
        text(graphics, "§7" + tr("speed") + " §b" + String.format("%.1f", selected.getMovementSpeed())
                + "  §7" + tr("armor") + " §f" + (int) selected.getArmor(), LEFT_X, y, BODY_TEXT, LEFT_W, 0xFFFFFF);
        y += line + gap;

        // Откуда бонусы
        text(graphics, "§7" + tr("rank") + " §a+" + (int) (warriorBonusDamage * 100) + "% ⚔ +" + (int) (warriorBonusHealth * 100) + "% ❤",
                LEFT_X, y, BODY_TEXT, LEFT_W, 0xFFFFFF);
        y += line;
        if (monarch != null) {
            text(graphics, "§7" + tr("monarch") + " §a+" + (int) (monarchBonusDamage * 100) + "% ⚔ +"
                    + (int) (monarchBonusHealth * 100) + "% ❤", LEFT_X, y, BODY_TEXT, LEFT_W, 0xFFFFFF);
            y += line;
        }
        text(graphics, "§7" + tr("total_bonus") + " §d+" + (int) (totalBonus * 100) + "%", LEFT_X, y, BODY_TEXT, LEFT_W, 0xFFFFFF);
        y += line;
        text(graphics, "§8" + tr("base") + " ❤ " + (int) selected.getMaxHealth() + "  ⚔ " + String.format("%.1f", selected.getAttackDamage()),
                LEFT_X, y, BODY_TEXT, LEFT_W, 0xFFFFFF);
        y += line + gap;

        // Статистика
        text(graphics, "§7" + tr("summons") + " §f" + selected.getSummonCount(), LEFT_X, y, BODY_TEXT, LEFT_W, 0xFFFFFF);
        y += line;
        text(graphics, "§7" + tr("kills") + " §f" + selected.getTotalKills(), LEFT_X, y, BODY_TEXT, LEFT_W, 0xFFFFFF);
        y += line;
        text(graphics, "§7" + tr("damage_dealt") + " §f" + selected.getTotalDamage(), LEFT_X, y, BODY_TEXT, LEFT_W, 0xFFFFFF);
        y += line + gap;

        // Статус
        String status = selected.isReady() ? "§a§l" + tr("ready") : "§c§l" + tr("cooldown") + " §f" + tr("seconds", selected.getCooldownSeconds());
        text(graphics, status, LEFT_X, y, BODY_TEXT, LEFT_W, 0xFFFFFF);
    }

    private void renderWarriorCenter(GuiGraphics graphics) {
        ShadowRecord selected = selected();
        if (selected == null) return;
        LivingEntity previewEntity = createEntityFromRecord(selected);
        if (previewEntity == null) return;

        // Модель — только внутри центральной рамки, даже если модель мода больше своего хитбокса
        graphics.enableScissor(gx(FRAME_X0), gy(FRAME_Y0), gx(FRAME_X1), gy(FRAME_Y1));
        //TODO слежка за мышью использовать renderEntityInInventoryFollowsMouse
        InventoryScreen.renderEntityInInventory(
                graphics,
                gx(MODEL_X),
                gy(MODEL_FEET_Y),
                fitScale(previewEntity, MODEL_SIZE * scale),
                new Vector3f(0, 0, 0),
                new Quaternionf().rotateY((float) Math.toRadians(45)).rotateX((float) Math.toRadians(180F)),
                null,
                previewEntity
        );
        graphics.disableScissor();
    }

    /**
     * Модель для списка и центра: настоящий моб из записи (тип и облик на момент взлома),
     * перекрашенный в тень (метка {@link ShadowMark}). Для старых записей и удалённых модов — шаблон MoonDark.
     */
    @Nullable
    private LivingEntity createEntityFromRecord(ShadowRecord record) {
        Level level = Minecraft.getInstance().level;
        if (level == null) return null;
        return entityCache.computeIfAbsent(record.getId(), id -> {
            LivingEntity entity = createOriginal(record, level);
            if (entity == null) entity = ShadowEntityFactory.createPreviewEntity(record, level);
            if (entity instanceof Mob mob) mob.setNoAi(true);
            entity.setInvulnerable(true);
            entity.setPos(0, -1000, 0);
            return entity;
        });
    }

    @Nullable
    private static LivingEntity createOriginal(ShadowRecord record, Level level) {
        if (record.getSourceType() == null || record.getSourceNbt() == null) return null;
        Optional<EntityType<?>> type = EntityType.byString(record.getSourceType());
        if (type.isEmpty()) return null;
        try {
            Entity entity = type.get().create(level);
            if (!(entity instanceof LivingEntity living)) return null;
            living.load(record.getSourceNbt().copy());
            // Размер мог зависеть от загруженных данных (возраст дракона): хитбокс по ним
            living.refreshDimensions();
            living.setData(ShadowMark.MARK, true);
            return living;
        } catch (RuntimeException e) {
            MoonDark.LOGGER.warn("Коллекция: модель {} не создаётся, показываю шаблон", record.getSourceType(), e);
            return null;
        }
    }

    /**
     * Размер модели по её габаритам: гаст и равагер помещаются в ту же рамку, что и зомби,
     * а курица и чешуйница — заметно крупнее, но не во всю рамку.
     */
    private static float fitScale(LivingEntity entity, float size) {
        // Модель бывает больше хитбокса (драконы): учитываем и рамку отсечения рендера
        var cull = entity.getBoundingBoxForCulling();
        float extent = (float) Math.max(Math.max(entity.getBbHeight(), entity.getBbWidth()),
                Math.max(cull.getYsize(), Math.max(cull.getXsize(), cull.getZsize())));
        float factor = 1.8F / Math.max(extent, 0.1F);
        if (extent > 3.0F) factor *= 0.75F; // у крупных мобов модель обычно длиннее хитбокса (хвосты, крылья)
        return size * Math.max(0.02F, Math.min(1.6F, factor));
    }

    public int recordCount() {
        return records == null ? 0 : records.size();
    }

    /** Выбрать воина (для сценариев проверки). */
    public void select(int index) {
        if (records != null && index >= 0 && index < records.size()) {
            selectedIndex = index;
            currentPage = index / ITEMS_PER_PAGE;
            if (renameField != null) renameField.setValue(records.get(index).getName());
        }
    }

    /** Переименование уходит на сервер: там хранится коллекция (клиентская копия — только для показа). */
    private void saveNameFromField() {
        if (selectedIndex >= 0 && selectedIndex < records.size()) {
            String newName = renameField.getValue().strip();
            ShadowRecord selected = records.get(selectedIndex);
            if (!newName.isEmpty() && !newName.equals(selected.getName())) {
                selected.rename(newName); // сразу в окне, сервер подтвердит синхронизацией
                PacketDistributor.sendToServer(new ServerboundCollectionEditPacket(
                        ServerboundCollectionEditPacket.Action.RENAME, selected.getId(), newName));
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        List<ShadowRecord> pageRecords = getCurrentPageRecords();
        for (int i = 0; i < pageRecords.size(); i++) {
            float rowY = ROW_Y + i * ROW_H;
            if (mouseX >= gx(RIGHT_X) && mouseX < gx(RIGHT_X + RIGHT_W) && mouseY >= gy(rowY) && mouseY < gy(rowY + ROW_H)) {
                saveNameFromField();
                selectedIndex = currentPage * ITEMS_PER_PAGE + i;
                renameField.setValue(pageRecords.get(i).getName());
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** Отпустить воина навсегда: запись удаляет сервер, окно обновится по синхронизации. */
    private void releaseWarrior() {
        if (selectedIndex >= 0 && selectedIndex < records.size()) {
            ShadowRecord selected = records.get(selectedIndex);
            PacketDistributor.sendToServer(new ServerboundCollectionEditPacket(
                    ServerboundCollectionEditPacket.Action.RELEASE, selected.getId(), ""));
            renameField.setValue("");
            selectedIndex = -1;
        }
    }

    /**
     * Перезарядка идёт и при открытом окне: между синхронизациями тикаем клиентскую копию,
     * а новая коллекция с сервера (КД, опыт, отпущенный воин) подхватывается сразу.
     */
    @Override
    public void tick() {
        super.tick();
        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        net.minecraft.nbt.CompoundTag tag = player.getPersistentData().getCompound("ShadowArmy");
        if (tag != loadedArmy) {
            reloadRecords(player, tag);
        } else if (records != null) {
            records.forEach(ShadowRecord::tickCooldown);
        }
    }

    private void reloadRecords(Player player, net.minecraft.nbt.CompoundTag tag) {
        String selectedId = selectedIndex >= 0 && selectedIndex < records.size() ? records.get(selectedIndex).getId() : null;
        ShadowArmy army = ArmyManager.getClientArmy(player);
        loadedArmy = tag;
        bossLimit = army.getMaxBossCollectionSize();
        normalLimit = army.getMaxCollectionSize();
        records = army.getRecordsAsList();
        selectedIndex = -1;
        for (int i = 0; selectedId != null && i < records.size(); i++) {
            if (records.get(i).getId().equals(selectedId)) selectedIndex = i;
        }
        entityCache.keySet().removeIf(id -> army.getFromCollection(id) == null);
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

    /**
     * Получить максимальное количество страниц
     */
    private int getMaxPage() {
        if (records == null || records.isEmpty()) return 0;
        return (int) Math.ceil(records.size() / (double) ITEMS_PER_PAGE) - 1;
    }

    /**
     * Получить список записей на текущей странице
     */
    private List<ShadowRecord> getCurrentPageRecords() {
        if (records == null || records.isEmpty()) return new ArrayList<>();

        int start = currentPage * ITEMS_PER_PAGE;
        int end = Math.min(start + ITEMS_PER_PAGE, records.size());

        if (start >= records.size()) {
            currentPage = getMaxPage();
            return getCurrentPageRecords();
        }

        return records.subList(start, end);
    }

    /** Номер страницы между кнопками «<<» и «>>». */
    private void renderPagination(GuiGraphics graphics) {
        if (getMaxPage() == 0) return;
        centered(graphics, (currentPage + 1) + " / " + (getMaxPage() + 1), RIGHT_X + RIGHT_W / 2, 104.5F, LIST_TEXT, 0xAAAAAA);
    }
}
