package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.ai.RunAI;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.games.RunGame;
import dev.thephonemod.games.hd.Canvas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.thephonemod.games.hd.RunStage")
abstract class AutoPlayRunStageMixin {
    @Shadow
    public abstract RunGame game();

    @Inject(method = "draw", at = @At("HEAD"))
    private void phonelinkAutoplay$run(Canvas c, float dt, boolean running, CallbackInfo ci) {
        if (!AutoPlay.enabled() || !Compat.phoneOpen()) {
            return;
        }
        RunGame g = this.game();
        if (g == null || g.over()) {
            return;
        }
        int act = RunAI.decide(g);
        switch (act) {
            case RunAI.START -> g.begin();
            case RunAI.LEFT -> g.move(-1);
            case RunAI.RIGHT -> g.move(1);
            case RunAI.JUMP -> g.jump();
            case RunAI.SLIDE -> g.slide();
            default -> {
            }
        }
    }
}
