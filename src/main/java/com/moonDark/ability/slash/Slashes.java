package com.moonDark.ability.slash;

import com.moonDark.MoonDark;
import com.moonDark.player.tree.PlayerTree;
import com.moonDark.player.tree.PlayerTreeNode;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * «Разрезы» — способность в конце ветви «Урон»: каждый полный (заряженный) взмах мечом рассекает
 * пространство перед игроком. Работает от удара по мобу, по блоку и мимо; частота — скорость атаки.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID)
public final class Slashes {

    /** Насколько полным должен быть замах. */
    private static final float CHARGE = 0.9F;
    /** Когда игрок рассекал пространство в последний раз (игровое время). */
    private static final Map<ServerPlayer, Long> LAST = new WeakHashMap<>();

    private Slashes() {
    }

    /** Меч ли это. «Чёрная Луна» и мечи Кузни не входят в тег мечей, поэтому смотрим и на класс предмета. */
    public static boolean isSword(ItemStack stack) {
        return stack.getItem() instanceof SwordItem || stack.is(ItemTags.SWORDS);
    }

    /** Умеет ли игрок и держит ли меч. */
    public static boolean ready(ServerPlayer player) {
        return isSword(player.getMainHandItem()) && !player.isSpectator() && PlayerTree.has(player, PlayerTreeNode.SLASHES);
    }

    private static void slash(ServerPlayer player) {
        long now = player.level().getGameTime();
        Long last = LAST.get(player);
        if (last != null && now >= last && now - last < player.getCurrentItemAttackStrengthDelay() * CHARGE - 1) return;
        LAST.put(player, now);
        SlashEntity.Variant[] variants = SlashEntity.Variant.values();
        SlashEntity.spawn(player, variants[player.getRandom().nextInt(variants.length)]);
    }

    /** Удар по цели: замах ещё не сброшен — видно, полный ли он. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAttack(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.getAttackStrengthScale(0.5F) >= CHARGE && ready(player)) slash(player);
    }

    /** Удар по блоку. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START
                && event.getEntity() instanceof ServerPlayer player && ready(player)) slash(player);
    }

    /** Взмах мимо: о нём знает только клиент, он присылает пакет. */
    public static void onSwing(ServerPlayer player) {
        if (player.getAttackStrengthScale(0.5F) < CHARGE || !ready(player)) return;
        player.resetAttackStrengthTicker(); // на клиенте промах уже сбросил замах
        slash(player);
    }
}
