package com.moonDark.event;

import com.moonDark.MoonDark;
import com.moonDark.ability.EnergySphere.EnergySphereManager;
import com.moonDark.command.DungeonCommand;
import com.moonDark.command.MoonDarkCommand;
import com.moonDark.command.ShadowStatsCommand;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.MonarchStats;
import com.moonDark.playerclass.PlayerClasses;
import net.minecraft.server.level.ServerPlayer;
import com.moonDark.stats.ArmyManager;
import com.moonDark.stats.ShadowArmy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = MoonDark.MOD_ID)
public class CommonEvents {

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        ShadowStatsCommand.register(event.getDispatcher());
        DungeonCommand.register(event.getDispatcher());
        MoonDarkCommand.register(event.getDispatcher());
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            // Старые сохранения: прокачанный Монарх получает класс автоматически
            PlayerClasses.migrateLegacy(serverPlayer);
            PlayerClasses.sync(serverPlayer);
        }
        ArmyManager.refreshArmy(event.getEntity());
        ArmyManager.syncToClient(event.getEntity());
        MonarchManager.syncToClient(event.getEntity());
    }

    /**
     * Клиент хранит класс, коллекцию и характеристики Монарха в данных своего игрока, а при возрождении
     * и смене измерения клиентский игрок создаётся заново и эти данные теряет. Без повторной отправки
     * клиент считал игрока «без класса»: меню приказов не открывалось, коллекция была пустой до перезахода.
     */
    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        resync(event.getEntity());
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        // Опора под ногами хранится блоком прежнего измерения: без сброса сервер грузит чанк с теми же
        // координатами здесь и встаёт (падение после выхода из владений). Касается всех переходов мода
        event.getEntity().setOnGround(false);
        // Живые воины коллекции идут за владельцем; оставшиеся в выгруженных чанках возвращаются в коллекцию
        // Во владения воины не идут: возвращаются в коллекцию, а работу им даёт Монарх (правки 7)
        if (com.moonDark.domain.DomainManager.isDomainLevel(event.getEntity().level())) {
            ArmyManager.getArmy(event.getEntity()).recallStrays(event.getEntity());
        } else {
            ArmyManager.getArmy(event.getEntity()).followOwner(event.getEntity());
        }
        resync(event.getEntity());
    }

    private static void resync(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        PlayerClasses.sync(serverPlayer);
        ArmyManager.syncToClient(serverPlayer);
        MonarchManager.syncToClient(serverPlayer);
        com.moonDark.player.MonarchDefense.sendHud(serverPlayer);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();

        if (player.level().isClientSide) return;

        ShadowArmy army = ArmyManager.getArmy(player);
        army.tick();

        if (army.isDirty()) {
            ArmyManager.syncToClient(player);
            army.markClean();
        }

        MonarchStats monarch = MonarchManager.get(player);
        if (monarch.isDirty()) {
            MonarchManager.syncToClient(player);
            monarch.markClean();
        }

        EnergySphereManager.getInstance().tick(player);
    }
}
