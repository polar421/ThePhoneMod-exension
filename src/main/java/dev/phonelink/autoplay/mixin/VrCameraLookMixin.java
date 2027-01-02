package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.vr.VrBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PhoneLink's camera app turns the Minecraft player when the viewfinder is dragged. In VR the
 * player's view belongs to the tracked headset, so that turn has no visible effect and dragging
 * the preview appears dead. Forward the drag to the VR camera controller instead, which aims the
 * clean rear camera pass.
 */
@Mixin(targets = "dev.thephonemod.ui.PhoneUi")
abstract class VrCameraLookMixin {
    @Inject(method = "look(DD)V", at = @At("HEAD"), cancellable = true)
    private static void phonelinkVr$cameraLook(double dx, double dy, CallbackInfo ci) {
        if (VrBridge.isVrCameraPreviewActive()) {
            VrBridge.vrCameraLook(dx, dy);
            ci.cancel();
        }
    }
}
