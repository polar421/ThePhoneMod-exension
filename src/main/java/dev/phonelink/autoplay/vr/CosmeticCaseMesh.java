package dev.phonelink.autoplay.vr;

import java.util.Arrays;

/**
 * Procedural VR phone case shell. The geometry wraps the physical phone (screen, camera, ports and
 * hardware stay visible) and every case colour is sampled from PhoneLink's own
 * {@code Cosmetics.caseColor()} through {@link Painter}, so all existing cases, custom colours,
 * gradients and animated patterns match the desktop implementation.
 *
 * <p>Local space is phone-local: +X right, +Y up, +Z out of the screen; units are meters.
 * Geometry is built once; {@link #paint(Painter)} only rewrites vertex colours, so animated
 * cases never rebuild the mesh.</p>
 */
public final class CosmeticCaseMesh {
    /** Case shell thickness around the phone sides and back. */
    public static final float EXTRA = 0.0016F;
    /** How far the case back sits behind the phone's back glass. */
    public static final float BACK_DROP = 0.0016F;
    /** How far the front lip rises above the phone's front glass. */
    public static final float FRONT_LIFT = 0.0010F;

    // Same camera plateau placement as PhoneModel.java.
    public static final float CAMERA_X = 0.0150F;
    public static final float CAMERA_Y = 0.0510F;
    public static final float CAMERA_HALF = 0.0168F;
    public static final float CAMERA_MARGIN = 0.0018F;
    /** Camera cut-out hole in the case back plate. */
    public static final float CUT_X0 = CAMERA_X - CAMERA_HALF - CAMERA_MARGIN;
    public static final float CUT_X1 = CAMERA_X + CAMERA_HALF + CAMERA_MARGIN;
    public static final float CUT_Y0 = CAMERA_Y - CAMERA_HALF - CAMERA_MARGIN;
    public static final float CUT_Y1 = CAMERA_Y + CAMERA_HALF + CAMERA_MARGIN;

    /** USB-C / speaker opening in the bottom rim. */
    private static final float PORT_HALF_WIDTH = 0.0056F;

    // Desktop Cosmetics.quads() design space: phone half extents 0.1875 x 0.375, pattern u 0..6, v 0..12.
    private static final float DESK_HALF_W = 0.1875F;
    private static final float DESK_HALF_H = 0.375F;
    private static final float DESK_U_MAX = 6.0F;
    private static final float DESK_V_MAX = 12.0F;

    private static final int COLS = 12;
    private static final int ROWS = 24;
    private static final int MAX_REFINE_DEPTH = 4;
    private static final int RING_SEGMENTS = 10;

    private static final int KIND_PATTERN = 0;
    private static final int KIND_BASE = 1;
    private static final int KIND_ACCENT = 2;

    /** Colour source implemented by PhoneCosmetics from PhoneLink's Cosmetics class. */
    public interface Painter {
        /** Pattern colour for texture coordinate (u 0..6, v 0..12) multiplied by shade (1 = full). */
        int pattern(float u, float v, float shade);

        /** Shaded main colour, e.g. the front lip or hardware button cover. */
        int shadeBase(float shade);

        /** Shaded accent colour. */
        int shadeAccent(float shade);
    }

    private float[] vertices; // quads * 4 vertices * 7 floats (x, y, z, r, g, b, a)
    private float[] uvs;      // quad * 2 (u, v)
    private float[] params;   // quad: shade factor
    private byte[] kinds;     // quad: KIND_*
    private int quads;
    private int length;

    private CosmeticCaseMesh() {
        vertices = new float[512 * 28];
        uvs = new float[512 * 2];
        params = new float[512];
        kinds = new byte[512];
    }

    public static CosmeticCaseMesh create() {
        CosmeticCaseMesh mesh = new CosmeticCaseMesh();
        mesh.build();
        return mesh;
    }

    /** Vertex data (x, y, z, r, g, b, a per vertex, 4 vertices per quad). */
    public float[] vertices() {
        return vertices;
    }

    /** Number of valid floats in {@link #vertices()}. */
    public int length() {
        return length;
    }

    public int quadCount() {
        return quads;
    }

    // ---------------------------------------------------------------- geometry

