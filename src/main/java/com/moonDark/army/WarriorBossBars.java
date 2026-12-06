package com.moonDark.army;

import com.moonDark.MoonDark;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.world.entity.Entity;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Босс, ставший тенью, — воин, а не враг: его полоса здоровья вверху экрана не нужна.
 * <p>
 * Полосу держит сам моб — поле типа {@link ServerBossEvent} (у Иссушителя ванильное, у боссов
 * других модов — их собственное). Поля ищутся по ванильному типу, без обращения к классам
 * чужих модов; найденная полоса скрывается ({@code setVisible(false)}: игроки её больше не получают).
 * Проверка повторяется раз в секунду — на случай мода, который включает полосу сам.
 */
public final class WarriorBossBars {

    private static final Map<Class<?>, List<Field>> FIELDS = new ConcurrentHashMap<>();

    private WarriorBossBars() {
    }

    public static void hide(Entity warrior) {
        for (Field field : fields(warrior.getClass())) {
            try {
                if (field.get(warrior) instanceof ServerBossEvent bar && bar.isVisible()) {
                    bar.setVisible(false);
                    bar.removeAllPlayers();
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                MoonDark.LOGGER.debug("Полоса босса {} не скрывается", warrior.getType(), e);
            }
        }
    }

    private static List<Field> fields(Class<?> type) {
        return FIELDS.computeIfAbsent(type, t -> {
            List<Field> found = new ArrayList<>();
            for (Class<?> c = t; c != null && c != Entity.class && c != Object.class; c = c.getSuperclass()) {
                for (Field field : c.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers()) || !ServerBossEvent.class.isAssignableFrom(field.getType())) continue;
                    try {
                        field.setAccessible(true);
                        found.add(field);
                    } catch (RuntimeException e) {
                        MoonDark.LOGGER.debug("Поле полосы {} недоступно", field, e);
                    }
                }
            }
            return found.isEmpty() ? List.of() : found;
        });
    }
}
