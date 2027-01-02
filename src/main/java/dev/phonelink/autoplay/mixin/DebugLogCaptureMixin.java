package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.DebugLog;
import dev.thephonemod.media.Capture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Logs PhoneLink camera capture actions when debug logging is ON. */
@Mixin(targets = "dev.thephonemod.media.Capture")
abstract class DebugLogCaptureMixin {
    @Inject(method = "takePhoto", at = @At("HEAD"))
    private static void phonelinkDebug$takePhoto(CallbackInfo ci) {
        DebugLog.log("PHONE-CAMERA", "Capture.takePhoto selfie=" + Capture.selfie());
    }

    @Inject(method = "setSelfie", at = @At("HEAD"))
    private static void phonelinkDebug$setSelfie(boolean value, CallbackInfo ci) {
        DebugLog.log("PHONE-CAMERA", "Capture.setSelfie " + value);
    }

    @Inject(method = "setZoom", at = @At("HEAD"))
    private static void phonelinkDebug$setZoom(float value, CallbackInfo ci) {
        DebugLog.log("PHONE-CAMERA", "Capture.setZoom " + value);
    }

    @Inject(method = "beginSelfiePass", at = @At("HEAD"))
    private static void phonelinkDebug$beginSelfiePass(CallbackInfo ci) {
        DebugLog.log("PHONE-CAMERA", "Capture.beginSelfiePass selfie=" + Capture.selfie()
                + " selfiePass=" + Capture.selfiePass + " frontPass=" + Capture.frontPass);
    }

    @Inject(method = "endSelfiePass", at = @At("HEAD"))
    private static void phonelinkDebug$endSelfiePass(CallbackInfo ci) {
        DebugLog.log("PHONE-CAMERA", "Capture.endSelfiePass selfie=" + Capture.selfie()
                + " selfiePass=" + Capture.selfiePass + " frontPass=" + Capture.frontPass);
    }
}
