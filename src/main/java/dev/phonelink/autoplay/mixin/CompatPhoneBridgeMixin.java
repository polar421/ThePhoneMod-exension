package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.vr.VrBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Bridges PhoneLink's phone-open check to the VR smartphone while a Visor session is active.
 * The desktop PhoneScreen is never opened during an active VR session.
 */
@Mixin(targets = "dev.thephonemod.compat.Compat")
abstract class CompatPhoneBridgeMixin {
    @Inject(method = "phoneOpen", at = @At("HEAD"), cancellable = true)
    private static void phonelinkVr$phoneOpen(CallbackInfoReturnable<Boolean> cir) {
        if (VrBridge.isForcePhoneOpen()) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "openPhone", at = @At("HEAD"), cancellable = true)
    private static void phonelinkVr$openPhone(CallbackInfo ci) {
        if (VrBridge.isVrSessionActive()) {
            ci.cancel();
        }
    }
}
