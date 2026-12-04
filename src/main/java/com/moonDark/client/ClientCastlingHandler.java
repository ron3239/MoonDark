package com.moonDark.client;

import com.moonDark.MoonDark;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.network.ServerboundCastlingPacket;
import com.moonDark.network.ServerboundGlowPacket;
import com.moonDark.utils.GetLookingAtWarrior;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT)
public class ClientCastlingHandler {

    public static boolean isCanceled = false;
    private static LivingEntity currentTarget = null;

    // ===== ОПТИМИЗАЦИЯ: ПОИСК КАЖДЫЙ 2-Й ТИК =====
    private static int tickCounter = 0;
    private static final int SEARCH_INTERVAL = 2;  // Каждый 2-й тик (10 раз/сек)

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) return;

        boolean isUsingSword = player.isUsingItem() &&
                player.getUseItem().getItem() instanceof com.moonDark.item.MoonDark.MoonDarkSword;

        if (isUsingSword) {
            if (isCanceled) {
                clearTarget();
                return;
            }

            // ===== ОПТИМИЗАЦИЯ: НЕ КАЖДЫЙ ТИК =====
            tickCounter++;
            if (tickCounter % SEARCH_INTERVAL != 0) return;

            // ===== ПОИСК ВОИНА =====
            net.minecraft.world.entity.Mob foundTarget = GetLookingAtWarrior.getLookingAtWarrior(player);

            if (foundTarget != null) {
                if (currentTarget != foundTarget) {
                    clearTarget();
                    currentTarget = foundTarget;
                    highlightTarget(player, currentTarget);
                }
                return;
            }

            // Если не нашли — убираем подсветку
            if (currentTarget != null) {
                clearTarget();
            }
        } else {
            if (currentTarget != null) {
                clearTarget();
            }
        }
    }

    @SubscribeEvent
    public static void onMouseButton(InputEvent.MouseButton.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) return;

        if (event.getButton() == 0 && event.getAction() == 1) {
            if (player.isUsingItem() &&
                    player.getUseItem().getItem() instanceof com.moonDark.item.MoonDark.MoonDarkSword) {
                isCanceled = true;
                clearTarget();
            }
        }
    }

    public static void onRelease(Player player) {
        if (!isCanceled && currentTarget != null) {
            int targetId = currentTarget.getId();
            PacketDistributor.sendToServer(new ServerboundCastlingPacket(targetId));
        }
        clearTarget();
    }

    public static void clearTarget() {
        if (currentTarget != null) {
            PacketDistributor.sendToServer(new ServerboundGlowPacket(currentTarget.getId(), false));
            currentTarget = null;
        }
    }

    private static void highlightTarget(Player player, LivingEntity target) {
        if (target == null) return;
        PacketDistributor.sendToServer(new ServerboundGlowPacket(target.getId(), true));

        // TODO: сделать анимацию портала под ногами игрока и воина
    }
}