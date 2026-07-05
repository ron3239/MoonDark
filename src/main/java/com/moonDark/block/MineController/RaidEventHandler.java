package com.moonDark.block.MineController;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "moon_dark")
public class RaidEventHandler {

    @SubscribeEvent
    public static void onMobDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Monster mob)) return;
        if (mob.level().isClientSide) return;

        CompoundTag data = mob.getPersistentData();
        if (!data.contains("RaidId")) return;

        int raidId = data.getInt("RaidId");
        BlockPos raidPos = BlockPos.of(data.getLong("RaidPos"));

        Level level = mob.level();
        BlockEntity be = level.getBlockEntity(raidPos);

        if (be instanceof MineControllerBlockEntity controller) {
            if (controller.getRaidId() == raidId) {
                controller.onMobKilled(mob);
            }
        }
    }
}