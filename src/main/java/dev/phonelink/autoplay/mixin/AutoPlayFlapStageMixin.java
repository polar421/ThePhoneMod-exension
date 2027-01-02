package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.ai.FlapAI;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.games.FlapGame;
import dev.thephonemod.games.hd.Canvas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.thephonemod.games.hd.FlapStage")
abstract class AutoPlayFlapStageMixin {
    @Shadow
    public abstract FlapGame game();

    @Inject(method = "draw", at = @At("HEAD"))
    private void phonelinkAutoplay$flap(Canvas c, float dt, boolean running, CallbackInfo ci) {
        if (!AutoPlay.enabled() || !Compat.phoneOpen()) {
            return;
        }
        FlapGame g = this.game();
        if (g == null || g.over()) {
            return;
        }
        if (FlapAI.shouldFlap(g)) {
            g.flap();
        }
    }
}
