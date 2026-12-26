package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.BuyAllButton;
import dev.thephonemod.ui.Gfx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds a Buy all button to the "Made of" list in Style and the "Finishes" list in the case maker. */
@Mixin(targets = "dev.thephonemod.ui.CaseScreens")
abstract class StyleBuyAllMixin {
    @Inject(method = "heading", at = @At("RETURN"))
    private void phonelinkAutoplay$buyAll(Gfx g, String s, int y, CallbackInfoReturnable<Integer> cir) {
        boolean caseFinishes;
        if ("Made of".equals(s)) {
            caseFinishes = false;
        } else if ("Finishes".equals(s)) {
            caseFinishes = true;
        } else {
            return;
        }
        PhoneUiBaseInvoker ui = (PhoneUiBaseInvoker) (Object) this;
        BuyAllButton.drawHeading(g, ui.phonelinkAutoplay$sx(), ui.phonelinkAutoplay$sw(), y, caseFinishes, ui);
    }
}
