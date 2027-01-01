package dev.thephonemod.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager")
public abstract class SodiumCullMixin {
    @ModifyExpressionValue(
        method = "notifyChangedCamera",
        at = @At(value = "FIELD", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSectionManager;frame:I"),
        require = 0
    )
    private int thephonemod$ownChunks(int frame) {
        return frame + 1;
    }
}
