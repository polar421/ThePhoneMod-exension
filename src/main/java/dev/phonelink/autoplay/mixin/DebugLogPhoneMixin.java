package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.DebugLog;
import dev.phonelink.autoplay.MixinReflect;
import dev.thephonemod.ui.Gfx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Logs every PhoneUi action when debug logging is ON. */
@Mixin(targets = "dev.thephonemod.ui.PhoneUi")
abstract class DebugLogPhoneMixin {
    private static String phonelinkDebug$lastApp = "";

    @Inject(method = "onOpened", at = @At("HEAD"))
    private void phonelinkDebug$onOpened(CallbackInfo ci) {
        DebugLog.log("PHONE", "PhoneUi.onOpened");
    }

    @Inject(method = "onClosed", at = @At("HEAD"))
    private void phonelinkDebug$onClosed(CallbackInfo ci) {
        DebugLog.log("PHONE", "PhoneUi.onClosed");
    }

    @Inject(method = "onTakenOut", at = @At("HEAD"))
    private void phonelinkDebug$onTakenOut(CallbackInfo ci) {
        DebugLog.log("PHONE", "PhoneUi.onTakenOut");
    }

    @Inject(method = "openFromKey", at = @At("HEAD"))
    private void phonelinkDebug$openFromKey(String app, CallbackInfo ci) {
        DebugLog.log("PHONE", "PhoneUi.openFromKey app=" + app);
    }

    @Inject(method = "toast", at = @At("HEAD"))
    private void phonelinkDebug$toast(String text, CallbackInfo ci) {
        DebugLog.log("PHONE", "PhoneUi.toast: " + text);
    }

    @Inject(method = "toggleRecording", at = @At("HEAD"))
    private void phonelinkDebug$toggleRecording(CallbackInfo ci) {
        DebugLog.log("PHONE", "PhoneUi.toggleRecording");
    }

    @Inject(method = "drawApp", at = @At("HEAD"))
    private void phonelinkDebug$drawApp(Gfx g, CallbackInfo ci) {
        if (!DebugLog.enabled) {
            return;
        }
        String app = MixinReflect.enumName(this, "app");
        if (!app.equals(phonelinkDebug$lastApp)) {
            phonelinkDebug$lastApp = app;
            DebugLog.log("PHONE", "PhoneUi app=" + app + " inCamera=" + ((dev.thephonemod.ui.PhoneUi) (Object) this).inCameraApp());
        }
    }

    @Inject(method = "mouseClicked(DDI)Z", at = @At("HEAD"))
    private void phonelinkDebug$mouseClickedHead(double mx, double my, int button, CallbackInfoReturnable<Boolean> cir) {
        DebugLog.log("PHONE", "PhoneUi.mouseClicked x=" + fmt(mx) + " y=" + fmt(my) + " button=" + button);
    }

    @Inject(method = "mouseClicked(DDI)Z", at = @At("RETURN"))
    private void phonelinkDebug$mouseClickedReturn(double mx, double my, int button, CallbackInfoReturnable<Boolean> cir) {
        DebugLog.log("PHONE", "PhoneUi.mouseClicked -> " + cir.getReturnValue());
    }

    @Inject(method = "mouseDragged(DDI)Z", at = @At("HEAD"))
    private void phonelinkDebug$mouseDragged(double mx, double my, int button, CallbackInfoReturnable<Boolean> cir) {
        DebugLog.log("PHONE", "PhoneUi.mouseDragged x=" + fmt(mx) + " y=" + fmt(my) + " button=" + button);
    }

    @Inject(method = "mouseReleased(DDI)Z", at = @At("HEAD"))
    private void phonelinkDebug$mouseReleased(double mx, double my, int button, CallbackInfoReturnable<Boolean> cir) {
        DebugLog.log("PHONE", "PhoneUi.mouseReleased x=" + fmt(mx) + " y=" + fmt(my) + " button=" + button);
    }

    @Inject(method = "mouseScrolled(D)Z", at = @At("HEAD"))
    private void phonelinkDebug$mouseScrolled1(double amount, CallbackInfoReturnable<Boolean> cir) {
        DebugLog.log("PHONE", "PhoneUi.mouseScrolled amount=" + fmt(amount));
    }

    @Inject(method = "mouseScrolled(DD)Z", at = @At("HEAD"))
    private void phonelinkDebug$mouseScrolled2(double right, double amount, CallbackInfoReturnable<Boolean> cir) {
        DebugLog.log("PHONE", "PhoneUi.mouseScrolled right=" + fmt(right) + " amount=" + fmt(amount));
    }

    @Inject(method = "keyPressed(III)Z", at = @At("HEAD"))
    private void phonelinkDebug$keyPressed3(int key, int scancode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        DebugLog.log("PHONE", "PhoneUi.keyPressed key=" + key + " scancode=" + scancode + " modifiers=" + modifiers);
    }

    @Inject(method = "keyPressed(II)Z", at = @At("HEAD"))
    private void phonelinkDebug$keyPressed2(int key, int scancode, CallbackInfoReturnable<Boolean> cir) {
        DebugLog.log("PHONE", "PhoneUi.keyPressed key=" + key + " scancode=" + scancode);
    }

    @Inject(method = "charTyped", at = @At("HEAD"))
    private void phonelinkDebug$charTyped(String s, CallbackInfoReturnable<Boolean> cir) {
        DebugLog.log("PHONE", "PhoneUi.charTyped: " + s);
    }

    @Inject(method = "look(DD)V", at = @At("HEAD"))
    private static void phonelinkDebug$look(double dx, double dy, CallbackInfo ci) {
        DebugLog.log("PHONE", "PhoneUi.look dx=" + fmt(dx) + " dy=" + fmt(dy));
    }

    private static String fmt(double v) {
        return String.format(java.util.Locale.ROOT, "%.2f", v);
    }
}
