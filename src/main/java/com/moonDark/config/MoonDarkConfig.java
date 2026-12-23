package com.moonDark.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Серверный конфиг мода: {@code config/moon_dark-server.toml}, для отдельного мира
 * переопределяется файлом {@code <мир>/serverconfig/moon_dark-server.toml}.
 * Синхронизируется с клиентом.
 * <p>
 * Здесь живут балансные числа. Значения с пометкой {@code TODO(balance)}
 * в геймкарте не утверждены и подбираются тестами.
 */
public final class MoonDarkConfig {

    public static final ModConfigSpec SPEC;

    // ===== Классы =====
    public static final ModConfigSpec.EnumValue<com.moonDark.playerclass.ClassDistribution> CLASS_DISTRIBUTION;
    public static final java.util.Map<com.moonDark.playerclass.PlayerClass, ModConfigSpec.IntValue> CLASS_LIMITS =
            new java.util.EnumMap<>(com.moonDark.playerclass.PlayerClass.class);

    // ===== Монарх: уровень, опыт, взлом =====
    public static final ModConfigSpec.IntValue LEVEL_FAST_UNTIL;
    public static final ModConfigSpec.IntValue LEVEL_FAST_BASE;
    public static final ModConfigSpec.IntValue LEVEL_FAST_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue LEVEL_BASE;
    public static final ModConfigSpec.DoubleValue LEVEL_COEFFICIENT;
    public static final ModConfigSpec.DoubleValue LEVEL_EXPONENT;
    public static final ModConfigSpec.DoubleValue XP_BOSS_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue XP_WARRIOR_SHARE;
    public static final ModConfigSpec.DoubleValue HACK_CHANCE_MIN;
    public static final ModConfigSpec.DoubleValue HACK_CHANCE_MAX;
    public static final ModConfigSpec.DoubleValue HACK_CHANCE_EXPONENT;
    public static final ModConfigSpec.IntValue ARMY_FIELD_LIMIT;
    public static final ModConfigSpec.IntValue ARMY_COOLDOWN_TICKS;
    public static final ModConfigSpec.IntValue ARMY_BOSS_COOLDOWN_TICKS;
    public static final ModConfigSpec.IntValue ARMY_BOSS_LIMIT_BASE;
    public static final ModConfigSpec.IntValue ARMY_BOSS_LIMIT_PER_LEVELS;
    public static final ModConfigSpec.DoubleValue DEFENSE_ARMOR_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue DEFENSE_HEALTH_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue DEFENSE_REGEN_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue AURA_BASE;
    public static final ModConfigSpec.DoubleValue AURA_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue AURA_REGEN_PER_SECOND;
    public static final ModConfigSpec.IntValue AURA_COOLDOWN_TICKS;
    public static final ModConfigSpec.IntValue AMULET_COOLDOWN_TICKS;
    public static final ModConfigSpec.DoubleValue AMULET_PAY_FRACTION;
    public static final ModConfigSpec.IntValue HEALER_INTERVAL_TICKS;
    public static final ModConfigSpec.DoubleValue HEALER_HEAL_FRACTION;
    public static final ModConfigSpec.DoubleValue HEALER_RANGE;
    public static final ModConfigSpec.DoubleValue TANK_KNOCKBACK_RESISTANCE;
    public static final ModConfigSpec.IntValue UNLOCK_CASTLING_LEVEL;
    public static final ModConfigSpec.IntValue UNLOCK_AMULET_LEVEL;
    public static final ModConfigSpec.IntValue UNLOCK_ULTIMATES_LEVEL;
    public static final ModConfigSpec.IntValue UNLOCK_SLASHES_LEVEL;
    public static final ModConfigSpec.IntValue UNLOCK_SOUL_HARVEST_LEVEL;
    public static final ModConfigSpec.IntValue UNLOCK_DISSOLVE_LEVEL;
    public static final ModConfigSpec.DoubleValue SLASH_DAMAGE;
    public static final ModConfigSpec.DoubleValue SLASH_DISTANCE;
    public static final ModConfigSpec.DoubleValue SOUL_HARVEST_AURA;
    public static final ModConfigSpec.IntValue SOUL_HARVEST_COOLDOWN_CUT;
    public static final ModConfigSpec.IntValue DISSOLVE_TICKS;
    public static final ModConfigSpec.DoubleValue SWORD_BONUS_BASE;
    public static final ModConfigSpec.DoubleValue SWORD_BONUS_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue SWORD_NIGHT_BONUS;

