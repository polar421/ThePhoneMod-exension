package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.vr.VrBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps the desktop first-person hand phone disabled while Visor is rendering. */
@Mixin(targets = "dev.thephonemod.HandPhone")
abstract class HandPhoneBridgeMixin {
    @Inject(method = "enabled", at = @At("HEAD"), cancellable = true)
    private static void phonelinkVr$enabled(CallbackInfoReturnable<Boolean> cir) {
        if (VrBridge.isVrSessionActive()) {
            cir.setReturnValue(false);
        }
    }
}
