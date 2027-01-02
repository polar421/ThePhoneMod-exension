package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.ai.SweeperAI;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.games.Sweeper;
import dev.thephonemod.games.hd.Canvas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.thephonemod.games.hd.SweeperStage")
abstract class AutoPlaySweeperStageMixin {
    @Shadow
    public abstract Sweeper game();

    @Inject(method = "draw", at = @At("HEAD"))
    private void phonelinkAutoplay$sweeper(Canvas c, float dt, boolean running, CallbackInfo ci) {
        if (!AutoPlay.enabled() || !Compat.phoneOpen()) {
            return;
        }
        Sweeper g = this.game();
        if (g == null || g.over()) {
            return;
        }
        int[] m = SweeperAI.nextMove(g);
        if (m != null) {
            if (m[0] == 0) {
                g.dig(m[1], System.currentTimeMillis());
            } else {
                g.toggleFlag(m[1]);
            }
        }
    }
}
