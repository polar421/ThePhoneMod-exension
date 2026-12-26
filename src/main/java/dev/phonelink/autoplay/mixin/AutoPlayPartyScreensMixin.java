package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.AutoPlayToast;
import dev.phonelink.autoplay.MixinReflect;
import dev.phonelink.autoplay.ai.Connect4AI;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.games.ConnectFour;
import dev.thephonemod.ui.Gfx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.thephonemod.ui.PartyScreens")
abstract class AutoPlayPartyScreensMixin {
    @Shadow
    ConnectFour four;

    @Unique
    private long autoPlayFourNextAt;

    @Inject(method = "drawConnect4", at = @At("HEAD"))
    private void phonelinkAutoplay$connect4(Gfx g, CallbackInfo ci) {
        if (!AutoPlay.enabled() || !Compat.phoneOpen()) {
            return;
        }
        // Auto Play only plays against the phone bot, never against another player.
        String mode = MixinReflect.enumName(this, "fourMode");
        if (!"BOT".equals(mode)) {
            if (!mode.isEmpty()) {
                AutoPlayToast.skippedAgainstPlayer();
            }
            return;
        }
        ConnectFour game = this.four;
        if (game == null || game.winner != 0 || game.turn != 1) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now < this.autoPlayFourNextAt) {
            return;
        }
        this.autoPlayFourNextAt = now + 250L;
        int col = Connect4AI.choose(game, 6);
        if (col >= 0) {
            game.drop(col);
        }
    }
}
