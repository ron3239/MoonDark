package com.moonDark.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.moonDark.hackvisual.ShadowMark;
import net.minecraft.world.entity.Entity;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.moonDark.attachment.DreamData;
import com.moonDark.attachment.ModAttachments;
import com.moonDark.dungeon.DungeonManager;
import com.moonDark.dungeon.DungeonSession;
import com.moonDark.dungeon.DungeonTrial;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import com.moonDark.playerclass.PlayerClass;
import com.moonDark.playerclass.PlayerClasses;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Arrays;

/**
 * Отладочная и административная команда мода: {@code /moondark}, коротко {@code /md}.
 * <pre>
 * /md class get [игрок]
 * /md class set &lt;игрок&gt; &lt;класс&gt;   (OP)
 * /md class reset &lt;игрок&gt;          (OP)
 * /md level get [игрок]
 * /md level set &lt;игрок&gt; &lt;уровень&gt;  (OP)
 * /md dream get [игрок]
 * /md dream day &lt;игрок&gt; &lt;день&gt;      (OP)
 * /md dungeon enter|exit &lt;игрок&gt;     (OP)
 * /md rift spawn &lt;тема&gt; &lt;стадия&gt; &lt;глубина&gt; | list | closeall   (OP)
 * </pre>
 */
public final class MoonDarkCommand {

    private static final DynamicCommandExceptionType UNKNOWN_CLASS = new DynamicCommandExceptionType(
            id -> Component.translatable("command.moon_dark.class.unknown", id));

