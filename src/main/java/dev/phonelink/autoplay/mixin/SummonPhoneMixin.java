package dev.phonelink.autoplay.mixin;

import dev.thephonemod.ui.Gfx;
import dev.thephonemod.ui.SummonStyleBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Routes phone input to the extension's Summon Animations Style category. */
@Mixin(targets = "dev.thephonemod.ui.PhoneUi")
abstract class SummonPhoneMixin {
    @Inject(method = "drawApp", at = @At("HEAD"))
    private void phonelinkAutoplay$summonDrawApp(Gfx g, CallbackInfo ci) {
        try {
            SummonStyleBridge.onDrawApp(this);
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "clickAt", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$summonClick(double mx, double my, int button, CallbackInfoReturnable<Boolean> cir) {
        try {
            if (SummonStyleBridge.click(this, mx, my, button)) {
                cir.setReturnValue(true);
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "mouseScrolled(DD)Z", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$summonScroll(double right, double amount, CallbackInfoReturnable<Boolean> cir) {
        try {
            if (SummonStyleBridge.scroll(this, amount)) {
                cir.setReturnValue(true);
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "keyPressed(III)Z", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$summonKey(int key, int scancode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        try {
            if (SummonStyleBridge.keyPressed(this, key)) {
                cir.setReturnValue(true);
            }
        } catch (Throwable ignored) {
        }
    }
}
