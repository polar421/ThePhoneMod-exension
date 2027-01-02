package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.screen.PhoneDisplayRender;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Gives the GUI scissor stack the full logical projection bounds during a phone display render.
 *
 * <p>GuiGraphicsExtractor normally creates the scissor stack with the real window's GUI-scaled
 * size. The high-resolution phone pass scales the logical UI into the selected 1:2 target, so
 * with the real bounds every scissor is cut at the old window size. All host logical UI
 * coordinates and window queries stay unchanged; only this initial scissor bound is widened.</p>
 */
@Mixin(targets = "net.minecraft.client.gui.GuiGraphicsExtractor$ScissorStack")
abstract class ScissorStackMixin {
    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true)
    private static ScreenRectangle phonelink$displayScissorBounds(ScreenRectangle screenSize) {
        int width = PhoneDisplayRender.scissorWidth();
        int height = PhoneDisplayRender.scissorHeight();
        if (width > 0 && height > 0) {
            return new ScreenRectangle(0, 0, width, height);
        }
        return screenSize;
    }
}
