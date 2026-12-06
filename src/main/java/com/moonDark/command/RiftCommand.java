package com.moonDark.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.moonDark.rift.RiftEntity;
import com.moonDark.rift.RiftInstance;
import com.moonDark.rift.RiftManager;
import com.moonDark.rift.RiftStage;
import com.moonDark.rift.RiftTheme;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.UUID;

/**
 * {@code /md rift spawn <тема> <стадия> <глубина>} — трещина перед исполнителем;
 * {@code /md rift list} — открытые разломы; {@code /md rift closeall} — выгнать всех и закрыть.
 */
final class RiftCommand {

    private RiftCommand() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("rift")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("spawn")
                        .then(Commands.argument("theme", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(
                                        Arrays.stream(RiftTheme.values()).map(RiftTheme::id), b))
                                .then(Commands.argument("stage", StringArgumentType.word())
                                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(
                                                Arrays.stream(RiftStage.values()).map(RiftStage::id), b))
                                        .then(Commands.argument("depth", IntegerArgumentType.integer(1, 5))
                                                .executes(RiftCommand::spawn)))))
                .then(Commands.literal("list").executes(RiftCommand::list))
                .then(Commands.literal("closeall").executes(RiftCommand::closeAll));
    }

    private static int spawn(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        RiftTheme theme = RiftTheme.byId(StringArgumentType.getString(ctx, "theme"));
        RiftStage stage = RiftStage.byId(StringArgumentType.getString(ctx, "stage"));
        int depth = IntegerArgumentType.getInteger(ctx, "depth");
        if (RiftManager.isRiftLevel(src.getLevel())) {
            src.sendFailure(Component.translatable("command.moon_dark.rift.inside"));
            return 0;
        }
        Vec3 pos = src.getPosition();
        if (src.getEntity() != null) {
            Vec3 look = src.getEntity().getLookAngle();
            pos = pos.add(new Vec3(look.x, 0, look.z).normalize().scale(3));
        }
        RiftEntity rift = RiftEntity.create(src.getLevel(), theme, stage, depth);
        rift.moveTo(pos.x, Math.floor(pos.y), pos.z, 0, 0);
        src.getLevel().addFreshEntity(rift);
        src.sendSuccess(() -> Component.translatable("command.moon_dark.rift.spawned",
                Component.translatable("rift.moon_dark.theme." + theme.id()),
                Component.translatable("rift.moon_dark.stage." + stage.id()), depth), true);
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        RiftManager manager = RiftManager.get(ctx.getSource().getServer());
        if (manager.instances().isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.translatable("command.moon_dark.rift.none"), false);
            return 0;
        }
        for (RiftInstance instance : manager.instances()) {
            ctx.getSource().sendSuccess(() -> Component.literal("#" + instance.id() + " слот " + instance.slot() + " "
                    + instance.theme().id() + " " + instance.stage().id() + " " + instance.depth()
                    + " — участников " + instance.participants().size()), false);
        }
        return manager.instances().size();
    }

    private static int closeAll(CommandContext<CommandSourceStack> ctx) {
        RiftManager manager = RiftManager.get(ctx.getSource().getServer());
        int count = manager.instances().size();
        for (RiftInstance instance : new ArrayList<>(manager.instances())) {
            for (UUID uuid : new ArrayList<>(instance.participants())) {
                ServerPlayer player = ctx.getSource().getServer().getPlayerList().getPlayer(uuid);
                if (player != null) manager.leave(player, true);
            }
            if (manager.get(instance.id()) != null) manager.close(ctx.getSource().getServer(), instance);
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("command.moon_dark.rift.closed", count), true);
        return count;
    }
}
