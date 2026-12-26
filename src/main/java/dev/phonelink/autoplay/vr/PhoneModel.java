package dev.phonelink.autoplay.vr;

/**
 * Procedural 3D smartphone mesh. Geometry is baked once per appearance/case combination into
 * compact vertex arrays (x, y, z, r, g, b, a) for immediate-mode drawing with McVertexBuilder.
 *
 * <p>Local space: +X right, +Y up, +Z out of the screen. All dimensions are in meters.</p>
 */
public final class PhoneModel {
    private static final int CORNER_SEGMENTS = 6;
    private static final int CIRCLE_SEGMENTS = 16;

    private static volatile Baked cached;

    private PhoneModel() {
    }

    public static Baked get(PhoneVrConfig.PhoneAppearance appearance, PhoneVrConfig.CaseStyle caseStyle) {
        Baked b = cached;
        if (b != null && b.appearance == appearance && b.caseStyle == caseStyle) {
            return b;
        }
        b = bake(appearance, caseStyle);
        cached = b;
        return b;
    }

    public static final class Baked {
        public final PhoneVrConfig.PhoneAppearance appearance;
        public final PhoneVrConfig.CaseStyle caseStyle;
        /** Opaque body geometry: 7 floats per vertex. */
        public final float[] opaque;
        /** Translucent case shell geometry: 7 floats per vertex. */
        public final float[] translucent;
        /** Front glass reflection geometry: 7 floats per vertex, drawn after the display. */
        public final float[] glare;

        Baked(PhoneVrConfig.PhoneAppearance appearance, PhoneVrConfig.CaseStyle caseStyle,
              float[] opaque, float[] translucent, float[] glare) {
            this.appearance = appearance;
            this.caseStyle = caseStyle;
            this.opaque = opaque;
            this.translucent = translucent;
            this.glare = glare;
        }
    }

    // ---------------------------------------------------------------- colours

    private static final class Palette {
        final float[] frame;
        final float[] frameLight;
        final float[] frameDark;
        final float[] backTop;
        final float[] backBottom;
        final float[] backEdge;
        final float[] bezel = rgb(10, 11, 13);
        final float[] camera = rgb(48, 49, 52);
        final float[] cameraDark = rgb(32, 33, 36);
        final float[] lensRing = rgb(126, 128, 132);
        final float[] lensInner = rgb(20, 21, 24);
        final float[] lensGlass = rgb(24, 44, 78);
        final float[] lensHighlight = rgb(116, 158, 214);
        final float[] flash = rgb(246, 240, 214);
        final float[] flashCore = rgb(255, 253, 244);
        final float[] emblem;
        final float[] bottomPort = rgb(26, 26, 28);

        Palette(int frameR, int frameG, int frameB, int backR, int backG, int backB) {
            this.frame = rgb(frameR, frameG, frameB);
            this.frameLight = rgb(Math.min(255, frameR + 58), Math.min(255, frameG + 58), Math.min(255, frameB + 58));
            this.frameDark = rgb(Math.max(0, frameR - 52), Math.max(0, frameG - 52), Math.max(0, frameB - 52));
            this.backTop = rgb(Math.min(255, backR + 20), Math.min(255, backG + 20), Math.min(255, backB + 20));
            this.backBottom = rgb(Math.max(0, backR - 8), Math.max(0, backG - 8), Math.max(0, backB - 8));
            this.backEdge = rgb(Math.max(0, frameR - 26), Math.max(0, frameG - 26), Math.max(0, frameB - 26));
            this.emblem = rgb(Math.min(255, backR + 46), Math.min(255, backG + 46), Math.min(255, backB + 46));
        }
    }

    private static Palette palette(PhoneVrConfig.PhoneAppearance a) {
        return switch (a) {
            case TITANIUM_GREY -> new Palette(112, 113, 116, 88, 90, 94);
            case GRAPHITE -> new Palette(66, 67, 71, 34, 35, 39);
            case SILVER -> new Palette(190, 192, 196, 172, 174, 178);
            case MIDNIGHT_BLUE -> new Palette(42, 52, 78, 27, 35, 60);
            case ROSE_GOLD -> new Palette(182, 140, 126, 166, 128, 116);
        };
    }

