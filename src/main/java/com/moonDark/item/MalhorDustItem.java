package com.moonDark.item;

import com.moonDark.dungeon.DungeonManager;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Optional;

/**
 * Пыль Малхора: игрок сам решает стать Монархом — использует пыль (ПКМ),
 * а следующей ночью сон переносит его в Чистилище (геймкарта, раздел 5; лор, раздел 7).
 * <p>
 * Пыль работает с {@code dungeon.purgatoryDay}-го личного дня, только у игрока без класса
 * и только если класс Монарха в мире свободен. Отказ не тратит пыль.
 */
public class MalhorDustItem extends Item {

    public MalhorDustItem() {
        super(new Properties().stacksTo(16).rarity(Rarity.RARE));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }

        DungeonManager dungeon = DungeonManager.getInstance();
        Optional<Component> refusal = dungeon.dustRefusal(serverPlayer);
        if (refusal.isPresent()) {
            serverPlayer.displayClientMessage(refusal.get(), true);
            return InteractionResultHolder.fail(stack);
        }

        dungeon.activateDust(serverPlayer);
        stack.consume(1, serverPlayer);

        level.playSound(null, serverPlayer.blockPosition(), SoundEvents.SAND_BREAK, SoundSource.PLAYERS, 1.0F, 0.6F);
        level.playSound(null, serverPlayer.blockPosition(), SoundEvents.AMBIENT_CAVE.value(), SoundSource.PLAYERS, 0.5F, 0.5F);
        ((ServerLevel) level).sendParticles(ParticleTypes.PORTAL,
                serverPlayer.getX(), serverPlayer.getY() + 1.0, serverPlayer.getZ(), 40, 0.4, 0.6, 0.4, 0.2);
        serverPlayer.sendSystemMessage(Component.translatable("message.moon_dark.dust.used"));
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.moon_dark.malhor_dust.desc"));
    }
}
