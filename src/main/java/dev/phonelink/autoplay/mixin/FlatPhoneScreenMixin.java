package dev.phonelink.autoplay.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.phonelink.autoplay.screen.FlatScreenBacking;
import dev.phonelink.autoplay.screen.PhoneDisplayRender;
import dev.thephonemod.ui.Gfx;
import net.minecraft.client.renderer.SubmitNodeCollector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Consumer;

/**
 * Adds the opaque screen backing to the flat first-person hand phone and the flat third-person
 * phone screen, closes the recessed bezel seam, and renders the phone UI at the shared display
 * quality target without changing the host JAR.
 */
@Mixin(targets = "dev.thephonemod.compat.PhoneScreenTexture")
abstract class FlatPhoneScreenMixin {
    @Shadow(remap = false)
    private static float u1;

    @Shadow(remap = false)
    private static float v1;

    @WrapMethod(method = "render")
    private static void phonelink$renderHighResolution(int uiW, int uiH, Consumer<Gfx> consumer,
                                                       Operation<Void> original) {
        if (uiW <= 0 || uiH <= 0 || consumer == null) {
            original.call(uiW, uiH, consumer);
            return;
        }
        boolean active = PhoneDisplayRender.begin(uiW, uiH);
        if (!active) {
            original.call(uiW, uiH, consumer);
            return;
        }
        try {
            original.call(uiW, uiH, PhoneDisplayRender.wrap(consumer, uiW, uiH));
            // The scaled UI fills the whole 1:2 target, so the host's UV bounds are the full texture.
            u1 = 1.0F;
            v1 = 1.0F;
        } finally {
            PhoneDisplayRender.end();
        }
    }

    /**
     * Feeds the selected display target size to the host target-sizing calls only. All other
     * Window size, GUI-scale and scaled-size queries keep their real Minecraft values for the
     * host UI (for example slider drag normalization and symbol scaling).
     */
    @ModifyExpressionValue(method = "render",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;getWidth()I"))
    private static int phonelink$displayTargetWidth(int original) {
        int value = PhoneDisplayRender.overrideWidth();
        return value > 0 ? value : original;
    }

    @ModifyExpressionValue(method = "render",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;getHeight()I"))
    private static int phonelink$displayTargetHeight(int original) {
        int value = PhoneDisplayRender.overrideHeight();
        return value > 0 ? value : original;
    }

    @WrapMethod(method = "drawQuad")
    private static void phonelink$backing(PoseStack poseStack, SubmitNodeCollector collector,
                                          Operation<Void> original) {
        FlatScreenBacking.submit(poseStack, collector);
        original.call(poseStack, collector);
    }
}
