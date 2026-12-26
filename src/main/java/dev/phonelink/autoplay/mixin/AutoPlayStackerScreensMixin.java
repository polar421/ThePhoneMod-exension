package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.ai.StackerAI;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.ui.Gfx;
import dev.thephonemod.games.Battle;
import dev.thephonemod.games.StackerGame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.thephonemod.ui.StackerScreens")
abstract class AutoPlayStackerScreensMixin {
    @Shadow
    private long stackerCountdown;

    @Inject(method = "stackerInput", at = @At("HEAD"))
    private void phonelinkAutoplay$stacker(StackerGame game, long dt, CallbackInfo ci) {
        if (!AutoPlay.enabled() || !Compat.phoneOpen() || Battle.started || game == null || game.over()) {
            return;
        }
        if (this.stackerCountdown <= 0L) {
            StackerAI.step(game);
        }
    }
}