    private static float[] rgb(int r, int g, int b) {
        return new float[]{r / 255.0F, g / 255.0F, b / 255.0F, 1.0F};
    }

    private static float[] shade(float[] c, float f) {
        return new float[]{
                Math.min(1.0F, c[0] * f),
                Math.min(1.0F, c[1] * f),
                Math.min(1.0F, c[2] * f),
                c[3]
        };
    }

    private static float[] alpha(float[] c, float a) {
        return new float[]{c[0], c[1], c[2], a};
    }

    // ---------------------------------------------------------------- bake

    static Baked bake(PhoneVrConfig.PhoneAppearance appearance, PhoneVrConfig.CaseStyle caseStyle) {
        Palette p = palette(appearance);
        MeshBuilder opaque = new MeshBuilder(2048);
        MeshBuilder trans = new MeshBuilder(512);
        MeshBuilder glare = new MeshBuilder(128);

        float bandHalfT = 0.0040F;

        // Metal frame band running around the whole phone.
        roundedSlab(opaque, 0, 0, PhoneSpec.HALF_W, PhoneSpec.HALF_H, PhoneSpec.CORNER_RADIUS,
                -bandHalfT, bandHalfT, CORNER_SEGMENTS, p.bezel, p.backEdge, p.frameLight, p.frameDark, 0.0F);

        float glassHalfW = PhoneSpec.HALF_W - 0.0007F;
        float glassHalfH = PhoneSpec.HALF_H - 0.0007F;
        float glassRadius = PhoneSpec.CORNER_RADIUS - 0.0007F;

        // Front glass + black bezel.
        roundedSlab(opaque, 0, 0, glassHalfW, glassHalfH, glassRadius,
                0.0010F, PhoneSpec.FRONT_Z + 0.00005F, CORNER_SEGMENTS,
                p.bezel, p.backEdge, shade(p.bezel, 0.7F), shade(p.bezel, 0.5F), 0.0F);

        // Rear matte glass panel.
        roundedSlab(opaque, 0, 0, glassHalfW, glassHalfH, glassRadius,
                PhoneSpec.BACK_Z - 0.00005F, -0.0010F, CORNER_SEGMENTS,
                p.backEdge, p.backBottom, p.backEdge, p.backEdge, 0.0F);

        // Emblem: a subtle generic ring mark on the rear glass.
        disc(opaque, 0.0F, -0.004F, 0.0066F, PhoneSpec.BACK_Z - 0.00010F, true, p.emblem);
        disc(opaque, 0.0F, -0.004F, 0.0050F, PhoneSpec.BACK_Z - 0.00014F, true, p.backBottom);
        // Small leaf-like accent above the ring.
        quad(opaque,
                -0.0018F, 0.0066F, PhoneSpec.BACK_Z - 0.00015F,
                0.0012F, 0.0062F, PhoneSpec.BACK_Z - 0.00015F,
                0.0024F, 0.0098F, PhoneSpec.BACK_Z - 0.00015F,
                -0.0004F, 0.0092F, PhoneSpec.BACK_Z - 0.00015F, p.emblem);

        // Camera plateau (upper-left when looking at the back, i.e. +X in screen space).
        float camX = 0.0150F;
        float camY = 0.0510F;
        float camHalf = 0.0168F;
        roundedSlab(opaque, camX, camY, camHalf, camHalf, 0.0064F,
                -0.00650F, -0.00405F, 5, p.cameraDark, p.camera, p.frameLight, p.frameDark, 0.0F);
        roundedSlab(opaque, camX, camY, camHalf - 0.0010F, camHalf - 0.0010F, 0.0058F,
                -0.00666F, -0.00640F, 5, p.cameraDark, p.cameraDark, p.frame, p.frameDark, 0.0F);

        // Three lenses: two stacked on the left of the back view, one on the right.
        lens(opaque, camX + 0.0070F, camY + 0.0070F, 0.0059F, p);
        lens(opaque, camX + 0.0070F, camY - 0.0070F, 0.0059F, p);
        lens(opaque, camX - 0.0066F, camY - 0.0006F, 0.0059F, p);

        // Flash and depth sensor.
        cylinder(opaque, camX - 0.0078F, camY + 0.0100F, 0.0023F, -0.00678F, -0.00660F,
                CIRCLE_SEGMENTS, shade(p.camera, 0.8F), p.cameraDark, p.cameraDark);
        disc(opaque, camX - 0.0078F, camY + 0.0100F, 0.0020F, -0.00681F, true, p.flash);
        disc(opaque, camX - 0.0078F, camY + 0.0100F, 0.0011F, -0.00684F, true, p.flashCore);
        cylinder(opaque, camX - 0.0078F, camY - 0.0108F, 0.0019F, -0.00674F, -0.00660F,
                CIRCLE_SEGMENTS, shade(p.camera, 0.8F), p.cameraDark, p.cameraDark);
        disc(opaque, camX - 0.0078F, camY - 0.0108F, 0.0013F, -0.00677F, true, shade(p.lensGlass, 0.6F));

        // Side hardware.
        float bx = PhoneSpec.HALF_W - 0.0002F;
        // Power button (right edge).
        box(opaque, bx, PhoneSpec.HALF_W + 0.0014F, 0.0170F, 0.0390F, -0.0015F, 0.0015F,
                p.frame, p.frameLight, p.frameDark);
        // Action button (left edge, above the volume keys).
        box(opaque, -PhoneSpec.HALF_W - 0.0012F, -PhoneSpec.HALF_W + 0.0002F, 0.0500F, 0.0565F, -0.0013F, 0.0013F,
                p.frame, p.frameLight, p.frameDark);
        // Volume up / down (left edge).
        box(opaque, -PhoneSpec.HALF_W - 0.0014F, -PhoneSpec.HALF_W + 0.0002F, 0.0300F, 0.0460F, -0.0016F, 0.0016F,
                p.frame, p.frameLight, p.frameDark);
        box(opaque, -PhoneSpec.HALF_W - 0.0014F, -PhoneSpec.HALF_W + 0.0002F, 0.0120F, 0.0280F, -0.0016F, 0.0016F,
                p.frame, p.frameLight, p.frameDark);

        // Bottom edge: USB-C port, speaker grilles and screws.
        float bottomY = -PhoneSpec.HALF_H - 0.0003F;
        float bottomY2 = -PhoneSpec.HALF_H + 0.0003F;
        box(opaque, -0.0046F, 0.0046F, bottomY, bottomY2, -0.0015F, 0.0015F,
                shade(p.bottomPort, 0.8F), p.frameLight, p.frameDark);
        box(opaque, -0.0034F, 0.0034F, bottomY - 0.00015F, bottomY2, -0.0009F, 0.0009F,
                p.bottomPort, p.bottomPort, p.bottomPort);
        for (int i = 0; i < 5; i++) {
            float x = 0.0096F + i * 0.0022F;
            box(opaque, x, x + 0.0012F, bottomY, bottomY2, -0.0008F, 0.0009F,
                    p.bottomPort, p.frameDark, p.frameDark);
            box(opaque, -x - 0.0012F, -x, bottomY, bottomY2, -0.0008F, 0.0009F,
                    p.bottomPort, p.frameDark, p.frameDark);
        }

        // Front glass reflections (drawn after the display in the renderer).
        float sw = PhoneSpec.SCREEN_HALF_W;
        float sh = PhoneSpec.SCREEN_HALF_H;
        float gz = PhoneSpec.SCREEN_Z + 0.00018F;
        quad(glare,
                -0.80F * sw, 0.95F * sh, gz,
                -0.45F * sw, 0.95F * sh, gz,
                0.35F * sw, -0.95F * sh, gz,
                0.00F * sw, -0.95F * sh, gz,
                1.0F, 1.0F, 1.0F, 0.038F);
        quad(glare,
                0.60F * sw, 0.95F * sh, gz,
                0.78F * sw, 0.95F * sh, gz,
                0.42F * sw, 0.42F * sh, gz,
                0.28F * sw, 0.42F * sh, gz,
                1.0F, 1.0F, 1.0F, 0.022F);

        if (caseStyle != PhoneVrConfig.CaseStyle.NONE) {
            addCase(caseStyle, p, opaque, trans);
        }

        return new Baked(appearance, caseStyle, opaque.toArray(), trans.toArray(), glare.toArray());
    }

