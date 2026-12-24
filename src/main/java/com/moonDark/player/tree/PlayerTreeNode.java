package com.moonDark.player.tree;

import com.moonDark.config.MoonDarkConfig;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntSupplier;

/**
 * Узел дерева развития Монарха (правки 4, «Переработка дерева развития»).
 * <p>
 * Один узел — одно изучение: рангов нет, каждое следующее улучшение — свой узел со своим id, ценой и
 * описанием («Здоровье I», «Здоровье II»…). Узел открывается, когда изучены <b>все</b> его родители.
 * <ul>
 *     <li>Центр пуст: пять ветвей начинаются от него и открыты сразу. Предмет «Ядро ауры»
 *     ({@link com.moonDark.item.AuraCoreItem}) ставит в центр узел «Аура» — он очков не стоит.</li>
 *     <li>Узлы, которым аура нужна ({@link #needsAura()}), до этого не показываются и не изучаются.</li>
 *     <li>Пять ветвей: Урон, Охота, Тень, Защита, Армия. Каждая заканчивается способностью.</li>
 *     <li>Между соседними ветвями — узлы-перемычки: родители в обеих ветвях.</li>
 *     <li>«Владения» стоят отдельно и ни с чем не связаны: нужны только уровень и очки.</li>
 * </ul>
 * Полная цена дерева равна очкам на 100 уровне ({@link PlayerTree#totalPoints(int)}) — проверяется
 * игровым тестом. Место узла задано в полярной раскладке: ветвь — направление, цепочка — полоса в ней.
 */
public final class PlayerTreeNode {

    /** Ветвь: цвет и направление от центра в градусах (0 — вправо, по часовой стрелке). */
    public enum Branch {
        CORE(0xFFC9A6FF, 0), DAMAGE(0xFFE8604C, -18), HUNT(0xFF6CCB8C, 54), SHADOW(0xFF7FA4F0, 126),
        DEFENSE(0xFFE6B84E, 198), ARMY(0xFFB57BFF, 270), DOMAIN(0xFF58D6D0, 90);

        private final int color;
        private final double angle;

        Branch(int color, double degrees) {
            this.color = color;
            this.angle = Math.toRadians(degrees);
        }

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public int color() {
            return color;
        }

        public double angle() {
            return angle;
        }
    }

    /** Что прибавляет узел. Одинаковые прибавки разных узлов складываются. */
    public enum Effect {
        MELEE_DAMAGE(true), ATTACK_SPEED(true), LIFESTEAL(true), MAX_HEALTH(false), ARMOR(false), TOUGHNESS(false),
        REGEN(false), KNOCKBACK(true), MOVE_SPEED(true), COOLDOWN(true), AURA(false), XP(true), EXECUTION(true), HACK(true),
        WARRIOR_HEALTH(true), WARRIOR_DAMAGE(true), ARMY_LIMIT(false), BOSS_LIMIT(false);

        private final boolean percent;

        Effect(boolean percent) {
            this.percent = percent;
        }

        public boolean percent() {
            return percent;
        }

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private static final Map<String, PlayerTreeNode> BY_ID = new LinkedHashMap<>();
    private static final List<PlayerTreeNode> ALL = new ArrayList<>();

    private final String id;
    private final String nameKey;
    /** Номер в цепочке; 0 — узел без номера. */
    private final int number;
    private final Branch branch;
    private final int cost;
    private final IntSupplier level;
    private final String icon;
    private final boolean ability;
    private final Map<Effect, Double> effects = new EnumMap<>(Effect.class);
    private final List<PlayerTreeNode> parents = new ArrayList<>();
    private boolean needsAura;
    private final float x;
    private final float y;

    private PlayerTreeNode(String nameKey, int number, Branch branch, int cost, IntSupplier level, String icon, boolean ability,
                           float x, float y) {
        this.id = number > 0 ? nameKey + "_" + number : nameKey;
        this.nameKey = nameKey;
        this.number = number;
        this.branch = branch;
        this.cost = cost;
        this.level = level;
        this.icon = icon;
        this.ability = ability;
        this.x = x;
        this.y = y;
        ALL.add(this);
        if (BY_ID.put(id, this) != null) throw new IllegalStateException("Повтор узла дерева: " + id);
    }

