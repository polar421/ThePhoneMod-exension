package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.AutoPlayToast;
import dev.thephonemod.games.Sweeper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Blocks Creeper Sweeper best times and coins while Auto Play is on. */
@Mixin(targets = "dev.thephonemod.ui.SweeperScreens")
abstract class ScoreGateSweeperMixin {
    @Inject(method = "afterSweep", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$gateSweeperReward(Sweeper s, CallbackInfo ci) {
        if (!AutoPlay.scoresAllowed()) {
            AutoPlayToast.scoreBlocked();
            ci.cancel();
        }
    }
}
