package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlayButton;
import dev.phonelink.autoplay.DirectoryAddAll;
import dev.phonelink.autoplay.PlayerAddOverlay;
import dev.phonelink.autoplay.PurrzlePanel;
import dev.phonelink.autoplay.ScorePrivacyPanel;
import dev.thephonemod.ui.Gfx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "dev.thephonemod.ui.PhoneUi")
abstract class AutoPlayPhoneUiMixin {
    @Inject(method = "drawFrame", at = @At("HEAD"))
    private void phonelinkAutoplay$frameStart(Gfx g, int x0, int y0, int W, int H, CallbackInfo ci) {
        PurrzlePanel.reset();
        PlayerAddOverlay.reset();
        DirectoryAddAll.reset();
        ScorePrivacyPanel.reset();
    }

    @Inject(method = "drawFrame", at = @At("RETURN"))
    private void phonelinkAutoplay$drawButton(Gfx g, int x0, int y0, int W, int H, CallbackInfo ci) {
        AutoPlayButton.draw(g, x0, y0, W, H);
        ScorePrivacyPanel.draw(g, x0, y0, W, H);
    }

    @Inject(method = "clickAt", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$clickAt(double mx, double my, int button, CallbackInfoReturnable<Boolean> cir) {
        if (ScorePrivacyPanel.click(mx, my, button)
                || DirectoryAddAll.click(mx, my, button)
                || PlayerAddOverlay.click(mx, my, button)
                || PurrzlePanel.click(mx, my, button)
                || AutoPlayButton.click(mx, my, button)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "hitAt", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$hitAt(double mx, double my, int button, CallbackInfoReturnable<Boolean> cir) {
        if (button == 0 && (ScorePrivacyPanel.contains(mx, my)
                || DirectoryAddAll.contains(mx, my)
                || PlayerAddOverlay.contains(mx, my)
                || PurrzlePanel.contains(mx, my)
                || AutoPlayButton.contains(mx, my))) {
            cir.setReturnValue(true);
        }
    }
}
