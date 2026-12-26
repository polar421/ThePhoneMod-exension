package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.AutoPlayToast;
import dev.thephonemod.Config;
import dev.thephonemod.games.BeatHop;
import dev.thephonemod.games.Chess;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Blocks Chess wins and Beat Hop best scores and coins while Auto Play is on. */
@Mixin(targets = "dev.thephonemod.ui.ArcadeScreens")
abstract class ScoreGateArcadeMixin {
    @Shadow
    private boolean chessPaid;

    @Unique
    private static final int[] phonelinkAutoplay$hopGate = new int[8];
    @Unique
    private static final int[] phonelinkAutoplay$hopReported = new int[8];
    @Unique
    private static boolean phonelinkAutoplay$hopGateActive;

    @Inject(method = "payChess", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$gateChessReward(Chess c, CallbackInfo ci) {
        if (!AutoPlay.scoresAllowed()) {
            this.chessPaid = true;
            AutoPlayToast.scoreBlocked();
            ci.cancel();
        }
    }

    @Redirect(method = "drawHopPlay", at = @At(value = "FIELD",
            target = "Ldev/thephonemod/Config;hopBest:[I", opcode = Opcodes.GETSTATIC))
    private static int[] phonelinkAutoplay$gateHopBest() {
        if (AutoPlay.scoresAllowed()) {
            phonelinkAutoplay$hopGateActive = false;
            return Config.hopBest;
        }
        if (!phonelinkAutoplay$hopGateActive) {
            System.arraycopy(Config.hopBest, 0, phonelinkAutoplay$hopGate, 0, phonelinkAutoplay$hopGate.length);
            System.arraycopy(Config.hopBest, 0, phonelinkAutoplay$hopReported, 0, phonelinkAutoplay$hopReported.length);
            phonelinkAutoplay$hopGateActive = true;
        }
        return phonelinkAutoplay$hopGate;
    }

    @Redirect(method = "drawHopPlay", at = @At(value = "INVOKE",
            target = "Ldev/thephonemod/games/BeatHop;reward(I)I"))
    private static int phonelinkAutoplay$gateHopCoins(int level) {
        if (AutoPlay.scoresAllowed()) {
            return BeatHop.reward(level);
        }
        AutoPlayToast.scoreBlocked();
        return 0;
    }

    @Inject(method = "drawHopPlay", at = @At("RETURN"))
    private void phonelinkAutoplay$toastHopGate(CallbackInfo ci) {
        if (AutoPlay.scoresAllowed() || !phonelinkAutoplay$hopGateActive) {
            return;
        }
        for (int i = 0; i < phonelinkAutoplay$hopGate.length; i++) {
            if (phonelinkAutoplay$hopGate[i] != phonelinkAutoplay$hopReported[i]) {
                phonelinkAutoplay$hopReported[i] = phonelinkAutoplay$hopGate[i];
                AutoPlayToast.scoreBlocked();
                return;
            }
        }
    }
}
