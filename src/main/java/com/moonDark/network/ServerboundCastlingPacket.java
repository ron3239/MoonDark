package com.moonDark.network;

import com.moonDark.MoonDark;
import com.moonDark.ability.ShadowAbilitiesSword;
import com.moonDark.config.MoonDarkConfig;
import com.moonDark.playerclass.PlayerClasses;
import com.moonDark.entity.ShadowEntity;
import com.moonDark.item.MoonDark.MoonDarkSword;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record ServerboundCastlingPacket(int targetId) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ServerboundCastlingPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.parse(MoonDark.MOD_ID + ":castling"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundCastlingPacket> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.INT,
                    ServerboundCastlingPacket::targetId,
                    ServerboundCastlingPacket::new
            );

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerboundCastlingPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = (ServerPlayer) context.player();
            if (player == null) return;
            if (!PlayerClasses.isMonarch(player)) return;
            // Ранг II: рокировка открывается с уровня unlocks.castling (≈5)
            int need = MoonDarkConfig.UNLOCK_CASTLING_LEVEL.get();
            if (com.moonDark.player.MonarchManager.get(player).getLevel() < need) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                        "message.moon_dark.unlock.castling", need), true);
                return;
            }

            Level level = player.level();
            Entity entity = level.getEntity(packet.targetId());

            if (!(entity instanceof net.minecraft.world.entity.Mob shadow)) return;
            if (!shadow.isAlive()) return;
            if (!player.getUUID().equals(com.moonDark.army.Warriors.owner(shadow))) return;

            // Рокировка возможна только с мечом в руке, вне перезарядки и в пределах дальности
            ItemStack held = player.getMainHandItem();
            if (!(held.getItem() instanceof MoonDarkSword)) return;
            if (player.getCooldowns().isOnCooldown(held.getItem())) return;
            double maxDistance = MoonDarkConfig.CASTLING_MAX_DISTANCE.get();
            if (player.distanceToSqr(shadow) > maxDistance * maxDistance) return;

            // ===== МЕНЯЕМ МЕСТАМИ =====
            ShadowAbilitiesSword.swapWithWarrior(player, shadow);

            // ===== КУЛДАУН НА СЕРВЕРЕ =====
            player.getCooldowns().addCooldown(held.getItem(), MoonDarkConfig.CASTLING_COOLDOWN_TICKS.get());
        });
    }
}