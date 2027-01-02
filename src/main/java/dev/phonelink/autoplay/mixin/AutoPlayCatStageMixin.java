package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.PurrzleAutoPlay;
import dev.thephonemod.Config;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.games.CatGrid;
import dev.thephonemod.games.hd.Canvas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.thephonemod.games.hd.CatStage")
abstract class AutoPlayCatStageMixin {
    @Shadow
    private CatGrid game;
    @Shadow
    private int at;
    @Shadow
    private boolean notes;

    @Shadow
    public abstract void fresh(CatGrid.Level level);

    @Shadow
    private void check() {
        throw new AssertionError();
    }

    @Inject(method = "fresh", at = @At("RETURN"))
    private void phonelinkAutoplay$newGrid(CatGrid.Level level, CallbackInfo ci) {
        CatGrid p = this.game;
        if (p == null || !AutoPlay.enabled() || !Compat.phoneOpen()) {
            return;
        }
        long now = System.currentTimeMillis();
        PurrzleAutoPlay.seedBest(p, (long) Config.gameInt("purrzle.best." + p.level.name(), 0) * 100L);
        if (PurrzleAutoPlay.onPuzzleCreated(p, now)) {
            phonelinkAutoplay$solve(p, now);
        }
    }

    @Inject(method = "draw", at = @At("HEAD"))
    private void phonelinkAutoplay$beforeDraw(Canvas c, float dt, boolean running, CallbackInfo ci) {
        long now = System.currentTimeMillis();
        CatGrid p = this.game;
        PurrzleAutoPlay.noteActiveGrid(p);
        if (!AutoPlay.enabled() || !Compat.phoneOpen()) {
            PurrzleAutoPlay.onInactive(p, now);
            return;
        }
        if (p == null) {
            return;
        }
        PurrzleAutoPlay.seedBest(p, (long) Config.gameInt("purrzle.best." + p.level.name(), 0) * 100L);
        int action = PurrzleAutoPlay.beforeDraw(p, now);
        if (action == PurrzleAutoPlay.ACTION_REDO) {
            this.fresh(p.level);
        } else if (action == PurrzleAutoPlay.ACTION_SOLVE) {
            phonelinkAutoplay$solve(p, now);
        }
    }

    @Inject(method = "draw", at = @At("RETURN"))
    private void phonelinkAutoplay$afterDraw(Canvas c, float dt, boolean running, CallbackInfo ci) {
        PurrzleAutoPlay.onFrameDrawn(this.game, System.currentTimeMillis());
    }

    @Unique
    private void phonelinkAutoplay$solve(CatGrid p, long now) {
        boolean ok = PurrzleAutoPlay.solveNow(p, now, (cell, value) -> {
            this.at = cell;
            this.notes = false;
            return p.place(cell, value);
        });
        if (ok) {
            this.check();
        }
    }
}
