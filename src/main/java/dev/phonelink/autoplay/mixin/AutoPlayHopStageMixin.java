package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.ai.BeatHopAI;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.games.BeatHop;
import dev.thephonemod.games.hd.Stage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "dev.thephonemod.games.hd.HopStage")
abstract class AutoPlayHopStageMixin {
    @Shadow
    private BeatHop game;

    @Redirect(method = "run", at = @At(value = "INVOKE",
            target = "Ldev/thephonemod/games/hd/Stage$Phone;held()Z"))
    private boolean phonelinkAutoplay$hopHeld(Stage.Phone phone) {
        BeatHop g = this.game;
        if (AutoPlay.enabled() && Compat.phoneOpen() && g != null && !g.dead && !g.won) {
            return BeatHopAI.shouldHold(g);
        }
        return phone.held();
    }
}
