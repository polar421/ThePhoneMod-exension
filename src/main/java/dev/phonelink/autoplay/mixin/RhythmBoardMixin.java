package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.AutoPlayToast;
import dev.phonelink.autoplay.ScorePrivacy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Blocks online score uploads unless the global and per-game privacy settings allow them. */
@Mixin(targets = "dev.thephonemod.net.RhythmBoard")
abstract class RhythmBoardMixin {
    @Inject(method = "submit", at = @At("HEAD"), cancellable = true)
    private static void phonelinkExtension$gateScoreUpload(String song, int perfect, int great, int good, int miss,
                                                           int maxCombo, CallbackInfoReturnable<Boolean> cir) {
        if (!AutoPlay.scoresAllowed()) {
            AutoPlayToast.scoreBlocked();
            cir.setReturnValue(false);
            return;
        }
        if (!ScorePrivacy.allowGameUpload(ScorePrivacy.RHYTHM, "Rhythm completion")) {
            cir.setReturnValue(false);
        }
    }
}
