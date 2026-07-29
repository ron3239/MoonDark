package com.moonDark.client.gui;

import com.moonDark.MoonDark;
import com.moonDark.block.MineController.entity.MineControllerBlockEntity;
import com.moonDark.block.MineController.entity.MineData;
import com.moonDark.block.MineController.manager.FarmingManager;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.entity.ShadowEntityFactory;
import com.moonDark.network.SendWarriorsPacket;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import com.moonDark.stats.ShadowRecord;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MineScreen extends Screen {

    private static final Component TITLE = Component.translatable("gui.moon_dark.mine");
    private static final ResourceLocation TEXTURE =
            ResourceLocation.parse(MoonDark.MOD_ID + ":textures/gui/template.png");

    private final int imageWidth = 68;
    private final int imageHeight = 116;
    private int leftPos;
    private int topPos;
    private static final int MAX_WORKERS = 5;

    private final float scale = 4.5F;
    private final float textScale = 2.0F;

    private final BlockPos controllerPos;
    private MineControllerBlockEntity blockEntity;
    private MineData mineData;

    // Список воинов
    private List<ShadowRecord> records;
    private int currentPage = 0;
    private static final int ITEMS_PER_PAGE = 10;
    private static final int ROW_HEIGHT = 40;

    // Кэш сущностей
    private final Map<String, ShadowEntity> entityCache = new HashMap<>();

    // Кнопки
    private Button startFarmingButton;
    private Button prevPageButton;
    private Button nextPageButton;

    private boolean showProgressBar = false;
    private List<String> selectedWarriorIds = new ArrayList<>(); // ← Храним ID, а не индексы!
    public boolean needsRefresh = false;

    // Позиции для двух фонов
    private int mineBackgroundX;
    private int mineBackgroundY;
    private int listBackgroundX;
    private int listBackgroundY;

    public MineScreen(BlockPos pos) {
        super(TITLE);
        this.controllerPos = pos;
        this.records = getAvailableWarriors();
    }

    @Override
    protected void init() {
        super.init();

        int scaledWidth = (int) (this.imageWidth * scale);
        int scaledHeight = (int) (this.imageHeight * scale);
        this.leftPos = (this.width - scaledWidth) / 2;
        this.topPos = (this.height - scaledHeight) / 2;

        mineBackgroundX = this.leftPos - 200;
        mineBackgroundY = this.topPos + 20;
        listBackgroundX = this.leftPos + (int) (this.imageWidth * scale) + 100;
        listBackgroundY = this.topPos + 20;

        // Получаем данные с сервера через BlockEntity
        if (Minecraft.getInstance().level != null) {
            var be = Minecraft.getInstance().level.getBlockEntity(controllerPos);
            if (be instanceof MineControllerBlockEntity controller) {
                this.blockEntity = controller;
                this.mineData = controller.getMineData();
            }
        }

        updateWarriorList();

        int centerX = this.width / 2;
        int centerY = this.height / 2;

        int buttonWidth = 200;
        int buttonHeight = 60;

        startFarmingButton = Button.builder(
                        Component.literal("§6⛏ Фармить"),
                        btn -> {
                            if (blockEntity != null && mineData != null && !mineData.isFarming()) {
                                // ===== ОТПРАВЛЯЕМ ВОИНОВ НА СЕРВЕР =====
                                sendSelectedWarriors();
                            }
                        }
                )
                .bounds(centerX / 2 + 100, centerY + 25, buttonWidth, buttonHeight)
                .build();

        startFarmingButton.active = mineData != null &&
                !mineData.isFarming() &&
                !selectedWarriorIds.isEmpty();
        addRenderableWidget(startFarmingButton);

        int listStartX = listBackgroundX;
        int listStartY = listBackgroundY + 205;
        int listHeight = 8 * ROW_HEIGHT;
        int paginationY = listStartY + listHeight + 10;

        prevPageButton = Button.builder(
                        Component.literal("<<"),
                        btn -> {
                            if (currentPage > 0) {
                                currentPage--;
                                updateWarriorList();
                            }
                        }
                )
                .bounds(listStartX, paginationY, 40, 20)
                .build();
        addRenderableWidget(prevPageButton);

        nextPageButton = Button.builder(
                        Component.literal(">>"),
                        btn -> {
                            int maxPage = getMaxPage();
                            if (currentPage < maxPage) {
                                currentPage++;
                                updateWarriorList();
                            }
                        }
                )
                .bounds(listStartX + 250, paginationY, 40, 20)
                .build();
        addRenderableWidget(nextPageButton);

        updateButtons();
    }

    private void updateWarriorList() {
        this.records = getAvailableWarriors();
        // Очищаем кэш, чтобы пересоздать превью
        clearEntityCache();
    }

    private void clearEntityCache() {
        entityCache.clear();
    }

    private void updateButtons() {
        if (mineData == null) return;

        boolean canFarm = !mineData.isFarming() && !selectedWarriorIds.isEmpty();
        startFarmingButton.active = canFarm;
        startFarmingButton.setMessage(Component.literal(
                mineData.isFarming() ? "§6⏳ Фармим..." : "§6⛏ Фармить"
        ));
    }

    private List<ShadowRecord> getAvailableWarriors() {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            System.out.println("getAvailableWarriors: player = null");
            return new ArrayList<>();
        }

        ShadowArmy army = ArmyManager.getArmy(player);
        if (army == null) {
            System.out.println("getAvailableWarriors: army = null");
            return new ArrayList<>();
        }

        List<ShadowRecord> list = army.getRecordsAsList();
        System.out.println("getAvailableWarriors: найдено " + list.size() + " воинов");
        for (ShadowRecord r : list) {
            System.out.println("  - " + r.getId() + " | " + r.getName() + " | working: " + r.isWorking());
        }

        return list;
    }

    private ShadowEntity createEntityFromRecord(ShadowRecord record) {
        if (Minecraft.getInstance().level == null) return null;

        String id = record.getId();

        if (entityCache.containsKey(id)) {
            return entityCache.get(id);
        }

        ShadowEntity entity = ShadowEntityFactory.createPreviewEntity(record, Minecraft.getInstance().level);
        entity.setNoAi(true);
        entity.setInvulnerable(true);
        entity.setPos(0, -1000, 0);

        entityCache.put(id, entity);
        return entity;
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        this.renderBackground(graphics, mouseX, mouseY, partialTicks);

        // ===== 1. ФОН ШАХТЫ =====
        graphics.pose().pushPose();
        graphics.pose().translate(mineBackgroundX, mineBackgroundY, 0);
        graphics.pose().scale(scale * 1.5F, scale, 1.0F);
        graphics.blit(TEXTURE, 0, 0, 0, 0, this.imageWidth, this.imageHeight, this.imageWidth, this.imageHeight);
        graphics.pose().popPose();

        // ===== 2. ФОН СПИСКА =====
        graphics.pose().pushPose();
        graphics.pose().translate(listBackgroundX, listBackgroundY, 0);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.blit(TEXTURE, 0, 0, 0, 0, this.imageWidth, this.imageHeight, 68, 116);
        graphics.pose().popPose();

        // ===== 3. ИНФОРМАЦИЯ О ШАХТЕ =====
        renderMineInfo(graphics);

        // ===== 4. СПИСОК ВОИНОВ =====
        renderWarriorList(graphics);

        // ===== 5. КНОПКА ИЛИ ПРОГРЕСС-БАР =====
        if (showProgressBar) {
            renderFarmProgress(graphics);
        } else {
            for (var renderable : this.renderables) {
                renderable.render(graphics, mouseX, mouseY, partialTicks);
            }
        }

        // ===== 6. ПАГИНАЦИЯ =====
        renderPagination(graphics);
    }

    private void renderMineInfo(GuiGraphics graphics) {
        if (mineData == null) return;

        int leftX = mineBackgroundX + 20;
        int leftY = mineBackgroundY + 15;

        ResourceLocation mineIcon = ResourceLocation.parse(MoonDark.MOD_ID + ":textures/gui/mine_icon.png");

        graphics.pose().pushPose();
        graphics.pose().translate(leftX + 136, leftY, 0);
        graphics.pose().scale(3.0F, 3.0F, 1.0F);
        graphics.blit(mineIcon, 0, 0, 0, 0, 16, 16, 16, 16);
        graphics.pose().popPose();

        graphics.pose().pushPose();
        graphics.pose().scale(textScale, textScale, 1.0F);
        graphics.drawString(
                font,
                "§7§lШАХТА",
                (int) ((leftX + 20 + 170) / textScale),
                (int) ((leftY + 22) / textScale),
                0xFFFFFF,
                false
        );
        graphics.pose().popPose();

        int infoY = leftY + 55;

        int baseOre = 10;
        int count = Math.max(1, mineData.getWorkersCount());
        int workerBonus = count * 3;
        int baseAmount = baseOre + workerBonus;

        int minOre = (int) (baseAmount * 0.7) * count;
        int maxOre = (int) (baseAmount * 1.3) * count;

        ResourceLocation void_shard_black = ResourceLocation.parse(MoonDark.MOD_ID + ":textures/item/void_shard_black.png");
        ResourceLocation void_shard_white = ResourceLocation.parse(MoonDark.MOD_ID + ":textures/item/void_shard_white.png");

        graphics.pose().pushPose();
        graphics.pose().translate(leftX + 85, infoY + 100, 0);
        graphics.pose().scale(5F, 5F, 1.0F);
        graphics.blit(void_shard_black, 0, 0, 0, 0, 16, 16, 16, 16);
        graphics.pose().popPose();

        graphics.pose().pushPose();
        graphics.pose().translate(leftX + 115, infoY + 100, 0);
        graphics.pose().scale(5F, 5F, 1.0F);
        graphics.blit(void_shard_white, 0, 0, 0, 0, 16, 16, 16, 16);
        graphics.pose().popPose();

        graphics.pose().pushPose();
        graphics.pose().scale(4.4F, 4.4F, 1.0F);
        graphics.drawString(
                font,
                minOre + "-" + maxOre,
                (int) ((leftX + 200) / 4.4F),
                (int) ((infoY + 120) / 4.4F),
                0xFF870EDC,
                false
        );
        graphics.pose().popPose();

        graphics.drawString(font, "§7Воинов: §b" + mineData.getWorkersCount() + "§7/§f" + MAX_WORKERS,
                leftX + 185, infoY + 120 + 60, 0xFFFFFF, false);

        // Показываем сколько выбрано
        graphics.drawString(font, "§7Выбрано: §b" + selectedWarriorIds.size() + "§7/§f" + MAX_WORKERS,
                leftX + 185, infoY + 120 + 80, 0xFFFFFF, false);
    }

    private void renderWarriorList(GuiGraphics graphics) {
        graphics.pose().pushPose();
        graphics.pose().scale(textScale, textScale, 1.0F);
        graphics.drawString(
                font,
                "§7§lАРМИЯ",
                (int) ((listBackgroundX + 115) / textScale),
                (int) ((listBackgroundY + 15) / textScale),
                0xFFFFFF,
                false
        );
        graphics.pose().popPose();

        if (records == null || records.isEmpty()) {
            graphics.drawString(
                    font,
                    "§7Коллекция пуста",
                    listBackgroundX + 20,
                    listBackgroundY + 50,
                    0xAAAAAA,
                    false
            );
            return;
        }

        List<ShadowRecord> pageRecords = getCurrentPageRecords();
        if (pageRecords.isEmpty()) {
            currentPage = getMaxPage();
            pageRecords = getCurrentPageRecords();
        }

        int startX = listBackgroundX + 40;
        int startY = listBackgroundY + 50;

        for (int i = 0; i < pageRecords.size(); i++) {
            ShadowRecord record = pageRecords.get(i);
            int y = startY + i * ROW_HEIGHT;

            int textCenterY = y + (ROW_HEIGHT - 8) / 2;

            // Подсветка выбранных (по ID)
            if (selectedWarriorIds.contains(record.getId())) {
                graphics.fill(startX - 10, y, startX + 230, y + ROW_HEIGHT, 0x44870EDC);
            }

            // Подсветка работающих
            if (record.isWorking()) {
                graphics.fill(startX - 10, y, startX + 230, y + ROW_HEIGHT, 0x44FFAA00);
            }

            LivingEntity previewEntity = createEntityFromRecord(record);
            if (previewEntity != null) {
                InventoryScreen.renderEntityInInventory(
                        graphics,
                        startX,
                        y + 40,
                        ROW_HEIGHT - 25,
                        new Vector3f(0, 0, 0),
                        new Quaternionf().rotateY((float) Math.toRadians(30)).rotateX((float) Math.toRadians(180F)),
                        null,
                        previewEntity
                );
            }

            String status = record.isReady() ? "§a" : "§c";
            String workStatus = record.isWorking() ? " §6⛏" : "";
            String name = status + record.getName().replaceAll(".*\\.", "").replace("_", "") + workStatus;
            graphics.drawString(font, name, startX + 30, textCenterY, 0xFFFFFF, false);

            int efficiency = i * 10;
            String color = efficiency > 50 ? "§a" : efficiency > 25 ? "§e" : "§c";
            graphics.drawString(font, "§6⛏ " + color + efficiency + "§6%", startX + 160, textCenterY, 0xFFFFFF, false);
        }
    }

    private void renderFarmProgress(GuiGraphics graphics) {
        int progress = 0;
        int time = 0;
        boolean farming = false;

        if (mineData != null) {
            farming = mineData.isFarming();
            progress = mineData.getFarmProgress();
            time = mineData.getFarmTime();
        }

        if (showProgressBar && !farming) {
            progress = 0;
            time = 0;
        }

        if (!showProgressBar && !farming) return;

        int centerX = this.width / 2;
        int centerY = this.height / 2 + 25;

        int barWidth = 200;
        int barHeight = 30;
        int barX = centerX - barWidth / 2;
        int barY = centerY;

        graphics.fill(barX, barY, barX + barWidth, barY + barHeight, 0xFF333333);
        int filled = (int) (barWidth * progress / 100f);
        graphics.fill(barX, barY, barX + filled, barY + barHeight, 0xFF9B30FF);

        String progressText = "§f" + progress + "%";
        graphics.drawString(font, progressText,
                centerX - font.width(progressText) / 2,
                barY + barHeight / 2 - 4,
                0xFFFFFF, false);

        int secondsLeft = (FarmingManager.FARM_DURATION - time) / 20;
        int minutes = secondsLeft / 60;
        int seconds = secondsLeft % 60;
        String timeText = String.format("§7⏱ %02d:%02d", minutes, seconds);
        graphics.drawString(font, timeText,
                centerX - font.width(timeText) / 2,
                barY + barHeight + 5,
                0xAAAAAA, false);
    }

    // ==================== ОТПРАВКА ВОИНОВ ====================

    private void sendSelectedWarriors() {
        System.out.println("===== sendSelectedWarriors =====");
        System.out.println("selectedWarriorIds: " + selectedWarriorIds);
        System.out.println("Размер: " + selectedWarriorIds.size());

        if (selectedWarriorIds.isEmpty()) {
            Minecraft.getInstance().player.sendSystemMessage(
                    Component.literal("§cВыбери воинов для фарма!")
            );
            return;
        }

        if (blockEntity == null || mineData == null) {
            System.out.println("blockEntity или mineData = null!");
            return;
        }

        int currentWorkers = mineData.getWorkersCount();
        int availableSlots = MAX_WORKERS - currentWorkers;

        if (selectedWarriorIds.size() > availableSlots) {
            Minecraft.getInstance().player.sendSystemMessage(
                    Component.literal("§cСлишком много воинов! Можно отправить максимум §f" + availableSlots)
            );
            return;
        }

        // ===== СОХРАНЯЕМ РАЗМЕР =====
        int sentCount = selectedWarriorIds.size();

        // ===== ОТПРАВЛЯЕМ ПАКЕТ =====
        var packet = new SendWarriorsPacket(controllerPos, new ArrayList<>(selectedWarriorIds));
        PacketDistributor.sendToServer(packet);
        System.out.println("Пакет отправлен! ID: " + selectedWarriorIds);

        // ===== ПОКАЗЫВАЕМ ПРОГРЕСС-БАР СРАЗУ =====
        showProgressBar = true;
        startFarmingButton.visible = false;
        startFarmingButton.active = false;

        // Обновляем локальные данные
        if (mineData != null) {
            mineData.setFarming(true);
            mineData.setFarmProgress(0);
            mineData.setFarmTime(0);
            mineData.setWorkersCount(currentWorkers + sentCount);
        }

        // Сразу обновляем клиентский FarmingManager, чтобы tick() не перезатёр состояние
        if (blockEntity != null) {
            blockEntity.getFarmingManager().setFarming(true);
            blockEntity.getFarmingManager().setFarmProgress(0);
            blockEntity.getFarmingManager().setFarmTime(0);
            blockEntity.getFarmingManager().setWorkersCount(currentWorkers + sentCount);
            blockEntity.getState().setFarming(true);
            blockEntity.getState().setWorkersCount(currentWorkers + sentCount);
        }

        // Очищаем выбранных
        selectedWarriorIds.clear();
        updateWarriorList();
        updateButtons();

        // Сообщение игроку
        Minecraft.getInstance().player.sendSystemMessage(
                Component.literal("§b" + sentCount + " §aвоинов отправлено в шахту!")
        );
    }

    // ==================== ПАГИНАЦИЯ ====================

    private void renderPagination(GuiGraphics graphics) {
        if (records == null || records.isEmpty()) return;

        int totalPages = getMaxPage() + 1;
        String pageText = (currentPage + 1) + " / " + totalPages;

        int listStartX = listBackgroundX + 50;
        int listStartY = listBackgroundY + 165;
        int listHeight = 8 * ROW_HEIGHT;
        int paginationY = listStartY + listHeight + 10;

        graphics.drawString(font, pageText, listStartX + 90, paginationY, 0xAAAAAA, false);
    }

    private int getMaxPage() {
        if (records == null || records.isEmpty()) return 0;
        return (int) Math.ceil(records.size() / (double) ITEMS_PER_PAGE) - 1;
    }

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

    // ==================== ВЗАИМОДЕЙСТВИЕ ====================

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        List<ShadowRecord> pageRecords = getCurrentPageRecords();
        int startX = listBackgroundX + 20;
        int startY = listBackgroundY + 50;

        System.out.println("===== MOUSE CLICKED =====");
        System.out.println("pageRecords size: " + pageRecords.size());

        for (int i = 0; i < pageRecords.size(); i++) {
            int y = startY + i * ROW_HEIGHT;

            if (mouseX >= startX && mouseX <= startX + 220 &&
                    mouseY >= y && mouseY <= y + ROW_HEIGHT) {

                ShadowRecord record = pageRecords.get(i);
                String id = record.getId();

                System.out.println("Клик по воину: " + record.getName());
                System.out.println("ID: " + id);
                System.out.println("isWorking: " + record.isWorking());
                System.out.println("selectedWarriorIds ДО: " + selectedWarriorIds);

                if (record.isWorking()) {
                    Minecraft.getInstance().player.sendSystemMessage(
                            Component.literal("§cЭтот воин уже работает в шахте!")
                    );
                    return true;
                }

                if (selectedWarriorIds.contains(id)) {
                    selectedWarriorIds.remove(id);
                    System.out.println("Воин УБРАН из выбранных");
                    Minecraft.getInstance().player.sendSystemMessage(
                            Component.literal("§7" + record.getName() + " §cубран из выбранных")
                    );
                } else {
                    if (selectedWarriorIds.size() >= MAX_WORKERS) {
                        Minecraft.getInstance().player.sendSystemMessage(
                                Component.literal("§cМаксимум §f" + MAX_WORKERS + " §cвоинов!")
                        );
                        return true;
                    }
                    selectedWarriorIds.add(id);
                    System.out.println("Воин ДОБАВЛЕН в выбранные");
                    Minecraft.getInstance().player.sendSystemMessage(
                            Component.literal("§7" + record.getName() + " §aдобавлен в выбранные (§f" +
                                    selectedWarriorIds.size() + "§7/§f" + MAX_WORKERS + "§a)")
                    );
                }

                System.out.println("selectedWarriorIds ПОСЛЕ: " + selectedWarriorIds);
                System.out.println("Размер: " + selectedWarriorIds.size());
                updateButtons();
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();

        // ===== ОБНОВЛЯЕМ ДАННЫЕ С СЕРВЕРА =====
        if (Minecraft.getInstance().level != null) {
            var be = Minecraft.getInstance().level.getBlockEntity(controllerPos);
            if (be instanceof MineControllerBlockEntity controller) {
                this.blockEntity = controller;

                // ===== БЕРЕМ ДАННЫЕ НАПРЯМУЮ ИЗ FARMINGMANAGER =====
                if (mineData == null) {
                    mineData = new MineData();
                }

                // Обновляем данные из FarmingManager (самый свежий источник)
                mineData.setFarming(controller.getFarmingManager().isFarming());
                mineData.setFarmProgress(controller.getFarmingManager().getProgress());
                mineData.setFarmTime(controller.getFarmingManager().getTime());
                mineData.setWorkersCount(controller.getFarmingManager().getWorkersCount());

                // Остальные данные из state
                mineData.setWave(controller.getState().getCurrentWave());
                mineData.setCleared(controller.getState().isWavesComplete());

                System.out.println("📊 tick: isFarming=" + mineData.isFarming() +
                        ", progress=" + mineData.getFarmProgress() +
                        ", showProgressBar=" + showProgressBar);
            }
        }

        // ===== ОБНОВЛЯЕМ UI ЕСЛИ НУЖНО =====
        if (needsRefresh) {
            refreshWarriorList();
            needsRefresh = false;
        }

        // ===== УПРАВЛЕНИЕ ПРОГРЕСС-БАРОМ =====
        if (mineData != null) {
            if (mineData.isFarming()) {
                // Фарм идет - показываем прогресс-бар
                showProgressBar = true;
                startFarmingButton.visible = false;
                startFarmingButton.active = false;
                System.out.println("📊 tick: показываем прогресс-бар (isFarming=true)");
            } else if (!mineData.isFarming() && showProgressBar) {
                // Фарм завершился - скрываем прогресс-бар и показываем кнопку
                System.out.println("📊 tick: фарм завершился, скрываем прогресс-бар");
                showProgressBar = false;
                startFarmingButton.visible = true;
                startFarmingButton.active = true;
                selectedWarriorIds.clear();
                needsRefresh = true;
            }
        }

        updateButtons();
    }

    public void refreshWarriorList() {
        System.out.println("🔄 Обновление списка воинов");
        this.records = getAvailableWarriors();
        clearEntityCache();
        updateButtons();
    }

    @Override
    public void onClose() {
        clearEntityCache();
        super.onClose();
    }
}