    // ===== Раскладка =====

    /** Расстояние от центра до первого узла ветви и между узлами цепочки, единицы холста дерева. */
    private static final float FIRST = 38, STEP = 21, LANE = 21;

    private static float px(Branch b, double step, double lane) {
        double r = FIRST + (step - 1) * STEP;
        return (float) (Math.cos(b.angle) * r - Math.sin(b.angle) * lane * LANE);
    }

    private static float py(Branch b, double step, double lane) {
        double r = FIRST + (step - 1) * STEP;
        return (float) (Math.sin(b.angle) * r + Math.cos(b.angle) * lane * LANE);
    }

    private static final IntSupplier NO_LEVEL = () -> 0;

    /**
     * Цепочка одинаковых улучшений: {@code count} узлов подряд, каждый следующий требует предыдущий.
     * Первый узел цепочки требует {@code root} (null — открыт сразу); место — полоса {@code lane}, начиная с {@code step}.
     */
    private static PlayerTreeNode[] chain(Branch branch, String key, String icon, int count, PlayerTreeNode root,
                                          double step, double lane, Object... effects) {
        PlayerTreeNode[] out = new PlayerTreeNode[count];
        PlayerTreeNode prev = root;
        for (int i = 0; i < count; i++) {
            out[i] = new PlayerTreeNode(key, i + 1, branch, 1, NO_LEVEL, icon, false,
                    px(branch, step + i, lane), py(branch, step + i, lane)).effects(effects).needs(prev);
            prev = out[i];
        }
        return out;
    }

    /** Способность в конце ветви. */
    private static PlayerTreeNode ability(Branch branch, String key, String icon, IntSupplier level, double step, double lane,
                                          PlayerTreeNode... parents) {
        return new PlayerTreeNode(key, 0, branch, 3, level, icon, true, px(branch, step, lane), py(branch, step, lane)).needs(parents);
    }

    /** Перемычка между соседними ветвями {@code a} и {@code b} (по часовой стрелке). */
    private static PlayerTreeNode bridge(Branch a, String key, String icon, PlayerTreeNode one, PlayerTreeNode two, Object... effects) {
        double angle = a.angle + Math.toRadians(36);
        double r = 112;
        return new PlayerTreeNode(key, 0, a, 2, NO_LEVEL, icon, false, (float) (Math.cos(angle) * r), (float) (Math.sin(angle) * r))
                .effects(effects).needs(one, two);
    }

    private PlayerTreeNode effects(Object... pairs) {
        for (int i = 0; i < pairs.length; i += 2) effects.put((Effect) pairs[i], ((Number) pairs[i + 1]).doubleValue());
        return this;
    }

    private PlayerTreeNode needs(PlayerTreeNode... nodes) {
        for (PlayerTreeNode node : nodes) if (node != null) parents.add(node);
        return this;
    }

    private PlayerTreeNode bound() {
        needsAura = true;
        return this;
    }

    /** Уровень из общего конфига; пока конфиг не загружен — значение по умолчанию. */
    private static IntSupplier level(java.util.function.Supplier<net.neoforged.neoforge.common.ModConfigSpec.IntValue> value) {
        return () -> {
            try {
                return value.get().get();
            } catch (IllegalStateException notLoaded) {
                return value.get().getDefault();
            }
        };
    }

    // ===== Узлы =====

    /** Прибавка здоровья одного узла (правки 4: «10 узлов на каждый по 0.25 хп»). */
    public static final double HEALTH_PER_NODE = 0.25;

    public static final PlayerTreeNode AURA, SLASHES, AMULET, CASTLING, DISSOLVE, SOUL_HARVEST, DOMAIN;

