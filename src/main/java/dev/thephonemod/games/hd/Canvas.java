package dev.thephonemod.games.hd;

import java.util.Arrays;

public final class Canvas {
    public final int[] px;
    public final int w;
    public final int h;
    public final float k;
    public final float width;
    public final float height;
    private float[] cover = new float[4096];
    private float[] pts = new float[1024];
    private int[] ends = new int[64];
    private int count;
    private int contours;
    private final float[][] stack = new float[24][6];
    private int depth;
    private float a = 1, b, c, d = 1, e, f;
    private int cx0, cy0, cx1, cy1;

    public Canvas(int width, int height, float k) {
        this.width = width;
        this.height = height;
        this.k = k;
        this.w = Math.max(1, Math.round(width * k));
        this.h = Math.max(1, Math.round(height * k));
        this.px = new int[this.w * this.h];
        this.reset();
    }

    public void reset() {
        this.a = this.d = this.k;
        this.b = this.c = this.e = this.f = 0;
        this.depth = 0;
        this.noClip();
    }

    public void clear(int argb) {
        Arrays.fill(this.px, argb);
    }

    public Canvas push() {
        float[] s = this.stack[this.depth++];
        s[0] = this.a; s[1] = this.b; s[2] = this.c; s[3] = this.d; s[4] = this.e; s[5] = this.f;
        return this;
    }

    public Canvas pop() {
        float[] s = this.stack[--this.depth];
        this.a = s[0]; this.b = s[1]; this.c = s[2]; this.d = s[3]; this.e = s[4]; this.f = s[5];
        return this;
    }

    public Canvas move(float x, float y) {
        this.e += this.a * x + this.c * y;
        this.f += this.b * x + this.d * y;
        return this;
    }

    public Canvas scale(float x, float y) {
        this.a *= x; this.b *= x; this.c *= y; this.d *= y;
        return this;
    }

    public Canvas turn(float radians) {
        float cs = (float)Math.cos(radians), sn = (float)Math.sin(radians);
        float na = this.a * cs + this.c * sn, nb = this.b * cs + this.d * sn;
        this.c = this.c * cs - this.a * sn;
        this.d = this.d * cs - this.b * sn;
        this.a = na;
        this.b = nb;
        return this;
    }

    public void clip(float x, float y, float cw, float ch) {
        this.cx0 = Math.max(0, Math.round(this.a * x + this.e));
        this.cy0 = Math.max(0, Math.round(this.d * y + this.f));
        this.cx1 = Math.min(this.w, Math.round(this.a * (x + cw) + this.e));
        this.cy1 = Math.min(this.h, Math.round(this.d * (y + ch) + this.f));
    }

    public void noClip() {
        this.cx0 = this.cy0 = 0;
        this.cx1 = this.w;
        this.cy1 = this.h;
    }

    public Canvas path() {
        this.count = 0;
        this.contours = 0;
        return this;
    }

    private void point(float x, float y) {
        if (this.count + 2 > this.pts.length) this.pts = Arrays.copyOf(this.pts, this.pts.length * 2);
        this.pts[this.count++] = this.a * x + this.c * y + this.e;
        this.pts[this.count++] = this.b * x + this.d * y + this.f;
        this.lx = x;
        this.ly = y;
    }

    private float lx, ly;

    public Canvas to(float x, float y) {
        this.point(x, y);
        return this;
    }

    public Canvas curve(float x1, float y1, float x2, float y2, float x, float y) {
        float x0 = this.lx, y0 = this.ly;
        for (int i = 1; i <= 10; i++) {
            float t = i / 10F, u = 1 - t;
            this.point(u * u * u * x0 + 3 * u * u * t * x1 + 3 * u * t * t * x2 + t * t * t * x,
                u * u * u * y0 + 3 * u * u * t * y1 + 3 * u * t * t * y2 + t * t * t * y);
        }
        return this;
    }

    public Canvas close() {
        if (this.contours == this.ends.length) this.ends = Arrays.copyOf(this.ends, this.ends.length * 2);
        this.ends[this.contours++] = this.count;
        return this;
    }

