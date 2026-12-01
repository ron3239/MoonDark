package com.moonDark.client.hackvisual;

import net.minecraft.client.renderer.MultiBufferSource;

/**
 * Источник буферов одного взломанного моба на один кадр.
 * {@link #finish()} вызывается сразу после {@code EntityRenderer.render}:
 * здесь вариант дорисовывает записанные слои (свечение, вуаль, трещины).
 */
public interface ShadowPass extends MultiBufferSource {

    void finish();
}
