package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.ai.SiegeAI;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.ui.Gfx;
import dev.thephonemod.games.SiegeGame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.thephonemod.ui.SiegeScreens")
abstract class AutoPlaySiegeScreensMixin {
    @Shadow
    private SiegeGame siege;

    @Inject(method = "drawSiege", at = @At("HEAD"))
    private void phonelinkAutoplay$siege(Gfx g, CallbackInfo ci) {
        if (AutoPlay.enabled() && Compat.phoneOpen() && this.siege != null && !this.siege.over()) {
            SiegeAI.step(this.siege);
        }
    }
}