    // ===== Данж 40-го дня =====
    public static final ModConfigSpec.IntValue DREAM_DAY;
    public static final ModConfigSpec.IntValue FAIL_ROLLBACK_DAYS;
    public static final ModConfigSpec.IntValue TRIAL_START_DELAY_TICKS;
    public static final ModConfigSpec.IntValue INSTANCE_SPACING;
    public static final ModConfigSpec.IntValue CALCULATION_SELECT_TICKS;
    public static final ModConfigSpec.IntValue CALCULATION_MOVE_TICKS;
    public static final ModConfigSpec.DoubleValue SHADOW_SPEED;
    public static final ModConfigSpec.DoubleValue SHADOW_TRAINING_SPEED;
    public static final ModConfigSpec.DoubleValue SHADOW_CATCH_UP_DISTANCE;
    public static final ModConfigSpec.DoubleValue SHADOW_CATCH_UP_FACTOR;
    public static final ModConfigSpec.BooleanValue SHADOW_LOOP_SHORTCUT;
    public static final ModConfigSpec.IntValue SHADOW_DELAY_TICKS;
    public static final ModConfigSpec.IntValue SHADOW_RUNE_TICKS;
    public static final ModConfigSpec.DoubleValue SHADOW_RUNE_RADIUS;
    public static final ModConfigSpec.DoubleValue SHADOW_PUSHBACK;
    public static final ModConfigSpec.DoubleValue SHADOW_SPEEDUP;
    public static final ModConfigSpec.IntValue ECHO_RECORD_TICKS;
    public static final ModConfigSpec.IntValue ECHO_HOLD_TICKS;
    public static final ModConfigSpec.IntValue ECHO_MAX;
    public static final ModConfigSpec.IntValue ECHO_SACRIFICE_TICKS;
    public static final ModConfigSpec.IntValue ECHO_TORCH_GATE_TICKS;
    public static final ModConfigSpec.IntValue ECHO_TRAP_ARMED_TICKS;
    public static final ModConfigSpec.IntValue ECHO_TRAP_SAFE_TICKS;

    // ===== Рокировка =====
    public static final ModConfigSpec.IntValue CASTLING_COOLDOWN_TICKS;
    public static final ModConfigSpec.DoubleValue CASTLING_MAX_DISTANCE;

