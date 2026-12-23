package com.moonDark.domain;

import com.moonDark.item.ShadowGear;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Что куёт Кузня владений (правки 8). Каждый уровень Кузни открывает новые части снаряжения:
 * <pre>
 * 1 — Сумеречный меч          6 — Теневые поножи и ботинки
 * 2 — Сумеречные шлем и грудь  7 — Пустотные меч и топор
 * 3 — Сумеречные поножи, ботинки, топор   8 — Пустотная броня целиком
 * 4 — Теневые меч и топор      9 — меч и топор Легата
 * 5 — Теневые шлем и грудь     10 — броня Легата
 * </pre>
 * Цена и время растут с «весом» части (меч 2 … нагрудник 8) и со ступенью. Готовое ложится на
 * склад владений и забирается через Передатчик; Кузня куёт выбранное, пока хватает ресурсов.
 * TODO(balance): цены и время.
 */
public final class ForgeRecipes {

    private ForgeRecipes() {
    }

    public record Recipe(ShadowGear.Grade grade, ShadowGear.Piece piece, int level, Map<DomainResource, Integer> cost, int work) {
        public Item item() {
            return ShadowGear.ITEMS.get(grade).get(piece).get();
        }

        public String id() {
            return BuiltInRegistries.ITEM.getKey(item()).toString();
        }
    }

    private static List<Recipe> all;

    public static List<Recipe> all() {
        if (all == null) {
            List<Recipe> out = new ArrayList<>();
            for (ShadowGear.Grade g : ShadowGear.Grade.values()) {
                for (ShadowGear.Piece p : ShadowGear.Piece.values()) out.add(make(g, p));
            }
            all = List.copyOf(out);
        }
        return all;
    }

    @Nullable
    public static Recipe byId(String id) {
        for (Recipe r : all()) if (r.id().equals(id)) return r;
        return null;
    }

    private static int unlock(ShadowGear.Grade g, ShadowGear.Piece p) {
        boolean weapon = p == ShadowGear.Piece.SWORD || p == ShadowGear.Piece.AXE;
        boolean top = p == ShadowGear.Piece.HELMET || p == ShadowGear.Piece.CHESTPLATE;
        return switch (g) {
            case DUSK -> p == ShadowGear.Piece.SWORD ? 1 : top ? 2 : 3;
            case SHADE -> weapon ? 4 : top ? 5 : 6;
            case VOID -> weapon ? 7 : 8;
            case LEGATE -> weapon ? 9 : 10;
        };
    }

    private static Recipe make(ShadowGear.Grade g, ShadowGear.Piece p) {
        int w = p.weight;
        Map<DomainResource, Integer> cost = new EnumMap<>(DomainResource.class);
        switch (g) {
            case DUSK -> {
                cost.put(DomainResource.DARK_MATTER, 4 * w);
                cost.put(DomainResource.IRON, w);
            }
            case SHADE -> {
                cost.put(DomainResource.DARK_MATTER, 8 * w);
                cost.put(DomainResource.IRON, w);
                cost.put(DomainResource.AMETHYST, w);
            }
            case VOID -> {
                cost.put(DomainResource.DARK_MATTER, 14 * w);
                cost.put(DomainResource.OBSIDIAN, w);
                cost.put(DomainResource.DIAMOND, Math.max(1, w / 2));
            }
            case LEGATE -> {
                cost.put(DomainResource.DARK_MATTER, 24 * w);
                cost.put(DomainResource.GOLD, w);
                cost.put(DomainResource.DIAMOND, w);
                cost.put(DomainResource.NETHERITE, 1);
            }
        }
        int work = 20 * w * (g.ordinal() + 1); // секунд работы одного мечника
        return new Recipe(g, p, unlock(g, p), cost, work);
    }

    /** Такт раз в секунду у работающей Кузни. @return изменился ли склад */
    static boolean tick(MinecraftServer server, DomainManager.Plot plot, Building b) {
        Recipe r = byId(b.transmuteTarget);
        if (r == null || b.level < r.level()) return false;
        b.buffer += b.workSpeed() * DomainLogic.debugSpeed;
        boolean shown = false;
        do {
            if (b.paid == 0) {
                // Ресурсы берутся в начале штуки: их не потратит стройка, пока идёт ковка
                if (!plot.storage.take(r.cost())) {
                    b.buffer = 0; // нечем ковать — работа не копится впрок
                    return false;
                }
                b.paid = 1;
            }
            if (b.buffer < r.work()) return true; // прогресс виден в окне
            b.buffer -= r.work();
            b.paid = 0;
            // «Запасливость»: у ремесленника иногда остаются ресурсы на ещё одну штуку
            if (plot.thrift && b.hasRole(com.moonDark.entity.ShadowRole.CRAFTSMAN) && server.overworld().random.nextFloat() < 0.2F) {
                plot.storage.refund(r.cost());
            }
            plot.storage.addProduct(r.item(), 1);
            net.minecraft.server.level.ServerLevel level = DomainManager.domainLevel(server);
            if (!shown && level != null) com.moonDark.effects.MoonEffects.forged(level, b.origin(plot.center()), b);
            shown = true; // при ускорении за такт куётся много штук — эффект один
        } while (!Production.made(server, plot, b, r.item()));
        return true;
    }
}
