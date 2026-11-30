package com.moonDark.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.moonDark.dungeon.DungeonManager;
import com.moonDark.dungeon.chess.ArenaMode;
import com.moonDark.dungeon.chess.ChessArenaController;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

public class DungeonCommand {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
                Commands.literal("dungeon")
                        // Отладочная команда: вход/сброс/арена только для операторов
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("enter")
                                .executes(context -> {
                                    CommandSourceStack source = context.getSource();
                                    if (source.getEntity() instanceof ServerPlayer player) {
                                        DungeonManager.getInstance().enterDungeon(player);
                                        return 1;
                                    }
                                    return 0;
                                })
                        )
                        .then(Commands.literal("reset")
                                .executes(context -> {
                                    CommandSourceStack source = context.getSource();
                                    if (source.getEntity() instanceof ServerPlayer player) {
                                        DungeonManager.getInstance().exitDungeon(player);
                                        source.sendSuccess(
                                                () -> net.minecraft.network.chat.Component.literal("§aПрогресс данжа сброшен!"),
                                                true
                                        );
                                        return 1;
                                    }
                                    return 0;
                                })
                        )
                        .then(Commands.literal("start")
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    BlockPos cornerPos = new BlockPos(7, 101, 1);
                                    ChessArenaController.getInstance().startArena(player, cornerPos, ArenaMode.RAID);
                                    return 1;
                                })
                        )
        );
    }
}