package dev.phonelink.autoplay.mixin;

import dev.thephonemod.ThePhoneMod;
import dev.phonelink.autoplay.vr.VrBridge;
import dev.thephonemod.media.Capture;
import dev.thephonemod.media.Images;
import dev.thephonemod.ui.Gfx;
import dev.thephonemod.ui.PhoneUi;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * In VR the display is opaque, so PhoneLink's transparent "see-through" rear viewfinder would show
 * the dark glass. Paint the VR camera preview into the viewfinder area before the UI draws on top.
 */
@Mixin(targets = "dev.thephonemod.ui.CameraScreens")
abstract class VrCameraUiMixin {
    @Inject(method = "drawCamera", at = @At("HEAD"))
    private void phonelinkVr$cameraPreview(Gfx g, CallbackInfo ci) {
        if (!VrBridge.isVrCameraPreviewActive() || Capture.selfie()) {
            return;
        }
        PhoneUi ui = ThePhoneMod.ui();
        if (ui == null) {
            return;
        }
        int[] rect = ui.debugScreenRect();
        if (rect == null || rect.length < 4) {
            return;
        }
        int sx = rect[0];
        int sy = rect[1];
        int sw = rect[2];
        int sh = rect[3];
        int gy1 = sy + 26;
        int gy2 = sy + sh - 50;
        if (gy2 <= gy1 || sw <= 0) {
            return;
        }
        g.fill(sx, gy1, sx + sw, gy2, 0xFF000000);
        if (Capture.selfView.prepare()) {
            cover(g, Capture.selfView, sx, gy1, sw, gy2 - gy1);
        }
    }

    private static void cover(Gfx g, Images.LiveTexture t, int x, int y, int w, int h) {
        if (t.width <= 0 || t.height <= 0 || w <= 0 || h <= 0) {
            return;
        }
        float target = (float) w / h;
        float src = (float) t.width / t.height;
        int u = 0;
        int v = 0;
        int rw = t.width;
        int rh = t.height;
        if (src > target) {
            rw = Math.max(1, Math.round(t.height * target));
            u = (t.width - rw) / 2;
        } else {
            rh = Math.max(1, Math.round(t.width / target));
            v = (t.height - rh) / 2;
        }
        g.image(t.id, x, y, w, h, u, v, rw, rh, t.width, t.height);
    }
}