    public Canvas poly(float... xy) {
        for (int i = 0; i < xy.length; i += 2) this.point(xy[i], xy[i + 1]);
        return this.close();
    }

    public Canvas oval(float x, float y, float rx, float ry) {
        float r = Math.max(rx, ry) * Math.max(Math.abs(this.a) + Math.abs(this.b), Math.abs(this.c) + Math.abs(this.d));
        int n = Math.max(10, Math.min(72, (int)(r * 1.6F) + 6));
        for (int i = 0; i < n; i++) {
            double t = Math.PI * 2 * i / n;
            this.point(x + (float)Math.cos(t) * rx, y + (float)Math.sin(t) * ry);
        }
        return this.close();
    }

    public Canvas round(float x, float y, float rw, float rh, float r) {
        r = Math.min(r, Math.min(rw, rh) / 2);
        for (int q = 0; q < 4; q++) {
            float mx = q == 0 || q == 3 ? x + r : x + rw - r;
            float my = q < 2 ? y + r : y + rh - r;
            for (int i = 0; i <= 5; i++) {
                double t = Math.PI + Math.PI / 2 * (q + i / 5.0);
                this.point(mx + (float)Math.cos(t) * r, my + (float)Math.sin(t) * r);
            }
        }
        return this.close();
    }

    public void fill(int top, int bottom) {
        this.paint(top, bottom);
    }

    public void fill(int color) {
        this.paint(color, color);
    }

    private void paint(int top, int bottom) {
        if (this.count == 0) return;
        float x0 = Float.MAX_VALUE, y0 = x0, x1 = -x0, y1 = -x0;
        for (int i = 0; i < this.count; i += 2) {
            x0 = Math.min(x0, this.pts[i]); x1 = Math.max(x1, this.pts[i]);
            y0 = Math.min(y0, this.pts[i + 1]); y1 = Math.max(y1, this.pts[i + 1]);
        }
        if (x1 < this.cx0 || y1 < this.cy0 || x0 >= this.cx1 || y0 >= this.cy1 || x1 - x0 > 8000) return;
        int bx = (int)Math.floor(x0) - 1, by = Math.max(this.cy0, (int)Math.floor(y0));
        int bw = (int)Math.ceil(x1) - bx + 3, bh = Math.min(this.cy1, (int)Math.ceil(y1) + 1) - by;
        if (bh <= 0) return;
        int size = bw * bh + 4;
        if (this.cover.length < size) this.cover = new float[size * 3 / 2];
        else Arrays.fill(this.cover, 0, size, 0);
        int from = 0;
        for (int s = 0; s < this.contours; s++) {
            int to = this.ends[s];
            // every piece goes round the same way, so overlaps add up instead of cutting holes
            float area = 0;
            for (int i = from; i < to; i += 2) {
                int j = i + 2 < to ? i + 2 : from;
                area += this.pts[i] * this.pts[j + 1] - this.pts[j] * this.pts[i + 1];
            }
            float dir = area < 0 ? -1 : 1;
            for (int i = from; i < to; i += 2) {
                int j = i + 2 < to ? i + 2 : from;
                this.edge(this.pts[i] - bx, this.pts[i + 1] - by, this.pts[j] - bx, this.pts[j + 1] - by, bw, bh, dir);
            }
            from = to;
        }
        boolean flat = top == bottom;
        float span = Math.max(1, y1 - y0);
        for (int y = 0; y < bh; y++) {
            int col = flat ? top : mix(top, bottom, (by + y + 0.5F - y0) / span);
            int al = col >>> 24;
            if (al == 0) continue;
            float acc = 0;
            int row = (by + y) * this.w;
            for (int x = 0; x < bw; x++) {
                acc += this.cover[y * bw + x];
                int X = bx + x;
                if (X < this.cx0 || X >= this.cx1) continue;
                float cv = acc < 0 ? -acc : acc;
                if (cv < 0.004F) continue;
                int cov = cv >= 1 ? al : (int)(cv * al + 0.5F);
                this.px[row + X] = over(this.px[row + X], col, cov);
            }
        }
    }

