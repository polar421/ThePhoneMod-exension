package dev.phonelink.autoplay.mixin;

import dev.thephonemod.ui.Gfx;
import dev.thephonemod.ui.NavigatorBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Extension-only hooks that place Navigator screens and input inside the host phone UI. */
@Mixin(targets = "dev.thephonemod.ui.PhoneUi")
abstract class NavigatorUiMixin {
    @Inject(method = "drawApp", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$drawApp(Gfx g, CallbackInfo ci) {
        try {
            if (NavigatorBridge.drawApp(this, g)) {
                ci.cancel();
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "clickAt", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$clickAt(double mx, double my, int button, CallbackInfoReturnable<Boolean> cir) {
        try {
            if (NavigatorBridge.click(this, mx, my, button)) {
                cir.setReturnValue(true);
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "mouseScrolled(DD)Z", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$scroll(double right, double amount, CallbackInfoReturnable<Boolean> cir) {
        try {
            if (NavigatorBridge.scroll(this, amount)) {
                cir.setReturnValue(true);
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "keyPressed(III)Z", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$keyPressed(int key, int scancode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        try {
            if (NavigatorBridge.keyPressed(this, key)) {
                cir.setReturnValue(true);
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$charTyped(String text, CallbackInfoReturnable<Boolean> cir) {
        try {
            if (NavigatorBridge.charTyped(this, text)) {
                cir.setReturnValue(true);
            }
        } catch (Throwable ignored) {
        }
    }
}
