package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.ai.SnakeAI;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.games.SnakeGame;
import dev.thephonemod.games.hd.Canvas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.thephonemod.games.hd.SnakeStage")
abstract class AutoPlaySnakeStageMixin {
    @Shadow
    public abstract SnakeGame game();

    @Inject(method = "draw", at = @At("HEAD"))
    private void phonelinkAutoplay$snake(Canvas c, float dt, boolean running, CallbackInfo ci) {
        if (!AutoPlay.enabled() || !Compat.phoneOpen()) {
            return;
        }
        SnakeGame g = this.game();
        if (g == null || g.over()) {
            return;
        }
        int d = SnakeAI.decide(g);
        if (d >= 0) {
            g.turn(d);
        }
    }
}