    private void edge(float x0, float y0, float x1, float y1, int bw, int bh, float dir) {
        if (y0 == y1) return;
        if (y0 > y1) {
            float t = x0; x0 = x1; x1 = t;
            t = y0; y0 = y1; y1 = t;
            dir = -dir;
        }
        float dx = (x1 - x0) / (y1 - y0);
        float x = x0;
        if (y0 < 0) x -= y0 * dx;
        int end = Math.min(bh, (int)Math.ceil(y1));
        for (int y = Math.max(0, (int)y0); y < end; y++) {
            int row = y * bw;
            float dy = Math.min(y + 1, y1) - Math.max(y, y0);
            if (dy <= 0) continue;
            float nx = x + dx * dy, dd = dy * dir;
            float l = Math.min(x, nx), r = Math.max(x, nx);
            int li = (int)l, ri = (int)Math.ceil(r);
            if (ri <= li + 1) {
                float m = 0.5F * (x + nx) - li;
                this.cover[row + li] += dd - dd * m;
                this.cover[row + li + 1] += dd * m;
            } else {
                float s = 1 / (r - l), lf = l - li, a0 = 0.5F * s * (1 - lf) * (1 - lf);
                float rf = r - ri + 1, am = 0.5F * s * rf * rf;
                this.cover[row + li] += dd * a0;
                if (ri == li + 2) {
                    this.cover[row + li + 1] += dd * (1 - a0 - am);
                } else {
                    float a1 = s * (1.5F - lf);
                    this.cover[row + li + 1] += dd * (a1 - a0);
                    for (int i = li + 2; i < ri - 1; i++) this.cover[row + i] += dd * s;
                    this.cover[row + ri - 1] += dd * (1 - (a1 + (ri - li - 3) * s) - am);
                }
                this.cover[row + ri] += dd * am;
            }
            x = nx;
        }
    }

    public void rect(float x, float y, float rw, float rh, int top, int bottom) {
        this.path().poly(x, y, x + rw, y, x + rw, y + rh, x, y + rh).fill(top, bottom);
    }

    public void rect(float x, float y, float rw, float rh, int col) {
        this.rect(x, y, rw, rh, col, col);
    }

    public void box(float x, float y, float rw, float rh, float r, int top, int bottom) {
        this.path().round(x, y, rw, rh, r).fill(top, bottom);
    }

    public void box(float x, float y, float rw, float rh, float r, int col) {
        this.box(x, y, rw, rh, r, col, col);
    }

    public void dot(float x, float y, float r, int col) {
        this.path().oval(x, y, r, r).fill(col);
    }

    public void oval(float x, float y, float rx, float ry, int top, int bottom) {
        this.path().oval(x, y, rx, ry).fill(top, bottom);
    }

    public void oval(float x, float y, float rx, float ry, int col) {
        this.oval(x, y, rx, ry, col, col);
    }

    public void line(float x0, float y0, float x1, float y1, float thick, int col) {
        this.path().stroke(thick, x0, y0, x1, y1).fill(col);
    }

    public Canvas stroke(float thick, float... xy) {
        float r = thick / 2;
        for (int i = 0; i + 3 < xy.length; i += 2) {
            double ang = Math.atan2(xy[i + 3] - xy[i + 1], xy[i + 2] - xy[i]);
            for (int s = 0; s <= 12; s++) {
                double t = ang + Math.PI / 2 + Math.PI * (s <= 6 ? s : s - 1) / 6 * 1.0;
                int at = s <= 6 ? i : i + 2;
                if (s == 12) t = ang + Math.PI * 2.5;
                this.point(xy[at] + (float)Math.cos(t) * r, xy[at + 1] + (float)Math.sin(t) * r);
            }
            this.close();
        }
        return this;
    }

    public void ring(float x, float y, float r, float thick, int col) {
        this.ring(x, y, r, r, thick, col);
    }

