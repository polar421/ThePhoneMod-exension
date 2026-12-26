package dev.phonelink.autoplay.vr;

import dev.thephonemod.games.Cosmetics;

import java.util.List;

/**
 * Growable vertex buffer for desktop cosmetic quads: 7 floats per vertex (x, y, z, r, g, b, a),
 * 4 vertices per quad. The backing array is reused across rebuilds.
 */
final class CosmeticQuadBuffer {
    private float[] data = new float[256];
    private int length;

    void set(List<Cosmetics.Quad> quads, float scale, float offsetY) {
        length = 0;
        append(quads, scale, 0.0F, -offsetY * scale, 0.0F, 0.0F, 0.0F);
    }

    /** Empties the buffer without releasing its backing array. */
    void reset() {
        length = 0;
    }

    /**
     * Appends quads scaled by scale, rotated by rotZDeg around Z then rotXDeg around X, and
     * translated by (tx, ty, tz) into phone-local space.
     */
    void append(List<Cosmetics.Quad> quads, float scale, float tx, float ty, float tz,
                float rotZDeg, float rotXDeg) {
        int needed = length + quads.size() * 28;
        if (needed > data.length) {
            data = new float[Math.max(needed, data.length * 2)];
        }
        float rz = (float) Math.toRadians(rotZDeg);
        float rx = (float) Math.toRadians(rotXDeg);
        float cz = (float) Math.cos(rz);
        float sz = (float) Math.sin(rz);
        float cx = (float) Math.cos(rx);
        float sx = (float) Math.sin(rx);
        int n = length;
        for (Cosmetics.Quad q : quads) {
            float[] v = q.xyz();
            int argb = q.argb();
            float r = ((argb >> 16) & 255) / 255.0F;
            float g = ((argb >> 8) & 255) / 255.0F;
            float b = (argb & 255) / 255.0F;
            float a = ((argb >>> 24) & 255) / 255.0F;
            for (int i = 0; i + 2 < 12; i += 3) {
                float x = v[i] * scale;
                float y = v[i + 1] * scale;
                float z = v[i + 2] * scale;
                // Rotate around X, then around Z, matching the desktop charm pose.
                float y1 = y * cx - z * sx;
                float z1 = y * sx + z * cx;
                data[n++] = x * cz - y1 * sz + tx;
                data[n++] = x * sz + y1 * cz + ty;
                data[n++] = z1 + tz;
                data[n++] = r;
                data[n++] = g;
                data[n++] = b;
                data[n++] = a;
            }
        }
        length = n;
    }

    void clear() {
        length = 0;
    }

    float[] data() {
        return data;
    }

    int length() {
        return length;
    }
}
