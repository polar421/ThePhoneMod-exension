package dev.phonelink.autoplay.mixin;

import dev.thephonemod.ui.NavigatorHome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marks the Navigator home icon launch before the host switches to its carrier app. */
@Mixin(targets = "dev.thephonemod.ui.HomeScreens")
abstract class NavigatorHomeScreensMixin {
    @Inject(method = "launch", at = @At("HEAD"))
    private void phonelinkAutoplay$launch(@Coerce Object app, float[] from, CallbackInfo ci) {
        try {
            NavigatorHome.onLaunch(app);
        } catch (Throwable ignored) {
        }
    }
}