    // ===== Разломы =====
    public static final ModConfigSpec.IntValue RIFT_SLOT_SPACING;
    public static final ModConfigSpec.IntValue RIFT_OFFLINE_WAIT_TICKS;
    public static final ModConfigSpec.IntValue RIFT_COUNTDOWN_TICKS;
    public static final ModConfigSpec.IntValue RIFT_LIFETIME_TICKS;
    public static final ModConfigSpec.IntValue RIFT_GROUP_SIZE;
    public static final ModConfigSpec.IntValue RIFT_BED_DISTANCE;
    public static final ModConfigSpec.BooleanValue RIFT_NATURAL;
    public static final ModConfigSpec.IntValue RIFT_SPAWN_INTERVAL_TICKS;
    public static final ModConfigSpec.DoubleValue RIFT_SPAWN_CHANCE;
    public static final ModConfigSpec.IntValue RIFT_SPAWN_MIN_DISTANCE;
    public static final ModConfigSpec.IntValue RIFT_SPAWN_MAX_DISTANCE;
    public static final ModConfigSpec.IntValue RIFT_SPAWN_SEPARATION;
    public static final ModConfigSpec.IntValue RIFT_MAX_NEAR_PLAYER;
    public static final ModConfigSpec.IntValue RIFT_ROOMS_BASE;
    public static final ModConfigSpec.IntValue DOMAIN_UNLOCK_LEVEL;
    public static final ModConfigSpec.IntValue DOMAIN_PLOT_SPACING;
    public static final ModConfigSpec.IntValue DOMAIN_PLOT_RADIUS;
    public static final ModConfigSpec.IntValue RIFT_MOBS_PER_ROOM;
    public static final ModConfigSpec.DoubleValue RIFT_HEALTH_PER_STAGE;
    public static final ModConfigSpec.DoubleValue RIFT_DAMAGE_PER_STAGE;
    public static final ModConfigSpec.DoubleValue RIFT_HEALTH_PER_PLAYER;
    public static final ModConfigSpec.DoubleValue RIFT_BOSS_HEALTH;
    public static final ModConfigSpec.IntValue SEAL_SHARDS;
    public static final ModConfigSpec.IntValue RIFT_CLOSE_AFTER_BOSS_TICKS;
    public static final ModConfigSpec.DoubleValue RIFT_PEARL_CHANCE_BASE;
    public static final ModConfigSpec.DoubleValue RIFT_PEARL_CHANCE_PER_STAGE;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.comment("Классы игроков (Монарх, Тинкер, Драконовод, Договорщик, Живописец)").push("classes");
        CLASS_DISTRIBUTION = b
                .comment("Сколько игроков может занимать один класс:",
                        "UNIQUE — только один; LIMITED — лимит из раздела limits; UNLIMITED — без ограничений")
                .defineEnum("distribution", com.moonDark.playerclass.ClassDistribution.UNIQUE);
        b.comment("Лимиты игроков на класс для режима LIMITED").push("limits");
        for (com.moonDark.playerclass.PlayerClass cls : com.moonDark.playerclass.PlayerClass.values()) {
            if (cls.isNone()) continue;
            CLASS_LIMITS.put(cls, b.defineInRange(cls.id(), 2, 1, 1000));
        }
        b.pop();
        b.pop();

