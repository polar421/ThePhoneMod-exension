package dev.phonelink.autoplay.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.phonelink.autoplay.screen.FlatScreenBacking;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The host clears the phone UI target to transparent black. An opaque dark clear keeps every
 * screen pixel opaque, including during fades and before/after UI redraws.
 */
@Mixin(targets = "dev.thephonemod.compat.Gpu")
abstract class GpuClearMixin {
    @Inject(method = "clear", at = @At("HEAD"), cancellable = true)
    private static void phonelink$clearOpaquePhoneScreen(RenderTarget target, CallbackInfo ci) {
        if (target != null) {
            FlatScreenBacking.clearOpaque(target);
        }
        ci.cancel();
    }
}
