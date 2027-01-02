package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.AutoPlayToast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Blocks stage game best scores, stats and coins while Auto Play or Score Privacy is on. */
@Mixin(targets = "dev.thephonemod.ui.StageScreens$GamePhone")
abstract class ScoreGateStageScreensMixin {
    @Inject(method = "set", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$gateSet(String key, int value, CallbackInfo ci) {
        if (AutoPlay.scoresAllowed() || !phonelinkAutoplay$isScoreKey(key)) {
            return;
        }
        AutoPlayToast.scoreBlocked();
        ci.cancel();
    }

    @Inject(method = "finished", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$gateFinished(Object game, CallbackInfoReturnable<Integer> cir) {
        if (!AutoPlay.scoresAllowed()) {
            AutoPlayToast.scoreBlocked();
            cir.setReturnValue(0);
        }
    }

    @Unique
    private static boolean phonelinkAutoplay$isScoreKey(String key) {
        if (key == null) {
            return false;
        }
        return key.equals("lines")
                || key.equals("blackjack")
                || key.startsWith("sweeper.")
                || key.startsWith("purrzle.best.")
                || key.startsWith("hop.");
    }
}
