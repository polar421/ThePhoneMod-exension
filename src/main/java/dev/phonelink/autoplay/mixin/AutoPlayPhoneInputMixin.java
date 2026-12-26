package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.thephonemod.ui.AutoPlayRateField;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "dev.thephonemod.ui.PhoneUi")
abstract class AutoPlayPhoneInputMixin {
    @Inject(method = "keyPressed(III)Z", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$rateKey(int key, int scancode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        if (!AutoPlayRateField.focusedOn(this)) {
            return;
        }
        switch (key) {
            case 40, 88 -> {
                AutoPlay.setRhythmRate(AutoPlayRateField.text());
                AutoPlayRateField.clear(this);
                cir.setReturnValue(true);
            }
            case 41 -> {
                AutoPlayRateField.clear(this);
                cir.setReturnValue(true);
            }
            case 25 -> {
                Minecraft mc = Minecraft.getInstance();
                if (mc != null && mc.keyboardHandler != null) {
                    AutoPlayRateField.typeDigits(mc.keyboardHandler.getClipboard());
                }
                cir.setReturnValue(true);
            }
            case 42 -> {
                AutoPlayRateField.backspace();
                cir.setReturnValue(true);
            }
            default -> {
            }
        }
    }

    @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$rateChar(String s, CallbackInfoReturnable<Boolean> cir) {
        if (AutoPlayRateField.focusedOn(this)) {
            AutoPlayRateField.typeDigits(s);
            cir.setReturnValue(true);
        }
    }
}
