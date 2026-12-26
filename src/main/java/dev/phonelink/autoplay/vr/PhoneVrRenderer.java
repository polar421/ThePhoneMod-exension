package dev.phonelink.autoplay.vr;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import dev.thephonemod.compat.PhoneScreenTexture;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.vmstudio.visor.api.compatibility.mcversion.render.McGlState;
import org.vmstudio.visor.api.compatibility.mcversion.render.McShaders;
import org.vmstudio.visor.api.compatibility.mcversion.render.McVertexBuilder;

/**
 * Draws the handheld phone in Visor's world render pipeline. All geometry is static, pre-baked
 * vertex data; this class only transforms and submits it with Visor's immediate-mode helpers.
 */
final class PhoneVrRenderer {
    private static final VertexFormat POSITION_COLOR = VertexFormat.builder(0)
            .addAttribute("Position", GpuFormat.RGB32_FLOAT)
            .addAttribute("Color", GpuFormat.RGBA8_UNORM)
            .build();
    private static final VertexFormat POSITION_COLOR_TEX = VertexFormat.builder(0)
            .addAttribute("Position", GpuFormat.RGB32_FLOAT)
            .addAttribute("UV0", GpuFormat.RG32_FLOAT)
            .addAttribute("Color", GpuFormat.RGBA8_UNORM)
            .build();

    private static final float OFF_SCREEN_R = 0.012F;
    private static final float OFF_SCREEN_G = 0.014F;
    private static final float OFF_SCREEN_B = 0.018F;

    void render(Matrix4f phoneToView,
                PhoneModel.Baked model,
                float screenPower,
                float brightness,
                boolean screenReady,
                float u1,
                float v1,
                float[] caseVerts,
                int caseLen,
                float alpha,
                float effect) {
        float a = Math.max(0.0F, Math.min(1.0F, alpha));
        if (a <= 0.001F) {
            return;
        }
        boolean fade = a < 0.999F;
        McGlState.enableDepthTest();
        McGlState.depthFunc(GL11.GL_LEQUAL);
        McGlState.depthMask(true);
        McGlState.disableCull();
        if (fade) {
            McGlState.enableBlend();
            McGlState.defaultBlendFunc();
        } else {
            McGlState.disableBlend();
        }
        McGlState.setShaderColor(1.0F, 1.0F, 1.0F, a);

        // Opaque body: frame, glass, bezel, camera hardware, buttons.
        McShaders.use(McShaders.Core.POSITION_COLOR);
        drawColored(model.opaque, phoneToView);

        // Equipped PhoneLink Style case shell (uses Cosmetics.caseColor colours).
        if (caseVerts != null && caseLen > 0) {
            drawColored(caseVerts, caseLen, phoneToView);
        }

        // Optional clear case shell.
        if (model.translucent.length > 0) {
            McGlState.enableBlend();
            McGlState.defaultBlendFunc();
            McGlState.depthMask(false);
            drawColored(model.translucent, phoneToView);
            McGlState.depthMask(true);
        }

        // Dark glass area when the display is off or not yet ready.
        if (screenPower < 0.99F || !screenReady) {
            if (fade) {
                McGlState.enableBlend();
                McGlState.defaultBlendFunc();
            } else {
                McGlState.disableBlend();
            }
            McGlState.setShaderColor(1.0F, 1.0F, 1.0F, a);
            drawOffScreen(phoneToView, screenPower);
        }

        // Live PhoneLink display mapped onto the screen surface.
        if (screenPower > 0.01F && screenReady) {
            drawScreen(phoneToView, brightness * screenPower, u1, v1, a);
        }

        // Subtle glass reflections over the display.
        if (model.glare.length > 0) {
            McGlState.enableBlend();
            McGlState.defaultBlendFunc();
            McGlState.depthMask(false);
            McShaders.use(McShaders.Core.POSITION_COLOR);
            McGlState.setShaderColor(1.0F, 1.0F, 1.0F, a);
            drawColored(model.glare, phoneToView);
            McGlState.depthMask(true);
        }

        // Restrained materialise / power-down glow frame. No particles, no allocation.
        if (effect > 0.004F) {
            drawEffect(phoneToView, effect, a);
        }

        // Restore Visor / vanilla friendly defaults.
        McGlState.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        McGlState.defaultBlendFunc();
        McGlState.disableBlend();
        McGlState.enableCull();
        McGlState.depthMask(true);
        McGlState.enableDepthTest();
        McGlState.depthFunc(GL11.GL_LEQUAL);
    }

    /** Draws an independent cosmetic mesh (charms follow the phone, toppers follow the head). */
    void drawCosmetic(float[] vertices, int length, Matrix4f matrix) {
        drawCosmetic(vertices, length, matrix, 1.0F);
    }

    /** Draws a cosmetic mesh with the opacity of the phone (charms fade with the phone). */
    void drawCosmetic(float[] vertices, int length, Matrix4f matrix, float alpha) {
        if (vertices == null || length <= 0) {
            return;
        }
        float a = Math.max(0.0F, Math.min(1.0F, alpha));
        if (a <= 0.001F) {
            return;
        }
        McGlState.enableDepthTest();
        McGlState.depthFunc(GL11.GL_LEQUAL);
        McGlState.depthMask(true);
        McGlState.disableCull();
        if (a < 0.999F) {
            McGlState.enableBlend();
            McGlState.defaultBlendFunc();
        } else {
            McGlState.disableBlend();
        }
        McGlState.setShaderColor(1.0F, 1.0F, 1.0F, a);
        McShaders.use(McShaders.Core.POSITION_COLOR);
        drawColored(vertices, length, matrix);
        McGlState.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        McGlState.defaultBlendFunc();
        McGlState.disableBlend();
        McGlState.enableCull();
        McGlState.depthMask(true);
        McGlState.enableDepthTest();
    }

