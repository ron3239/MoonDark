package com.moonDark.client.gui;

import com.moonDark.MoonDark;
import com.moonDark.entity.ShadowEntityFactory;
import com.moonDark.hackvisual.ShadowMark;
import com.moonDark.stats.ShadowRecord;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Модели воинов для окон коллекции, развития и снаряжения: настоящий моб из записи
 * (тип и облик на момент взлома, со снаряжением), перекрашенный в тень ({@link ShadowMark}).
 * Для старых записей и удалённых модов — шаблон MoonDark.
 */
public final class WarriorPreview {

    private final Map<String, LivingEntity> cache = new HashMap<>();

    @Nullable
    public LivingEntity get(ShadowRecord record) {
        Level level = Minecraft.getInstance().level;
        if (level == null) return null;
        return cache.computeIfAbsent(record.getId(), id -> {
            LivingEntity entity = createOriginal(record, level);
            if (entity == null) entity = ShadowEntityFactory.createPreviewEntity(record, level);
            if (entity instanceof Mob mob) {
                mob.setNoAi(true);
                com.moonDark.army.WarriorEquipment.applyTo(mob, record);
            }
            entity.setInvulnerable(true);
            entity.setPos(0, -1000, 0);
            return entity;
        });
    }

    /** Запись изменилась (снаряжение): модель пересоздаётся при следующем показе. */
    public void forget(String recordId) {
        cache.remove(recordId);
    }

    public void retain(java.util.function.Predicate<String> keep) {
        cache.keySet().removeIf(id -> !keep.test(id));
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
     * Модель в области: ноги в точке ({@code x}, {@code feetY}) в единицах интерфейса,
     * {@code size} — высота обычного моба (1,8 блока) в единицах интерфейса.
     */
    public static void render(GuiGraphics graphics, LivingEntity entity, float x, float feetY, float size, float yaw) {
        InventoryScreen.renderEntityInInventory(graphics, x, feetY, fitScale(entity, size / 1.8F),
                new Vector3f(0, 0, 0),
                new Quaternionf().rotateY((float) Math.toRadians(yaw)).rotateX((float) Math.toRadians(180F)),
                null, entity);
    }

    /** Голова воина в квадрате {@code size}: у стоячих мобов — верх модели, у низких и широких — целиком. */
    public static void renderHead(GuiGraphics graphics, LivingEntity entity, int x, int y, int size) {
        float w = Math.max(0.2F, entity.getBbWidth()), h = Math.max(0.2F, entity.getBbHeight());
        boolean tall = h > w * 1.4F;
        float scale = tall ? size * 2.7F / Math.min(h, 1.95F) : size * 0.8F / Math.max(w, h);
        float feet = tall ? y + size * 0.12F + h * scale : y + size / 2F + h * scale / 2;
        graphics.enableScissor(x, y, x + size, y + size);
        InventoryScreen.renderEntityInInventory(graphics, x + size / 2F, feet, scale, new Vector3f(0, 0, 0),
                new Quaternionf().rotateY((float) Math.toRadians(25)).rotateX((float) Math.toRadians(180F)), null, entity);
        graphics.disableScissor();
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
}
