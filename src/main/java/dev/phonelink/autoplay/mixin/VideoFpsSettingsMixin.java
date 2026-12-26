package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.VideoFpsSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.thephonemod.ui.SettingsScreens")
abstract class VideoFpsSettingsMixin {
    @Inject(method = "lambda$drawCallSettings$6", at = @At("HEAD"), cancellable = true)
    private static void phonelinkExtension$cycleVideoFps(CallbackInfo ci) {
        VideoFpsSettings.cycle();
        ci.cancel();
    }
}
