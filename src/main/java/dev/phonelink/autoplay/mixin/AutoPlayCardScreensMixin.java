package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.ai.CardBattleAI;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.games.CardBattle;
import dev.thephonemod.games.CardsOnline;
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
        boolean online = this.battleOnline;
        CardBattle b = online ? CardsOnline.sim : this.battle;
        if (b == null || b.winner >= 0) {
            return;
        }
        if (online && (!CardsOnline.playing()
                || System.currentTimeMillis() < CardsOnline.startsAt
                || CardsOnline.pendingCard != null)) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now < this.autoPlayCardNextAt) {
            return;
        }
        int me = online ? CardsOnline.me : 0;
        CardBattleAI.Choice ch = CardBattleAI.choose(b, me);
        if (ch == null) {
            this.autoPlayCardNextAt = now + 120L;
            return;
        }
        boolean played = online
                ? CardsOnline.play(ch.card(), ch.x(), ch.y())
                : b.playCard(0, ch.card(), ch.x(), ch.y());
        if (played) {
            this.autoPlayCardNextAt = now + 350L;
        } else {
            this.autoPlayCardNextAt = now + 120L;
        }
    }
}
