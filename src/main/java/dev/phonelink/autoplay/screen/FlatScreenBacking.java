package dev.phonelink.autoplay.screen;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Vector4f;

/**
 * Opaque flat-mode display backing and phone texture clear. Used by the flat mixins in this
 * extension without modifying the pinned The Phone Mod host JAR.
 */
public final class FlatScreenBacking {
    private static final Identifier WHITE =
            Identifier.fromNamespaceAndPath("thephonemod", "textures/misc/white.png");
    private static final int FULL_BRIGHT = 15728880;
    private static final Vector4f CLEAR_COLOR = new Vector4f(
            PhoneDisplay.BACKGROUND_R, PhoneDisplay.BACKGROUND_G, PhoneDisplay.BACKGROUND_B, 1.0F);
    private static final SubmitNodeCollector.CustomGeometryRenderer RENDERER =
            FlatScreenBacking::renderBacking;

    private FlatScreenBacking() {
    }

    /** Submits the static opaque backing quad set in the current phone pose. */
    public static void submit(PoseStack poseStack, SubmitNodeCollector collector) {
        if (poseStack == null || collector == null) {
            return;
        }
        collector.submitCustomGeometry(poseStack, RenderTypes.entitySolid(WHITE), RENDERER);
    }

    /** Clears the phone screen target to an opaque dark color instead of transparent black. */
    public static void clearOpaque(RenderTarget target) {
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
                target.getColorTexture(), CLEAR_COLOR, target.getDepthTexture(), 1.0D);
    }

    private static void renderBacking(PoseStack.Pose pose, VertexConsumer consumer) {
        float[] vertices = FlatScreenGeometry.BACKING_QUADS;
        for (int i = 0; i + 2 < vertices.length; i += 3) {
            consumer.addVertex(pose, vertices[i], vertices[i + 1], vertices[i + 2])
                    .setColor(PhoneDisplay.BACKGROUND_ARGB)
                    .setUv(0.5F, 0.5F)
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(FULL_BRIGHT)
                    .setNormal(pose, 0.0F, 0.0F, 1.0F);
        }
    }
}
