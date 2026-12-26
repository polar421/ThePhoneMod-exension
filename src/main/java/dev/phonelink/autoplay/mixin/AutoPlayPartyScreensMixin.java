package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.MixinReflect;
import dev.phonelink.autoplay.ai.Connect4AI;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.games.ConnectFour;
import dev.thephonemod.games.FourOnline;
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
        String mode = MixinReflect.enumName(this, "fourMode");
        boolean online = mode.equals("ONLINE");
        ConnectFour game = online ? FourOnline.game : this.four;
        if (game == null || game.winner != 0 || mode.isEmpty()) {
            return;
        }
        boolean myTurn = switch (mode) {
            case "LOCAL" -> true;
            case "ONLINE" -> FourOnline.myTurn();
            default -> game.turn == 1;
        };
        if (!myTurn) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now < this.autoPlayFourNextAt) {
            return;
        }
        this.autoPlayFourNextAt = now + 250L;
        int col = Connect4AI.choose(game, 6);
        if (col >= 0) {
            if (online) {
                FourOnline.drop(col);
            } else {
                game.drop(col);
            }
        }
    }
}
