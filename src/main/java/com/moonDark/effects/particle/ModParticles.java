package com.moonDark.effects.particle;

import com.moonDark.MoonDark;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.particles.ParticleType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, MoonDark.MOD_ID);

    // Регистрируем наш новый тип частицы
    public static final RegistryObject<SimpleParticleType> PURPLE_SOUL_FLAME =
            PARTICLES.register("purple_soul_flame", () -> new SimpleParticleType(true));
}