        b.comment("Теневой Монарх: уровень, опыт, шанс взлома (геймкарта, раздел 5)").push("monarch");
        b.comment("Опыт за уровень n → n+1. Быстрая ступень до fastUntil: fastBase + fastPerLevel × n;",
                "дальше: base + coefficient × n^exponent. По умолчанию 100 уровень ≈ 150 000 опыта ≈ 100+ часов").push("level");
        LEVEL_FAST_UNTIL = b.defineInRange("fastUntil", 10, 1, 100);
        LEVEL_FAST_BASE = b.defineInRange("fastBase", 30, 1, 100000);
        LEVEL_FAST_PER_LEVEL = b.defineInRange("fastPerLevel", 25, 0, 100000);
        LEVEL_BASE = b.defineInRange("base", 200.0, 0.0, 1e7);
        LEVEL_COEFFICIENT = b.defineInRange("coefficient", 3.3, 0.0, 1e6);
        LEVEL_EXPONENT = b.defineInRange("exponent", 1.5, 0.5, 4.0);
        b.pop();
        b.comment("Опыт: за моба 1 + здоровье/4").push("xp");
        XP_BOSS_MULTIPLIER = b.comment("Множитель опыта за босса (тег c:bosses). TODO(balance)")
                .defineInRange("bossMultiplier", 5.0, 1.0, 100.0);
        XP_WARRIOR_SHARE = b.comment("Доля опыта Монарху за убийство его воином. TODO(balance)")
                .defineInRange("warriorShare", 0.5, 0.0, 1.0);
        b.pop();
        b.comment("Шанс взлома: min + (max − min) × (уровень/100)^exponent. Тег moon_dark:hack_blacklist не взламывается")
                .push("hack");
        HACK_CHANCE_MIN = b.defineInRange("chanceMin", 0.002, 0.0, 1.0);
        HACK_CHANCE_MAX = b.defineInRange("chanceMax", 0.97, 0.0, 1.0);
        HACK_CHANCE_EXPONENT = b.comment("Крутизна кривой. TODO(balance)").defineInRange("exponent", 2.0, 0.1, 10.0);
        b.pop();
        b.comment("Армия").push("army");
        ARMY_FIELD_LIMIT = b.comment("Сколько коллекционных воинов может быть на поле; 0 — без лимита (геймкарта: «не ограничено»)")
                .defineInRange("fieldLimit", 0, 0, 10000);
        ARMY_COOLDOWN_TICKS = b.comment("Перезарядка воина из коллекции после гибели или гибели владельца, тики (было 30 с). TODO(balance)")
                .defineInRange("cooldownTicks", 20 * 90, 0, 20 * 60 * 60);
        ARMY_BOSS_COOLDOWN_TICKS = b.comment("Перезарядка босса из коллекции, тики (было 30 с). TODO(balance)")
                .defineInRange("bossCooldownTicks", 20 * 240, 0, 20 * 60 * 60);
        b.comment("Боссы (тег c:bosses) — элита коллекции со своим лимитом: base + уровень / perLevels").push("bossCollection");
        ARMY_BOSS_LIMIT_BASE = b.comment("Слотов боссов на 1 уровне. TODO(balance)").defineInRange("base", 1, 0, 1000);
        ARMY_BOSS_LIMIT_PER_LEVELS = b.comment("+1 слот каждые N уровней; 0 — не растёт. TODO(balance)")
                .defineInRange("perLevels", 20, 0, 100);
        b.pop();
        b.comment("Параметры способностей классов воинов").push("roles");
        TANK_KNOCKBACK_RESISTANCE = b.comment("Танк: сопротивление отбрасыванию (держит строй). TODO(balance)")
                .defineInRange("tankKnockbackResistance", 0.6, 0.0, 1.0);
        HEALER_INTERVAL_TICKS = b.comment("Целитель, «Исцеление» (есть с начала): как часто лечит, тики. TODO(balance)")
                .defineInRange("healerIntervalTicks", 60, 5, 20 * 60);
        HEALER_HEAL_FRACTION = b.comment("Целитель: сколько лечит за раз, доля максимального здоровья цели. TODO(balance)")
                .defineInRange("healerHealFraction", 0.12, 0.0, 1.0);
        HEALER_RANGE = b.comment("Целитель: дальность лечения, блоки").defineInRange("healerRange", 12.0, 1.0, 64.0);
        b.pop();
        b.pop();
        b.comment("Защита Монарха без предметов: броня → аура → здоровье → амулет").push("defense");
        DEFENSE_ARMOR_PER_LEVEL = b.comment("Броня за уровень (атрибут). TODO(balance)").defineInRange("armorPerLevel", 0.2, 0.0, 10.0);
        DEFENSE_HEALTH_PER_LEVEL = b.comment("Доп. здоровье за уровень. TODO(balance)").defineInRange("healthPerLevel", 0.2, 0.0, 10.0);
        DEFENSE_REGEN_PER_LEVEL = b.comment("Регенерация здоровья в секунду за уровень. TODO(balance)")
                .defineInRange("regenPerLevel", 0.01, 0.0, 10.0);
        // Имена ключей новые (правки 4): в старых файлах конфига остались бы прежние 4 + 0,4 × уровень и 2/с
        AURA_BASE = b.comment("Аура: вместимость после пробуждения (узлы «Запас ауры» прибавляют сверху)")
                .defineInRange("auraCapacity", 10.0, 0.0, 1000.0);
        AURA_PER_LEVEL = b.comment("Прибавка вместимости ауры за уровень Монарха; 0 — растёт только деревом")
                .defineInRange("auraCapacityPerLevel", 0.0, 0.0, 100.0);
        AURA_REGEN_PER_SECOND = b.comment("Восстановление ауры в секунду (до правок 4 было 2). TODO(balance)")
                .defineInRange("auraRecoveryPerSecond", 0.5, 0.0, 1000.0);
        AURA_COOLDOWN_TICKS = b.comment("КД ауры после пробития, тики (В31: 30 с)").defineInRange("auraCooldownTicks", 600, 0, 72000);
        AMULET_COOLDOWN_TICKS = b.comment("КД амулета, тики (В30: 120 с)").defineInRange("amuletCooldownTicks", 2400, 0, 720000);
        AMULET_PAY_FRACTION = b.comment("Сколько максимального здоровья платит игрок за смертельный удар (геймкарта: 25%)")
                .defineInRange("amuletPayFraction", 0.25, 0.0, 1.0);
        b.pop();
        b.comment("С какого уровня Монарха можно изучить способность в дереве развития (рокировка ~5, амулет ~15);",
                        "ultimates — групповые ульты, открываются уровнем")
                .push("unlocks");
        UNLOCK_CASTLING_LEVEL = b.defineInRange("castling", 5, 1, 100);
        UNLOCK_AMULET_LEVEL = b.defineInRange("amulet", 15, 1, 100);
        UNLOCK_ULTIMATES_LEVEL = b.defineInRange("ultimates", 20, 1, 100);
        UNLOCK_SOUL_HARVEST_LEVEL = b.defineInRange("soulHarvest", 25, 1, 100);
        UNLOCK_DISSOLVE_LEVEL = b.defineInRange("dissolve", 25, 1, 100);
        UNLOCK_SLASHES_LEVEL = b.defineInRange("slashes", 30, 1, 100);
        b.pop();
        b.comment("Способности дерева развития").push("treeAbilities");
        SLASH_DAMAGE = b.comment("«Разрезы»: урон — доля урона удара мечом. TODO(balance)")
                .defineInRange("slashDamage", 0.5, 0.0, 10.0);
        SLASH_DISTANCE = b.comment("«Разрезы»: как далеко уходит разрез, блоки").defineInRange("slashDistance", 2.0, 0.5, 16.0);
        SOUL_HARVEST_AURA = b.comment("«Жатва душ»: сколько ауры возвращает убийство. TODO(balance)")
                .defineInRange("soulHarvestAura", 2.0, 0.0, 100.0);
        SOUL_HARVEST_COOLDOWN_CUT = b.comment("«Жатва душ»: на сколько тиков убийство сокращает перезарядку пробитой ауры")
                .defineInRange("soulHarvestCooldownCut", 60, 0, 72000);
        DISSOLVE_TICKS = b.comment("«Растворение»: сколько тиков игрок невидим и быстр после пробития ауры")
                .defineInRange("dissolveTicks", 80, 0, 20 * 60);
        b.pop();
        b.comment("Меч «Чёрная Луна»: доп. урон Монарха = bonusBase + bonusPerLevel × уровень").push("sword");
        SWORD_BONUS_BASE = b.defineInRange("bonusBase", 3.0, 0.0, 1000.0);
        SWORD_BONUS_PER_LEVEL = b.comment("TODO(balance)").defineInRange("bonusPerLevel", 2.5, 0.0, 100.0);
        SWORD_NIGHT_BONUS = b.comment("Доп. урон магией ночью (вопрос В35), 0 — выключить. TODO(balance)")
                .defineInRange("nightBonus", 15.0, 0.0, 1000.0);
        b.pop();
        b.pop();