    private MoonDarkCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralCommandNode<CommandSourceStack> root = dispatcher.register(
                Commands.literal("moondark")
                        .then(Commands.literal("class")
                                .then(Commands.literal("get")
                                        .executes(ctx -> showClass(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .executes(ctx -> showClass(ctx.getSource(), EntityArgument.getPlayer(ctx, "player")))))
                                .then(Commands.literal("set")
                                        .requires(src -> src.hasPermission(2))
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .then(Commands.argument("class", StringArgumentType.word())
                                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                                                Arrays.stream(PlayerClass.values())
                                                                        .filter(c -> !c.isNone())
                                                                        .map(PlayerClass::id), builder))
                                                        .executes(MoonDarkCommand::setClass))))
                                .then(Commands.literal("reset")
                                        .requires(src -> src.hasPermission(2))
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .executes(ctx -> resetClass(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"))))))
                        .then(Commands.literal("level")
                                .then(Commands.literal("get")
                                        .executes(ctx -> showLevel(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .executes(ctx -> showLevel(ctx.getSource(), EntityArgument.getPlayer(ctx, "player")))))
                                .then(Commands.literal("set")
                                        .requires(src -> src.hasPermission(2))
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .then(Commands.argument("level", IntegerArgumentType.integer(1, 100))
                                                        .executes(MoonDarkCommand::setLevel)))))
                        .then(Commands.literal("dream")
                                .then(Commands.literal("get")
                                        .executes(ctx -> showDream(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .executes(ctx -> showDream(ctx.getSource(), EntityArgument.getPlayer(ctx, "player")))))
                                .then(Commands.literal("day")
                                        .requires(src -> src.hasPermission(2))
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .then(Commands.argument("day", IntegerArgumentType.integer(0, 10000))
                                                        .executes(MoonDarkCommand::setDreamDay)))))
                        .then(Commands.literal("dungeon")
                                .requires(src -> src.hasPermission(2))
                                .then(Commands.literal("enter")
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .executes(ctx -> {
                                                    ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
                                                    return DungeonManager.getInstance().enter(player) ? 1 : 0;
                                                })))
                                .then(Commands.literal("exit")
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .executes(ctx -> {
                                                    ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
                                                    DungeonManager.getInstance().exitByAdmin(player);
                                                    return 1;
                                                })))
                                // Перейти к испытанию (для проверки): игрок должен быть в данже
                                .then(Commands.literal("trial")
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .then(Commands.argument("trial", StringArgumentType.word())
                                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                                                Arrays.stream(DungeonTrial.values()).map(DungeonTrial::id), builder))
                                                        .executes(ctx -> {
                                                            ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
                                                            DungeonTrial trial = DungeonTrial.byId(StringArgumentType.getString(ctx, "trial"));
                                                            if (!DungeonManager.getInstance().jumpToTrial(player, trial)) {
                                                                ctx.getSource().sendFailure(Component.translatable("command.moon_dark.dungeon.not_in"));
                                                                return 0;
                                                            }
                                                            ctx.getSource().sendSuccess(() -> Component.translatable(
                                                                    "command.moon_dark.dungeon.trial", player.getDisplayName(),
                                                                    Component.translatable("trial.moon_dark." + trial.id())), true);
                                                            return 1;
                                                        })))))
                        .then(RiftCommand.build())
                        .then(DomainCommand.build())
                        // ЭКСПЕРИМЕНТ (этап 3а): пометить мобов взломанными, чтобы сравнить вид
                        .then(Commands.literal("shadowmark")
                                .requires(src -> src.hasPermission(2))
                                .then(Commands.argument("targets", EntityArgument.entities())
                                        .then(Commands.argument("marked", BoolArgumentType.bool())
                                                .executes(ctx -> {
                                                    boolean marked = BoolArgumentType.getBool(ctx, "marked");
                                                    int n = 0;
                                                    for (Entity e : EntityArgument.getEntities(ctx, "targets")) {
                                                        ShadowMark.set(e, marked);
                                                        n++;
                                                    }
                                                    int count = n;
                                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                                            "shadow_mark=" + marked + ": " + count), true);
                                                    return count;
                                                }))))
        );
        dispatcher.register(Commands.literal("md").redirect(root));
    }

    // ==================== КЛАСС ====================

    private static int showClass(CommandSourceStack source, ServerPlayer player) {
        PlayerClass cls = PlayerClasses.get(player);
        source.sendSuccess(() -> Component.translatable("command.moon_dark.class.get",
                player.getDisplayName(), cls.displayName()), false);
        return 1;
    }

    private static int setClass(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        String id = StringArgumentType.getString(ctx, "class");
        PlayerClass cls = PlayerClass.byId(id);
        if (cls.isNone()) throw UNKNOWN_CLASS.create(id);

        switch (PlayerClasses.assign(player, cls)) {
            case OK -> source.sendSuccess(() -> Component.translatable("command.moon_dark.class.set",
                    player.getDisplayName(), cls.displayName()), true);
            case ALREADY_HAS -> source.sendFailure(Component.translatable("command.moon_dark.class.already",
                    player.getDisplayName(), cls.displayName()));
            case TAKEN -> {
                String holderName = PlayerClasses.holderOf(source.getServer(), cls)
                        .map(uuid -> source.getServer().getProfileCache().get(uuid)
                                .map(profile -> profile.getName()).orElse(uuid.toString()))
                        .orElse("?");
                source.sendFailure(Component.translatable("command.moon_dark.class.taken",
                        cls.displayName(), holderName));
                return 0;
            }
        }
        return 1;
    }

    private static int resetClass(CommandSourceStack source, ServerPlayer player) {
        PlayerClasses.reset(player);
        source.sendSuccess(() -> Component.translatable("command.moon_dark.class.reset",
                player.getDisplayName()), true);
        return 1;
    }

    // ==================== СОН И ДАНЖ ====================

    private static int showDream(CommandSourceStack source, ServerPlayer player) {
        DreamData dream = player.getData(ModAttachments.DREAM_DATA);
        DungeonSession session = DungeonManager.getInstance().session(player);
        source.sendSuccess(() -> Component.translatable("command.moon_dark.dream.get",
                player.getDisplayName(), dream.getDayCount(), dream.isDustActive(),
                dream.isDreamCompleted(), session.isActive(), session.getFuel(),
                session.getTrial().id()), false);
        return 1;
    }

    private static int setDreamDay(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        int day = IntegerArgumentType.getInteger(ctx, "day");
        player.getData(ModAttachments.DREAM_DATA).setDayCount(day);
        source.sendSuccess(() -> Component.translatable("command.moon_dark.dream.day_set",
                player.getDisplayName(), day), true);
        return 1;
    }

    // ==================== УРОВЕНЬ ====================

    private static int showLevel(CommandSourceStack source, ServerPlayer player) {
        MonarchStats stats = MonarchManager.get(player);
        source.sendSuccess(() -> Component.translatable("command.moon_dark.level.get",
                player.getDisplayName(), stats.getLevel(), stats.getXp()), false);
        return 1;
    }

    private static int setLevel(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        int level = IntegerArgumentType.getInteger(ctx, "level");
        MonarchManager.setLevel(player, level);
        source.sendSuccess(() -> Component.translatable("command.moon_dark.level.set",
                player.getDisplayName(), level), true);
        return 1;
    }
}
