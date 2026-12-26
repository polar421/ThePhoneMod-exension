package dev.phonelink.autoplay.mixin;

import dev.thephonemod.ui.Gfx;
import dev.thephonemod.ui.SummonStyleBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds the extension-owned "Summon Animations" category inside the host Style app. */
@Mixin(targets = "dev.thephonemod.ui.StyleScreens")
abstract class StyleSummonMixin {
    @Inject(method = "drawShop", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$drawSummonPage(Gfx g, CallbackInfo ci) {
        try {
            if (SummonStyleBridge.drawShop(this, g)) {
                ci.cancel();
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "drawShop", at = @At("RETURN"))
    private void phonelinkAutoplay$drawSummonEntry(Gfx g, CallbackInfo ci) {
        try {
            SummonStyleBridge.drawEntry(this, g);
        } catch (Throwable ignored) {
        }
    }
}