        b.comment("Данж 40-го дня (Чистилище Малхора)").push("dungeon");
        DREAM_DAY = b
                .comment("С какого личного дня Пыль Малхора открывает Чистилище во сне")
                .defineInRange("dreamDay", 40, 1, 1000);
        FAIL_ROLLBACK_DAYS = b
                .comment("На сколько дней откатывается счётчик, когда погасли все три факела. TODO(balance)")
                .defineInRange("failRollbackDays", 10, 0, 1000);
        TRIAL_START_DELAY_TICKS = b
                .comment("Пауза перед стартом испытания после входа или возрождения, тики")
                .defineInRange("trialStartDelayTicks", 100, 0, 20 * 60);
        INSTANCE_SPACING = b
                .comment("Расстояние по X между экземплярами Чистилища разных игроков, блоки")
                .defineInRange("instanceSpacing", 1024, 256, 1 << 20);

        b.comment("Испытание «Расчёт» (шахматная доска)").push("calculation");
        CALCULATION_SELECT_TICKS = b
                .comment("Время на выбор клетки после показа ходов, тики. TODO(balance)")
                .defineInRange("selectTicks", 120, 20, 20 * 60);
        CALCULATION_MOVE_TICKS = b
                .comment("Время хода фигур, тики. Ферзь через всю доску идёт ~70 тиков. TODO(balance)")
                .defineInRange("moveTicks", 90, 40, 20 * 30);
        b.pop();

