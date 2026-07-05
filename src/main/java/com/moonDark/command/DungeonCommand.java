package com.moonDark.command;

import com.mojang.brigadier.CommandDispatcher;
import com.moonDark.dungeon.DungeonManager;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;

public class DungeonCommand {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
                Commands.literal("dungeon")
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
        );
    }
}