    private static void lens(MeshBuilder out, float x, float y, float radius, Palette p) {
        // Outer metal ring barrel.
        cylinder(out, x, y, radius, -0.00742F, -0.00662F, CIRCLE_SEGMENTS,
                p.lensRing, p.cameraDark, p.cameraDark);
        disc(out, x, y, radius, -0.00746F, true, p.lensRing);
        disc(out, x, y, radius * 0.82F, -0.00750F, true, p.lensInner);
        disc(out, x, y, radius * 0.68F, -0.00754F, true, p.lensGlass);
        disc(out, x, y, radius * 0.50F, -0.00758F, true, shade(p.lensGlass, 1.35F));
        // Glass glint.
        disc(out, x + radius * 0.22F, y + radius * 0.24F, radius * 0.17F, -0.00762F, true, p.lensHighlight);
        disc(out, x - radius * 0.20F, y - radius * 0.22F, radius * 0.09F, -0.00762F, true,
                shade(p.lensHighlight, 0.75F));
    }

    private static void addCase(PhoneVrConfig.CaseStyle style, Palette p, MeshBuilder opaque, MeshBuilder trans) {
        boolean clear = style == PhoneVrConfig.CaseStyle.CLEAR;
        MeshBuilder out = clear ? trans : opaque;
        float[] caseColor;
        float[] caseLip;
        float[] caseInside;
        switch (style) {
            case CLEAR -> {
                caseColor = new float[]{0.82F, 0.88F, 0.94F, 0.30F};
                caseLip = new float[]{0.90F, 0.94F, 0.98F, 0.38F};
                caseInside = new float[]{0.55F, 0.60F, 0.66F, 0.42F};
            }
            case BLACK -> {
                caseColor = rgb(24, 25, 28);
                caseLip = rgb(52, 53, 58);
                caseInside = rgb(14, 14, 16);
            }
            case NAVY -> {
                caseColor = rgb(26, 38, 66);
                caseLip = rgb(46, 62, 98);
                caseInside = rgb(15, 22, 40);
            }
            default -> {
                caseColor = rgb(92, 58, 36);
                caseLip = rgb(124, 82, 54);
                caseInside = rgb(52, 32, 20);
            }
        }
        float extra = 0.0021F;
        float zBack = -0.0058F;
        float zFront = PhoneSpec.FRONT_Z + 0.00085F;
        roundedCaseFrame(out, 0, 0,
                PhoneSpec.HALF_W + extra, PhoneSpec.HALF_H + extra, PhoneSpec.CORNER_RADIUS + extra,
                PhoneSpec.HALF_W - 0.0005F, PhoneSpec.HALF_H - 0.0005F, PhoneSpec.CORNER_RADIUS - 0.0005F,
                zBack, zFront, CORNER_SEGMENTS,
                shade(caseColor, 0.90F), shade(caseColor, 1.02F), caseLip, caseInside, 0.0012F);

        // Case button covers so the hardware stays visible with a case on.
        float bx = PhoneSpec.HALF_W + extra;
        box(out, bx - 0.0006F, bx + 0.0009F, 0.0160F, 0.0400F, -0.0017F, 0.0017F,
                caseColor, caseLip, shade(caseColor, 0.7F));
        box(out, -bx - 0.0009F, -bx + 0.0006F, 0.0288F, 0.0472F, -0.0018F, 0.0018F,
                caseColor, caseLip, shade(caseColor, 0.7F));
        box(out, -bx - 0.0009F, -bx + 0.0006F, 0.0108F, 0.0272F, -0.0018F, 0.0018F,
                caseColor, caseLip, shade(caseColor, 0.7F));
        box(out, -bx - 0.0007F, -bx + 0.0006F, 0.0488F, 0.0577F, -0.0015F, 0.0015F,
                caseColor, caseLip, shade(caseColor, 0.7F));
    }

