package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.vr.PhoneVrOverlay;
import dev.thephonemod.ui.Gfx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Paints the VR keyboard and touch pointer directly into PhoneLink's phone display texture. */
@Mixin(targets = "dev.thephonemod.ui.PhoneUi")
abstract class VrPhoneOverlayMixin {
    @Inject(method = "renderOnPhone", at = @At("RETURN"))
    private void phonelinkVr$overlay(Gfx g, int W, int H, CallbackInfo ci) {
        PhoneVrOverlay.paint(g, W, H);
    }
}
