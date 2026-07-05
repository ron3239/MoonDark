package com.moonDark.effects.particle;

import com.moonDark.MoonDark;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class ModParticles {

    public static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, MoonDark.MOD_ID);

    public static final Supplier<SimpleParticleType> PURPLE_SOUL_FLAME =
            PARTICLES.register("purple_soul_flame", () -> new SimpleParticleType(true));
}