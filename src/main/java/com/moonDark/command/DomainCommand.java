package com.moonDark.command;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.moonDark.domain.Building;
import com.moonDark.domain.DomainLogic;
import com.moonDark.domain.DomainManager;
import com.moonDark.domain.DomainResource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Arrays;
import java.util.stream.Stream;

/**
 * Команды владений для проверки и отладки (правки 8):
 * {@code /md domain give <ресурс|all> <кол-во>} — на склад исполнителя (до вместимости);
 * {@code /md domain finish} — завершить все стройки; {@code /md domain speed <множитель>} — ускорить
 * стройки и добычу на всём сервере до перезапуска; {@code /md domain info} — сводка участка.
 */
final class DomainCommand {

    private DomainCommand() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("domain")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("give")
                        .then(Commands.argument("resource", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(
                                        Stream.concat(Stream.of("all"), Arrays.stream(DomainResource.values()).map(DomainResource::id)), b))
                                .then(Commands.argument("amount", LongArgumentType.longArg(1))
                                        .executes(DomainCommand::give))))
                .then(Commands.literal("finish").executes(DomainCommand::finish))
                .then(Commands.literal("speed")
                        .then(Commands.argument("multiplier", DoubleArgumentType.doubleArg(0.1, 1000))
                                .executes(DomainCommand::speed)))
                .then(Commands.literal("info").executes(DomainCommand::info));
    }

    private static DomainManager.Plot plot(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        DomainManager.Plot plot = DomainManager.get(ctx.getSource().getServer()).existing(player.getUUID());
        if (plot == null) ctx.getSource().sendFailure(Component.translatable("command.moon_dark.domain.none"));
        return plot;
    }

    private static int give(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        DomainManager.Plot plot = plot(ctx);
        if (plot == null) return 0;
        String id = StringArgumentType.getString(ctx, "resource");
        long amount = LongArgumentType.getLong(ctx, "amount");
        long cap = plot.capacity(false);
        if (id.equals("all")) {
            for (DomainResource r : DomainResource.values()) plot.storage.add(r, amount, cap);
        } else {
            DomainResource r = Arrays.stream(DomainResource.values()).filter(x -> x.id().equals(id)).findFirst().orElse(null);
            if (r == null) {
                ctx.getSource().sendFailure(Component.translatable("command.moon_dark.domain.bad_resource", id));
                return 0;
            }
            plot.storage.add(r, amount, cap);
        }
        DomainLogic.changed(ctx.getSource().getServer(), plot);
        ctx.getSource().sendSuccess(() -> Component.translatable("command.moon_dark.domain.given", amount, id, cap), true);
        return 1;
    }

    private static int finish(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        DomainManager.Plot plot = plot(ctx);
        if (plot == null) return 0;
        int n = DomainLogic.finishAll(ctx.getSource().getServer(), plot);
        ctx.getSource().sendSuccess(() -> Component.translatable("command.moon_dark.domain.finished", n), true);
        return n;
    }

    private static int speed(CommandContext<CommandSourceStack> ctx) {
        double m = DoubleArgumentType.getDouble(ctx, "multiplier");
        DomainLogic.debugSpeed = m;
        ctx.getSource().sendSuccess(() -> Component.translatable("command.moon_dark.domain.speed", m), true);
        return 1;
    }

    private static int info(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        DomainManager.Plot plot = plot(ctx);
        if (plot == null) return 0;
        CommandSourceStack src = ctx.getSource();
        src.sendSuccess(() -> Component.translatable("command.moon_dark.domain.info", plot.castleLevel(),
                plot.radius(false), plot.workerCount(), plot.slots(false), plot.capacity(false), DomainLogic.debugSpeed), false);
        for (Building b : plot.buildings.values()) {
            String state = b.constructing() ? " → " + b.targetLevel + " (" + (int) b.progress + ")" : "";
            src.sendSuccess(() -> Component.literal(" #" + b.id + " ").append(b.type.displayName())
                    .append(" " + b.level + state + ", ⚒" + b.workers.size()), false);
        }
        return 1;
    }
}