    public void ring(float x, float y, float rx, float ry, float thick, int col) {
        int n = Math.max(16, Math.min(64, (int)(Math.max(rx, ry) * this.k)));
        this.path();
        float t = thick / 2;
        for (int i = 0; i < n; i++) {
            double p = Math.PI * 2 * i / n, q = Math.PI * 2 * (i + 1) / n;
            float pc = (float)Math.cos(p), ps = (float)Math.sin(p), qc = (float)Math.cos(q), qs = (float)Math.sin(q);
            this.poly(x + pc * (rx - t), y + ps * (ry - t), x + pc * (rx + t), y + ps * (ry + t),
                x + qc * (rx + t), y + qs * (ry + t), x + qc * (rx - t), y + qs * (ry - t));
        }
        this.fill(col);
    }

    public void leaned(Scene3D.Tex t, float x, float y, float ux, float uy, float vx, float vy, float light) {
        this.push();
        float na = this.a * ux + this.c * uy, nb = this.b * ux + this.d * uy, nc = this.a * vx + this.c * vy, nd = this.b * vx + this.d * vy;
        this.move(x, y);
        this.a = na; this.b = nb; this.c = nc; this.d = nd;
        this.dim = light;
        this.picture(t.px(), t.w(), t.h(), 0, 0, 1, 1, 1);
        this.dim = 1;
        this.pop();
    }

    private float dim = 1;
    private int tint = 0xFFFFFFFF;

    public void tint(int col) {
        this.tint = col | 0xFF000000;
    }

    public void picture(int[] src, int sw, int sh, float x, float y, float dw, float dh, float alpha) {
        float ax = this.a * x + this.c * y + this.e, ay = this.b * x + this.d * y + this.f;
        float ux = this.a * dw, uy = this.b * dw, vx = this.c * dh, vy = this.d * dh;
        if (uy == 0 && vx == 0) {
            // straight pictures sit exactly on the screen's pixels
            float rx = Math.round(ax + ux), ry = Math.round(ay + vy);
            ax = Math.round(ax);
            ay = Math.round(ay);
            ux = rx - ax;
            vy = ry - ay;
        }
        float det = ux * vy - uy * vx;
        if (Math.abs(det) < 0.01F) return;
        float mx = Math.min(0, Math.min(ux, Math.min(vx, ux + vx))), Mx = Math.max(0, Math.max(ux, Math.max(vx, ux + vx)));
        float my = Math.min(0, Math.min(uy, Math.min(vy, uy + vy))), My = Math.max(0, Math.max(uy, Math.max(vy, uy + vy)));
        int x0 = Math.max(this.cx0, (int)Math.floor(ax + mx)), x1 = Math.min(this.cx1, (int)Math.ceil(ax + Mx));
        int y0 = Math.max(this.cy0, (int)Math.floor(ay + my)), y1 = Math.min(this.cy1, (int)Math.ceil(ay + My));
        for (int yy = y0; yy < y1; yy++) {
            for (int xx = x0; xx < x1; xx++) {
                float rx = xx + 0.5F - ax, ry = yy + 0.5F - ay;
                float u = (rx * vy - ry * vx) / det, v = (ry * ux - rx * uy) / det;
                if (u < 0 || v < 0 || u >= 1 || v >= 1) continue;
                int col = src[(int)(v * sh) * sw + (int)(u * sw)];
                int al = (int)((col >>> 24) * alpha);
                if (this.tint != 0xFFFFFFFF) col = Mc.times(col, this.tint);
                if (this.dim < 1) col = mix(col, col & 0xFF000000, 1 - this.dim);
                if (al > 0) this.px[yy * this.w + xx] = over(this.px[yy * this.w + xx], col, al);
            }
        }
    }

    public void pic(Scene3D.Tex t, float x, float y, float dw, float dh) {
        this.picture(t.px(), t.w(), t.h(), x, y, dw, dh, 1);
    }

    public void pic(Scene3D.Tex t, float x, float y, float dw, float dh, float alpha) {
        this.picture(t.px(), t.w(), t.h(), x, y, dw, dh, alpha);
    }

