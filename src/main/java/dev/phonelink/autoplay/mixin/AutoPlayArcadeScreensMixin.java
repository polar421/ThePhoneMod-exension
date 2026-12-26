package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.AutoPlayToast;
import dev.phonelink.autoplay.ChessAutoPlay;
import dev.phonelink.autoplay.MixinReflect;
import dev.phonelink.autoplay.ai.BeatHopAI;
import dev.phonelink.autoplay.ai.DiggerAI;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.ui.Gfx;
import dev.thephonemod.games.BeatHop;
import dev.thephonemod.games.Chess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

@Mixin(targets = "dev.thephonemod.ui.ArcadeScreens")
abstract class AutoPlayArcadeScreensMixin {
    @Shadow
    private Chess chess;
    @Shadow
    private BeatHop hop;

    @Shadow
    protected abstract Chess board();

    @Shadow
    protected abstract boolean myMove(Chess c);

    @Shadow
    protected abstract void playMove(Chess c, Chess.Move m);

    @Unique
    private CompletableFuture<Chess.Move> autoPlayFuture;
    @Unique
    private long autoPlayNextAt;
    @Unique
    private int autoPlayChessPly = -1;

    @Inject(method = "drawChessPlay", at = @At("HEAD"))
    private void phonelinkAutoplay$chess(Gfx g, CallbackInfo ci) {
        if (!AutoPlay.enabled() || !Compat.phoneOpen()) {
            this.phonelinkAutoplay$cancelChessSearch();
            return;
        }
        // Auto Play only plays against the phone bot, never against another player.
        String mode = MixinReflect.enumName(this, "chessMode");
        if (!"BOT".equals(mode)) {
            if (!mode.isEmpty()) {
                AutoPlayToast.skippedAgainstPlayer();
            }
            this.phonelinkAutoplay$cancelChessSearch();
            return;
        }
        Chess c = this.board();
        if (c == null) {
            this.phonelinkAutoplay$cancelChessSearch();
            return;
        }
        if (this.autoPlayFuture != null) {
            if (this.autoPlayFuture.isDone()) {
                Chess.Move m = this.autoPlayFuture.getNow(null);
                this.autoPlayFuture = null;
                int expectedPly = this.autoPlayChessPly;
                this.autoPlayChessPly = -1;
                if (m != null
                        && AutoPlay.enabled()
                        && "BOT".equals(MixinReflect.enumName(this, "chessMode"))
                        && this.board() == c
                        && this.myMove(c)
                        && c.history.size() == expectedPly
                        && ChessAutoPlay.isLegal(c, m)) {
                    this.playMove(c, m);
                    this.autoPlayNextAt = System.currentTimeMillis() + 250L;
                }
            }
            return;
        }
        if (!this.myMove(c) || System.currentTimeMillis() < this.autoPlayNextAt) {
            return;
        }
        Chess copy = new Chess();
        for (Chess.Move m : c.history) {
            if (!copy.play(m)) {
                return;
            }
        }
        if (copy.history.size() != c.history.size()) {
            return;
        }
        int basePly = c.history.size();
        this.autoPlayChessPly = basePly;
        this.autoPlayFuture = CompletableFuture.supplyAsync(() -> {
            Chess.Move m = ChessAutoPlay.chooseMove(copy);
            return AutoPlay.enabled() ? m : null;
        });
    }

    @Unique
    private void phonelinkAutoplay$cancelChessSearch() {
        if (this.autoPlayFuture != null) {
            this.autoPlayFuture.cancel(false);
            this.autoPlayFuture = null;
            ChessAutoPlay.cancel();
        }
        this.autoPlayChessPly = -1;
    }

    @Inject(method = "hopHeld", at = @At("RETURN"), cancellable = true)
    private void phonelinkAutoplay$hopHeld(CallbackInfoReturnable<Boolean> cir) {
        if (AutoPlay.enabled() && Compat.phoneOpen() && this.hop != null && !this.hop.dead && !this.hop.won) {
            cir.setReturnValue(BeatHopAI.shouldHold(this.hop));
        }
    }

    @Inject(method = "drawDigger", at = @At("HEAD"))
    private void phonelinkAutoplay$digger(Gfx g, CallbackInfo ci) {
        if (AutoPlay.enabled() && Compat.phoneOpen()) {
            DiggerAI.step(System.currentTimeMillis());
        }
    }
}