    private void build() {
        float outerW = PhoneSpec.HALF_W + EXTRA;
        float outerH = PhoneSpec.HALF_H + EXTRA;
        float outerR = PhoneSpec.CORNER_RADIUS + EXTRA;
        float zBack = PhoneSpec.BACK_Z - BACK_DROP;
        float zFront = PhoneSpec.FRONT_Z + FRONT_LIFT;

        // Back plate: rounded rectangle minus the camera cut-out, adaptive grid for round corners.
        float cellW = (2.0F * outerW) / COLS;
        float cellH = (2.0F * outerH) / ROWS;
        for (int row = 0; row < ROWS; row++) {
            float y0 = -outerH + row * cellH;
            for (int col = 0; col < COLS; col++) {
                float x0 = -outerW + col * cellW;
                addBackCell(x0, y0, x0 + cellW, y0 + cellH, outerW, outerH, outerR, zBack, 0);
            }
        }

        // Camera cut-out inner walls (case thickness around the camera window).
        float wallZ = PhoneSpec.BACK_Z;
        addQuad(
                CUT_X0, CUT_Y0, zBack, CUT_X1, CUT_Y0, zBack, CUT_X1, CUT_Y0, wallZ, CUT_X0, CUT_Y0, wallZ,
                KIND_BASE, 0.0F, 0.0F, 0.55F, 0.0F, 0.0F, -1.0F);
        addQuad(
                CUT_X1, CUT_Y1, zBack, CUT_X0, CUT_Y1, zBack, CUT_X0, CUT_Y1, wallZ, CUT_X1, CUT_Y1, wallZ,
                KIND_BASE, 0.0F, 0.0F, 0.55F, 0.0F, 0.0F, -1.0F);
        addQuad(
                CUT_X0, CUT_Y1, zBack, CUT_X0, CUT_Y0, zBack, CUT_X0, CUT_Y0, wallZ, CUT_X0, CUT_Y1, wallZ,
                KIND_BASE, 0.0F, 0.0F, 0.55F, -1.0F, 0.0F, 0.0F);
        addQuad(
                CUT_X1, CUT_Y0, zBack, CUT_X1, CUT_Y1, zBack, CUT_X1, CUT_Y1, wallZ, CUT_X1, CUT_Y0, wallZ,
                KIND_BASE, 0.0F, 0.0F, 0.55F, 1.0F, 0.0F, 0.0F);

        // Side rim band (wraps the phone edges; desktop samples sides at u = -0.2 / 6.2, v = -0.2 / 12.2).
        float[] outerPath = roundedRect(outerW, outerH, outerR, RING_SEGMENTS);
        int points = outerPath.length / 2;
        for (int i = 0; i < points; i++) {
            int j = (i + 1) % points;
            float x0 = outerPath[i * 2];
            float y0 = outerPath[i * 2 + 1];
            float x1 = outerPath[j * 2];
            float y1 = outerPath[j * 2 + 1];
            float dx = x1 - x0;
            float dy = y1 - y0;
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len < 1.0e-7F) {
                continue;
            }
            float nx = dy / len;
            float ny = -dx / len;
            float mx = (x0 + x1) * 0.5F;
            float my = (y0 + y1) * 0.5F;
            // Keep the USB-C port and speaker openings visible.
            if (my < 0.0F && Math.abs(my + outerH) < 0.002F && Math.abs(mx) < PORT_HALF_WIDTH) {
                continue;
            }
            float u;
            float v;
            if (Math.abs(nx) >= Math.abs(ny)) {
                u = nx > 0.0F ? DESK_U_MAX + 0.2F : -0.2F;
                v = mapV(my);
            } else {
                u = mapU(mx);
                v = ny > 0.0F ? -0.2F : DESK_V_MAX + 0.2F;
            }
            addQuad(
                    x0, y0, zBack, x1, y1, zBack, x1, y1, zFront, x0, y0, zFront,
                    KIND_PATTERN, u, v, 0.86F, nx, ny, 0.0F);
        }

        // Front lip ring: keeps the screen open and covers the bezel like a real case.
        float innerW = PhoneSpec.SCREEN_HALF_W + 0.0003F;
        float innerH = PhoneSpec.SCREEN_HALF_H + 0.0003F;
        float innerR = Math.max(0.004F, PhoneSpec.CORNER_RADIUS - 0.0014F);
        float[] innerPath = roundedRect(innerW, innerH, innerR, RING_SEGMENTS);
        for (int i = 0; i < points; i++) {
            int j = (i + 1) % points;
            float ox0 = outerPath[i * 2];
            float oy0 = outerPath[i * 2 + 1];
            float ox1 = outerPath[j * 2];
            float oy1 = outerPath[j * 2 + 1];
            float ix0 = innerPath[i * 2];
            float iy0 = innerPath[i * 2 + 1];
            float ix1 = innerPath[j * 2];
            float iy1 = innerPath[j * 2 + 1];
            // Flat front face of the lip.
            addQuad(
                    ox0, oy0, zFront, ox1, oy1, zFront, ix1, iy1, zFront, ix0, iy0, zFront,
                    KIND_BASE, 0.0F, 0.0F, 0.70F, 0.0F, 0.0F, 1.0F);
            // Inner wall from the lip down to the glass.
            addQuad(
                    ix0, iy0, zFront, ix1, iy1, zFront, ix1, iy1, PhoneSpec.FRONT_Z, ix0, iy0, PhoneSpec.FRONT_Z,
                    KIND_BASE, 0.0F, 0.0F, 0.52F, 0.0F, 0.0F, -1.0F);
        }