    public void shaded(Scene3D.Tex t, float x, float y, float dw, float dh, float light) {
        this.pic(t, x, y, dw, dh);
        if (light < 1) this.rect(x, y, dw, dh, alpha(0, 1 - light));
    }

    public void tile(Scene3D.Tex t, float x, float y, float tw, float th, float size, float offX, float offY) {
        int x0 = Math.max(this.cx0, Math.round(this.a * x + this.e)), x1 = Math.min(this.cx1, Math.round(this.a * (x + tw) + this.e));
        int y0 = Math.max(this.cy0, Math.round(this.d * y + this.f)), y1 = Math.min(this.cy1, Math.round(this.d * (y + th) + this.f));
        float u0 = this.a * x + this.e - offX * this.a, v0 = this.d * y + this.f - offY * this.d;
        float ku = t.w() / (size * this.a), kv = t.w() / (size * this.d);
        int[] src = t.px();
        for (int yy = y0; yy < y1; yy++) {
            int row = Math.floorMod((int)Math.floor((yy + 0.5F - v0) * kv), t.h()) * t.w();
            for (int xx = x0; xx < x1; xx++) {
                int col = src[row + Math.floorMod((int)Math.floor((xx + 0.5F - u0) * ku), t.w())];
                if (col >>> 24 > 0) this.px[yy * this.w + xx] = over(this.px[yy * this.w + xx], col, col >>> 24);
            }
        }
    }

    public void tile(Scene3D.Tex t, float x, float y, float tw, float th, float size) {
        this.tile(t, x, y, tw, th, size, 0, 0);
    }

    public void slices(Scene3D.Tex t, int of, float x, float y, float dw, float dh, int edge) {
        float s = t.w() / (float)of;
        int sw = of, sh = Math.round(t.h() / s);
        float ex = Math.min(edge, dw / 2), ey = Math.min(edge, dh / 2);
        for (int j = 0; j < 3; j++) {
            float top = j == 0 ? 0 : j == 1 ? ey : dh - ey, tall = j == 1 ? dh - 2 * ey : ey;
            float sy = j == 0 ? 0 : j == 1 ? edge : sh - ey, sth = j == 1 ? sh - 2 * edge : ey;
            for (int i = 0; i < 3; i++) {
                float left = i == 0 ? 0 : i == 1 ? ex : dw - ex, wide = i == 1 ? dw - 2 * ex : ex;
                float sx = i == 0 ? 0 : i == 1 ? edge : sw - ex, stw = i == 1 ? sw - 2 * edge : ex;
                this.repeat(t, s, sx, sy, stw, sth, x + left, y + top, wide, tall);
            }
        }
    }

    private void repeat(Scene3D.Tex t, float s, float sx, float sy, float sw, float sh, float x, float y, float dw, float dh) {
        if (dw <= 0 || dh <= 0 || sw <= 0 || sh <= 0) return;
        int x0 = Math.max(this.cx0, Math.round(this.a * x + this.e)), x1 = Math.min(this.cx1, Math.round(this.a * (x + dw) + this.e));
        int y0 = Math.max(this.cy0, Math.round(this.d * y + this.f)), y1 = Math.min(this.cy1, Math.round(this.d * (y + dh) + this.f));
        float ox = this.a * x + this.e, oy = this.d * y + this.f;
        for (int yy = y0; yy < y1; yy++) {
            float v = (yy + 0.5F - oy) / this.d;
            int row = Math.min(t.h() - 1, Math.max(0, (int)((sy + v % sh) * s))) * t.w();
            for (int xx = x0; xx < x1; xx++) {
                float u = (xx + 0.5F - ox) / this.a;
                int col = t.px()[row + Math.min(t.w() - 1, Math.max(0, (int)((sx + u % sw) * s)))];
                if (col >>> 24 > 0) this.px[yy * this.w + xx] = over(this.px[yy * this.w + xx], col, col >>> 24);
            }
        }
    }

