package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.ai.BlockAI;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.games.BlockGame;
import dev.thephonemod.games.Rewards;
import dev.thephonemod.games.hd.Canvas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.thephonemod.games.hd.BlocksStage")
abstract class AutoPlayBlocksStageMixin {
    @Shadow
    public abstract BlockGame game();

    @Inject(method = "draw", at = @At("HEAD"))
    private void phonelinkAutoplay$blocks(Canvas c, float dt, boolean running, CallbackInfo ci) {
        if (!AutoPlay.enabled() || !Compat.phoneOpen()) {
            return;
        }
        BlockGame g = this.game();
        if (g == null || g.over()) {
            return;
        }
        int[] m = BlockAI.choose(g);
        if (m != null) {
            int before = g.linesCleared();
            if (g.place(m[0], m[1], m[2]) && g.linesCleared() > before) {
                Rewards.onBlocksLines(g.linesCleared() - before);
            }
        }
    }
}
