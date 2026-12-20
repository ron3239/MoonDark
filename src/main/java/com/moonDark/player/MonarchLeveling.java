package com.moonDark.player;

import com.moonDark.config.MoonDarkConfig;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/**
 * Формулы прокачки Монарха (геймкарта, раздел 5; вопрос В11 плана).
 * <p>
 * <b>Уровень.</b> Старт с 1, максимум 100. До 10 уровня — быстрая ступень
 * ({@code fastBase + fastPerLevel × n} опыта за уровень n → n+1), дальше стандартная
 * ({@code base + coefficient × n^exponent}). При значениях по умолчанию:
 * до 10 уровня ≈ 1 400 опыта (≈ 200 зомби, около часа-полутора), до 100 ≈ 150 000 опыта.
 * <p>
 * <b>Расчёт на 100 часов.</b> Опыт за моба ≈ 1 + здоровье/4 (зомби — 6). Активная игра даёт
 * ≈ 150 убийств в час сама и столько же воинами (воины дают половину опыта), то есть
 * ≈ 1 350 опыта в час; 150 000 опыта — около 110 часов. Разломы и боссы ускоряют путь.
 * <p>
 * <b>Шанс взлома.</b> {@code min + (max − min) × (уровень / 100)^exponent}:
 * 0,2% на старте, 97% на 100 уровне (на 1 уровне ≈ один воин на 480 убийств).
 */
public final class MonarchLeveling {

    public static final int MIN_LEVEL = 1;
    public static final int MAX_LEVEL = 100;
    /** Порог повышения (геймкарта): с 49 на 50 — только Печатью Повышения. */
    public static final int PROMOTION_LEVEL = 49;

    /** Боссы из общего тега модов. */
    public static final TagKey<EntityType<?>> BOSSES =
            TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath("c", "bosses"));
    /**
     * Элита: больше опыта Монарху и отдельный лимит коллекции. Включает {@code #c:bosses},
     * а также варден и древний страж, которые в общий тег боссов не входят.
     */
    public static final TagKey<EntityType<?>> ELITE =
            TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath("moon_dark", "elite"));
    /** Мобы, которых нельзя взломать. */
    public static final TagKey<EntityType<?>> HACK_BLACKLIST =
            TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath("moon_dark", "hack_blacklist"));

    private MonarchLeveling() {
    }

    /** Значение конфига или значение по умолчанию, если конфиг ещё не загружен (меню, клиент до входа). */
    private static <T> T cfg(net.neoforged.neoforge.common.ModConfigSpec.ConfigValue<T> value) {
        try {
            return value.get();
        } catch (IllegalStateException notLoaded) {
            return value.getDefault();
        }
    }

    /** Сколько опыта нужно, чтобы с уровня {@code level} перейти на следующий (0 на максимуме). */
    public static int xpToNext(int level) {
        if (level >= MAX_LEVEL) return 0;
        if (level < cfg(MoonDarkConfig.LEVEL_FAST_UNTIL)) {
            return cfg(MoonDarkConfig.LEVEL_FAST_BASE) + cfg(MoonDarkConfig.LEVEL_FAST_PER_LEVEL) * level;
        }
        return (int) Math.round(cfg(MoonDarkConfig.LEVEL_BASE)
                + cfg(MoonDarkConfig.LEVEL_COEFFICIENT) * Math.pow(level, cfg(MoonDarkConfig.LEVEL_EXPONENT)));
    }

    /** Весь опыт от 1 уровня до {@code level}. */
    public static long totalXpFor(int level) {
        long sum = 0;
        for (int l = MIN_LEVEL; l < Math.min(level, MAX_LEVEL); l++) sum += xpToNext(l);
        return sum;
    }

    /** Шанс взлома на уровне, 0…1. */
    public static double hackChance(int level) {
        double min = cfg(MoonDarkConfig.HACK_CHANCE_MIN);
        double max = cfg(MoonDarkConfig.HACK_CHANCE_MAX);
        double t = Math.max(0, Math.min(1, level / (double) MAX_LEVEL));
        return min + (max - min) * Math.pow(t, cfg(MoonDarkConfig.HACK_CHANCE_EXPONENT));
    }

    /** Босс или элитный моб (тег {@code moon_dark:elite}). */
    public static boolean isBoss(LivingEntity entity) {
        if (entity instanceof com.moonDark.entity.ShadowEntity shadow && shadow.bossOrigin()) return true;
        return entity.getType().is(ELITE) || entity.getType().is(BOSSES);
    }

    /** Можно ли взломать моба: не игрок, не воин армии, не в чёрном списке. */
    public static boolean canBeHacked(LivingEntity entity) {
        // Свой или чужой воин армии не взламывается повторно — иначе убитая тень «воскресает»
        // Боссы взламываются (правки 2, п. 7) и занимают отдельный лимит коллекции
        return !entity.getType().is(HACK_BLACKLIST)
                && !(entity instanceof net.minecraft.world.entity.player.Player)
                && !com.moonDark.army.Warriors.isWarrior(entity)
                && !(entity instanceof com.moonDark.entity.ShadowEntity);
    }

    /** Лимит боссов в коллекции на уровне: base + уровень / perLevels. */
    public static int bossLimit(int level) {
        int base = cfgInt(MoonDarkConfig.ARMY_BOSS_LIMIT_BASE);
        int per = cfgInt(MoonDarkConfig.ARMY_BOSS_LIMIT_PER_LEVELS);
        return base + (per > 0 ? level / per : 0);
    }

    private static int cfgInt(net.neoforged.neoforge.common.ModConfigSpec.IntValue value) {
        try {
            return value.get();
        } catch (IllegalStateException notLoaded) {
            return value.getDefault();
        }
    }

    /** Опыт Монарху за убийство моба. */
    public static int mobXp(LivingEntity entity) {
        double xp = 1 + entity.getMaxHealth() / 4.0;
        if (isBoss(entity)) xp *= cfg(MoonDarkConfig.XP_BOSS_MULTIPLIER);
        return Math.max(1, (int) Math.round(xp));
    }
}
