package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.AutoPlayToast;
import dev.thephonemod.Config;
import dev.thephonemod.games.Rewards;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Blocks Tower Tussle wins and coins while Auto Play is on. */
@Mixin(targets = "dev.thephonemod.ui.CardScreens")
abstract class ScoreGateCardMixin {
    @Shadow
    private int battleCoins;

    @Redirect(method = "battleOver", at = @At(value = "INVOKE",
            target = "Ldev/thephonemod/games/Rewards;earn(I)V"))
    private void phonelinkAutoplay$gateBotCoins(int coins) {
        if (AutoPlay.scoresAllowed()) {
            Rewards.earn(coins);
        } else {
            this.battleCoins = 0;
            AutoPlayToast.scoreBlocked();
        }
    }

    @Redirect(method = "battleOver", at = @At(value = "INVOKE",
            target = "Ldev/thephonemod/Config;setGameInt(Ljava/lang/String;I)V"))
    private void phonelinkAutoplay$gateBotStat(String key, int value) {
        if (AutoPlay.scoresAllowed()) {
            Config.setGameInt(key, value);
        } else {
            AutoPlayToast.scoreBlocked();
        }
    }

    @Redirect(method = "onlineOver", at = @At(value = "INVOKE",
            target = "Ldev/thephonemod/games/Rewards;earn(I)V"))
    private void phonelinkAutoplay$gateFriendCoins(int coins) {
        if (AutoPlay.scoresAllowed()) {
            Rewards.earn(coins);
        } else {
            this.battleCoins = 0;
            AutoPlayToast.scoreBlocked();
        }
    }

    @Redirect(method = "onlineOver", at = @At(value = "INVOKE",
            target = "Ldev/thephonemod/Config;setGameInt(Ljava/lang/String;I)V"))
    private void phonelinkAutoplay$gateFriendStat(String key, int value) {
        if (AutoPlay.scoresAllowed()) {
            Config.setGameInt(key, value);
        } else {
            AutoPlayToast.scoreBlocked();
        }
    }
}