    static {
        AURA = new PlayerTreeNode("aura", 0, Branch.CORE, 0, NO_LEVEL, "moon_dark:aura_core", true, 0, 0);

        // ===== Урон: меч игрока → «Разрезы» =====
        Branch b = Branch.DAMAGE;
        PlayerTreeNode[] damage = chain(b, "damage", "minecraft:iron_sword", 8, null, 1, 0, Effect.MELEE_DAMAGE, 0.03);
        PlayerTreeNode[] speed = chain(b, "attack_speed", "minecraft:golden_sword", 4, damage[1], 3, -1, Effect.ATTACK_SPEED, 0.04);
        PlayerTreeNode[] execution = chain(b, "execution", "minecraft:netherite_axe", 3, damage[2], 4, 1, Effect.EXECUTION, 0.07);
        SLASHES = ability(b, "slashes", "minecraft:netherite_sword", level(() -> MoonDarkConfig.UNLOCK_SLASHES_LEVEL), 9.6, 0,
                damage[7], speed[3], execution[2]);

        // ===== Охота: опыт и взлом → «Жатва душ» =====
        b = Branch.HUNT;
        PlayerTreeNode[] xp = chain(b, "xp", "minecraft:experience_bottle", 5, null, 1, 0, Effect.XP, 0.08);
        PlayerTreeNode[] hack = chain(b, "hack", "minecraft:echo_shard", 6, xp[0], 2, 1, Effect.HACK, 0.08);
        SOUL_HARVEST = ability(b, "soul_harvest", "minecraft:soul_lantern", level(() -> MoonDarkConfig.UNLOCK_SOUL_HARVEST_LEVEL), 8.6, 0.5,
                xp[4], hack[5]).bound();

        // ===== Тень: скорость, перезарядка, запас ауры → «Растворение» =====
        b = Branch.SHADOW;
        PlayerTreeNode[] move = chain(b, "move_speed", "minecraft:feather", 5, null, 1, 0, Effect.MOVE_SPEED, 0.03);
        PlayerTreeNode[] cooldown = chain(b, "cooldown", "minecraft:clock", 5, move[0], 2, -1, Effect.COOLDOWN, 0.08);
        PlayerTreeNode[] capacity = chain(b, "aura_capacity", "minecraft:amethyst_shard", 5, move[1], 3, 1, Effect.AURA, 1.0);
        for (PlayerTreeNode n : capacity) n.bound();
        DISSOLVE = ability(b, "dissolve", "minecraft:phantom_membrane", level(() -> MoonDarkConfig.UNLOCK_DISSOLVE_LEVEL), 8.6, 0,
                move[4], cooldown[4], capacity[4]).bound();

        // ===== Защита: здоровье, броня, регенерация → Амулет =====
        b = Branch.DEFENSE;
        PlayerTreeNode[] health = chain(b, "health", "minecraft:golden_apple", 10, null, 1, 0, Effect.MAX_HEALTH, HEALTH_PER_NODE);
        PlayerTreeNode[] armor = chain(b, "armor", "minecraft:iron_chestplate", 6, health[1], 3, -1, Effect.ARMOR, 0.5, Effect.TOUGHNESS, 0.5);
        PlayerTreeNode[] regen = chain(b, "regen", "minecraft:glistering_melon_slice", 5, health[2], 4, 1, Effect.REGEN, 0.05);
        chain(b, "steadfast", "minecraft:shield", 2, armor[3], 7, -2, Effect.KNOCKBACK, 0.15);
        AMULET = ability(b, "amulet", "moon_dark:shackles_of_humility", level(() -> MoonDarkConfig.UNLOCK_AMULET_LEVEL), 11.6, 0,
                health[9], armor[5], regen[4]);

        // ===== Армия: места, здоровье и урон воинов → Рокировка =====
        b = Branch.ARMY;
        // Коллекция: на старте 5 мест и 1 для босса (конфиг), со всей цепочкой — 30 и 6
        PlayerTreeNode[] limit = chain(b, "army_limit", "minecraft:ender_chest", 5, null, 1, 0, Effect.ARMY_LIMIT, 5.0, Effect.BOSS_LIMIT, 1.0);
        PlayerTreeNode[] flesh = chain(b, "warrior_health", "minecraft:bone", 5, limit[0], 2, -1, Effect.WARRIOR_HEALTH, 0.05);
        PlayerTreeNode[] blade = chain(b, "warrior_damage", "minecraft:stone_sword", 5, limit[0], 2, 1, Effect.WARRIOR_DAMAGE, 0.05);
        CASTLING = ability(b, "castling", "minecraft:ender_pearl", level(() -> MoonDarkConfig.UNLOCK_CASTLING_LEVEL), 7.6, 0,
                limit[4], flesh[4], blade[4]);

        // ===== Перемычки между ветвями =====
        bridge(Branch.ARMY, "banner", "minecraft:white_banner", blade[2], speed[1], Effect.WARRIOR_DAMAGE, 0.05, Effect.MELEE_DAMAGE, 0.05);
        bridge(Branch.DAMAGE, "vampirism", "minecraft:ghast_tear", execution[0], xp[2], Effect.LIFESTEAL, 0.06);
        bridge(Branch.HUNT, "lure", "minecraft:goat_horn", hack[2], cooldown[2], Effect.XP, 0.10, Effect.HACK, 0.10);
        bridge(Branch.SHADOW, "dense_aura", "minecraft:amethyst_cluster", capacity[1], armor[1], Effect.AURA, 2.0).bound();
        bridge(Branch.DEFENSE, "one_flesh", "minecraft:nether_star", regen[0], flesh[2], Effect.WARRIOR_HEALTH, 0.05, Effect.REGEN, 0.05);

        // ===== Владения: отдельно, без связей =====
        DOMAIN = new PlayerTreeNode("domain", 0, Branch.DOMAIN, 5, level(() -> MoonDarkConfig.DOMAIN_UNLOCK_LEVEL),
                "moon_dark:storage_gate", true, 0, 232);
    }