    /**
     * A restrained glow frame around the phone body. The frame sits in phone-local space, so it
     * stays aligned with the real model and never moves the camera. Uses 8 quads only.
     */
    private static void drawEffect(Matrix4f matrix, float effect, float alpha) {
        float e = Math.max(0.0F, Math.min(1.0F, effect));
        float swell = 0.006F + 0.010F * (1.0F - e);
        float hw = PhoneSpec.HALF_W + swell;
        float hh = PhoneSpec.HALF_H + swell;
        float z = PhoneSpec.FRONT_Z + 0.0012F;
        float thick = 0.0025F;
        float r = 0.55F;
        float g = 0.85F;
        float b = 1.0F;
        float a = 0.28F * e * alpha;
        if (a <= 0.004F) {
            return;
        }
        McGlState.enableBlend();
        McGlState.defaultBlendFunc();
        McGlState.depthMask(false);
        McShaders.use(McShaders.Core.POSITION_COLOR);
        McGlState.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        McVertexBuilder vb = McVertexBuilder.get();
        vb.begin(PrimitiveTopology.QUADS, POSITION_COLOR);
        // Top, bottom, left and right bars.
        quad(vb, matrix, -hw, hh - thick, z, hw, hh, z, r, g, b, a);
        quad(vb, matrix, -hw, -hh, z, hw, -hh + thick, z, r, g, b, a);
        quad(vb, matrix, -hw, -hh + thick, z, -hw + thick, hh - thick, z, r, g, b, a);
        quad(vb, matrix, hw - thick, -hh + thick, z, hw, hh - thick, z, r, g, b, a);
        vb.draw();
        McGlState.depthMask(true);
        McGlState.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void quad(McVertexBuilder vb, Matrix4f matrix,
                             float x1, float y1, float z1, float x2, float y2, float z2,
                             float r, float g, float b, float a) {
        vb.vertex(matrix, x1, y1, z1).color(r, g, b, a).endVertex();
        vb.vertex(matrix, x2, y1, z1).color(r, g, b, a).endVertex();
        vb.vertex(matrix, x2, y2, z2).color(r, g, b, a).endVertex();
        vb.vertex(matrix, x1, y2, z2).color(r, g, b, a).endVertex();
    }

    private static void drawColored(float[] vertices, Matrix4f matrix) {
        drawColored(vertices, vertices.length, matrix);
    }

    private static void drawColored(float[] vertices, int length, Matrix4f matrix) {
        if (length <= 0) {
            return;
        }
        int end = Math.min(length, vertices.length);
        McVertexBuilder b = McVertexBuilder.get();
        b.begin(PrimitiveTopology.QUADS, POSITION_COLOR);
        for (int i = 0; i + 6 < end; i += 7) {
            b.vertex(matrix, vertices[i], vertices[i + 1], vertices[i + 2])
                    .color(vertices[i + 3], vertices[i + 4], vertices[i + 5], vertices[i + 6])
                    .endVertex();
        }
        b.draw();
    }

    private static void drawOffScreen(Matrix4f matrix, float screenPower) {
        float lift = 0.35F + 0.65F * Math.max(0.0F, Math.min(1.0F, screenPower));
        float r = OFF_SCREEN_R * lift;
        float g = OFF_SCREEN_G * lift;
        float bl = OFF_SCREEN_B * lift;
        McVertexBuilder b = McVertexBuilder.get();
        b.begin(PrimitiveTopology.QUADS, POSITION_COLOR);
        float sw = PhoneSpec.SCREEN_HALF_W;
        float sh = PhoneSpec.SCREEN_HALF_H;
        float z = PhoneSpec.SCREEN_Z;
        b.vertex(matrix, -sw, -sh, z).color(r, g, bl, 1.0F).endVertex();
        b.vertex(matrix, sw, -sh, z).color(r, g, bl, 1.0F).endVertex();
        b.vertex(matrix, sw, sh, z).color(r, g, bl, 1.0F).endVertex();
        b.vertex(matrix, -sw, sh, z).color(r, g, bl, 1.0F).endVertex();
        b.draw();
    }

    private static void drawScreen(Matrix4f matrix, float brightness, float u1, float v1, float alpha) {
        McGlState.enableBlend();
        McGlState.defaultBlendFunc();
        McGlState.depthMask(true);
        McShaders.use(McShaders.Core.POSITION_TEX_COLOR);
        McGlState.setShaderColor(brightness, brightness, brightness, alpha);
        McGlState.setShaderTexture(0, PhoneScreenTexture.ID);
        float sw = PhoneSpec.SCREEN_HALF_W;
        float sh = PhoneSpec.SCREEN_HALF_H;
        float z = PhoneSpec.SCREEN_Z;
        float vBottom = 1.0F - v1;
        McVertexBuilder b = McVertexBuilder.get();
        b.begin(PrimitiveTopology.QUADS, POSITION_COLOR_TEX);
        // PhoneScreenTexture renders the UI into the top-left region of its target and is
        // sampled with v=1 at the top of the interface, matching PhoneLink's own drawQuad().
        b.vertex(matrix, -sw, -sh, z).color(1.0F, 1.0F, 1.0F, 1.0F).uv(0.0F, vBottom).endVertex();
        b.vertex(matrix, sw, -sh, z).color(1.0F, 1.0F, 1.0F, 1.0F).uv(u1, vBottom).endVertex();
        b.vertex(matrix, sw, sh, z).color(1.0F, 1.0F, 1.0F, 1.0F).uv(u1, 1.0F).endVertex();
        b.vertex(matrix, -sw, sh, z).color(1.0F, 1.0F, 1.0F, 1.0F).uv(0.0F, 1.0F).endVertex();
        b.draw();
        McGlState.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
