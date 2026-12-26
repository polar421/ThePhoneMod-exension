package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.ai.SweeperAI;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.ui.Gfx;
import dev.thephonemod.games.Sweeper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.thephonemod.ui.SweeperScreens")
abstract class AutoPlaySweeperScreensMixin {
    @Shadow
    public Sweeper sweeper;

    @Shadow
    protected abstract void afterSweep(Sweeper s);

    @Inject(method = "drawSweeper", at = @At("HEAD"))
    private void phonelinkAutoplay$sweeper(Gfx g, CallbackInfo ci) {
        if (!AutoPlay.enabled() || !Compat.phoneOpen() || this.sweeper == null || this.sweeper.over()) {
            return;
        }
        int[] m = SweeperAI.nextMove(this.sweeper);
        if (m != null) {
            if (m[0] == 0) {
                this.sweeper.dig(m[1], System.currentTimeMillis());
            } else {
                this.sweeper.toggleFlag(m[1]);
            }
            this.afterSweep(this.sweeper);
        }
    }
}
