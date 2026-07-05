package com.moonDark.effects.particle;

import com.moonDark.MoonDark;
import com.moonDark.effects.particle.ModParticles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = MoonDark.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public class ClientParticleHandler {

    @SubscribeEvent
    public static void registerParticles(RegisterParticleProvidersEvent event) {
        // Привязываем нашу фабрику к зарегистрированному типу PURPLE_SMOKE
        event.registerSpriteSet(ModParticles.PURPLE_SOUL_FLAME.get(), PurpleSoulFlameProvider ::new);
    }

    // Это и есть наша фабрика, которая создает и окрашивает частицы
    public static class PurpleSoulFlameProvider  implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprite;

        public PurpleSoulFlameProvider (SpriteSet sprite) {
            this.sprite = sprite;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level,
                                       double x, double y, double z,
                                       double xSpeed, double ySpeed, double zSpeed) {

            // Используем стандартную логику дымовой частицы
            TextureSheetParticle particle = new TextureSheetParticle(level, x, y, z,
                    xSpeed, ySpeed, zSpeed) {
                @Override
                public ParticleRenderType getRenderType() {
                    return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
                }
            };

            // Устанавливаем текстуры из SpriteSet (те, что в JSON)
            particle.pickSprite(this.sprite);
            // Устанавливаем цвет: R=0.7, G=0.2, B=0.8 — это фиолетовый
            particle.setColor(0.4745f, 0.2275f, 0.6235f);
            // Немного увеличим время жизни, чтобы было красивее
            particle.setLifetime(30);

            return particle;
        }
    }
}