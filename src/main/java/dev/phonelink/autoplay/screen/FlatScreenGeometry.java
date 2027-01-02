package dev.phonelink.autoplay.screen;

/**
 * Flat (desktop) handheld phone display geometry in PhoneLink's local phone space.
 *
 * <p>The host mesh recesses the screen face (z = 0.0322) behind the raised front bezel
 * (z = 0.0405). The recess walls are backface-culled on some sides, which leaves a visible
 * world-colored seam at the screen edge. This backing sits inside that recess and extends
 * under the bezel rim so no line of sight can pass between the bezel and the screen face.</p>
 */
public final class FlatScreenGeometry {
    /** Screen opening in the host PhoneMesh and PhoneScreenTexture.drawQuad(). */
    public static final float SCREEN_HALF_W = 0.1875F;
    public static final float SCREEN_HALF_H = 0.375F;
    /** Host screen face (PhoneMesh body) and live screen quad (PhoneScreenTexture.drawQuad). */
    public static final float SCREEN_FACE_Z = 0.0322F;
    public static final float SCREEN_QUAD_Z = 0.03325F;
    /** Backing depth: above the screen face, safely below the live screen quad and bezel rim. */
    public static final float BACKING_Z = 0.03275F;
    /** How far the backing reaches under the bezel around the screen opening. */
    public static final float BACKING_MARGIN = 0.020F;
    /** Small diagonal fill at the opening corners, kept well inside the body silhouette. */
    public static final float CORNER_FILL = 0.012F;
    /** Host body silhouette half extents (14 x 26 grid of 0.03125 cells). */
    public static final float BODY_HALF_W = 0.21875F;
    public static final float BODY_HALF_H = 0.40625F;

    /** Quads as x, y, z triplets, counter-clockwise as seen from the front (+Z). */
    public static final float[] BACKING_QUADS = buildBacking();

    private FlatScreenGeometry() {
    }

    private static float[] buildBacking() {
        float sx = SCREEN_HALF_W;
        float sy = SCREEN_HALF_H;
        float m = BACKING_MARGIN;
        float c = CORNER_FILL;
        float z = BACKING_Z;
        float[] out = new float[9 * 12];
        int offset = 0;
        // Screen opening itself.
        offset = rect(out, offset, -sx, -sy, sx, sy, z);
        // Side and top/bottom strips under the bezel rim.
        offset = rect(out, offset, -sx - m, -sy, -sx, sy, z);
        offset = rect(out, offset, sx, -sy, sx + m, sy, z);
        offset = rect(out, offset, -sx, sy, sx, sy + m, z);
        offset = rect(out, offset, -sx, -sy - m, sx, -sy, z);
        // Small corner fills at the opening corners.
        offset = rect(out, offset, -sx - c, sy, -sx, sy + c, z);
        offset = rect(out, offset, sx, sy, sx + c, sy + c, z);
        offset = rect(out, offset, -sx - c, -sy - c, -sx, -sy, z);
        rect(out, offset, sx, -sy - c, sx + c, -sy, z);
        return out;
    }

    private static int rect(float[] out, int offset, float x0, float y0, float x1, float y1, float z) {
        out[offset++] = x0;
        out[offset++] = y0;
        out[offset++] = z;
        out[offset++] = x1;
        out[offset++] = y0;
        out[offset++] = z;
        out[offset++] = x1;
        out[offset++] = y1;
        out[offset++] = z;
        out[offset++] = x0;
        out[offset++] = y1;
        out[offset++] = z;
        return offset;
    }

    /** True if the backing geometry covers the local (x, y) point on the front plane. */
    public static boolean covers(float x, float y) {
        float[] v = BACKING_QUADS;
        for (int q = 0; q < v.length; q += 12) {
            float minX = Math.min(Math.min(v[q], v[q + 3]), Math.min(v[q + 6], v[q + 9]));
            float maxX = Math.max(Math.max(v[q], v[q + 3]), Math.max(v[q + 6], v[q + 9]));
            float minY = Math.min(Math.min(v[q + 1], v[q + 4]), Math.min(v[q + 7], v[q + 10]));
            float maxY = Math.max(Math.max(v[q + 1], v[q + 4]), Math.max(v[q + 7], v[q + 10]));
            if (x >= minX && x <= maxX && y >= minY && y <= maxY) {
                return true;
            }
        }
        return false;
    }
}
