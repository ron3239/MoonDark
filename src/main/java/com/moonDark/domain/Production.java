package com.moonDark.domain;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Заказы Кузни и Трансмутатора (правки 4): что делать и сколько штук. Здесь же — причина простоя:
 * раньше здание без ресурсов молча стояло, а окно всё равно писало «Куёт», и казалось, что
 * производство сломано. Причина считается одинаково на сервере и на клиенте — из данных участка.
 */
public final class Production {

    /** Заказ без числа: работать, пока не остановят. */
    public static final int ENDLESS = -1;
    public static final int MAX_ORDER = 9999;

    private Production() {
    }

    public static long day(Level level) {
        return level.getDayTime() / 24000L;
    }

    /** Поставить заказ (пустой предмет — остановить). Взятые под прежний заказ ресурсы возвращаются. */
    static void order(DomainManager.Plot plot, Building b, String itemId, int count) {
        boolean same = itemId.equals(b.transmuteTarget);
        if (!same) stop(plot, b);
        b.transmuteTarget = itemId;
        b.orderLeft = itemId.isEmpty() ? 0 : count <= 0 ? ENDLESS : Math.min(count, MAX_ORDER);
        b.orderTotal = b.orderLeft;
    }

    /** Остановить работу и вернуть на склад то, что взято на недоделанный предмет. */
    static void stop(DomainManager.Plot plot, Building b) {
        if (b.paid > 0) {
            if (b.type == BuildingType.FORGE) {
                ForgeRecipes.Recipe r = ForgeRecipes.byId(b.transmuteTarget);
                if (r != null) plot.storage.refund(r.cost());
            } else if (b.type == BuildingType.SCRIPTORIUM) {
                plot.storage.refund(Map.of(DomainResource.VOID_PEARL, (int) b.paid));
            } else {
                plot.storage.refund(Map.of(DomainResource.DARK_MATTER, (int) Math.min(Integer.MAX_VALUE, b.paid)));
            }
        }
        b.paid = 0;
        b.buffer = 0;
        b.transmuteTarget = "";
        b.orderLeft = 0;
        b.orderTotal = 0;
    }

    /** Готова одна штука. @return true — заказ выполнен, здание остановлено */
    static boolean made(MinecraftServer server, DomainManager.Plot plot, Building b, Item item) {
        if (b.orderLeft < 0) return false;
        if (--b.orderLeft > 0) return false;
        int total = b.orderTotal;
        stop(plot, b);
        ServerPlayer owner = plot.owner() == null ? null : server.getPlayerList().getPlayer(plot.owner());
        if (owner != null) {
            owner.displayClientMessage(Component.translatable("message.moon_dark.domain.order_done", b.type.displayName(),
                    item.getDescription(), total).withStyle(ChatFormatting.LIGHT_PURPLE), false);
        }
        return true;
    }

    /** Почему здание сейчас не производит, или null — работает (или ему нечего делать). */
    @Nullable
    public static Component problem(DomainManager.Plot plot, Building b, long day, boolean client) {
        boolean orders = b.type == BuildingType.FORGE || b.type == BuildingType.TRANSMUTER || b.type == BuildingType.SCRIPTORIUM;
        if (orders && b.transmuteTarget.isEmpty()) return null;
        if (b.constructing()) return Component.translatable("gui.moon_dark.domain.stop.construction");
        if (b.workers.isEmpty()) return Component.translatable("gui.moon_dark.domain.stop.workers");
        BuildingDefs.Level def = BuildingDefs.level(b.type, b.level, client);
        switch (b.type) {
            case FORGE -> {
                ForgeRecipes.Recipe r = ForgeRecipes.byId(b.transmuteTarget);
                if (r == null || b.paid > 0 || plot.storage.has(r.cost())) return null;
                return missing(plot, r.cost());
            }
            case TRANSMUTER -> {
                if (def != null && b.day == day && b.dayUsed >= (long) def.stat("daily_limit")) {
                    return Component.translatable("gui.moon_dark.domain.stop.daily");
                }
                if (plot.storage.get(DomainResource.DARK_MATTER) <= 0) return missing(plot, Map.of(DomainResource.DARK_MATTER, 1));
            }
            case MINE -> {
                if (plot.storage.get(DomainResource.DARK_MATTER) >= plot.capacity(client)) {
                    return Component.translatable("gui.moon_dark.domain.stop.full");
                }
            }
            default -> {
            }
        }
        return null;
    }

    private static Component missing(DomainManager.Plot plot, Map<DomainResource, Integer> cost) {
        MutableComponent list = Component.empty();
        boolean first = true;
        for (var e : cost.entrySet()) {
            long lack = e.getValue() - plot.storage.get(e.getKey());
            if (lack <= 0) continue;
            if (!first) list.append(", ");
            list.append(e.getKey().displayName()).append(" " + lack);
            first = false;
        }
        return Component.translatable("gui.moon_dark.domain.stop.missing", list);
    }

    /** Доля готовности текущей штуки, 0–1. */
    public static double progress(Building b, boolean client) {
        if (b.transmuteTarget.isEmpty()) return 0;
        if (b.type == BuildingType.FORGE) {
            ForgeRecipes.Recipe r = ForgeRecipes.byId(b.transmuteTarget);
            return r == null ? 0 : Math.min(1, b.buffer / Math.max(1, r.work()));
        }
        int rate = Transmutation.rate(b.transmuteTarget, client);
        return rate <= 0 ? 0 : Math.min(1, b.paid / (double) rate);
    }

    /** Секунд работы на одну штуку при нынешних рабочих (без суточного лимита). */
    public static double secondsPerItem(Building b, String itemId, boolean client) {
        double speed = Math.max(0.01, b.workSpeed());
        if (b.type == BuildingType.FORGE) {
            ForgeRecipes.Recipe r = ForgeRecipes.byId(itemId);
            return r == null ? 0 : r.work() / speed;
        }
        BuildingDefs.Level def = BuildingDefs.level(b.type, Math.max(1, b.level), client);
        double perMin = def == null ? 1 : Math.max(0.01, def.stat("dark_matter_per_min"));
        return Transmutation.rate(itemId, client) * 60.0 / (perMin * speed);
    }
}
