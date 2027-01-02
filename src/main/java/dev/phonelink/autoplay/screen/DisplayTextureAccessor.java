package dev.phonelink.autoplay.screen;

import com.mojang.renderpearl.api.textures.GpuSampler;

/** Implemented by the mixin on the host phone texture so the extension can select its sampler. */
public interface DisplayTextureAccessor {
    void phonelink$setSampler(GpuSampler sampler);
}
