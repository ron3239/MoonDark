package com.moonDark.bind;

import com.moonDark.MoonDark;
import com.moonDark.ability.EnergySphere.EnergySphereAbility;
import com.moonDark.client.gui.CollectionScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public class KeyInputHandler {

    private static boolean summonPressed = false;
    private static boolean capturePressed = false;
    private static boolean summonElitePressed = false;
    private static boolean returnPressed = false;
    private static boolean guiPressed = false;
    private  static boolean spherePressed = false;

    @SubscribeEvent
    public static void onKeyInput(InputEvent.Key event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;

        // B - созвать всех воинов
        if (KeyBindings.SUMMON_ALL.get().isDown() && !summonPressed) {
            summonPressed = true;
            player.connection.sendCommand("summonall");
        } else if (!KeyBindings.SUMMON_ALL.get().isDown()) {
            summonPressed = false;
        }

        // N - захватить воина
        if (KeyBindings.CAPTURE.get().isDown() && !capturePressed) {
            capturePressed = true;
            player.connection.sendCommand("shadowcapture");
        } else if (!KeyBindings.CAPTURE.get().isDown()) {
            capturePressed = false;
        }

        // M - призвать всех элитных
        if (KeyBindings.SUMMON_ELITE_ALL.get().isDown() && !summonElitePressed) {
            summonElitePressed = true;
            player.connection.sendCommand("shadowsummonall");
        } else if (!KeyBindings.SUMMON_ELITE_ALL.get().isDown()) {
            summonElitePressed = false;
        }

        // R - вернуть элитных воинов в коллекцию
        if (KeyBindings.RETURN_ELITE.get().isDown() && !returnPressed) {
            returnPressed = true;
            player.connection.sendCommand("shadowreturn");
        } else if (!KeyBindings.RETURN_ELITE.get().isDown()) {
            returnPressed = false;
        }
        // J - открыть коллекцию
        if (KeyBindings.OPEN_COLLECTION.get().isDown() && !guiPressed) {
            guiPressed = true;
            System.out.println("Открываем GUI");
            Minecraft.getInstance().setScreen(new CollectionScreen());
        } else if (!KeyBindings.OPEN_COLLECTION.get().isDown()) {
            guiPressed = false;
        }

        if (KeyBindings.ENERGY_SPHERE.get().isDown() && !spherePressed) {
            spherePressed = true;
            player.connection.sendCommand("sphere");
        } else if (!KeyBindings.ENERGY_SPHERE.get().isDown()) {
            spherePressed = false;
        }
    }
}