    public static List<PlayerTreeNode> values() {
        return Collections.unmodifiableList(ALL);
    }

    @Nullable
    public static PlayerTreeNode byId(String id) {
        return BY_ID.get(id);
    }

    /** Полная стоимость дерева в очках. */
    public static int fullCost() {
        int sum = 0;
        for (PlayerTreeNode n : ALL) sum += n.cost;
        return sum;
    }

    // ===== Свойства =====

    public String id() {
        return id;
    }

    public Branch branch() {
        return branch;
    }

    public int cost() {
        return cost;
    }

    /** С какого уровня Монарха можно изучить; 0 — с любого. */
    public int level() {
        return level.getAsInt();
    }

    public String icon() {
        return icon;
    }

    /** Способность (открывает механику), а не прибавка к числу. */
    public boolean ability() {
        return ability;
    }

    /** Номер в цепочке («III» — 3); 0 — без номера. */
    public int number() {
        return number;
    }

    public Map<Effect, Double> effects() {
        return Collections.unmodifiableMap(effects);
    }

    public double value(Effect effect) {
        return effects.getOrDefault(effect, 0.0);
    }

    /** Узлы, без которых этот не открыть (нужны все). */
    public List<PlayerTreeNode> parents() {
        return Collections.unmodifiableList(parents);
    }

    /** Узел работает только с пробуждённой аурой: до неё его нет ни в дереве, ни в подсказках. */
    public boolean needsAura() {
        return needsAura;
    }

    /** Начало ветви: линия к нему идёт от центра. */
    public boolean root() {
        return parents.isEmpty() && this != AURA && this != DOMAIN;
    }

    /** Место на холсте дерева; центр — (0; 0). */
    public float x() {
        return x;
    }

    public float y() {
        return y;
    }

    /** Общее имя цепочки: к нему добавляется номер. */
    public String translationKey() {
        return "tree.moon_dark." + nameKey;
    }

    public String roman() {
        String[] r = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return number < r.length ? r[number] : String.valueOf(number);
    }

    @Override
    public String toString() {
        return id;
    }
}