        b.comment("Испытание «Тень»: погоня по следу игрока").push("shadow");
        SHADOW_SPEED = b
                .comment("Скорость тени относительно максимальной скорости игрока (бег ≈ 5,6 блока/с). TODO(balance)")
                .defineInRange("speedFactor", 1.15, 0.1, 3.0);
        SHADOW_TRAINING_SPEED = b
                .comment("Скорость тени на обучающем участке. TODO(balance)")
                .defineInRange("trainingSpeedFactor", 0.7, 0.1, 3.0);
        SHADOW_CATCH_UP_DISTANCE = b
                .comment("Если тень отстала по следу дальше этого, она догоняет быстрее, блоки. TODO(balance)")
                .defineInRange("catchUpDistance", 22.0, 4.0, 500.0);
        SHADOW_CATCH_UP_FACTOR = b
                .comment("Во сколько раз тень ускоряется, когда сильно отстала. TODO(balance)")
                .defineInRange("catchUpFactor", 1.5, 1.0, 5.0);
        SHADOW_LOOP_SHORTCUT = b
                .comment("Срезать петли: если след пересёк сам себя, тень перескакивает на более позднюю часть",
                        "(бег по кругу не спасает)")
                .define("loopShortcut", true);
        SHADOW_DELAY_TICKS = b
                .comment("Задержка: через сколько тиков после старта тень выходит на след. TODO(balance)")
                .defineInRange("delayTicks", 60, 0, 20 * 60);
        SHADOW_RUNE_TICKS = b
                .comment("Сколько стоять у руны для активации, тики")
                .defineInRange("runeHoldTicks", 40, 1, 20 * 30);
        SHADOW_RUNE_RADIUS = b
                .comment("Радиус активации руны, блоки")
                .defineInRange("runeRadius", 2.5, 1.0, 8.0);
        SHADOW_PUSHBACK = b
                .comment("На сколько блоков следа руна отбрасывает тень назад. TODO(balance)")
                .defineInRange("pushbackBlocks", 14.0, 0.0, 200.0);
        SHADOW_SPEEDUP = b
                .comment("Насколько ускоряется тень после каждой руны (доля скорости игрока). TODO(balance)")
                .defineInRange("speedupPerRune", 0.05, 0.0, 1.0);
        b.pop();

