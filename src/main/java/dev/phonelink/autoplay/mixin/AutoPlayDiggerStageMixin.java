package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.ai.DiggerAI;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.games.hd.Canvas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.thephonemod.games.hd.DiggerStage")
abstract class AutoPlayDiggerStageMixin {
    @Inject(method = "draw", at = @At("HEAD"))
    private void phonelinkAutoplay$digger(Canvas c, float dt, boolean running, CallbackInfo ci) {
        if (AutoPlay.enabled() && Compat.phoneOpen()) {
            DiggerAI.step(System.currentTimeMillis());
        }
    }
}
