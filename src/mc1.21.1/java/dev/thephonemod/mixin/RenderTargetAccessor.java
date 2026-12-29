package dev.thephonemod.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderTarget.class)
public interface RenderTargetAccessor {
    @Accessor("colorTextureId")
    void thephonemod$setColor(int id);

    @Accessor("depthBufferId")
    void thephonemod$setDepth(int id);
}
