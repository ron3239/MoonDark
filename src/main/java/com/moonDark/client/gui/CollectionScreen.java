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

    private final int imageWidth = 223;
    private final int imageHeight = 118;
    private int leftPos;
    private int topPos;

    private final float scale = 4.5F;
    private final float textScale = 2.0F;

    // Список воинов
    private int scrollOffset = 0;
    private static final int VISIBLE_ROWS = 10;
    private static final int ROW_HEIGHT = 40;

    private LivingEntity cachedEntity;
    List<ShadowRecord> records;
    private final Map<String, LivingEntity> entityCache = new HashMap<>();

    private int selectedIndex = -1;
    private EditBox renameField;
    private List<Button> selectionButtons = new ArrayList<>();

    private int currentPage = 0;                      // Текущая страница
    private static final int ITEMS_PER_PAGE = 10;     // Воинов на одной странице
    private Button prevPageButton;                    // Кнопка "Назад"
    private Button nextPageButton;                    // Кнопка "Вперёд"


    public CollectionScreen() {
        super(TITLE);

    }

    @Override
    protected void init() {
        super.init();

        int scaledWidth = (int) (this.imageWidth * scale);
        int scaledHeight = (int) (this.imageHeight * scale);
        this.leftPos = (this.width - scaledWidth) / 2;
        this.topPos = (this.height - scaledHeight) / 2;

        Player player = Minecraft.getInstance().player;
        ShadowArmy army = ArmyManager.getClientArmy(player);
        this.records = army.getRecordsAsList();

        int centerX = this.width / 2 - 174;
        int centerY = this.height / 2 - 245;

        // ===== Поле для ввода имени =====
        renameField = new EditBox(font, centerX, centerY, 348, 40, Component.literal("Новое имя")) {
            @Override
            public void setFocused(boolean focused) {
                boolean wasFocused = this.isFocused();
                super.setFocused(focused);
                if (wasFocused && !focused) {
                    saveNameFromField();
                }
            }

            @Override
            public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                String text = this.getValue();
                if (text.isEmpty() && !this.isFocused()) {
                    text = this.getMessage().getString().replaceAll(".*\\.", "").replace("_", "");
                    graphics.drawString(font, text, this.getX(), this.getY() + (this.getHeight() - 8) / 2, 0x888888, false);
                } else if (!text.isEmpty()) {
                    graphics.drawString(font, text, this.getX(), this.getY() + (this.getHeight() - 8) / 2, 0x9B30FF, false);
                }

                if (this.isFocused() && (System.currentTimeMillis() / 500 % 2 == 0)) {
                    int cursorX = this.getX() + font.width(this.getValue().substring(0, this.getCursorPosition()));
                    graphics.fill(cursorX, this.getY() + 4, cursorX + 1, this.getY() + this.getHeight() - 4, 0xFF9B30FF);
                }
            }
        };
        renameField.setMaxLength(32);
        renameField.setEditable(true);
        renameField.setVisible(true);
        renameField.setBordered(false);
        renameField.setTextColor(0x9B30FF);
        renameField.setResponder(text -> {});
        addRenderableWidget(renameField);


        // ===== КНОПКИ ПАГИНАЦИИ (СНИЗУ ПОД СПИСКОМ ВОИНОВ) =====
        int listStartX = this.leftPos + (int) (this.imageWidth * scale) - 270;
        int listStartY = this.topPos + 80;
        int listHeight = 10 * ROW_HEIGHT;
        int paginationY = listStartY + listHeight + 45;

// ===== Кнопка ОТПУСТИТЬ =====
        CustomButton releaseButton = CustomButton.customBuilder(
                        Component.literal("§cОТПУСТИТЬ"),
                        btn -> {releaseWarrior();
                        }
                )
                .bounds(centerX + 250, (int) (this.height / 1.3f), 80, 40)
                .textureSize(32, 19)
                .build();
        addRenderableWidget(releaseButton);

// ===== Кнопка НАЗАД (<<) =====
        CustomButton prevPageButton = CustomButton.customBuilder(
                        Component.literal("<<"),
                        btn -> {
                            if (currentPage > 0) {
                                currentPage--;
                                selectedIndex = -1;
                            }
                        }
                )
                .bounds(listStartX - 20, paginationY, 40, 20)
                .textureSize(32, 19)
                .build();
        addRenderableWidget(prevPageButton);

