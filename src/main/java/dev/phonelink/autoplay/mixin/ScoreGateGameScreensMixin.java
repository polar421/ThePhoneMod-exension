package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.AutoPlayToast;
import dev.thephonemod.Config;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Blocks the live Blocks best score update while Auto Play is on. */
@Mixin(targets = "dev.thephonemod.ui.GameScreens")
abstract class ScoreGateGameScreensMixin {
    @Unique
    private static int phonelinkAutoplay$lastBlockedBest = -1;

    @Redirect(method = "drawBlocks", at = @At(value = "FIELD",
            target = "Ldev/thephonemod/Config;blocksBest:I", opcode = Opcodes.PUTSTATIC))
    private static void phonelinkAutoplay$gateBlocksBest(int value) {
        if (AutoPlay.scoresAllowed()) {
            Config.blocksBest = value;
            phonelinkAutoplay$lastBlockedBest = -1;
            return;
        }
        if (value < phonelinkAutoplay$lastBlockedBest) {
            phonelinkAutoplay$lastBlockedBest = -1;
        }
        if (value > phonelinkAutoplay$lastBlockedBest) {
            phonelinkAutoplay$lastBlockedBest = value;
            AutoPlayToast.scoreBlocked();
        }
    }
}
