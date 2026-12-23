package com.moonDark.player;

import com.moonDark.MoonDark;
import com.moonDark.attachment.ModAttachments;
import com.moonDark.config.MoonDarkConfig;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.item.Items;
import com.moonDark.player.tree.PlayerTree;
import com.moonDark.player.tree.PlayerTreeNode;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.stats.ArmyManager;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Защита Монарха без предметов (геймкарта, раздел 5: «Аура, щит и броня», «Амулет»).
 * <p>
 * Порядок получения урона: <b>броня → аура → здоровье → амулет</b>.
 * <ul>
 *     <li><b>Броня и здоровье</b> — модификаторы атрибутов от уровня, скин виден.</li>
 *     <li><b>Аура</b> — поглощение (ванильное absorption): 10 единиц после пробуждения «Ауры» в дереве
 *     развития плюс узлы запаса. Медленно восстанавливается; пробитая аура уходит в КД.</li>
 *     <li><b>Здоровье</b> — регенерация от уровня.</li>
 *     <li><b>Амулет</b> (Оковы смирения в слоте Curios) — смертельный удар при ауре в КД:
 *     игрок платит 25% максимального здоровья, остаток принимают коллекционные воины в мире,
 *     начиная с самого крепкого; лишнее переходит к следующим, если воинов нет — к игроку.
 *     При здоровье ≤ 25% оплатить нельзя. Работает, когда «Амулет» изучен в дереве развития.</li>
 * </ul>
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID)
public final class MonarchDefense {

    private static final ResourceLocation ARMOR_ID = id("monarch_armor");
    private static final ResourceLocation HEALTH_ID = id("monarch_health");
    private static final ResourceLocation AURA_ID = id("monarch_aura");