// ===== Кнопка ВПЕРЁД (>>) =====
        CustomButton nextPageButton = CustomButton.customBuilder(
                        Component.literal(">>"),
                        btn -> {
                            int maxPage = getMaxPage();
                            if (currentPage < maxPage) {
                                currentPage++;
                                selectedIndex = -1;
                            }
                        }
                )
                .bounds(listStartX + 220, paginationY, 40, 20)
                .textureSize(32, 19)
                .build();
        addRenderableWidget(nextPageButton);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        // 1. Рисуем стандартное затемнение заднего фона игрового мира
        this.renderBackground(graphics, mouseX, mouseY, partialTicks);

        // 2. РЕНДЕР ГЛАВНОЙ ТЕКСТУРЫ ОКНА (с фиксом размытия)
        graphics.pose().pushPose();
        graphics.pose().translate(this.leftPos, this.topPos, 0);
        graphics.pose().scale(scale, scale, 1.0F);


        graphics.blit(TEXTURE, 0, 0, 0, 0, this.imageWidth, this.imageHeight, 256, 256);
        graphics.pose().popPose();

        // 3. ОТРИСОВКА ТОЛЬКО ВИДЖЕТОВ (Твой EditBox и кнопки)
        // Рендерим их строго ПОСЛЕ фона, чтобы их было видно, но ДО кастомных списков
        for (net.minecraft.client.gui.components.Renderable renderable : this.renderables) {
            renderable.render(graphics, mouseX, mouseY, partialTicks);
        }


        // 5. РЕНДЕР ТЕКСТА ЗАГОЛОВКОВ (в push/pop pose для масштабирования)
        graphics.pose().pushPose();
        graphics.pose().scale(textScale, textScale, 1.0F);
        graphics.drawString(font, "§7§lХАРАКТЕРИСТИКА", (int) ((this.leftPos + 53) / textScale), (int) ((this.topPos + 32) / textScale), 0xFFFFFF, false);
        graphics.drawString(font, "§7§lАРМИЯ", (int) ((this.leftPos + (int) (this.imageWidth * scale) - 180) / textScale), (int) ((this.topPos + 30) / textScale), 0xFFFFFF, false);
        graphics.pose().popPose();

        // 6. ТВОЯ КАСТОМНАЯ ОТРИСОВКА
        // Список воинов (строки)
        renderWarriorList(graphics);

        // Левая панель с подробными характеристиками
        renderWarriorStatistics(graphics);

        // 7. ЦЕНТРАЛЬНАЯ 3D МОДЬ СУЩЕСТВА (Рендерится в самом конце поверх всего интерфейса)
        renderWarriorCenter(graphics);

        // 8. ОТРИСОВКА ТУЛТИПОВ (ПОДСКАЗОК)
        // Рендерим всплывающие подсказки в самый последний момент, чтобы они не перекрывались
        renderPagination(graphics);
    }

    private void renderWarriorList(GuiGraphics graphics) {
        if (records == null || records.isEmpty()) {
            graphics.drawString(
                    font,
                    "§7Коллекция пуста",
                    this.leftPos + (int) (this.imageWidth * scale) - 180,
                    this.topPos + 90,
                    0xAAAAAA,
                    false
            );
            return;
        }

        // ===== ИСПОЛЬЗУЕМ ПАГИНАЦИЮ =====
        List<ShadowRecord> pageRecords = getCurrentPageRecords();
        if (pageRecords.isEmpty()) {
            currentPage = getMaxPage();
            pageRecords = getCurrentPageRecords();
        }

        Player player = Minecraft.getInstance().player;
        int startX = this.leftPos + (int) (this.imageWidth * scale) - 270;
        int startY = this.topPos + 80;

        for (int i = 0; i < pageRecords.size(); i++) {
            ShadowRecord record = pageRecords.get(i);
            int y = startY + i * ROW_HEIGHT;

            int blockX = startX;
            int blockY = y;
            int blockWidth = 260;
            int blockHeight = ROW_HEIGHT;

            // Центрирование текста по вертикали
            int textCenterY = blockY + (blockHeight - 8) / 2;

            // 3D МОДЕЛЬ
            LivingEntity previewEntity = createEntityFromRecord(record);
            if (previewEntity != null) InventoryScreen.renderEntityInInventory(
                    graphics,
                    startX,
                    blockY + 40,
                    fitScale(previewEntity, ROW_HEIGHT - 25),
                    new Vector3f(0, 0, 0),
                    new Quaternionf().rotateY((float) Math.toRadians(30)).rotateX((float) Math.toRadians(180F)),
                    null,
                    previewEntity
            );

            // Имя
            String status = record.isReady() ? "§a" : "§c";
            String name = status + record.getName().replaceAll(".*\\.", "").replace("_", "");
            graphics.drawString(font, name, startX + 30, textCenterY, 0xFFFFFF, false);

            // Здоровье
            double finalHealth;
            if (player != null) {
                finalHealth = StatsCalculator.calculateHealthForRecord(record, player);
            } else {
                finalHealth = record.getTotalHealth();
            }
            graphics.drawString(font, "§c❤ " + (int) finalHealth, startX + 140, textCenterY, 0xFFFFFF, false);

            // Урон
            double finalDamage;
            if (player != null) {
                finalDamage = StatsCalculator.calculateDamageForRecord(record, player);
            } else {
                finalDamage = record.getAttackDamage() * (1 + record.getBonusDamage());
            }
            graphics.drawString(font, "§6⚔ " + (int) finalDamage, startX + 170, textCenterY, 0xFFFFFF, false);

            // КД
            if (!record.isReady()) {
                graphics.drawString(font, "§7⏱ " + record.getCooldownSeconds() + "с", startX + 220, textCenterY, 0xAAAAAA, false);
            }
        }
    }


    private void renderWarriorStatistics(GuiGraphics graphics) {
        // ========== ЛЕВАЯ ПАНЕЛЬ (ДЕТАЛЬНАЯ ИНФОРМАЦИЯ) ==========
        if (selectedIndex >= 0 && selectedIndex < records.size()) {
            ShadowRecord selected = records.get(selectedIndex);
            Player player = Minecraft.getInstance().player;

            int leftX = this.leftPos + 20;
            int leftY = this.topPos + 90;
            int lineHeight = 20;
            int y = leftY;

            // Имя воина (крупно)
            graphics.drawString(font, "§5§l" + selected.getName().replaceAll(".*\\.", "").replace("_", " "), leftX, y, 0xFFFFFF, false);
            y += lineHeight + 5;

            // ========== РАНГ ВОИНА И XP ==========
            String rankName = selected.getRankName();
            int currentXP = selected.getCurrentXP();
            int xpForNext = selected.getXPForNextRank();
            float progress = selected.getRankProgress();

            // Ранг воина
            graphics.drawString(font, "§7Ранг воина: §5" + rankName, leftX, y, 0xFFFFFF, false);
            y += lineHeight;

            // XP воина и прогресс-бар
            if (xpForNext != -1) {
                graphics.drawString(font, "§7XP воина: §f" + currentXP + "§7/§f" + xpForNext, leftX, y, 0xFFFFFF, false);
                y += lineHeight - 5;

                // Прогресс-бар XP
                int barWidth = 150;
                int filledWidth = (int) (barWidth * progress);
                graphics.fill(leftX, y, leftX + barWidth, y + 5, 0xFF333333);
                graphics.fill(leftX, y, leftX + filledWidth, y + 5, 0xFF9B30FF);
                y += lineHeight;
            } else {
                graphics.drawString(font, "§7XP воина: §f" + currentXP + " §6§l(MAX)", leftX, y, 0xFFFFFF, false);
                y += lineHeight;
            }


            // ========== БОНУС ОТ РАНГА ВОИНА ==========
            double warriorBonusDamage = selected.getBonusDamage();
            double warriorBonusHealth = selected.getBonusHealth();

            graphics.drawString(font, "§7Бонус ранга: §a+" + (int) (warriorBonusDamage * 100) + "% урон / +" + (int) (warriorBonusHealth * 100) + "% здоровье", leftX, y, 0xFFFFFF, false);
            y += lineHeight + 5;

            // ========== БОНУС ОТ МОНАРХА ==========
            if (player != null) {
                // Сохраняем текущее значение y в финальную переменную для лямбды
                final int currentY = y;

                MonarchStats monarch = MonarchManager.getClientStats(player);
                int monarchLevel = monarch.getLevel();
                double monarchBonusDamage = monarch.getDamageBonus();
                double monarchBonusHealth = monarch.getHealthBonus();

                graphics.drawString(font, "§7Уровень Монарха: §5" + monarchLevel, leftX, currentY, 0xFFFFFF, false);

                int y2 = currentY + lineHeight;
                graphics.drawString(font, "§7Бонус Монарха: §a+" + (int) (monarchBonusDamage * 100) + "% урон / +" + (int) (monarchBonusHealth * 100) + "% здоровье", leftX, y2, 0xFFFFFF, false);

                int y3 = y2 + lineHeight + 5;

                // Итоговые характеристики
                double finalDamage = selected.getAttackDamage() * (1 + warriorBonusDamage) * (1 + monarchBonusDamage);
                double finalHealth = selected.getMaxHealth() * (1 + warriorBonusHealth) * (1 + monarchBonusHealth);
                double totalBonus = (1 + warriorBonusDamage) * (1 + monarchBonusDamage) - 1;

                graphics.drawString(font, "§7Итоговый бонус: §d+" + (int) (totalBonus * 100) + "%", leftX, y3, 0xFFFFFF, false);

                int y4 = y3 + lineHeight + 5;
                graphics.drawString(font, "§7Итоговое здоровье: §c❤ " + String.format("%.1f", finalHealth), leftX, y4, 0xFFFFFF, false);

                int y5 = y4 + lineHeight;
                graphics.drawString(font, "§7Итоговый урон: §6⚔ " + String.format("%.1f", finalDamage), leftX, y5, 0xFFFFFF, false);

                int y6 = y5 + lineHeight + 5;
                graphics.drawString(font, "§8База здоровья: §7" + (int) selected.getMaxHealth(), leftX, y6, 0xFFFFFF, false);

                int y7 = y6 + lineHeight;
                graphics.drawString(font, "§8База урона: §7" + String.format("%.1f", selected.getAttackDamage()), leftX, y7, 0xFFFFFF, false);

                // Обновляем внешнюю переменную y
                // Для этого нужно вынести код или использовать изменяемый контейнер

                // Обновляем y после лямбды (приблизительно)
                y += 9 * lineHeight + 15;
            } else {
                // Если игрока нет - показываем только базовые
                graphics.drawString(font, "§7Здоровье: §c❤ " + (int) selected.getTotalHealth(), leftX, y, 0xFFFFFF, false);
                y += lineHeight;
                graphics.drawString(font, "§7Урон: §6⚔ " + String.format("%.1f", selected.getAttackDamage()), leftX, y, 0xFFFFFF, false);
                y += lineHeight;
            }

            // ========== ОСТАЛЬНЫЕ ХАРАКТЕРИСТИКИ ==========
            graphics.drawString(font, "§7Скорость: §b" + String.format("%.1f", selected.getMovementSpeed()), leftX, y, 0xFFFFFF, false);
            y += lineHeight;
            graphics.drawString(font, "§7Броня: §8" + (int) selected.getArmor(), leftX, y, 0xFFFFFF, false);
            y += lineHeight + 5;

            // ========== СТАТИСТИКА ==========
            graphics.drawString(font, "§7Призывов: §f" + selected.getSummonCount(), leftX, y, 0xFFFFFF, false);
            y += lineHeight;
            graphics.drawString(font, "§7Убийств: §f" + selected.getTotalKills(), leftX, y, 0xFFFFFF, false);
            y += lineHeight;
            graphics.drawString(font, "§7Урона нанесено: §f" + selected.getTotalDamage(), leftX, y, 0xFFFFFF, false);
            y += lineHeight + 5;

            // ========== СТАТУС ==========
            if (selected.isReady()) {
                graphics.drawString(font, "§a§lГОТОВ", leftX, y, 0xFFFFFF, false);
            } else {
                graphics.drawString(font, "§c§lПЕРЕЗАРЯДКА: §f" + selected.getCooldownSeconds() + "с", leftX, y, 0xFFFFFF, false);
            }
        }
    }

    private void renderWarriorCenter(GuiGraphics graphics) {
        // ========== ЦЕНТРАЛЬНЫЙ БЛОК (3D МОДЕЛЬ) ==========
        if (selectedIndex >= 0 && selectedIndex < records.size()) {
            ShadowRecord selected = records.get(selectedIndex);

            int scaledWidth = (int) (this.imageWidth * scale);
            int scaledHeight = (int) (this.imageHeight * scale);
            int modelSize = 100;

            int centerX = this.leftPos + (scaledWidth - modelSize) / 2;
            int centerY = this.topPos + (scaledHeight - modelSize) / 2 + 40;
            // размер модели

            // Создаём сущность для рендера
            LivingEntity previewEntity = createEntityFromRecord(selected);
            if (previewEntity == null) return;

            // Отрисовка 3D модели
            //TODO слежка за мышью использовать renderEntityInInventoryFollowsMouse
            InventoryScreen.renderEntityInInventory(
                    graphics,
                    centerX + modelSize / 2,
                    centerY + modelSize,
                    fitScale(previewEntity, modelSize),
                    new Vector3f(0, 0, 0),
                    new Quaternionf().rotateY((float) Math.toRadians(45)).rotateX((float) Math.toRadians(180F)),
                    null,
                    previewEntity
            );

        }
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
    private static float fitScale(LivingEntity entity, int size) {
        float extent = Math.max(entity.getBbHeight(), entity.getBbWidth());
        float factor = 1.8F / Math.max(extent, 0.1F);
        return size * Math.max(0.15F, Math.min(1.6F, factor));
    }

    /** Выбрать воина (для сценариев проверки). */
    public void select(int index) {
        if (records != null && index >= 0 && index < records.size()) selectedIndex = index;
    }

    private void clearEntityCache() {
        entityCache.clear();
    }

    // Вызывай при обновлении records
    private void updateRecords(List<ShadowRecord> newRecords) {
        this.records = newRecords;
        clearEntityCache();
        currentPage = 0;      // ← Сброс на первую страницу
        selectedIndex = -1;   // ← Сброс выбора
    }

    private void saveNameFromField() {
        if (selectedIndex >= 0 && selectedIndex < records.size()) {
            String newName = renameField.getValue();
            ShadowRecord selected = records.get(selectedIndex);
            if (!newName.isEmpty() && selected.getName() != newName) {
                selected.rename(newName);

                // Очищаем поле
                renameField.setValue("");

                // Сообщение игроку
                Minecraft.getInstance().player.sendSystemMessage(
                        Component.literal("§aВоин переименован в §f" + newName)
                );
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // ===== ИСПОЛЬЗУЕМ ПАГИНАЦИЮ =====
        List<ShadowRecord> pageRecords = getCurrentPageRecords();
        int startX = this.leftPos + (int) (this.imageWidth * scale) - 270;
        int startY = this.topPos + 80;
        int blockWidth = 260;

        for (int i = 0; i < pageRecords.size(); i++) {
            int y = startY + i * ROW_HEIGHT;

            if (mouseX >= startX && mouseX <= startX + blockWidth &&
                    mouseY >= y && mouseY <= y + ROW_HEIGHT) {

                saveNameFromField();
                selectedIndex = currentPage * ITEMS_PER_PAGE + i;
                renameField.setValue(pageRecords.get(i).getName());

                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void releaseWarrior() {
        if (selectedIndex >= 0 && selectedIndex < records.size()) {
            ShadowRecord selected = records.get(selectedIndex);
            String id = selected.getId();

            // Удаляем из коллекции
            ShadowArmy army = ArmyManager.getClientArmy(Minecraft.getInstance().player);
            army.deleteRecord(id);

            // Обновляем список
            this.records = army.getRecordsAsList();

            // Сбрасываем выбор
            selectedIndex = -1;

            // Очищаем кэш сущностей
            clearEntityCache();

            //Кнопка
            //refreshSelectionButtons();


            // Сообщение игроку
            Minecraft.getInstance().player.sendSystemMessage(
                    Component.literal("§cВоин §f" + selected.getName() + " §cотпущен навсегда!")
            );
        }
    }

    private void createSelectionButtons() {
        // Удаляем старые кнопки
        for (Button btn : selectionButtons) {
            this.removeWidget(btn);
        }
        selectionButtons.clear();

        if (records == null || records.isEmpty()) return;

        int startX = this.leftPos + (int) (this.imageWidth * scale) - 280;
        int startY = this.topPos + 80;

        for (int i = 0; i < records.size(); i++) {
            ShadowRecord record = records.get(i);
            int y = startY + i * ROW_HEIGHT;
            int finalI = i;
            ShadowRecord finalRecord = record;

            Button invisibleButton = Button.builder(Component.literal(""), btn -> {
                saveNameFromField();
                selectedIndex = finalI;
                renameField.setValue(finalRecord.getName());
            }).bounds(startX, y, 260, ROW_HEIGHT).build();

            selectionButtons.add(invisibleButton);
            addRenderableWidget(invisibleButton);
        }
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

    /**
     * Отрисовка информации о пагинации
     */
    private void renderPagination(GuiGraphics graphics) {
        if (records == null || records.isEmpty()) return;

        int totalPages = getMaxPage() + 1;
        String pageText = (currentPage + 1) + " / " + totalPages;

        int listStartX = this.leftPos + (int) (this.imageWidth * scale) - 270;
        int listStartY = this.topPos + 80;
        int listHeight = 10 * ROW_HEIGHT;
        int paginationY = listStartY + listHeight + 14;

        int paginationX = listStartX + 90;

        graphics.drawString(font, pageText, paginationX, paginationY, 0xAAAAAA, false);
    }
}