        b.comment("Испытание «Эхо»: запись и воспроизведение прохода").push("echo");
        ECHO_RECORD_TICKS = b
                .comment("Максимальная длина записи эха, тики (Shift — закончить раньше). TODO(balance)")
                .defineInRange("recordTicks", 300, 20, 20 * 120);
        ECHO_HOLD_TICKS = b
                .comment("Сколько эхо стоит в конце записи, прежде чем раствориться, тики. TODO(balance)")
                .defineInRange("holdTicks", 400, 0, 20 * 600);
        ECHO_MAX = b
                .comment("Сколько эхо может существовать одновременно; жертва уменьшает число навсегда")
                .defineInRange("maxEchoes", 2, 1, 8);
        ECHO_SACRIFICE_TICKS = b
                .comment("Сколько держать Shift рядом с эхо на плите, чтобы пожертвовать им, тики")
                .defineInRange("sacrificeTicks", 30, 1, 20 * 10);
        ECHO_TORCH_GATE_TICKS = b
                .comment("Сколько держать Shift на алтаре факела, чтобы погасить факел, тики")
                .defineInRange("torchGateTicks", 40, 1, 20 * 10);
        ECHO_TRAP_ARMED_TICKS = b
                .comment("Ловушка: сколько тиков клетки смертельны. TODO(balance)")
                .defineInRange("trapArmedTicks", 40, 1, 20 * 30);
        ECHO_TRAP_SAFE_TICKS = b
                .comment("Ловушка: сколько тиков можно пройти. TODO(balance)")
                .defineInRange("trapSafeTicks", 24, 1, 20 * 30);
        b.pop();
        b.pop();

        b.comment("Рокировка: обмен местами с теневым воином через меч «Чёрная Луна»").push("castling");
        CASTLING_COOLDOWN_TICKS = b
                .comment("Перезарядка меча после рокировки, тики (20 тиков = 1 с). TODO(balance)")
                .defineInRange("cooldownTicks", 60, 0, 20 * 600);
        CASTLING_MAX_DISTANCE = b
                .comment("Максимальная дальность рокировки, блоки. TODO(balance)")
                .defineInRange("maxDistance", 64.0, 1.0, 512.0);
        b.pop();