        // Hardware button covers so power / volume / action buttons stay visible and usable.
        float xSide = outerW;
        addBox(xSide - 0.0002F, xSide + 0.0009F, 0.0160F, 0.0400F, -0.0018F, 0.0018F, 0.85F,
                1.0F, 0.0F, 0.0F);
        addBox(-xSide - 0.0009F, -xSide + 0.0002F, 0.0496F, 0.0569F, -0.0016F, 0.0016F, 0.85F,
                -1.0F, 0.0F, 0.0F);
        addBox(-xSide - 0.0009F, -xSide + 0.0002F, 0.0296F, 0.0464F, -0.0018F, 0.0018F, 0.85F,
                -1.0F, 0.0F, 0.0F);
        addBox(-xSide - 0.0009F, -xSide + 0.0002F, 0.0116F, 0.0284F, -0.0018F, 0.0018F, 0.85F,
                -1.0F, 0.0F, 0.0F);

        trim();
    }

    private void addBackCell(float x0, float y0, float x1, float y1,
                             float outerW, float outerH, float outerR,
                             float zBack, int depth) {
        // Split the cell around the camera cut-out so the hole edge is exact.
        if (x1 > CUT_X0 && x0 < CUT_X1 && y1 > CUT_Y0 && y0 < CUT_Y1) {
            addCellPart(x0, y0, Math.min(x1, CUT_X0), y1, outerW, outerH, outerR, zBack, depth);
            addCellPart(Math.max(x0, CUT_X1), y0, x1, y1, outerW, outerH, outerR, zBack, depth);
            float mx0 = Math.max(x0, CUT_X0);
            float mx1 = Math.min(x1, CUT_X1);
            addCellPart(mx0, y0, mx1, Math.min(y1, CUT_Y0), outerW, outerH, outerR, zBack, depth);
            addCellPart(mx0, Math.max(y0, CUT_Y1), mx1, y1, outerW, outerH, outerR, zBack, depth);
            return;
        }
        addCellPart(x0, y0, x1, y1, outerW, outerH, outerR, zBack, depth);
    }

    private void addCellPart(float x0, float y0, float x1, float y1,
                             float outerW, float outerH, float outerR,
                             float zBack, int depth) {
        if (x1 - x0 < 1.0e-5F || y1 - y0 < 1.0e-5F) {
            return;
        }
        boolean inside0 = insideRounded(x0, y0, outerW, outerH, outerR);
        boolean inside1 = insideRounded(x1, y0, outerW, outerH, outerR);
        boolean inside2 = insideRounded(x1, y1, outerW, outerH, outerR);
        boolean inside3 = insideRounded(x0, y1, outerW, outerH, outerR);
        if (inside0 && inside1 && inside2 && inside3) {
            addBackQuad(x0, y0, x1, y1, zBack);
            return;
        }
        if (!inside0 && !inside1 && !inside2 && !inside3) {
            // Entirely outside the rounded corner? Check whether the cell still touches the curve.
            float cx = (x0 + x1) * 0.5F;
            float cy = (y0 + y1) * 0.5F;
            float halfDiag = (float) Math.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0)) * 0.5F;
            if (roundedOutside(cx, cy, outerW, outerH, outerR) > halfDiag) {
                return;
            }
        }
        if (depth >= MAX_REFINE_DEPTH) {
            float cx = (x0 + x1) * 0.5F;
            float cy = (y0 + y1) * 0.5F;
            if (insideRounded(cx, cy, outerW, outerH, outerR)) {
                addBackQuad(x0, y0, x1, y1, zBack);
            }
            return;
        }
        float mx = (x0 + x1) * 0.5F;
        float my = (y0 + y1) * 0.5F;
        addCellPart(x0, y0, mx, my, outerW, outerH, outerR, zBack, depth + 1);
        addCellPart(mx, y0, x1, my, outerW, outerH, outerR, zBack, depth + 1);
        addCellPart(x0, my, mx, y1, outerW, outerH, outerR, zBack, depth + 1);
        addCellPart(mx, my, x1, y1, outerW, outerH, outerR, zBack, depth + 1);
    }

    private void addBackQuad(float x0, float y0, float x1, float y1, float zBack) {
        float cx = (x0 + x1) * 0.5F;
        float cy = (y0 + y1) * 0.5F;
        float u = mapU(cx);
        float v = mapV(cy);
        addQuad(
                x0, y0, zBack, x1, y0, zBack, x1, y1, zBack, x0, y1, zBack,
                KIND_PATTERN, u, v, 1.0F, 0.0F, 0.0F, -1.0F);
    }

    private static boolean insideRounded(float x, float y, float halfW, float halfH, float radius) {
        float dx = Math.max(Math.abs(x) - (halfW - radius), 0.0F);
        float dy = Math.max(Math.abs(y) - (halfH - radius), 0.0F);
        return dx * dx + dy * dy <= radius * radius + 1.0e-9F;
    }

    private static float roundedOutside(float x, float y, float halfW, float halfH, float radius) {
        float dx = Math.max(Math.abs(x) - (halfW - radius), 0.0F);
        float dy = Math.max(Math.abs(y) - (halfH - radius), 0.0F);
        return Math.max(dx, dy) > 0.0F ? (float) Math.sqrt(dx * dx + dy * dy) - radius : 0.0F;
    }

    private static float mapU(float x) {
        return (PhoneSpec.HALF_W - x) / (2.0F * PhoneSpec.HALF_W) * DESK_U_MAX;
    }

    private static float mapV(float y) {
        return (PhoneSpec.HALF_H - y) / (2.0F * PhoneSpec.HALF_H) * DESK_V_MAX;
    }

    /** Same point order and segment count as PhoneModel.roundedRect(). */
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

    private void addBox(float x0, float x1, float y0, float y1, float z0, float z1,
                        float shade, float nx, float ny, float nz) {
        // +Z / -Z faces
        addQuad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, KIND_BASE, 0, 0, shade, nx, ny, nz);
        addQuad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, KIND_BASE, 0, 0, shade * 0.9F, nx, ny, nz);
        // +X / -X faces
        addQuad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, KIND_BASE, 0, 0, shade * 0.95F, nx, ny, nz);
        addQuad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, KIND_BASE, 0, 0, shade, nx, ny, nz);
        // +Y / -Y faces
        addQuad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, KIND_BASE, 0, 0, shade * 1.05F, nx, ny, nz);
        addQuad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, KIND_BASE, 0, 0, shade * 0.85F, nx, ny, nz);
    }

    private void addQuad(float x0, float y0, float z0,
                         float x1, float y1, float z1,
                         float x2, float y2, float z2,
                         float x3, float y3, float z3,
                         int kind, float u, float v, float param,
                         float nx, float ny, float nz) {
        if (quads >= kinds.length) {
            int cap = kinds.length * 2;
            vertices = Arrays.copyOf(vertices, cap * 28);
            uvs = Arrays.copyOf(uvs, cap * 2);
            params = Arrays.copyOf(params, cap);
            kinds = Arrays.copyOf(kinds, cap);
        }
        int off = quads * 28;
        put(off, x0, y0, z0);
        put(off + 7, x1, y1, z1);
        put(off + 14, x2, y2, z2);
        put(off + 21, x3, y3, z3);
        uvs[quads * 2] = u;
        uvs[quads * 2 + 1] = v;
        params[quads] = param;
        kinds[quads] = (byte) kind;
        quads++;
    }

    private void put(int off, float x, float y, float z) {
        vertices[off] = x;
        vertices[off + 1] = y;
        vertices[off + 2] = z;
    }

    private void trim() {
        length = quads * 28;
        if (length != vertices.length) {
            vertices = Arrays.copyOf(vertices, length);
        }
    }

    // ---------------------------------------------------------------- colours

    /** Rewrites only vertex colours; geometry and buffers are reused. */
    public void paint(Painter painter) {
        if (painter == null) {
            return;
        }
        for (int q = 0; q < quads; q++) {
            int kind = kinds[q];
            int argb;
            if (kind == KIND_PATTERN) {
                argb = painter.pattern(uvs[q * 2], uvs[q * 2 + 1], params[q]);
            } else if (kind == KIND_ACCENT) {
                argb = painter.shadeAccent(params[q]);
            } else {
                argb = painter.shadeBase(params[q]);
            }
            if ((argb & 0xFF000000) == 0) {
                argb |= 0xFF000000;
            }
            float r = ((argb >> 16) & 255) / 255.0F;
            float g = ((argb >> 8) & 255) / 255.0F;
            float b = (argb & 255) / 255.0F;
            float a = ((argb >>> 24) & 255) / 255.0F;
            int off = q * 28;
            for (int v = 0; v < 4; v++) {
                int c = off + v * 7 + 3;
                vertices[c] = r;
                vertices[c + 1] = g;
                vertices[c + 2] = b;
                vertices[c + 3] = a;
            }
        }
    }
}
