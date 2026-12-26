package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.AutoPlayToast;
import dev.phonelink.autoplay.ai.CardBattleAI;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.games.CardBattle;
import dev.thephonemod.ui.Gfx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.thephonemod.ui.CardScreens")
abstract class AutoPlayCardScreensMixin {
    @Shadow
    public CardBattle battle;
    @Shadow
    public boolean battleOnline;

    @Unique
    private long autoPlayCardNextAt;

    @Inject(method = "drawCardsPlay", at = @At("HEAD"))
    private void phonelinkAutoplay$cards(Gfx g, CallbackInfo ci) {
        if (!AutoPlay.enabled() || !Compat.phoneOpen()) {
            return;
        }
        // Auto Play only plays against the phone bot, never against another player.
        if (this.battleOnline) {
            AutoPlayToast.skippedAgainstPlayer();
            return;
        }
        CardBattle b = this.battle;
        if (b == null || b.winner >= 0) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now < this.autoPlayCardNextAt) {
            return;
        }
        CardBattleAI.Choice ch = CardBattleAI.choose(b, 0);
        if (ch == null) {
            this.autoPlayCardNextAt = now + 120L;
            return;
        }
        boolean played = b.playCard(0, ch.card(), ch.x(), ch.y());
        this.autoPlayCardNextAt = now + (played ? 350L : 120L);
    }
}
