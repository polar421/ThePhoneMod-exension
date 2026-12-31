package dev.thephonemod.compat;

import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.function.Supplier;
import net.dimaskama.mcef.api.MCEFBrowser;
import net.minecraft.client.renderer.texture.TextureHandle;

final class McefTexture implements TextureHandle {
    private final Supplier<MCEFBrowser> browser;

    McefTexture(Supplier<MCEFBrowser> br) {
        this.browser = br;
    }

    @Override
    public GpuSampler sampler() {
        return Gpu.smooth();
    }

    @Override
    public GpuTextureView textureView() {
        MCEFBrowser b = this.browser.get();
        return b == null ? null : b.getTextureView();
    }
}
