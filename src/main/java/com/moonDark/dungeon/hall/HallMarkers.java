package com.moonDark.dungeon.hall;

/**
 * Имена маркеров зала — общий язык геометрии и логики испытаний.
 * <p>
 * Логика испытания ничего не знает о форме зала: она получает {@link HallLayout}
 * и ищет в нём маркеры по этим именам. Маркер с суффиксом {@code :id} связывает
 * элементы между собой: плита {@code plate:a} открывает дверь {@code door:a}.
 * <p>
 * Все позиции маркеров — блок, в котором стоят ноги игрока (уровень пола + 1).
 * В NBT-структуре маркер ставится блоком структуры в режиме DATA, в поле
 * «метаданные» пишется имя маркера (см. {@link StructureHall}).
 */
public final class HallMarkers {

    // ===== Общие =====
    /** Точка появления игрока. В структуре можно указать поворот: {@code spawn:-90}. */
    public static final String SPAWN = "spawn";
    /** Факелы данжа (по порядку: первый гаснет последним). */
    public static final String TORCH = "torch";
    /** Выход: игрок, дошедший сюда, проходит испытание. */
    public static final String EXIT = "exit";

    /** Алтарь с мечом: подойти — и данж пройден. */
    public static final String ALTAR = "altar";

    // ===== «Тень» =====
    /** Рунный механизм с лучом: постоять рядом ~2 с. */
    public static final String RUNE = "rune";
    /** Конец обучающего участка: дальше тень идёт с полной скоростью. */
    public static final String TRAINING_END = "training_end";
    /** Дверь, которая закрывается через N тиков после старта: {@code timed_door:900}. */
    public static final String TIMED_DOOR = "timed_door:";
    /** Дверь к выходу из зала «Тени»: открывается, когда активны все руны. */
    public static final String EXIT_DOOR = "door:exit";

    // ===== «Эхо» =====
    /** Круг записи: встать на него — начать запись эха. */
    public static final String RECORD = "record";
    /** Рунная плита: пока на ней кто-то стоит, открыта дверь с тем же id. */
    public static final String PLATE = "plate:";
    /** Рунная дверь, связанная с плитой или алтарём. */
    public static final String DOOR = "door:";
    /** Плита жертвы: дверь с тем же id открывает только пожертвованное эхо. */
    public static final String SACRIFICE = "sacrifice:";
    /** Ловушка: клетки, которые периодически становятся смертельными. */
    public static final String TRAP = "trap:";
    /** Плита-заслонка: пока на ней кто-то стоит, ловушка с тем же id выключена. */
    public static final String JAM = "jam:";
    /** Алтарь факела: погасить факел добровольно и открыть дверь с тем же id. */
    public static final String TORCH_GATE = "torch_gate:";

    private HallMarkers() {
    }

    /** id связи из полного имени маркера: {@code "door:a" → "a"}, или пусто. */
    public static String linkId(String kind) {
        int i = kind.indexOf(':');
        return i < 0 ? "" : kind.substring(i + 1);
    }

    /** Тип маркера без id: {@code "door:a" → "door:"}. */
    public static String prefix(String kind) {
        int i = kind.indexOf(':');
        return i < 0 ? kind : kind.substring(0, i + 1);
    }
}