    private int letter(float size) {
        return Math.max(1, Math.round(size / 7 * (float)Math.hypot(this.a, this.b)));
    }

    public float textWidth(String s, float size) {
        return Font.width(s) * this.letter(size) / (float)Math.hypot(this.a, this.b);
    }

    public void text(String s, float x, float y, float size, int col) {
        int bright = Math.max(col >> 16 & 255, Math.max(col >> 8 & 255, col & 255));
        this.text(s, x, y, size, col, bright > 110);
    }

    public void text(String s, float x, float y, float size, int col, boolean shadow) {
        int k = this.letter(size), X = Math.round(this.a * x + this.c * y + this.e), Y = Math.round(this.b * x + this.d * y + this.f);
        if (shadow) Font.draw(this, s, X + k, Y + k, k, col & 0xFF000000 | (col & 0xFCFCFC) >> 2);
        Font.draw(this, s, X, Y, k, col);
    }

    public void textMid(String s, float x, float y, float size, int col) {
        this.text(s, x - this.textWidth(s, size) / 2, y, size, col);
    }

    public void textMidInk(String s, float x, float y, int col) {
        this.text(s, x - this.textWidth(s, 4.67F) / 2, y, 4.67F, col, false);
    }

    public void label(String s, float x, float y, float size, int col) {
        int k = this.letter(size), edge = col & 0xFF000000;
        x -= this.textWidth(s, size) / 2;
        int X = Math.round(this.a * x + this.c * y + this.e), Y = Math.round(this.b * x + this.d * y + this.f);
        Font.draw(this, s, X + k, Y, k, edge);
        Font.draw(this, s, X - k, Y, k, edge);
        Font.draw(this, s, X, Y + k, k, edge);
        Font.draw(this, s, X, Y - k, k, edge);
        Font.draw(this, s, X, Y, k, col);
    }

    void dotAt(int x, int y, int col, int al) {
        if (x < this.cx0 || y < this.cy0 || x >= this.cx1 || y >= this.cy1) return;
        int i = y * this.w + x;
        this.px[i] = over(this.px[i], col, al);
    }

    public static int mix(int p, int q, float t) {
        if (t <= 0) return p;
        if (t >= 1) return q;
        int n = (int)(t * 256), m = 256 - n;
        return ((p >>> 24) * m + (q >>> 24) * n >> 8) << 24 | ((p >> 16 & 255) * m + (q >> 16 & 255) * n >> 8) << 16
            | ((p >> 8 & 255) * m + (q >> 8 & 255) * n >> 8) << 8 | (p & 255) * m + (q & 255) * n >> 8;
    }

    public static int light(int col, float t) {
        return mix(col, col & 0xFF000000 | 0xFFFFFF, t);
    }

    public static int dark(int col, float t) {
        return mix(col, col & 0xFF000000, t);
    }

    public static int alpha(int col, float al) {
        return Math.max(0, Math.min(255, Math.round(al * 255))) << 24 | col & 0xFFFFFF;
    }

    static int over(int dst, int col, int cov) {
        if (cov >= 255) return col | 0xFF000000;
        if (cov <= 0) return dst;
        int da = dst >>> 24;
        if (da == 255) {
            int m = 255 - cov;
            int r = (col >> 16 & 255) * cov + (dst >> 16 & 255) * m, g = (col >> 8 & 255) * cov + (dst >> 8 & 255) * m;
            int bl = (col & 255) * cov + (dst & 255) * m;
            return 0xFF000000 | (r * 257 + 32768 >> 16) << 16 | (g * 257 + 32768 >> 16) << 8 | bl * 257 + 32768 >> 16;
        }
        float ca = cov / 255F, out = ca + da / 255F * (1 - ca);
        float p = ca / out, q = 1 - p;
        return Math.round(out * 255) << 24 | (int)((col >> 16 & 255) * p + (dst >> 16 & 255) * q) << 16
            | (int)((col >> 8 & 255) * p + (dst >> 8 & 255) * q) << 8 | (int)((col & 255) * p + (dst & 255) * q);
    }
}
