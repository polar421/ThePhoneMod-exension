package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.AutoPlayToast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Blocks Purrzle best times, solved count and coins while Auto Play or Score Privacy is on. */
@Mixin(targets = "dev.thephonemod.games.hd.CatStage")
abstract class ScoreGateCatStageMixin {
    @Inject(method = "check", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$gatePurrzleReward(CallbackInfo ci) {
        if (!AutoPlay.scoresAllowed()) {
            AutoPlayToast.scoreBlocked();
            ci.cancel();
        }
    }
}
