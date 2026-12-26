package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.thephonemod.Config;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Blocks the live Blocks best score update while Auto Play is on. */
@Mixin(targets = "dev.thephonemod.ui.GameScreens")
abstract class ScoreGateGameScreensMixin {
    @Redirect(method = "drawBlocks", at = @At(value = "FIELD",
            target = "dev/thephonemod/Config;blocksBest:I", opcode = Opcodes.PUTSTATIC))
    private static void phonelinkAutoplay$gateBlocksBest(int value) {
        if (AutoPlay.scoresAllowed()) {
            Config.blocksBest = value;
        }
    }
}
