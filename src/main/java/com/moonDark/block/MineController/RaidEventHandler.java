package com.moonDark.block.MineController;

import com.moonDark.MoonDark;
import com.moonDark.block.MineController.entity.MineControllerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

@EventBusSubscriber(modid = MoonDark.MOD_ID)
public class RaidEventHandler {

    @SubscribeEvent
    public static void onMobDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Monster mob)) return;
        if (mob.level().isClientSide) return;

        CompoundTag data = mob.getPersistentData();
        if (!data.contains("RaidId")) {
            System.out.println("!!! onMobDeath: моб без RaidId !!!");
            return;
        }

        int raidId = data.getInt("RaidId");
        BlockPos raidPos = BlockPos.of(data.getLong("RaidPos"));

        System.out.println("===== MOB DEATH EVENT =====");
        System.out.println("Моб: " + mob.getName().getString());
        System.out.println("RaidId: " + raidId);
        System.out.println("RaidPos: " + raidPos);

        Level level = mob.level();
        BlockEntity be = level.getBlockEntity(raidPos);

        if (be instanceof MineControllerBlockEntity controller) {
            System.out.println("Контроллер найден! controller.getRaidId()=" + controller.getRaidId());
            if (controller.getRaidId() == raidId) {
                System.out.println("RaidId совпадает! Вызываем onMobKilled()");
                controller.onMobKilled(mob);
            } else {
                System.out.println("!!! RaidId НЕ СОВПАДАЕТ: controller=" + controller.getRaidId() + ", mob=" + raidId);
            }
        } else {
            System.out.println("!!! Контроллер НЕ найден на позиции " + raidPos);
        }
        System.out.println("==========================");
    }
}