package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.vr.VrBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lets the VR camera controller use PhoneLink's clean camera render pass (the same nested pass
 * PhoneLink uses for selfies) for both previews and photos, including the normal rear camera.
 * While that pass runs, the 3D phone is hidden, so previews and photos never show the phone.
 */
@Mixin(targets = "dev.thephonemod.media.Capture")
abstract class VrCameraPassMixin {
    @Inject(method = "wantSelfieFrame", at = @At("HEAD"), cancellable = true)
    private static void phonelinkVr$wantCameraPassHead(CallbackInfoReturnable<Boolean> cir) {
        // In VR the camera app must not trigger PhoneLink's own full-rate nested pass
        // (Config.videoFps, often 60). The VR camera controller paces all passes instead.
        if (VrBridge.isVrCameraPreviewActive()) {
            cir.setReturnValue(VrBridge.wantsVrCameraPass());
        }
    }

    @Inject(method = "wantSelfieFrame", at = @At("RETURN"), cancellable = true)
    private static void phonelinkVr$wantCameraPass(CallbackInfoReturnable<Boolean> cir) {
        if (VrBridge.wantsVrCameraPass()) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "beginSelfiePass", at = @At("RETURN"))
    private static void phonelinkVr$beginCameraPass(CallbackInfo ci) {
        VrBridge.vrCameraPassBegin(dev.thephonemod.media.Capture.selfie());
    }

    @Inject(method = "endSelfiePass", at = @At("HEAD"))
    private static void phonelinkVr$endCameraPass(CallbackInfo ci) {
        VrBridge.vrCameraPassEnd();
    }

    @Inject(method = "onSelfieRendered", at = @At("RETURN"))
    private static void phonelinkVr$grabCameraFrame(CallbackInfo ci) {
        VrBridge.vrCameraGrab();
    }

    @Inject(method = "takePhoto", at = @At("HEAD"))
    private static void phonelinkVr$takePhoto(CallbackInfo ci) {
        VrBridge.requestVrCameraPhoto();
    }
}