        b.comment("Разломы: трещины в реальности и измерение moon_dark:rift (геймкарта, раздел 4)").push("rifts");
        RIFT_SLOT_SPACING = b
                .comment("Расстояние между экземплярами разломов в измерении, блоки (В36)")
                .defineInRange("slotSpacing", 2000, 256, 1 << 20);
        RIFT_OFFLINE_WAIT_TICKS = b
                .comment("Сколько ждать отключившегося участника, прежде чем выбросить его из разлома, тики (В38: 5 минут)")
                .defineInRange("offlineWaitTicks", 6000, 0, 20 * 60 * 60);
        RIFT_COUNTDOWN_TICKS = b
                .comment("Отсчёт после первого вступления в группу, тики")
                .defineInRange("countdownTicks", 200, 20, 20 * 120);
        RIFT_LIFETIME_TICKS = b
                .comment("Сколько живёт нетронутая трещина, тики. TODO(balance)")
                .defineInRange("lifetimeTicks", 24000, 200, 20 * 60 * 60 * 10);
        RIFT_GROUP_SIZE = b
                .comment("Наибольший размер группы")
                .defineInRange("groupSize", 4, 1, 16);
        RIFT_BED_DISTANCE = b
                .comment("Трещина не появляется ближе этого к кровати игрока, блоки (В37)")
                .defineInRange("bedDistance", 100, 0, 10000);
        b.comment("Подземелье внутри (этап 4.2): комнаты, сила мобов, босс, награда").push("dungeon");
        RIFT_ROOMS_BASE = b
                .comment("Комнат с мобами = это число + глубина; затем зал босса. TODO(balance)")
                .defineInRange("roomsBase", 1, 0, 20);
        RIFT_MOBS_PER_ROOM = b
                .comment("Мобов в комнате при одном игроке (+половина глубины, +2 за каждого игрока сверх первого). TODO(balance)")
                .defineInRange("mobsPerRoom", 3, 1, 30);
        RIFT_HEALTH_PER_STAGE = b
                .comment("Прибавка здоровья мобов за каждую ступень стадии (Царапина ×1, Бездна ×(1 + 4 × это)). TODO(balance)")
                .defineInRange("healthPerStage", 0.75, 0.0, 10.0);
        RIFT_DAMAGE_PER_STAGE = b
                .comment("Прибавка урона мобов за ступень стадии. TODO(balance)")
                .defineInRange("damagePerStage", 0.4, 0.0, 10.0);
        RIFT_HEALTH_PER_PLAYER = b
                .comment("Прибавка здоровья мобов за каждого игрока группы сверх первого (считается один раз на старте). TODO(balance)")
                .defineInRange("healthPerExtraPlayer", 0.35, 0.0, 5.0);
        RIFT_BOSS_HEALTH = b
                .comment("Множитель здоровья босса поверх стадии и группы. TODO(balance)")
                .defineInRange("bossHealth", 6.0, 1.0, 100.0);
        RIFT_CLOSE_AFTER_BOSS_TICKS = b
                .comment("Сколько разлом стоит после смерти босса (забрать воина и лут), тики")
                .defineInRange("closeAfterBossTicks", 1200, 100, 20 * 60 * 10);
        RIFT_PEARL_CHANCE_BASE = b
                .comment("Жемчужины Пустоты (только Монарху): бросков = глубина, шанс каждого = это + стадия × perStage; минимум одна. TODO(balance)")
                .defineInRange("pearlChanceBase", 0.3, 0.0, 1.0);
        RIFT_PEARL_CHANCE_PER_STAGE = b
                .defineInRange("pearlChancePerStage", 0.15, 0.0, 1.0);
        SEAL_SHARDS = b
                .comment("Сколько разных Осколков Печати нужно на Печать Повышения; 0 — min(3, число наполненных тем) (В15)")
                .defineInRange("sealShards", 0, 0, 3);
        b.pop();
        b.comment("Естественное появление").push("natural");
        RIFT_NATURAL = b
                .comment("Появляются ли разломы сами")
                .define("enabled", true);
        RIFT_SPAWN_INTERVAL_TICKS = b
                .comment("Как часто бросается попытка появления у каждого игрока, тики. TODO(balance)")
                .defineInRange("intervalTicks", 1200, 20, 20 * 60 * 60);
        RIFT_SPAWN_CHANCE = b
                .comment("Шанс появления за попытку (В37: разломы частые). TODO(balance)")
                .defineInRange("chance", 0.25, 0.0, 1.0);
        RIFT_SPAWN_MIN_DISTANCE = b
                .comment("Ближайшее расстояние от игрока, блоки")
                .defineInRange("minDistance", 24, 4, 512);
        RIFT_SPAWN_MAX_DISTANCE = b
                .comment("Дальнее расстояние от игрока, блоки")
                .defineInRange("maxDistance", 64, 8, 1024);
        RIFT_SPAWN_SEPARATION = b
                .comment("Разломы не появляются ближе этого друг к другу, блоки (В37)")
                .defineInRange("separation", 96, 0, 4096);
        RIFT_MAX_NEAR_PLAYER = b
                .comment("Сколько трещин может быть вокруг игрока (в радиусе 128 блоков)")
                .defineInRange("maxNearPlayer", 3, 1, 32);
        b.pop();
        b.pop();

        b.comment("Владения Монарха: личное измерение moon_dark:domain (геймкарта, раздел 8)").push("domain");
        DOMAIN_UNLOCK_LEVEL = b.comment("С какого уровня Монарха в дереве развития можно изучить «Владения»")
                .defineInRange("treeLevel", 20, 1, 100);
        DOMAIN_PLOT_SPACING = b.comment("Расстояние между участками Монархов в измерении, блоки")
                .defineInRange("plotSpacing", 1024, 128, 1 << 20);
        DOMAIN_PLOT_RADIUS = b.comment("Радиус острова участка, блоки (размер базы растёт с Замком — позже)")
                .defineInRange("plotRadius", 24, 12, 60);
        b.pop();

        SPEC = b.build();
    }

    private MoonDarkConfig() {
    }
}
