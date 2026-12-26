package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.vr.VrBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * During the nested selfie camera pass Visor's camera must count as "detached".
 * That makes the level extractor include the local player entity, so the selfie preview and
 * photos show the player's avatar (posed from the VR body/head/hand data).
 */
@Mixin(targets = "org.vmstudio.visor.core.client.render.camera.VRGameCamera")
abstract class VrGameCameraMixin {
    @Inject(method = "isDetached", at = @At("RETURN"), cancellable = true)
    private void phonelinkVr$selfieDetached(CallbackInfoReturnable<Boolean> cir) {
        if (VrBridge.isVrSelfiePassRenderActive()) {
            cir.setReturnValue(true);
        }
    }
}
