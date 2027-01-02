package dev.phonelink.autoplay.mixin;

import com.mojang.renderpearl.api.textures.GpuSampler;
import dev.phonelink.autoplay.screen.DisplayTextureAccessor;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Lets the extension choose linear or nearest sampling for the shared phone display texture.
 * The phone target's texture is the only texture this extension changes the sampler of.
 */
@Mixin(AbstractTexture.class)
abstract class TargetTextureMixin implements DisplayTextureAccessor {
    @Shadow(remap = false)
    protected GpuSampler sampler;

    @Override
    public void phonelink$setSampler(GpuSampler sampler) {
        this.sampler = sampler;
    }
}
