package com.moonDark.bind;

import com.moonDark.MoonDark;
import com.moonDark.client.gui.CollectionScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;

@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public class KeyInputHandler {

    private static boolean summonPressed = false;
    private static boolean capturePressed = false;
    private static boolean summonElitePressed = false;
    private static boolean returnPressed = false;
    private static boolean guiPressed = false;

    @SubscribeEvent
    public static void onKeyInput(InputEvent.Key event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;

        // V - радиальное меню приказов, пока клавиша удерживается
        if (KeyBindings.ARMY_MENU.isDown() && Minecraft.getInstance().screen == null
                && com.moonDark.playerclass.PlayerClasses.getClient(player) == com.moonDark.playerclass.PlayerClass.MONARCH) {
            Minecraft.getInstance().setScreen(new com.moonDark.client.gui.ArmyRadialScreen());
            return;
        }

        // U - дерево развития игрока (уровни пока есть только у Монарха)
        if (KeyBindings.PLAYER_TREE.consumeClick() && Minecraft.getInstance().screen == null
                && com.moonDark.playerclass.PlayerClasses.getClient(player) == com.moonDark.playerclass.PlayerClass.MONARCH) {
            Minecraft.getInstance().setScreen(new com.moonDark.client.gui.PlayerTreeScreen());
            return;
        }

        // H - владения Монарха: войти или выйти (уровень и прочие условия проверяет сервер)
        if (KeyBindings.DOMAIN.consumeClick() && Minecraft.getInstance().screen == null
                && com.moonDark.playerclass.PlayerClasses.getClient(player) == com.moonDark.playerclass.PlayerClass.MONARCH) {
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(com.moonDark.network.ServerboundDomainPacket.INSTANCE);
            return;
        }

        // Показать или скрыть ауру; пока она не пробуждена, клавиша молчит
        if (KeyBindings.AURA_LOOK.consumeClick() && Minecraft.getInstance().screen == null
                && com.moonDark.playerclass.PlayerClasses.getClient(player) == com.moonDark.playerclass.PlayerClass.MONARCH
                && com.moonDark.player.MonarchManager.getClientStats(player).hasNode(com.moonDark.player.tree.PlayerTreeNode.AURA)) {
            com.moonDark.client.ClientHooks.toggleAuraLook();
            return;
        }

        // G - «Приказ Короля»: уровень и перезарядку проверяет сервер
        if (KeyBindings.KINGS_ORDER.consumeClick() && Minecraft.getInstance().screen == null
                && com.moonDark.playerclass.PlayerClasses.getClient(player) == com.moonDark.playerclass.PlayerClass.MONARCH) {
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(com.moonDark.network.ServerboundKingsOrderPacket.INSTANCE);
            return;
        }

        // B - созвать всех воинов
        if (KeyBindings.SUMMON_ALL.isDown() && !summonPressed) {
            summonPressed = true;
            player.connection.sendCommand("summonall");
        } else if (!KeyBindings.SUMMON_ALL.isDown()) {
            summonPressed = false;
        }

        // N - захватить воина
        if (KeyBindings.CAPTURE.isDown() && !capturePressed) {
            capturePressed = true;
            player.connection.sendCommand("shadowcapture");
        } else if (!KeyBindings.CAPTURE.isDown()) {
            capturePressed = false;
        }

        // C - призвать всех элитных
        if (KeyBindings.SUMMON_ELITE_ALL.isDown() && !summonElitePressed) {
            summonElitePressed = true;
            player.connection.sendCommand("shadowsummonall");
        } else if (!KeyBindings.SUMMON_ELITE_ALL.isDown()) {
            summonElitePressed = false;
        }

        // R - вернуть элитных воинов в коллекцию
        if (KeyBindings.RETURN_ELITE.isDown() && !returnPressed) {
            returnPressed = true;
            player.connection.sendCommand("shadowreturn");
        } else if (!KeyBindings.RETURN_ELITE.isDown()) {
            returnPressed = false;
        }

        // J - открыть коллекцию
        if (KeyBindings.OPEN_COLLECTION.isDown() && !guiPressed) {
            guiPressed = true;
            MoonDark.LOGGER.debug("Открываем GUI");
            Minecraft.getInstance().setScreen(new CollectionScreen());
        } else if (!KeyBindings.OPEN_COLLECTION.isDown()) {
            guiPressed = false;
        }

        // K - энергетическая сфера
        // Групповая ульта магов («сфера») выключена по решению автора; код в ability/EnergySphere остаётся
//        if (KeyBindings.ENERGY_SPHERE.isDown() && !spherePressed) {
//            spherePressed = true;
//            player.connection.sendCommand("sphere");
//        } else if (!KeyBindings.ENERGY_SPHERE.isDown()) {
//            spherePressed = false;
//        }
    }
}