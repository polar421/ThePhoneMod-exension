package dev.thephonemod.games.hd;

import java.util.Arrays;

public final class Scene3D {
    public static final class Tex {
        private final int[] px;
        private final int w, h;
        private Tex[] small;

        public Tex(int[] px, int w, int h) {
            this.px = px;
            this.w = w;
            this.h = h;
        }

        public int[] px() {
            return this.px;
        }

        public int w() {
            return this.w;
        }

        public int h() {
            return this.h;
        }

        private Tex level(int n) {
            if (n <= 0) return this;
            if (this.small == null) {
                int most = 0;
                while (most < 4 && this.w >> most + 1 > 0 && this.h >> most + 1 > 0 && (this.w >> most & 1) == 0 && (this.h >> most & 1) == 0) most++;
                Tex[] all = new Tex[most];
                Tex from = this;
                for (int i = 0; i < most; i++) all[i] = from = half(from);
                this.small = all;
            }
            return this.small.length == 0 ? this : this.small[Math.min(n, this.small.length) - 1];
        }

        private static Tex half(Tex t) {
            int w = t.w / 2, h = t.h / 2;
            int[] p = new int[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int a = 0, r = 0, g = 0, b = 0, n = 0;
                    for (int i = 0; i < 4; i++) {
                        int c = t.px[(y * 2 + i / 2) * t.w + x * 2 + i % 2], al = c >>> 24;
                        a += al;
                        if (al == 0) continue;
                        r += c >> 16 & 255; g += c >> 8 & 255; b += c & 255;
                        n++;
                    }
                    if (n > 0) p[y * w + x] = Math.min(255, a * 3 / 8) << 24 | r / n << 16 | g / n << 8 | b / n;
                }
            }
            return new Tex(p, w, h);
        }
    }

    public static final int NORMAL = 0, BRIGHT = 1, BLEND = 2;
    private static final int STEP = 23;
    private float[] depth = new float[0];
    private Canvas out;
    private float cx, cy, cz, cosY = 1, sinY, cosP = 1, sinP, cosR = 1, sinR, focal, midX, midY;
    private int fog;
    private float fogFrom, fogTo;
    private float[] list = new float[STEP * 2048];
    private Tex[] texOf = new Tex[2048];
    private int tris;
    private boolean blends;
    private float[] m = {1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0};
    private final float[][] saved = new float[24][12];
    private int depthOf;
    private final float[] in = new float[9 * 5], cut = new float[9 * 5];
    public int tint = 0xFFFFFF, wash;
    public float fade = 1;

    public void begin(Canvas c, float fovDegrees, float midYShare, int fog, float fogFrom, float fogTo) {
        this.out = c;
        int n = c.w * c.h;
        if (this.depth.length != n) this.depth = new float[n];
        Arrays.fill(this.depth, 0);
        this.focal = c.w / 2F / (float)Math.tan(Math.toRadians(fovDegrees) / 2);
        this.midX = c.w / 2F;
        this.midY = c.h * midYShare;
        this.fog = fog;
        this.fogFrom = fogFrom;
        this.fogTo = fogTo;
        this.tris = 0;
        this.blends = false;
        this.plain();
        this.home();
    }

    public void plain() {
        this.tint = 0xFFFFFF;
        this.wash = 0;
        this.fade = 1;
    }

    public void camera(float x, float y, float z, float yaw, float pitch, float roll) {
        this.cx = x; this.cy = y; this.cz = z;
        this.cosY = (float)Math.cos(yaw); this.sinY = (float)Math.sin(yaw);
        this.cosP = (float)Math.cos(pitch); this.sinP = (float)Math.sin(pitch);
        this.cosR = (float)Math.cos(roll); this.sinR = (float)Math.sin(roll);
    }

    public void home() {
        this.m = new float[]{1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0};
        this.depthOf = 0;
    }

    public Scene3D push() {
        System.arraycopy(this.m, 0, this.saved[this.depthOf++], 0, 12);
        return this;
    }

    public Scene3D pop() {
        System.arraycopy(this.saved[--this.depthOf], 0, this.m, 0, 12);
        return this;
    }

    public Scene3D move(float x, float y, float z) {
        float[] t = this.m;
        t[9] += t[0] * x + t[1] * y + t[2] * z;
        t[10] += t[3] * x + t[4] * y + t[5] * z;
        t[11] += t[6] * x + t[7] * y + t[8] * z;
        return this;
    }

    public Scene3D scale(float s) {
        for (int i = 0; i < 9; i++) this.m[i] *= s;
        return this;
    }

    public Scene3D scale(float x, float y, float z) {
        for (int i = 0; i < 9; i += 3) {
            this.m[i] *= x; this.m[i + 1] *= y; this.m[i + 2] *= z;
        }
        return this;
    }

    public Scene3D turn(int axis, float r) {
        if (r == 0) return this;
        float cs = (float)Math.cos(r), sn = (float)Math.sin(r);
        int p = axis == 0 ? 1 : axis == 1 ? 2 : 0, q = axis == 0 ? 2 : axis == 1 ? 0 : 1;
        for (int i = 0; i < 9; i += 3) {
            float u = this.m[i + p], v = this.m[i + q];
            this.m[i + p] = u * cs + v * sn;
            this.m[i + q] = v * cs - u * sn;
        }
        return this;
    }

    public float[] where(float x, float y, float z) {
        float[] v = new float[3];
        this.view(x, y, z, v);
        if (v[2] < 0.1F) return null;
        float s = this.focal / v[2];
        return new float[]{(this.midX + v[0] * s) / this.out.k, (this.midY - v[1] * s) / this.out.k, s / this.out.k};
    }

    public float[] ground(float px, float py) {
        float vx = (px * this.out.k - this.midX) / this.focal, vy = (this.midY - py * this.out.k) / this.focal;
        float wy = vy * this.cosP - this.sinP, wz = vy * this.sinP + this.cosP;
        if (wy > -0.01F) return null;
        float t = -this.cy / wy, ax = vx * this.cosY + wz * this.sinY, az = wz * this.cosY - vx * this.sinY;
        return new float[]{this.cx + ax * t, this.cz + az * t};
    }

    private void view(float x, float y, float z, float[] o) {
        float[] t = this.m;
        float wx = t[0] * x + t[1] * y + t[2] * z + t[9] - this.cx;
        float wy = t[3] * x + t[4] * y + t[5] * z + t[10] - this.cy;
        float wz = t[6] * x + t[7] * y + t[8] * z + t[11] - this.cz;
        float vx = wx * this.cosY - wz * this.sinY, vz = wx * this.sinY + wz * this.cosY;
        float vy = wy * this.cosP + vz * this.sinP;
        vz = vz * this.cosP - wy * this.sinP;
        o[0] = vx * this.cosR - vy * this.sinR;
        o[1] = vx * this.sinR + vy * this.cosR;
        o[2] = vz;
    }

    private final float[] tmp = new float[3];

    private void vert(int i, float x, float y, float z, float u, float v) {
        this.view(x, y, z, this.tmp);
        int o = i * 5;
        this.in[o] = this.tmp[0]; this.in[o + 1] = this.tmp[1]; this.in[o + 2] = this.tmp[2];
        this.in[o + 3] = u; this.in[o + 4] = v;
    }

    public void quad(Tex t, float light, int mode, float[] p, float u0, float v0, float u1, float v1) {
        this.vert(0, p[0], p[1], p[2], u0, v0);
        this.vert(1, p[3], p[4], p[5], u1, v0);
        this.vert(2, p[6], p[7], p[8], u1, v1);
        this.vert(3, p[9], p[10], p[11], u0, v1);
        int n = this.near(4);
        for (int i = 2; i < n; i++) this.tri(t, light, mode, 0, i - 1, i);
    }

    private int near(int n) {
        final float near = 0.12F;
        int o = 0;
        for (int i = 0; i < n; i++) {
            int p = i * 5, q = (i + 1) % n * 5;
            boolean a = this.in[p + 2] >= near, b = this.in[q + 2] >= near;
            if (a) {
                System.arraycopy(this.in, p, this.cut, o++ * 5, 5);
            }
            if (a != b) {
                float s = (near - this.in[p + 2]) / (this.in[q + 2] - this.in[p + 2]);
                for (int j = 0; j < 5; j++) this.cut[o * 5 + j] = this.in[p + j] + (this.in[q + j] - this.in[p + j]) * s;
                o++;
            }
        }
        return o;
    }

    private boolean solid;

    private void tri(Tex t, float light, int mode, int i0, int i1, int i2) {
        float[] q = this.cut;
        i0 *= 5; i1 *= 5; i2 *= 5;
        float w0 = 1 / q[i0 + 2], w1 = 1 / q[i1 + 2], w2 = 1 / q[i2 + 2];
        float x0 = this.midX + q[i0] * this.focal * w0, yy0 = this.midY - q[i0 + 1] * this.focal * w0;
        float x1 = this.midX + q[i1] * this.focal * w1, yy1 = this.midY - q[i1 + 1] * this.focal * w1;
        float x2 = this.midX + q[i2] * this.focal * w2, yy2 = this.midY - q[i2 + 1] * this.focal * w2;
        float area = (x1 - x0) * (yy2 - yy0) - (x2 - x0) * (yy1 - yy0);
        if (Math.abs(area) < 0.01F || this.solid && area < 0) return;
        if (Math.max(yy0, Math.max(yy1, yy2)) < 0 || Math.min(yy0, Math.min(yy1, yy2)) > this.out.h) return;
        if (Math.max(x0, Math.max(x1, x2)) < 0 || Math.min(x0, Math.min(x1, x2)) > this.out.w) return;
        float tex = Math.abs((q[i1 + 3] - q[i0 + 3]) * (q[i2 + 4] - q[i0 + 4]) - (q[i2 + 3] - q[i0 + 3]) * (q[i1 + 4] - q[i0 + 4])) * t.w * t.h;
        float many = tex / Math.abs(area);
        if (many > 2.2F) t = t.level(many > 140 ? 4 : many > 35 ? 3 : many > 8.8F ? 2 : 1);
        if (this.tris == this.texOf.length) {
            this.texOf = Arrays.copyOf(this.texOf, this.tris * 2);
            this.list = Arrays.copyOf(this.list, this.list.length * 2);
        }
        float[] o = this.list;
        int n = this.tris * STEP;
        o[n] = x0; o[n + 1] = yy0; o[n + 2] = w0; o[n + 3] = q[i0 + 3] * w0; o[n + 4] = q[i0 + 4] * w0;
        o[n + 5] = x1; o[n + 6] = yy1; o[n + 7] = w1; o[n + 8] = q[i1 + 3] * w1; o[n + 9] = q[i1 + 4] * w1;
        o[n + 10] = x2; o[n + 11] = yy2; o[n + 12] = w2; o[n + 13] = q[i2 + 3] * w2; o[n + 14] = q[i2 + 4] * w2;
        o[n + 15] = area; o[n + 16] = mode;
        o[n + 17] = light * (this.tint >> 16 & 255) / 255; o[n + 18] = light * (this.tint >> 8 & 255) / 255; o[n + 19] = light * (this.tint & 255) / 255;
        o[n + 20] = this.wash >>> 24; o[n + 21] = this.wash & 0xFFFFFF; o[n + 22] = this.fade;
        this.texOf[this.tris++] = t;
        this.blends |= mode == BLEND;
    }

    public void end() {
        int strips = 12;
        java.util.stream.IntStream.range(0, strips).parallel().forEach(i -> {
            int from = this.out.h * i / strips, to = this.out.h * (i + 1) / strips;
            for (int t = 0; t < this.tris; t++) if (this.list[t * STEP + 16] != BLEND) this.raster(t, from, to);
            if (this.blends) {
                for (int t = 0; t < this.tris; t++) if (this.list[t * STEP + 16] == BLEND) this.raster(t, from, to);
            }
        });
        this.tris = 0;
    }

    private void raster(int index, int from, int to) {
        float[] o = this.list;
        int n = index * STEP;
        float x0 = o[n], yy0 = o[n + 1], w0 = o[n + 2], u0 = o[n + 3], v0 = o[n + 4];
        float x1 = o[n + 5], yy1 = o[n + 6], w1 = o[n + 7], u1 = o[n + 8], v1 = o[n + 9];
        float x2 = o[n + 10], yy2 = o[n + 11], w2 = o[n + 12], u2 = o[n + 13], v2 = o[n + 14];
        float area = o[n + 15];
        int mode = (int)o[n + 16];
        Tex t = this.texOf[index];
        int top = Math.max(from, (int)Math.ceil(Math.min(yy0, Math.min(yy1, yy2)) - 0.5F));
        int bot = Math.min(to - 1, (int)Math.floor(Math.max(yy0, Math.max(yy1, yy2)) - 0.5F));
        if (top > bot) return;
        float ia = 1 / area;
        // steps per pixel for the three values that are straight on screen
        float b1x = (yy2 - yy0) * ia, b1y = -(x2 - x0) * ia, b2x = -(yy1 - yy0) * ia, b2y = (x1 - x0) * ia;
        float wx = (w1 - w0) * b1x + (w2 - w0) * b2x, wy = (w1 - w0) * b1y + (w2 - w0) * b2y;
        float ux = (u1 - u0) * b1x + (u2 - u0) * b2x, uy = (u1 - u0) * b1y + (u2 - u0) * b2y;
        float vx = (v1 - v0) * b1x + (v2 - v0) * b2x, vy = (v1 - v0) * b1y + (v2 - v0) * b2y;
        int W = this.out.w, tw = t.w, th = t.h;
        int[] px = this.out.px, tex = t.px;
        int lr = Math.min(511, (int)(o[n + 17] * 256)), lg = Math.min(511, (int)(o[n + 18] * 256)), lb = Math.min(511, (int)(o[n + 19] * 256));
        int wa = (int)o[n + 20], wc = (int)o[n + 21];
        int fr = this.fog >> 16 & 255, fg = this.fog >> 8 & 255, fb = this.fog & 255;
        boolean easy = (tw & tw - 1) == 0 && (th & th - 1) == 0;
        int mw = tw - 1, mh = th - 1;
        float fogK = 256 / Math.max(0.01F, this.fogTo - this.fogFrom), fade = o[n + 22];
        for (int y = top; y <= bot; y++) {
            float yc = y + 0.5F, l = Float.MAX_VALUE, r = -l;
            for (int s = 0; s < 3; s++) {
                float ax = s == 0 ? x0 : s == 1 ? x1 : x2, ay = s == 0 ? yy0 : s == 1 ? yy1 : yy2;
                float bx = s == 0 ? x1 : s == 1 ? x2 : x0, by = s == 0 ? yy1 : s == 1 ? yy2 : yy0;
                if (ay <= yc != by <= yc) {
                    float X = ax + (yc - ay) * (bx - ax) / (by - ay);
                    if (X < l) l = X;
                    if (X > r) r = X;
                }
            }
            int xs = Math.max(0, (int)Math.ceil(l - 0.5F)), xe = Math.min(W - 1, (int)Math.ceil(r - 0.5F) - 1);
            if (xs > xe) continue;
            float dx = xs + 0.5F - x0, dy = yc - yy0;
            float w = w0 + wx * dx + wy * dy, u = u0 + ux * dx + uy * dy, v = v0 + vx * dx + vy * dy;
            int i = y * W + xs;
            for (int x = xs; x <= xe; x++, i++, w += wx, u += ux, v += vx) {
                if (w <= this.depth[i]) continue;
                float z = 1 / w;
                int tx, ty;
                if (easy) {
                    tx = (int)(u * z * tw + 65536) & mw;
                    ty = (int)(v * z * th + 65536) & mh;
                } else {
                    tx = Math.floorMod((int)Math.floor(u * z * tw), tw);
                    ty = Math.floorMod((int)Math.floor(v * z * th), th);
                }
                int col = tex[ty * tw + tx], al = col >>> 24;
                if (mode == BLEND ? al < 4 : al < 100) continue;
                int cr = (col >> 16 & 255) * lr >> 8, cg = (col >> 8 & 255) * lg >> 8, cb = (col & 255) * lb >> 8;
                if (wa > 0) {
                    cr += ((wc >> 16 & 255) - cr) * wa >> 8; cg += ((wc >> 8 & 255) - cg) * wa >> 8; cb += ((wc & 255) - cb) * wa >> 8;
                }
                if (mode != BRIGHT) {
                    int fo = (int)((z - this.fogFrom) * fogK);
                    if (fo > 0) {
                        if (fo > 256) fo = 256;
                        cr += (fr - cr) * fo >> 8; cg += (fg - cg) * fo >> 8; cb += (fb - cb) * fo >> 8;
                    }
                }
                int c = 0xFF000000 | (cr > 255 ? 255 : cr) << 16 | (cg > 255 ? 255 : cg) << 8 | (cb > 255 ? 255 : cb);
                if (mode == BLEND) {
                    px[i] = Canvas.over(px[i], c, (int)(al * fade));
                } else {
                    this.depth[i] = w;
                    px[i] = c;
                }
            }
        }
    }

    public static final int WEST = 0, EAST = 1, TOP = 2, BOTTOM = 3, FRONT = 4, BACK = 5;
    private static final float[] SHADE = {0.6F, 0.6F, 1F, 0.5F, 0.8F, 0.8F};
    private final float[] q = new float[12];

    private void face(int f, float x0, float y0, float z0, float x1, float y1, float z1) {
        switch (f) {
            case WEST -> set(x0, y1, z1, x0, y1, z0, x0, y0, z0, x0, y0, z1);
            case EAST -> set(x1, y1, z0, x1, y1, z1, x1, y0, z1, x1, y0, z0);
            case TOP -> set(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0);
            case BOTTOM -> set(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
            case FRONT -> set(x0, y1, z0, x1, y1, z0, x1, y0, z0, x0, y0, z0);
            default -> set(x1, y1, z1, x0, y1, z1, x0, y0, z1, x1, y0, z1);
        }
    }

    private void set(float... p) {
        System.arraycopy(p, 0, this.q, 0, 12);
    }

    public void cube(Tex top, Tex side, Tex bottom, float light, float x, float y, float z) {
        this.box(top, side, bottom, light, NORMAL, x, y, z, x + 1, y + 1, z + 1, 16);
    }

    public void cube(Tex t, float light, float x, float y, float z) {
        this.box(t, t, t, light, NORMAL, x, y, z, x + 1, y + 1, z + 1, 16);
    }

    public void box(Tex top, Tex side, Tex bottom, float light, int mode, float x0, float y0, float z0, float x1, float y1, float z1, float per) {
        this.solid = true;
        float k = per / 16;
        for (int f = 0; f < 6; f++) {
            this.face(f, x0, y0, z0, x1, y1, z1);
            float uw = (f < 2 ? z1 - z0 : x1 - x0) * k, vh = (f == TOP || f == BOTTOM ? z1 - z0 : y1 - y0) * k;
            this.quad(f == TOP ? top : f == BOTTOM ? bottom : side, light * SHADE[f], mode, this.q, 0, 0, uw, vh);
        }
        this.solid = false;
    }

    public void box(Tex t, float light, float x0, float y0, float z0, float x1, float y1, float z1) {
        this.box(t, t, t, light, NORMAL, x0, y0, z0, x1, y1, z1, 16);
    }

    public void side(Tex t, float light, int f, float x, float y, float z) {
        this.face(f, x, y, z, x + 1, y + 1, z + 1);
        this.solid = true;
        this.quad(t, light * SHADE[f], NORMAL, this.q, 0, 0, 1, 1);
        this.solid = false;
    }

    public void skin(Tex t, float tw, float th, float light, int mode, int f, float x0, float y0, float z0, float x1, float y1, float z1, float u, float v, float uw, float vh) {
        this.face(f, x0, y0, z0, x1, y1, z1);
        this.solid = x0 != x1 && y0 != y1 && z0 != z1;
        float in = 0.004F;
        this.quad(t, light * this.lit(f), mode, this.q, (u + Math.signum(uw) * in) / tw, (v + Math.signum(vh) * in) / th, (u + uw - Math.signum(uw) * in) / tw, (v + vh - Math.signum(vh) * in) / th);
        this.solid = false;
    }

    private float lit(int f) {
        int a = f < 2 ? 0 : f < 4 ? 1 : 2;
        float s = f == WEST || f == BOTTOM || f == FRONT ? -1 : 1;
        float nx = this.m[a] * s, ny = this.m[3 + a] * s, nz = this.m[6 + a] * s, l = (float)Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l == 0) return 1;
        float p = (0.2F * nx + ny - 0.7F * nz) / l / 1.237F, q = (-0.2F * nx + ny + 0.7F * nz) / l / 1.237F;
        return Math.min(1, 0.45F + 0.6F * (Math.max(0, p) + Math.max(0, q)));
    }

    public void cross(Tex t, float light, float x, float y, float z, float size) {
        float a = x + size * 0.05F, b = x + size * 0.95F, c = z + size * 0.05F, d = z + size * 0.95F;
        this.quad(t, light, NORMAL, new float[]{a, y + size, c, b, y + size, d, b, y, d, a, y, c}, 0, 0, 1, 1);
        this.quad(t, light, NORMAL, new float[]{a, y + size, d, b, y + size, c, b, y, c, a, y, d}, 0, 0, 1, 1);
    }

    public void flat(Tex t, float light, int mode, float x0, float y, float z0, float x1, float z1) {
        this.set(x0, y, z1, x1, y, z1, x1, y, z0, x0, y, z0);
        this.quad(t, light, mode, this.q, 0, 0, 1, 1);
    }

    public void card(Tex t, float light, int mode, float x, float y, float z, float w, float h) {
        float[] s = this.m;
        float X = s[0] * x + s[1] * y + s[2] * z + s[9], Y = s[3] * x + s[4] * y + s[5] * z + s[10], Z = s[6] * x + s[7] * y + s[8] * z + s[11];
        this.m = new float[]{1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0};
        float rx = this.cosY * w / 2, rz = -this.sinY * w / 2, ux = this.sinP * this.sinY * h / 2, uy = this.cosP * h / 2, uz = this.sinP * this.cosY * h / 2;
        this.set(X - rx + ux, Y + uy, Z - rz + uz, X + rx + ux, Y + uy, Z + rz + uz, X + rx - ux, Y - uy, Z + rz - uz, X - rx - ux, Y - uy, Z - rz - uz);
        this.quad(t, light, mode, this.q, 0, 0, 1, 1);
        this.m = s;
    }

    public void shadow(float x, float y, float z, float r) {
        float was = this.fade;
        this.fade = 0.5F * was;
        this.flat(Mc.tex("misc/shadow"), 0, BLEND, x - r, y, z - r, x + r, z + r);
        this.fade = was;
    }

    public void item(Tex t, float light, int mode, float size) {
        int w = t.w, h = t.h;
        float s = size / w, d = size / 32, x0 = -size / 2, y0 = -size / 2;
        this.set(x0, y0 + size, -d, x0 + size, y0 + size, -d, x0 + size, y0, -d, x0, y0, -d);
        this.quad(t, light * this.lit(FRONT), mode, this.q, 0, 0, 1, 1);
        this.set(x0, y0 + size, d, x0 + size, y0 + size, d, x0 + size, y0, d, x0, y0, d);
        this.quad(t, light * this.lit(BACK), mode, this.q, 0, 0, 1, 1);
        if (w > 32) return;
        float up = light * this.lit(TOP), down = light * this.lit(BOTTOM), left = light * this.lit(WEST), right = light * this.lit(EAST);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (t.px[y * w + x] >>> 24 < 100) continue;
                float px = x0 + x * s, py = y0 + size - y * s, u = (x + 0.5F) / w, v = (y + 0.5F) / h;
                if (y == 0 || t.px[(y - 1) * w + x] >>> 24 < 100) this.rim(t, up, mode, u, v, px, py, px + s, py, d);
                if (y == h - 1 || t.px[(y + 1) * w + x] >>> 24 < 100) this.rim(t, down, mode, u, v, px, py - s, px + s, py - s, d);
                if (x == 0 || t.px[y * w + x - 1] >>> 24 < 100) this.rim(t, left, mode, u, v, px, py, px, py - s, d);
                if (x == w - 1 || t.px[y * w + x + 1] >>> 24 < 100) this.rim(t, right, mode, u, v, px + s, py, px + s, py - s, d);
            }
        }
    }

    private void rim(Tex t, float light, int mode, float u, float v, float xa, float ya, float xb, float yb, float d) {
        this.set(xa, ya, -d, xb, yb, -d, xb, yb, d, xa, ya, d);
        this.quad(t, light, mode, this.q, u, v, u, v);
    }
}
