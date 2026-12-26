package dev.phonelink.autoplay.mixin;

import dev.thephonemod.ui.ExtensionSettingsBridge;
import dev.thephonemod.ui.Gfx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Routes phone input to the extension settings page while it is open inside Settings. */
@Mixin(targets = "dev.thephonemod.ui.PhoneUi")
abstract class ExtensionSettingsPhoneMixin {
    @Inject(method = "drawApp", at = @At("HEAD"))
    private void phonelinkAutoplay$extensionSettingsDrawApp(Gfx g, CallbackInfo ci) {
        try {
            ExtensionSettingsBridge.onDrawApp(this);
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "clickAt", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$extensionSettingsClick(double mx, double my, int button,
                                                         CallbackInfoReturnable<Boolean> cir) {
        try {
            if (ExtensionSettingsBridge.click(this, mx, my, button)) {
                cir.setReturnValue(true);
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "mouseScrolled(DD)Z", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$extensionSettingsScroll(double right, double amount,
                                                           CallbackInfoReturnable<Boolean> cir) {
        try {
            if (ExtensionSettingsBridge.scroll(this, amount)) {
                cir.setReturnValue(true);
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "keyPressed(III)Z", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$extensionSettingsKey(int key, int scancode, int modifiers,
                                                        CallbackInfoReturnable<Boolean> cir) {
        try {
            if (ExtensionSettingsBridge.keyPressed(this, key)) {
                cir.setReturnValue(true);
            }
        } catch (Throwable ignored) {
        }
    }
}
