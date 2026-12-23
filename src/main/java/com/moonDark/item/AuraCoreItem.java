package com.moonDark.item;

import com.moonDark.player.MonarchDefense;
import com.moonDark.player.MonarchManager;
import com.moonDark.player.tree.PlayerTree;
import com.moonDark.player.tree.PlayerTreeNode;
import com.moonDark.playerclass.PlayerClasses;
import net.minecraft.ChatFormatting;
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

/**
 * Ядро ауры (правки 4): ПКМ пробуждает «Ауру» — центр дерева развития Монарха. Расходуется один раз;
 * не Монарху или с уже пробуждённой аурой предмет не тратится.
 */
public class AuraCoreItem extends Item {

    public AuraCoreItem() {
        super(new Properties().rarity(Rarity.EPIC).stacksTo(1));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer server)) return InteractionResultHolder.success(stack);
        if (!PlayerClasses.isMonarch(player)) {
            player.displayClientMessage(Component.translatable("message.moon_dark.aura_core.not_monarch"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (MonarchManager.get(player).hasNode(PlayerTreeNode.AURA)) {
            player.displayClientMessage(Component.translatable("message.moon_dark.aura_core.done"), true);
            return InteractionResultHolder.fail(stack);
        }
        PlayerTree.grant(server, PlayerTreeNode.AURA);
        MonarchDefense.sendHud(server);
        if (!player.getAbilities().instabuild) stack.shrink(1);
        ServerLevel world = server.serverLevel();
        world.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.2F, 0.6F);
        world.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8F, 1.3F);
        world.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 1, player.getZ(), 90, 0.4, 0.8, 0.4, 0.12);
        world.sendParticles(ParticleTypes.WITCH, player.getX(), player.getY() + 1, player.getZ(), 40, 0.5, 0.9, 0.5, 0.05);
        player.sendSystemMessage(Component.translatable("message.moon_dark.aura_core.success",
                Component.keybind("key.moon_dark.player_tree")));
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.moon_dark.aura_core.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
