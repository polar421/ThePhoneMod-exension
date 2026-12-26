package dev.phonelink.autoplay.mixin;

import dev.thephonemod.ui.NavigatorHome;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Adds the Navigator app entry to the host home screen at runtime, without changing the host JAR. */
@Mixin(targets = "dev.thephonemod.ui.PhoneUi")
abstract class NavigatorHomeMixin {
    @Shadow
    @Final
    @Mutable
    static List<?> HOME_APPS;

    @Inject(method = "<clinit>", at = @At("TAIL"))
    private static void phonelinkAutoplay$addNavigatorApp(CallbackInfo ci) {
        try {
            HOME_APPS = NavigatorHome.withNavigatorApp(HOME_APPS);
        } catch (Throwable ignored) {
        }
    }
}
