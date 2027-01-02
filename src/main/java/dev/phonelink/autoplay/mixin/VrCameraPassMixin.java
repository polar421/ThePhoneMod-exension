package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.vr.VrBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lets the VR camera controller use PhoneLink's nested camera render pass (the same pass
 * PhoneLink uses for selfies) for both previews and photos, including the normal rear camera.
 * The 3D phone stays visible in that pass, so it does not flicker and photos include it.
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

    /**
     * While the VR camera app is open, only the nested camera pass may write the preview image.
     * The normal world pass uses a different camera view for selfie and another render target for
     * rear views, so letting it call live() on the normal frame makes the preview alternate
     * between two views (flicker). The nested pass (selfiePass) still calls live() itself.
     */
    @Inject(method = "onWorldDrawn", at = @At("HEAD"), cancellable = true)
    private static void phonelinkVr$skipNormalCameraLive(CallbackInfo ci) {
        if (VrBridge.isVrCameraPreviewActive()
                && !dev.thephonemod.media.Capture.selfiePass) {
            ci.cancel();
        }
    }

    @Inject(method = "takePhoto", at = @At("HEAD"))
    private static void phonelinkVr$takePhoto(CallbackInfo ci) {
        VrBridge.requestVrCameraPhoto();
    }
}
