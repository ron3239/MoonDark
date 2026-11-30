package com.moonDark.dungeon;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import top.theillusivec4.curios.api.CuriosApi;

/**
 * Снимает с игрока всё имущество перед входом в Чистилище и возвращает при выходе
 * (геймкарта, раздел 5: «во сне у человека нет ничего, кроме него самого»).
 * <p>
 * Сохраняются: инвентарь, броня и вторая рука, слоты Curios, уровень и опыт.
 * Результат — обычный {@link CompoundTag}, его хранит attachment сессии данжа,
 * поэтому вещи переживают смерть, выход из игры и перезапуск сервера.
 */
public final class InventoryStash {

    private static final String INVENTORY = "Inventory";
    private static final String CURIOS = "Curios";
    private static final String XP_LEVEL = "XpLevel";
    private static final String XP_PROGRESS = "XpProgress";
    private static final String XP_TOTAL = "XpTotal";

    private InventoryStash() {
    }

    /** Забрать всё у игрока. Инвентарь и слоты Curios после вызова пусты, опыт обнулён. */
    public static CompoundTag takeAll(Player player) {
        CompoundTag tag = new CompoundTag();

        tag.put(INVENTORY, player.getInventory().save(new ListTag()));
        player.getInventory().clearContent();

        CuriosApi.getCuriosInventory(player)
                .ifPresent(handler -> tag.put(CURIOS, handler.saveInventory(true)));

        tag.putInt(XP_LEVEL, player.experienceLevel);
        tag.putFloat(XP_PROGRESS, player.experienceProgress);
        tag.putInt(XP_TOTAL, player.totalExperience);
        setExperience(player, 0, 0, 0);

        player.inventoryMenu.broadcastChanges();
        return tag;
    }

    /**
     * Вернуть сохранённое. Всё, что игрок получил внутри данжа, пропадает:
     * инвентарь очищается перед восстановлением.
     */
    public static void restore(Player player, CompoundTag tag) {
        player.getInventory().clearContent();
        player.getInventory().load(tag.getList(INVENTORY, Tag.TAG_COMPOUND));

        if (tag.contains(CURIOS)) {
            ListTag curios = tag.getList(CURIOS, Tag.TAG_COMPOUND);
            CuriosApi.getCuriosInventory(player).ifPresent(handler -> handler.loadInventory(curios));
        }

        setExperience(player, tag.getInt(XP_LEVEL), tag.getFloat(XP_PROGRESS), tag.getInt(XP_TOTAL));

        player.inventoryMenu.broadcastChanges();
    }

    /** У {@link ServerPlayer} опыт выставляется через сеттеры, чтобы клиент получил обновление. */
    private static void setExperience(Player player, int level, float progress, int total) {
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.setExperienceLevels(level);
            serverPlayer.setExperiencePoints(Math.round(progress * serverPlayer.getXpNeededForNextLevel()));
        } else {
            player.experienceLevel = level;
            player.experienceProgress = progress;
        }
        player.totalExperience = total;
    }
}
