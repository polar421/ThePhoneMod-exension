package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.AutoPlayToast;
import dev.thephonemod.games.Chess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Blocks Chess wins and coins while Auto Play is on. */
@Mixin(targets = "dev.thephonemod.ui.ArcadeScreens")
abstract class ScoreGateArcadeMixin {
    @Shadow
    private boolean chessPaid;

    @Inject(method = "payChess", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$gateChessReward(Chess c, CallbackInfo ci) {
        if (!AutoPlay.scoresAllowed()) {
            this.chessPaid = true;
            AutoPlayToast.scoreBlocked();
            ci.cancel();
        }
    }
}
