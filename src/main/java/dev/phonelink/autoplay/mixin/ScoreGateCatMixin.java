package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.AutoPlayToast;
import dev.thephonemod.games.CatGrid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Blocks Purrzle best times, solved count and coins while Auto Play is on. */
@Mixin(targets = "dev.thephonemod.ui.CatScreens")
abstract class ScoreGateCatMixin {
    @Inject(method = "afterCat", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$gatePurrzleReward(CatGrid p, CallbackInfo ci) {
        if (!AutoPlay.scoresAllowed()) {
            AutoPlayToast.scoreBlocked();
            ci.cancel();
        }
    }
}
