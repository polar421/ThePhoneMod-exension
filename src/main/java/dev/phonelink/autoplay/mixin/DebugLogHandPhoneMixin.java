package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.DebugLog;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Logs the desktop hand-held phone actions when debug logging is ON. */
@Mixin(targets = "dev.thephonemod.HandPhone")
abstract class DebugLogHandPhoneMixin {
    @Inject(method = "inspect", at = @At("HEAD"))
    private static void phonelinkDebug$inspect(CallbackInfo ci) {
        DebugLog.log("PHONE", "HandPhone.inspect");
    }

    @Inject(method = "carry", at = @At("HEAD"))
    private static void phonelinkDebug$carry(CallbackInfo ci) {
        DebugLog.log("PHONE", "HandPhone.carry");
    }

    @Inject(method = "enteredWorld", at = @At("HEAD"))
    private static void phonelinkDebug$enteredWorld(CallbackInfo ci) {
        DebugLog.log("PHONE", "HandPhone.enteredWorld");
    }

    @Inject(method = "takeOut", at = @At("HEAD"))
    private static void phonelinkDebug$takeOut(CallbackInfoReturnable<Boolean> cir) {
        DebugLog.log("PHONE", "HandPhone.takeOut");
    }

    @Inject(method = "putAway", at = @At("HEAD"))
    private static void phonelinkDebug$putAway(CallbackInfo ci) {
        DebugLog.log("PHONE", "HandPhone.putAway");
    }

    @Inject(method = "backOut", at = @At("HEAD"))
    private static void phonelinkDebug$backOut(CallbackInfo ci) {
        DebugLog.log("PHONE", "HandPhone.backOut");
    }

    @Inject(method = "onEscape", at = @At("HEAD"))
    private static void phonelinkDebug$onEscape(CallbackInfoReturnable<Boolean> cir) {
        DebugLog.log("PHONE", "HandPhone.onEscape");
    }
}