    // ---------------------------------------------------------------- primitives

    /** Rounded-rectangle perimeter in CCW order; returns x,y pairs. */
    static float[] roundedRect(float halfW, float halfH, float radius, int segs) {
        float r = Math.max(0.0F, Math.min(radius, Math.min(halfW, halfH)));
        float[] out = new float[4 * (segs + 1) * 2];
        int idx = 0;
        float[][] centers = {
                {halfW - r, -halfH + r, -90.0F},
                {halfW - r, halfH - r, 0.0F},
                {-halfW + r, halfH - r, 90.0F},
                {-halfW + r, -halfH + r, 180.0F}
        };
        for (float[] c : centers) {
            for (int i = 0; i <= segs; i++) {
                double a = Math.toRadians(c[2] + 90.0F * i / segs);
                out[idx++] = c[0] + (float) Math.cos(a) * r;
                out[idx++] = c[1] + (float) Math.sin(a) * r;
            }
        }
        return out;
    }

    private static float outwardShade(float nx, float ny) {
        // Baked soft studio light: brighter from the upper-right/front.
        float f = 0.72F + 0.22F * nx + 0.20F * ny;
        return Math.max(0.45F, Math.min(1.15F, f));
    }

    static void roundedSlab(MeshBuilder out, float cx, float cy,
                            float halfW, float halfH, float radius,
                            float zBack, float zFront, int segs,
                            float[] frontColor, float[] backColor,
                            float[] sideLight, float[] sideDark, float unused) {
        float[] per = roundedRect(halfW, halfH, radius, segs);
        int n = per.length / 2;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            float x0 = cx + per[i * 2];
            float y0 = cy + per[i * 2 + 1];
            float x1 = cx + per[j * 2];
            float y1 = cy + per[j * 2 + 1];
            // Front face (+Z).
            tri(out, cx, cy, zFront, x0, y0, zFront, x1, y1, zFront, frontColor);
            // Back face (-Z).
            tri(out, cx, cy, zBack, x1, y1, zBack, x0, y0, zBack, backColor);
            // Side rim.
            float dx = x1 - x0;
            float dy = y1 - y0;
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            float nx = len > 1e-6F ? dy / len : 0.0F;
            float ny = len > 1e-6F ? -dx / len : 0.0F;
            float shade = outwardShade(nx, ny);
            float[] sideColor = blendColor(sideDark, sideLight, Math.max(0.0F, Math.min(1.0F, (shade - 0.45F) / 0.70F)));
            // Darken toward the back for a machined-edge gradient.
            float[] back = shade(sideColor, 0.82F);
            quadGradient(out,
                    x0, y0, zBack, back,
                    x1, y1, zBack, back,
                    x1, y1, zFront, sideColor,
                    x0, y0, zFront, sideColor);
        }
    }

    private static float[] blendColor(float[] a, float[] b, float t) {
        return new float[]{
                a[0] + (b[0] - a[0]) * t,
                a[1] + (b[1] - a[1]) * t,
                a[2] + (b[2] - a[2]) * t,
                a[3] + (b[3] - a[3]) * t
        };
    }

    static void roundedCaseFrame(MeshBuilder out, float cx, float cy,
                                 float outerW, float outerH, float outerR,
                                 float innerW, float innerH, float innerR,
                                 float zBack, float zFront, int segs,
                                 float[] backColor, float[] sideColor, float[] lipColor,
                                 float[] insideColor, float depth) {
        float[] outer = roundedRect(outerW, outerH, outerR, segs);
        float[] inner = roundedRect(innerW, innerH, innerR, segs);
        int n = outer.length / 2;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            float ox0 = cx + outer[i * 2];
            float oy0 = cy + outer[i * 2 + 1];
            float ox1 = cx + outer[j * 2];
            float oy1 = cy + outer[j * 2 + 1];
            float ix0 = cx + inner[i * 2];
            float iy0 = cy + inner[i * 2 + 1];
            float ix1 = cx + inner[j * 2];
            float iy1 = cy + inner[j * 2 + 1];

            // Full back plate.
            tri(out, cx, cy, zBack, ox1, oy1, zBack, ox0, oy0, zBack, backColor);
            // Outer rim.
            float dx = ox1 - ox0;
            float dy = oy1 - oy0;
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            float nx = len > 1e-6F ? dy / len : 0.0F;
            float ny = len > 1e-6F ? -dx / len : 0.0F;
            float[] rim = shade(sideColor, outwardShade(nx, ny));
            quadGradient(out,
                    ox0, oy0, zBack, shade(rim, 0.85F),
                    ox1, oy1, zBack, shade(rim, 0.85F),
                    ox1, oy1, zFront, rim,
                    ox0, oy0, zFront, rim);
            // Front lip ring.
            quad(out,
                    ox0, oy0, zFront, lipColor,
                    ox1, oy1, zFront, lipColor,
                    ix1, iy1, zFront, lipColor,
                    ix0, iy0, zFront, lipColor);
            // Inner wall of the camera/display opening.
            quad(out,
                    ix0, iy0, zFront, insideColor,
                    ix1, iy1, zFront, insideColor,
                    ix1, iy1, zFront - depth, insideColor,
                    ix0, iy0, zFront - depth, insideColor);
        }
    }

    static void box(MeshBuilder out, float x0, float x1, float y0, float y1, float z0, float z1,
                    float[] base, float[] top, float[] bottom) {
        // +Z and -Z
        quad(out, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, top);
        quad(out, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, bottom);
        // +X and -X
        quad(out, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, top);
        quad(out, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, bottom);
        // +Y and -Y
        quad(out, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, top);
        quad(out, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, bottom);
    }

    static void cylinder(MeshBuilder out, float cx, float cy, float radius, float zBack, float zFront,
                         int segs, float[] side, float[] capBack, float[] capFront) {
        for (int i = 0; i < segs; i++) {
            double a0 = 2.0 * Math.PI * i / segs;
            double a1 = 2.0 * Math.PI * (i + 1) / segs;
            float x0 = cx + (float) Math.cos(a0) * radius;
            float y0 = cy + (float) Math.sin(a0) * radius;
            float x1 = cx + (float) Math.cos(a1) * radius;
            float y1 = cy + (float) Math.sin(a1) * radius;
            float shade = outwardShade((float) Math.cos((a0 + a1) * 0.5), (float) Math.sin((a0 + a1) * 0.5));
            float[] c = shade(side, shade);
            quad(out, x0, y0, zBack, x1, y1, zBack, x1, y1, zFront, x0, y0, zFront, c);
            tri(out, cx, cy, zFront, x0, y0, zFront, x1, y1, zFront, capFront);
            tri(out, cx, cy, zBack, x1, y1, zBack, x0, y0, zBack, capBack);
        }
    }

    static void disc(MeshBuilder out, float cx, float cy, float radius, float z,
                     boolean facingBack, float[] color) {
        int segs = CIRCLE_SEGMENTS;
        for (int i = 0; i < segs; i++) {
            double a0 = 2.0 * Math.PI * i / segs;
            double a1 = 2.0 * Math.PI * (i + 1) / segs;
            if (facingBack) {
                a0 = -a0;
                a1 = -a1;
            }
            float x0 = cx + (float) Math.cos(a0) * radius;
            float y0 = cy + (float) Math.sin(a0) * radius;
            float x1 = cx + (float) Math.cos(a1) * radius;
            float y1 = cy + (float) Math.sin(a1) * radius;
            tri(out, cx, cy, z, x0, y0, z, x1, y1, z, color);
        }
    }

    private static void tri(MeshBuilder out, float ax, float ay, float az,
                            float bx, float by, float bz,
                            float cx, float cy, float cz, float[] c) {
        out.quad(ax, ay, az, bx, by, bz, cx, cy, cz, cx, cy, cz, c[0], c[1], c[2], c[3]);
    }

    private static void quad(MeshBuilder out,
                             float ax, float ay, float az,
                             float bx, float by, float bz,
                             float cx, float cy, float cz,
                             float dx, float dy, float dz, float[] c) {
        out.quad(ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz, c[0], c[1], c[2], c[3]);
    }

    private static void quad(MeshBuilder out,
                             float ax, float ay, float az,
                             float bx, float by, float bz,
                             float cx, float cy, float cz,
                             float dx, float dy, float dz,
                             float r, float g, float b, float a) {
        out.quad(ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz, r, g, b, a);
    }

    private static void quad(MeshBuilder out,
                             float ax, float ay, float az, float[] ca,
                             float bx, float by, float bz, float[] cb,
                             float cx, float cy, float cz, float[] cc,
                             float dx, float dy, float dz, float[] cd) {
        quadGradient(out, ax, ay, az, ca, bx, by, bz, cb, cx, cy, cz, cc, dx, dy, dz, cd);
    }

    private static void quadGradient(MeshBuilder out,
                                     float ax, float ay, float az, float[] ca,
                                     float bx, float by, float bz, float[] cb,
                                     float cx, float cy, float cz, float[] cc,
                                     float dx, float dy, float dz, float[] cd) {
        out.quadGradient(ax, ay, az, ca, bx, by, bz, cb, cx, cy, cz, cc, dx, dy, dz, cd);
    }

    /** Growable float buffer; degenerate quads are stored as triangles (last vertex repeated). */
    static final class MeshBuilder {
        private float[] data;
        private int size;

        MeshBuilder(int initialFloats) {
            this.data = new float[Math.max(64, initialFloats)];
        }

        private void ensure(int add) {
            if (size + add > data.length) {
                int cap = Math.max(data.length * 2, size + add);
                float[] next = new float[cap];
                System.arraycopy(data, 0, next, 0, size);
                data = next;
            }
        }

        void quad(float ax, float ay, float az, float bx, float by, float bz,
                  float cx, float cy, float cz, float dx, float dy, float dz,
                  float r, float g, float b, float a) {
            ensure(28);
            put(ax, ay, az, r, g, b, a);
            put(bx, by, bz, r, g, b, a);
            put(cx, cy, cz, r, g, b, a);
            put(dx, dy, dz, r, g, b, a);
        }

        void quadGradient(float ax, float ay, float az, float[] ca,
                          float bx, float by, float bz, float[] cb,
                          float cx, float cy, float cz, float[] cc,
                          float dx, float dy, float dz, float[] cd) {
            ensure(28);
            put(ax, ay, az, ca[0], ca[1], ca[2], ca[3]);
            put(bx, by, bz, cb[0], cb[1], cb[2], cb[3]);
            put(cx, cy, cz, cc[0], cc[1], cc[2], cc[3]);
            put(dx, dy, dz, cd[0], cd[1], cd[2], cd[3]);
        }

        private void put(float x, float y, float z, float r, float g, float b, float a) {
            data[size++] = x;
            data[size++] = y;
            data[size++] = z;
            data[size++] = r;
            data[size++] = g;
            data[size++] = b;
            data[size++] = a;
        }

        float[] toArray() {
            float[] out = new float[size];
            System.arraycopy(data, 0, out, 0, size);
            return out;
        }
    }
}
