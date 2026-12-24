package com.moonDark.item.MoonDark;

import com.moonDark.ability.ShadowAbilitiesSword;
import com.moonDark.client.ClientHooks;
import com.moonDark.config.MoonDarkConfig;
import com.moonDark.item.ModTiers;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.stats.ShadowStats;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.neoforged.fml.loading.FMLEnvironment;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.instance.SingletonAnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;

import java.util.List;
import java.util.function.Consumer;

public class MoonDarkSword extends SwordItem implements GeoItem {

    private final AnimatableInstanceCache cache = new SingletonAnimatableInstanceCache(this);

    /** Урон из атрибутов меча, как его показывает ванилла: 1 (игрок) + 18 (меч). */
    private static final float ATTRIBUTE_DAMAGE = 19.0F;

    /** Доп. урон Монарха на уровне: bonusBase + bonusPerLevel × уровень (конфиг sword). */
    public static float monarchBonus(int level) {
        return (float) (cfg(MoonDarkConfig.SWORD_BONUS_BASE) + cfg(MoonDarkConfig.SWORD_BONUS_PER_LEVEL) * level);
    }

    /** Доп. урон ночью (конфиг sword.nightBonus, вопрос В35). */
    public static float nightBonus() {
        return cfg(MoonDarkConfig.SWORD_NIGHT_BONUS).floatValue();
    }

    private static <T> T cfg(net.neoforged.neoforge.common.ModConfigSpec.ConfigValue<T> value) {
        try {
            return value.get();
        } catch (IllegalStateException notLoaded) {
            return value.getDefault();
        }
    }

    public MoonDarkSword() {
        super(
                ModTiers.MOON_TIER,
                new Item.Properties()
                        .stacksTo(1)
                        .rarity(Rarity.EPIC)
                        .fireResistant()
                        .attributes(SwordItem.createAttributes(
                                ModTiers.MOON_TIER,
                                18,
                                -2.4F
                        ))
        );
    }

    @Override
    public <T extends LivingEntity> int damageItem(ItemStack stack, int amount, @Nullable T entity, Consumer<Item> onBroken) {
        return super.damageItem(stack, 0, entity, onBroken);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        boolean result = super.hurtEnemy(stack, target, attacker);

        // Бонусы меча и взлом работают только у Теневого Монарха
        // По своим воинам бонусы, взлом и приказ «атаковать» не срабатывают: удар меча их только
        // восстанавливает при добивании (WarriorCombat)
        if (!attacker.level().isClientSide && attacker instanceof Player player && PlayerClasses.isMonarch(player)
                && !com.moonDark.army.WarriorCombat.isOwnWarrior(player, target)) {
            Level level = attacker.level();

            // Доп. урон Монарха по уровню (та же формула, что в подсказке)
            int monarchLevel = com.moonDark.player.MonarchManager.get(player).getLevel();
            target.hurt(target.damageSources().playerAttack(player), monarchBonus(monarchLevel));

            // Ночной бонус
            if (level.isNight() && nightBonus() > 0) {
                target.hurt(target.damageSources().magic(), nightBonus());
            }

            if (target.getHealth() <= 0) onKill(player, target);

            ShadowAbilitiesSword.orderShadowsToAttack(player, target);
        }

        return result;
    }

    /** Монарх убил этим мечом (ударом или «Разрезом»): счётчик и попытка взлома. */
    public static void onKill(Player player, LivingEntity target) {
        ShadowStats.addShadowKill(player);
        ShadowAbilitiesSword.onKill(player, target);
    }

    // ===== УДЕРЖАНИЕ ПКМ: позу руки ведёт client/sword/SwordMotion =====
    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000; // Бесконечное удержание
    }

    // ===== НАЖАТИЕ ПКМ (НАЧАЛО ПРИЦЕЛИВАНИЯ) =====
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack itemstack = player.getItemInHand(hand);
        player.startUsingItem(hand);

        if (level.isClientSide()) {
            ClientHooks.onSwordUseStart();
        }

        return InteractionResultHolder.consume(itemstack);
    }

    // ===== ОТПУСКАНИЕ ПКМ =====
    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (level.isClientSide() && entity instanceof Player player) {
            ClientHooks.onSwordReleased(player);
        }
    }

    // ===== ТУЛТИП (ОПИСАНИЕ) =====
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context,
                                List<Component> tooltipComponents,
                                TooltipFlag isAdvanced) {

        // Подсказка строится только на клиенте: уровень берётся из синхронизированных данных
        int monarchLevel = FMLEnvironment.dist.isClient() ? ClientHooks.localMonarchLevel() : 0;
        float monarchBonus = monarchLevel > 0 ? monarchBonus(monarchLevel) : 0;

        float baseDamage = ATTRIBUTE_DAMAGE;
        float totalDamage = baseDamage + monarchBonus;
        // ХАРАКТЕРИСТИКИ
        tooltipComponents.add(Component.literal(" §7При атаке:"));
        tooltipComponents.add(Component.literal("  §c" + String.format("%.1f", totalDamage) + " §7Урона"));

        if (monarchBonus > 0) {
            tooltipComponents.add(Component.literal("   §8(§f" + baseDamage + " §8+ §5" +
                    String.format("%.1f", monarchBonus) + " §5Монарх§8)"));
        }

        tooltipComponents.add(Component.literal("  §f1.6 §7Скорость атаки"));
        tooltipComponents.add(Component.literal(""));

        // ЭФФЕКТЫ
        tooltipComponents.add(Component.literal(" §d§l⚔ ЭФФЕКТЫ"));
        if (monarchLevel > 0) {
            tooltipComponents.add(Component.literal("  §5● §eБонус Монарха §8[§6LVL " + monarchLevel + "§8]"));
        }
        if (nightBonus() > 0) {
            tooltipComponents.add(Component.literal("  §c● §e+" + String.format("%.0f", nightBonus()) + " урона в ночное время"));
        }
        tooltipComponents.add(Component.literal(""));
        tooltipComponents.add(Component.translatable("item.moon_dark.moondark_sword.look", SwordLook.of(stack).title().copy().withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE))
                .withStyle(net.minecraft.ChatFormatting.GRAY));
        tooltipComponents.add(Component.translatable("item.moon_dark.moondark_sword.look.how").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));


    }



    // ===== GECKOLIB =====

    private PlayState predicate(software.bernie.geckolib.animation.AnimationState animationState) {
        return PlayState.STOP;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllerRegistrar) {
        controllerRegistrar.add(
                new AnimationController<>(this, "controller", 0, this::predicate)
        );
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }


    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRenderProvider() {
            private MoonDarkSwordRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
                if (renderer == null) {
                    renderer = new MoonDarkSwordRenderer();
                }
                return renderer;
            }
        });
    }


}