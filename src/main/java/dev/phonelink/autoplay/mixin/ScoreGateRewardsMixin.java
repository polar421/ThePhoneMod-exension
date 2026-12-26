package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.AutoPlayToast;
import dev.thephonemod.games.FlapGame;
import dev.thephonemod.games.RunGame;
import dev.thephonemod.games.SiegeGame;
import dev.thephonemod.games.SnakeGame;
import dev.thephonemod.games.StackerGame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Blocks game score, stat, goal and coin rewards while Auto Play is on. */
@Mixin(targets = "dev.thephonemod.games.Rewards")
abstract class ScoreGateRewardsMixin {
    @Inject(method = "onClear", at = @At("HEAD"), cancellable = true)
    private static void phonelinkAutoplay$gateClear(StackerGame.Clear c, StackerGame g, CallbackInfo ci) {
        if (!AutoPlay.scoresAllowed()) {
            AutoPlayToast.scoreBlocked();
            ci.cancel();
        }
    }

    @Inject(method = "onBlocksLines", at = @At("HEAD"), cancellable = true)
    private static void phonelinkAutoplay$gateBlocksLines(int lines, CallbackInfo ci) {
        if (!AutoPlay.scoresAllowed()) {
            AutoPlayToast.scoreBlocked();
            ci.cancel();
        }
    }

    @Inject(method = "stackerOver", at = @At("HEAD"), cancellable = true)
    private static void phonelinkAutoplay$gateStackerOver(StackerGame g, CallbackInfoReturnable<Integer> cir) {
        if (!AutoPlay.scoresAllowed()) {
            AutoPlayToast.scoreBlocked();
            cir.setReturnValue(0);
        }
    }

    @Inject(method = "battleOver", at = @At("HEAD"), cancellable = true)
    private static void phonelinkAutoplay$gateBattleOver(int place, int players, CallbackInfo ci) {
        if (!AutoPlay.scoresAllowed()) {
            AutoPlayToast.scoreBlocked();
            ci.cancel();
        }
    }

    @Inject(method = "blocksOver", at = @At("HEAD"), cancellable = true)
    private static void phonelinkAutoplay$gateBlocksOver(int score, CallbackInfoReturnable<Integer> cir) {
        if (!AutoPlay.scoresAllowed()) {
            AutoPlayToast.scoreBlocked();
            cir.setReturnValue(0);
        }
    }

    @Inject(method = "snakeOver", at = @At("HEAD"), cancellable = true)
    private static void phonelinkAutoplay$gateSnakeOver(SnakeGame g, CallbackInfoReturnable<Integer> cir) {
        if (!AutoPlay.scoresAllowed()) {
            AutoPlayToast.scoreBlocked();
            cir.setReturnValue(0);
        }
    }

    @Inject(method = "flapOver", at = @At("HEAD"), cancellable = true)
    private static void phonelinkAutoplay$gateFlapOver(FlapGame g, CallbackInfoReturnable<Integer> cir) {
        if (!AutoPlay.scoresAllowed()) {
            AutoPlayToast.scoreBlocked();
            cir.setReturnValue(0);
        }
    }

    @Inject(method = "runOver", at = @At("HEAD"), cancellable = true)
    private static void phonelinkAutoplay$gateRunOver(RunGame g, CallbackInfoReturnable<Integer> cir) {
        if (!AutoPlay.scoresAllowed()) {
            AutoPlayToast.scoreBlocked();
            cir.setReturnValue(0);
        }
    }

    @Inject(method = "siegeOver", at = @At("HEAD"), cancellable = true)
    private static void phonelinkAutoplay$gateSiegeOver(SiegeGame g, CallbackInfoReturnable<Integer> cir) {
        if (!AutoPlay.scoresAllowed()) {
            AutoPlayToast.scoreBlocked();
            cir.setReturnValue(0);
        }
    }
}
