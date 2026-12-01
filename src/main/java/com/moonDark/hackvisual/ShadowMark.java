package com.moonDark.hackvisual;

import com.moonDark.MoonDark;
import com.mojang.serialization.Codec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

/**
 * ЭКСПЕРИМЕНТ (этап 3а): метка «моб взломан» на настоящем мобе.
 * <p>
 * Взломанный моб остаётся своим типом (зомби, скелет, моб другого мода), а метка
 * говорит клиенту рисовать его теневым. Хранится на сущности и рассылается
 * игрокам, которые моба видят.
 */
@EventBusSubscriber(modid = MoonDark.MOD_ID)
public final class ShadowMark {

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, MoonDark.MOD_ID);

    public static final Supplier<AttachmentType<Boolean>> MARK = ATTACHMENTS.register(
            "shadow_mark", () -> AttachmentType.builder(() -> Boolean.FALSE).serialize(Codec.BOOL).build());

    private ShadowMark() {
    }

    public static boolean isMarked(Entity entity) {
        return Boolean.TRUE.equals(entity.getExistingDataOrNull(MARK));
    }

    /** Поставить или снять метку на сервере и сообщить клиентам. */
    public static void set(Entity entity, boolean marked) {
        entity.setData(MARK, marked);
        if (!entity.level().isClientSide) {
            PacketDistributor.sendToPlayersTrackingEntity(entity, new ShadowMarkPacket(entity.getId(), marked));
        }
    }

    /** Игрок начал видеть моба — отправить ему метку. */
    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer player && isMarked(event.getTarget())) {
            PacketDistributor.sendToPlayer(player, new ShadowMarkPacket(event.getTarget().getId(), true));
        }
    }
}
