package dev.phonelink.autoplay.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.thephonemod.ui.ExtensionSettingsBridge;
import dev.thephonemod.ui.Gfx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds the Extension Settings entry to the host Settings list and draws the extension page. */
@Mixin(targets = "dev.thephonemod.ui.SettingsScreens")
abstract class ExtensionSettingsScreensMixin {
    @Inject(method = "drawSettings", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$drawExtensionSettings(Gfx g, CallbackInfo ci) {
        try {
            if (ExtensionSettingsBridge.drawSettings(this, g)) {
                ci.cancel();
            }
        } catch (Throwable ignored) {
        }
    }

    @ModifyReturnValue(method = "drawSettingsMain", at = @At("RETURN"))
    private int phonelinkAutoplay$addExtensionRow(int original, Gfx g, int y) {
        try {
            return ExtensionSettingsBridge.drawMainRow(this, g, original);
        } catch (Throwable ignored) {
            return original;
        }
    }
}
