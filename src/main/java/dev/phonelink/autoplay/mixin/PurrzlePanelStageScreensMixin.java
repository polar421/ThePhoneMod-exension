package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.MixinReflect;
import dev.phonelink.autoplay.PurrzleAutoPlay;
import dev.phonelink.autoplay.PurrzlePanel;
import dev.thephonemod.games.CatGrid;
import dev.thephonemod.ui.Gfx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the Purrzle Auto Play panel over the Purrzle stage screen. */
@Mixin(targets = "dev.thephonemod.ui.StageScreens")
abstract class PurrzlePanelStageScreensMixin {
    @Inject(method = "drawStage", at = @At("RETURN"))
    private void phonelinkAutoplay$drawPurrzlePanel(Gfx g, CallbackInfo ci) {
        if (!"PURRZLE".equals(MixinReflect.enumName(this, "app"))) {
            return;
        }
        CatGrid p = PurrzleAutoPlay.currentGrid();
        if (p == null) {
            return;
        }
        int sx = MixinReflect.intField(this, "sx");
        int sy = MixinReflect.intField(this, "sy");
        int sw = MixinReflect.intField(this, "sw");
        int sh = MixinReflect.intField(this, "sh");
        if (sw > 0 && sh > 0) {
            PurrzlePanel.draw(g, sx, sy, sw, sh, p, System.currentTimeMillis());
        }
    }
}
