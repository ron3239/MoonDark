// ShadowStatsCommand.java
//ошибки норм
package com.moonDark.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import com.moonDark.stats.ShadowStats;
import com.moonDark.network.OpenCollectionScreenPacket;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.List;

public class ShadowStatsCommand {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
                Commands.literal("shadowstats")
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            if (source.getEntity() instanceof Player player) {
                                return showStats(source, player);
                            }
                            return 0;
                        })
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(context -> {
                                    CommandSourceStack source = context.getSource();
                                    ServerPlayer target = EntityArgument.getPlayer(context, "player");
                                    return showStats(source, target);
                                })
                        )
                        .then(Commands.literal("reset")
                                .requires(source -> source.hasPermission(2))
                                .executes(context -> {
                                    CommandSourceStack source = context.getSource();
                                    if (source.getEntity() instanceof Player player) {
                                        ShadowStats.resetStats(player);
                                        source.sendSuccess(() -> Component.literal("§aСтатистика сброшена!"), false);
                                    }
                                    return 1;
                                })
                        )

        );
        dispatcher.register(
                Commands.literal("shadowarmy")
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            if (source.getEntity() instanceof Player player) {
                                ShadowArmy army = ArmyManager.getArmy(player);
                                int totalActive = army.getTotalActiveCount();
                                int elite = army.getEliteCount();
                                int temporary = army.getTemporaryCount();
                                int collection = army.getCollectionSize();

                                source.sendSuccess(() -> Component.literal(
                                        "§5§l=== ТЕНЕВАЯ АРМИЯ ===\n" +
                                                "§7Всего на поле: §f" + totalActive + "\n" +
                                                "§7  - Элитных: §d" + elite + "\n" +
                                                "§7  - Временных: §e" + temporary + "\n" +
                                                "§7В коллекции: §b" + collection + "§7/§f" + army.getMaxCollectionSize()
                                ), false);
                                return 1;
                            }
                            return 0;
                        })
        );
        //позвать всех к себе
        dispatcher.register(
                Commands.literal("summonall")
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            if (source.getEntity() instanceof Player player) {
                                if (!PlayerClasses.requireMonarch(player)) return 0;
                                ShadowArmy.executeSummon(player);
                            }
                            return 1;
                        })
        );

        //обернуть воина в коллекцию
        dispatcher.register(
                Commands.literal("shadowcapture")
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            if (source.getEntity() instanceof Player player) {
                                if (!PlayerClasses.requireMonarch(player)) return 0;
                                ShadowArmy army = ArmyManager.getArmy(player);
                                army.captureLookingWarrior(player);
                                ArmyManager.syncToClient(player);
                            }
                            return 1;
                        })
        );

        // Команда /shadowsummonall - призвать всех элитных воинов
        dispatcher.register(
                Commands.literal("shadowsummonall")
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            if (source.getEntity() instanceof Player player) {
                                if (!PlayerClasses.requireMonarch(player)) return 0;
                                ShadowArmy army = ArmyManager.getArmy(player);
                                army.summonAllEliteAtPlayer(player);
                            }
                            return 1;
                        })
        );
        // /shadowreturn - вернуть всех элитных воинов в коллекцию
        dispatcher.register(
                Commands.literal("shadowreturn")
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            if (source.getEntity() instanceof Player player) {
                                if (!PlayerClasses.requireMonarch(player)) return 0;
                                ShadowArmy army = ArmyManager.getArmy(player);
                                army.returnAllEliteToCollection();
                                player.sendSystemMessage(
                                        Component.literal("§5§l⛓️ §fВсе элитные воины возвращены в коллекцию!")
                                );
                            }
                            return 1;
                        })
        );
        dispatcher.register(
                Commands.literal("shadowgui")
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            if (source.getEntity() instanceof ServerPlayer player) {
                                // Экран открывает клиент по пакету
                                PacketDistributor.sendToPlayer(player, OpenCollectionScreenPacket.INSTANCE);
                            }
                            return 1;
                        })
        );
