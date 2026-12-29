package dev.thephonemod.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderTarget.class)
public interface RenderTargetAccessor {
    @Accessor("colorTexture")
    void thephonemod$setColor(GpuTexture t);

    @Accessor("colorTextureView")
    void thephonemod$setColorView(GpuTextureView v);

    @Accessor("depthTexture")
    void thephonemod$setDepth(GpuTexture t);

    @Accessor("depthTextureView")
    void thephonemod$setDepthView(GpuTextureView v);
}
