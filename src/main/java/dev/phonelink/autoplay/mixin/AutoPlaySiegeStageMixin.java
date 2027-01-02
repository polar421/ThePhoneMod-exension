package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.ai.SiegeAI;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.games.SiegeGame;
import dev.thephonemod.games.hd.Canvas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.thephonemod.games.hd.SiegeStage")
abstract class AutoPlaySiegeStageMixin {
    @Shadow
    public abstract SiegeGame game();

    @Inject(method = "draw", at = @At("HEAD"))
    private void phonelinkAutoplay$siege(Canvas c, float dt, boolean running, CallbackInfo ci) {
        if (!AutoPlay.enabled() || !Compat.phoneOpen()) {
            return;
        }
        SiegeGame g = this.game();
        if (g != null && !g.over()) {
            SiegeAI.step(g);
        }
    }
}
