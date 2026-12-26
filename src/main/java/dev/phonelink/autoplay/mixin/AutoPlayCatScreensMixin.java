package dev.phonelink.autoplay.mixin;

import dev.thephonemod.Config;
import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.MixinReflect;
import dev.phonelink.autoplay.PurrzleAutoPlay;
import dev.phonelink.autoplay.PurrzlePanel;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.games.CatGrid;
import dev.thephonemod.ui.Gfx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.thephonemod.ui.CatScreens")
abstract class AutoPlayCatScreensMixin {
    @Shadow
    public CatGrid catGrid;
    @Shadow
    int catSel;
    @Shadow
    boolean catNotes;

    @Shadow
    protected abstract void afterCat(CatGrid p);

    @Shadow
    public abstract void newCatGrid(CatGrid.Level level);

    @Inject(method = "newCatGrid", at = @At("RETURN"))
    private void phonelinkAutoplay$newGrid(CatGrid.Level level, CallbackInfo ci) {
        CatGrid p = this.catGrid;
        if (p == null || !AutoPlay.enabled() || !Compat.phoneOpen()) {
            return;
        }
        if (!"PURRZLE".equals(MixinReflect.enumName(this, "app"))) {
            return;
        }
        long now = System.currentTimeMillis();
        PurrzleAutoPlay.seedBest(p, (long) Config.gameInt("purrzle.best." + p.level.name(), 0) * 100L);
        if (PurrzleAutoPlay.onPuzzleCreated(p, now)) {
            phonelinkAutoplay$solve(p, now);
        }
    }

    @Inject(method = "drawCatGrid", at = @At("HEAD"))
    private void phonelinkAutoplay$beforeDraw(Gfx g, CallbackInfo ci) {
        long now = System.currentTimeMillis();
        if (!AutoPlay.enabled() || !Compat.phoneOpen()) {
            PurrzleAutoPlay.onInactive(this.catGrid, now);
            return;
        }
        CatGrid p = this.catGrid;
        if (p == null) {
            return;
        }
        PurrzleAutoPlay.seedBest(p, (long) Config.gameInt("purrzle.best." + p.level.name(), 0) * 100L);
        int action = PurrzleAutoPlay.beforeDraw(p, now);
        if (action == PurrzleAutoPlay.ACTION_REDO) {
            this.newCatGrid(p.level);
        } else if (action == PurrzleAutoPlay.ACTION_SOLVE) {
            phonelinkAutoplay$solve(p, now);
        }
    }

    @Inject(method = "drawCatGrid", at = @At("RETURN"))
    private void phonelinkAutoplay$afterDraw(Gfx g, CallbackInfo ci) {
        long now = System.currentTimeMillis();
        CatGrid p = this.catGrid;
        PurrzleAutoPlay.onFrameDrawn(p, now);
        int sx = MixinReflect.intField(this, "sx");
        int sy = MixinReflect.intField(this, "sy");
        int sw = MixinReflect.intField(this, "sw");
        int sh = MixinReflect.intField(this, "sh");
        if (sw > 0 && sh > 0) {
            PurrzlePanel.draw(g, sx, sy, sw, sh, p, now);
        }
    }

    private void phonelinkAutoplay$solve(CatGrid p, long now) {
        boolean ok = PurrzleAutoPlay.solveNow(p, now, (cell, value) -> {
            this.catSel = cell;
            this.catNotes = false;
            return p.place(cell, value);
        });
        if (ok) {
            this.afterCat(p);
        }
    }
}