// Команда для просмотра статистики Монарха
        dispatcher.register(
                Commands.literal("monarch")
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            if (source.getEntity() instanceof Player player) {
                                MonarchStats monarch = MonarchManager.get(player);

                                player.sendSystemMessage(
                                        Component.literal(
                                                "§5§l╔══════════════════════════════════╗\n" +
                                                        "§5§l║      §d§lСТАТИСТИКА МОНАРХА      §5§l║\n" +
                                                        "§5§l╠══════════════════════════════════╣\n" +
                                                        "§5§l║ §7Уровень:      §f" + monarch.getLevel() + " §7/ §f100§5§l          ║\n" +
                                                        "§5§l║ §7Титул:        §f" + monarch.getLevelName() + "§5§l       ║\n" +
                                                        "§5§l║ §7XP:           §f" + monarch.getXp() + "§5§l              ║\n" +
                                                        "§5§l║ §7Лимит армии:  §f" + monarch.getArmyLimit() + "§5§l              ║\n" +
                                                        "§5§l║ §7Бонус урона:  §a+" + (int) (monarch.getDamageBonus() * 100) + "%§5§l            ║\n" +
                                                        "§5§l║ §7Бонус здоровья: §a+" + (int) (monarch.getHealthBonus() * 100) + "%§5§l          ║\n" +
                                                        "§5§l╚══════════════════════════════════╝"
                                        )
                                );
                            }
                            return 1;
                        })
        );

// Команда для добавления XP (только для тестирования)
        dispatcher.register(
                Commands.literal("shadowaddxp")
                        .requires(source -> source.hasPermission(2))  // Только ОП
                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, 10000))
                                .executes(context -> {
                                    CommandSourceStack source = context.getSource();
                                    if (source.getEntity() instanceof Player player) {
                                        int amount = IntegerArgumentType.getInteger(context, "amount");
                                        boolean leveledUp = MonarchManager.addXp(player, amount);
                                        MonarchStats monarch = MonarchManager.get(player);

                                        player.sendSystemMessage(
                                                Component.literal("§a+ " + amount + " XP! §7Текущий уровень: §f" + monarch.getLevel())
                                        );

                                        if (leveledUp) {
                                            player.sendSystemMessage(
                                                    Component.literal("§5§l✨ ПОЗДРАВЛЯЮ! Ты достиг §d§l" + monarch.getLevelName() + "§5§l уровня! ✨")
                                            );
                                        }
                                    }
                                    return 1;
                                })
                        )
        );
        dispatcher.register(
                Commands.literal("monarchsetlevel")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("level", IntegerArgumentType.integer(0, 100))
                                .executes(context -> {
                                    CommandSourceStack source = context.getSource();
                                    if (source.getEntity() instanceof Player player) {
                                        int level = IntegerArgumentType.getInteger(context, "level");
                                        MonarchManager.setLevel(player, level);
                                        MonarchStats monarch = MonarchManager.get(player);

                                        player.sendSystemMessage(
                                                Component.literal("§aУровень Монарха установлен на §f" + level + " §a(" + monarch.getLevelName() + "§a)")
                                        );
                                    }
                                    return 1;
                                })
                        )
        );
        // Групповая ульта магов («сфера») выключена по решению автора; код в ability/EnergySphere остаётся
//        dispatcher.register(
//                Commands.literal("sphere")
//                        .executes(context -> {
//                            CommandSourceStack source = context.getSource();
//                            if (source.getEntity() instanceof Player player) {
//                                if (!PlayerClasses.requireMonarch(player)) return 0;
//                                if (EnergySphereManager.getInstance().isSphereActive(player)) {
//                                    // Если сфера активна - выстреливаем
//                                    EnergySphereAbility.activate(player);
//                                    player.sendSystemMessage(
//                                            Component.literal("§a✦ Сфера выпущена!")
//                                    );
//                                } else {
//                                    // Если не активна - создаём
//                                    EnergySphereManager.getInstance().startSphere(player);
//                                    player.sendSystemMessage(
//                                            Component.literal("§b✦ Начинаем сбор энергии...")
//                                    );
//                                }
//                                return 1;
//                            }
//                            return 0;
//                        })
//        );


    }

    private static int showStats(CommandSourceStack source, Player target) {
        int shadowKills = ShadowStats.getShadowKills(target);
        int totalKills = ShadowStats.getTotalKills(target);
        String rank = ShadowStats.getRank(shadowKills);
        int nextRank = ShadowStats.getNextRankThreshold(shadowKills);
        int needed = nextRank - shadowKills;

        source.sendSuccess(() -> Component.literal(
                "§5✦ §fТеневых убийств: §d" + shadowKills +
                        " §8| §7Всего: §f" + totalKills +
                        " §8| §5" + rank
        ), false);

        if (needed > 0) {
            source.sendSuccess(() -> Component.literal(
                    "  §7До следующего ранга: §e" + needed + " §7убийств"
            ), false);
        } else {
            source.sendSuccess(() -> Component.literal(
                    "  §6§l✦ МАКСИМАЛЬНЫЙ РАНГ! ✦"
            ), false);
        }

        return 1;
    }

}