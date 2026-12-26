package dev.phonelink.autoplay.mixin;

import dev.thephonemod.Config;
import dev.phonelink.autoplay.VideoFpsSettings;
import java.util.Properties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.thephonemod.Config")
abstract class ConfigVideoFpsMixin {
    @Inject(method = "read", at = @At("RETURN"))
    private static void phonelinkExtension$keepHighVideoFps(Properties p, CallbackInfo ci) {
        try {
            String raw = p.getProperty("videoFps");
            if (raw != null) {
                Config.videoFps = VideoFpsSettings.clamp(Integer.parseInt(raw.trim()));
            }
        } catch (NumberFormatException ignored) {
            // Keep PhoneLink's default value for invalid input.
        }
    }
}