    private MonarchDefense() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MoonDark.MOD_ID, path);
    }

    /** Состояние защиты игрока: когда кончаются КД ауры и амулета (игровое время). */
    public static final class State {
        public State() {
        }

        long auraCooldownUntil;
        long amuletCooldownUntil;
        float lastAbsorption;

        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putLong("AuraCooldownUntil", auraCooldownUntil);
            tag.putLong("AmuletCooldownUntil", amuletCooldownUntil);
            return tag;
        }

        public static State load(CompoundTag tag) {
            State s = new State();
            s.auraCooldownUntil = tag.getLong("AuraCooldownUntil");
            s.amuletCooldownUntil = tag.getLong("AmuletCooldownUntil");
            return s;
        }

        public long auraCooldownUntil() {
            return auraCooldownUntil;
        }

        public long amuletCooldownUntil() {
            return amuletCooldownUntil;
        }
    }

    public static State state(Player player) {
        return player.getData(ModAttachments.MONARCH_DEFENSE);
    }

    // ==================== ФОРМУЛЫ ====================

    public static double armor(int level) {
        return MoonDarkConfig.DEFENSE_ARMOR_PER_LEVEL.get() * level;
    }

    public static double bonusHealth(int level) {
        return MoonDarkConfig.DEFENSE_HEALTH_PER_LEVEL.get() * level;
    }

    /** Вместимость пробуждённой ауры без узлов дерева: base + perLevel × уровень. */
    public static double auraLimit(int level) {
        return MoonDarkConfig.AURA_BASE.get() + MoonDarkConfig.AURA_PER_LEVEL.get() * level;
    }

    /** Вместимость ауры игрока с узлами дерева; 0 — «Аура» не пробуждена. */
    public static double auraLimit(Player player) {
        if (!PlayerTree.has(player, PlayerTreeNode.AURA)) return 0;
        return auraLimit(PlayerTree.stats(player).getLevel()) + PlayerTree.auraBonus(player);
    }

    /** «Жатва душ»: вернуть часть ауры и сократить перезарядку пробитой. */
    public static void restoreAura(Player player, float amount, int cooldownCut) {
        State state = state(player);
        if (isAuraOnCooldown(player)) {
            state.auraCooldownUntil -= cooldownCut;
            return;
        }
        float max = (float) auraLimit(player);
        if (player.getAbsorptionAmount() < max) player.setAbsorptionAmount(Math.min(max, player.getAbsorptionAmount() + amount));
    }

    public static boolean isAuraOnCooldown(Player player) {
        return player.level().getGameTime() < state(player).auraCooldownUntil;
    }

    // ==================== ТИК ====================

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) return;
        boolean monarch = PlayerClasses.isMonarch(player);
        MonarchStats stats = MonarchManager.get(player);
        int level = stats.getLevel();
        boolean awake = monarch && stats.hasNode(PlayerTreeNode.AURA);

        if (player.tickCount % 20 == 0) {
            applyModifier(player, Attributes.ARMOR, ARMOR_ID, monarch ? armor(level) : 0);
            applyModifier(player, Attributes.MAX_HEALTH, HEALTH_ID, monarch ? bonusHealth(level) : 0);
            applyModifier(player, Attributes.MAX_ABSORPTION, AURA_ID, awake ? auraLimit(level) : 0);
            if (monarch && player.isAlive() && player.getHealth() < player.getMaxHealth()) {
                player.heal((float) (MoonDarkConfig.DEFENSE_REGEN_PER_LEVEL.get() * level
                        + stats.treeSum(PlayerTreeNode.Effect.REGEN)));
            }
        }
        if (!monarch) return;
        // Аура не пробуждена: ни запаса, ни перезарядки — только HUD
        if (!awake) {
            if (player.tickCount % 20 == 0 && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) sendHud(serverPlayer);
            return;
        }

        State state = state(player);
        float absorption = player.getAbsorptionAmount();
        long now = player.level().getGameTime();
        // Аура пробита: была, а после удара её не стало — уходит в КД
        if (state.lastAbsorption > 0.01F && absorption <= 0.01F && player.hurtTime > 0) {
            state.auraCooldownUntil = now + MoonDarkConfig.AURA_COOLDOWN_TICKS.get();
            player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK,
                    SoundSource.PLAYERS, 1.0F, 0.6F);
            if (player instanceof net.minecraft.server.level.ServerPlayer broken) com.moonDark.player.tree.TreeAbilities.onAuraBroken(broken);
        }
        if (now >= state.auraCooldownUntil && player.isAlive()) {
            float max = (float) (auraLimit(level) + PlayerTree.auraBonus(player)); // + узлы запаса ауры
            if (absorption < max) {
                player.setAbsorptionAmount(Math.min(max,
                        absorption + MoonDarkConfig.AURA_REGEN_PER_SECOND.get().floatValue() / 20F));
            }
        }
        state.lastAbsorption = player.getAbsorptionAmount();

        // HUD: раз в секунду, только своему клиенту
        if (player.tickCount % 20 == 0 && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            sendHud(serverPlayer);
        }
    }

    /** Данные HUD своему клиенту: КД ауры и амулета, воины на поле. Также сразу после возрождения. */
    public static void sendHud(net.minecraft.server.level.ServerPlayer player) {
        State state = state(player);
        long now = player.level().getGameTime();
        int aura = (int) Math.max(0, state.auraCooldownUntil - now);
        int amulet = (int) Math.max(0, state.amuletCooldownUntil - now);
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                new com.moonDark.network.SyncMonarchHudPacket(aura, amulet, ArmyManager.getArmy(player).getTotalActiveCount()));
    }

    private static void applyModifier(Player player, Holder<Attribute> attribute, ResourceLocation id, double amount) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        AttributeModifier current = instance.getModifier(id);
        if (amount <= 0) {
            if (current != null) instance.removeModifier(id);
            return;
        }
        if (current == null || current.amount() != amount) {
            instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    // ==================== АМУЛЕТ ====================

    /** Последним из обработчиков: урон уже уменьшен бронёй и аурой, это урон по здоровью. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide) return;
        float damage = event.getNewDamage();
        if (damage < player.getHealth()) return; // не смертельно
        if (!PlayerClasses.isMonarch(player) || !hasAmulet(player)) return;
        if (!PlayerTree.has(player, PlayerTreeNode.AMULET)) return;
        // Амулет — после ауры: пока аура цела, он не нужен
        if (!isAuraOnCooldown(player) && player.getAbsorptionAmount() > 0.01F) return;
        State state = state(player);
        long now = player.level().getGameTime();
        if (now < state.amuletCooldownUntil) return;

        float result = absorbWithAmulet(player, damage);
        if (result < 0) {
            player.displayClientMessage(Component.translatable("message.moon_dark.amulet.too_weak"), true);
            return;
        }
        event.setNewDamage(result);
        state.amuletCooldownUntil = now + MoonDarkConfig.AMULET_COOLDOWN_TICKS.get();
        player.level().playSound(null, player.blockPosition(), SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 1.0F, 0.5F);
        player.displayClientMessage(Component.translatable("message.moon_dark.amulet.triggered"), true);
    }

    /**
     * Разделить смертельный удар: игрок платит долю максимального здоровья, остаток уходит
     * в коллекционных воинов (самый крепкий первым).
     *
     * @return урон, который всё-таки получит игрок, или -1, если оплатить нельзя
     */
    public static float absorbWithAmulet(Player player, float damage) {
        float pay = (float) (player.getMaxHealth() * MoonDarkConfig.AMULET_PAY_FRACTION.get());
        if (player.getHealth() <= pay) return -1;

        float rest = damage - pay;
        List<net.minecraft.world.entity.Mob> warriors = new ArrayList<>();
        for (net.minecraft.world.entity.Mob w : ArmyManager.getArmy(player).getEliteWarriors()) {
            if (w.isAlive() && com.moonDark.army.Warriors.recordId(w) != null && w.level() == player.level()) warriors.add(w);
        }
        warriors.sort(Comparator.comparingDouble(net.minecraft.world.entity.Mob::getHealth).reversed());
        for (net.minecraft.world.entity.Mob w : warriors) {
            if (rest <= 0) break;
            float hp = w.getHealth();
            spawnLink(player, w);
            if (rest >= hp) {
                rest -= hp;
                w.kill(); // уходит в КД через обычную смерть коллекционного воина
            } else {
                w.setHealth(hp - rest);
                rest = 0;
            }
        }
        return pay + Math.max(0, rest);
    }

    /** Надет ли амулет (Кандалы смирения) в слот Curios. Работает и на клиенте: Curios синхронизирует слоты. */
    public static boolean hasAmulet(Player player) {
        return CuriosApi.getCuriosInventory(player)
                .map(h -> h.isEquipped(Items.SHACKLES_OF_HUMILITY.asItem()))
                .orElse(false);
    }

    private static void spawnLink(Player player, net.minecraft.world.entity.Mob warrior) {
        if (!(player.level() instanceof ServerLevel level)) return;
        for (int i = 0; i <= 16; i++) {
            double t = i / 16.0;
            level.sendParticles(ParticleTypes.SOUL,
                    player.getX() + (warrior.getX() - player.getX()) * t,
                    player.getY() + 1.2 + (warrior.getY() - player.getY()) * t,
                    player.getZ() + (warrior.getZ() - player.getZ()) * t, 1, 0, 0, 0, 0);
        }
    }
}
