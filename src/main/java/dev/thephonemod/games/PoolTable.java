package dev.thephonemod.games;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

// Sixteen balls on a table, 0 is the cue ball. Lengths are phone pixels, y points down.
public final class PoolTable {
    public static final float W = 102.0F;
    public static final float H = 204.0F;
    public static final float R = 4.3F;
    public static final float TOP_SPEED = 640.0F;
    public static final float HEAD = H * 0.75F;
    private static final float FOOT = H * 0.26F;
    private static final float CORNER = 12.4F;
    private static final float SIDE = 9.8F;
    private static final float GRAVITY = 800.0F;
    private static final float SLIDE = 0.2F * GRAVITY;
    public static final float[][] POCKETS = {
        {-2.5F, -2.5F, 7.0F}, {W + 2.5F, -2.5F, 7.0F}, {-5.4F, H / 2, 6.9F}, {W + 5.4F, H / 2, 6.9F}, {-2.5F, H + 2.5F, 7.0F}, {W + 2.5F, H + 2.5F, 7.0F}
    };
    private static final float[][] RAILS = rails();

    public enum What {
        CLACK,
        RAIL,
        POCKET
    }

    public record Heard(What what, int ball, float x, float y, float force) {
    }

    public final float[] x = new float[16];
    public final float[] y = new float[16];
    public final float[] vx = new float[16];
    public final float[] vy = new float[16];
    public final float[] wx = new float[16];
    public final float[] wy = new float[16];
    public final float[] wz = new float[16];
    public final boolean[] in = new boolean[16];
    // null while a bot only tries out a shot
    public List<Heard> heard;
    public int firstHit;
    public boolean railAfter;
    public final List<Integer> fell = new ArrayList<>();
    private final boolean[] moving = new boolean[16];
    private boolean any;

    private static float[][] rails() {
        List<float[]> all = new ArrayList<>();
        for (int side = 0; side < 2; side++) {
            float edge = side == 0 ? 0 : W;
            float out = side == 0 ? -1 : 1;
            for (int half = 0; half < 2; half++) {
                float a = half == 0 ? CORNER : H / 2 + SIDE;
                float b = half == 0 ? H / 2 - SIDE : H - CORNER;
                float da = half == 0 ? -6.0F : -2.6F;
                float db = half == 0 ? 2.6F : 6.0F;
                all.add(new float[]{edge, a, edge, b});
                all.add(new float[]{edge, a, edge + out * 7.5F, a + da});
                all.add(new float[]{edge, b, edge + out * 7.5F, b + db});
            }

            float end = side == 0 ? 0 : H;
            all.add(new float[]{CORNER, end, W - CORNER, end});
            all.add(new float[]{CORNER, end, CORNER - 6.0F, end + out * 7.5F});
            all.add(new float[]{W - CORNER, end, W - CORNER + 6.0F, end + out * 7.5F});
        }

        return all.toArray(new float[0][]);
    }

    public PoolTable() {
    }

    public PoolTable(PoolTable o) {
        for (int i = 0; i < 16; i++) {
            this.x[i] = o.x[i];
            this.y[i] = o.y[i];
            this.in[i] = o.in[i];
        }
    }

    public void rack(Random random) {
        int[] order = {1, 2, 3, 4, 5, 6, 7, 9, 10, 11, 12, 13, 14, 15};
        for (int i = order.length - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int t = order[i];
            order[i] = order[j];
            order[j] = t;
        }

        // the two corners at the back are never of the same kind
        if (order[9] < 8 == order[13] < 8) {
            for (int i = 0; i < 9; i++) {
                if (order[i] < 8 != order[13] < 8) {
                    int t = order[i];
                    order[i] = order[9];
                    order[9] = t;
                    break;
                }
            }
        }

        int n = 0;
        float gap = R * 2 + 0.08F;
        for (int row = 0; row < 5; row++) {
            for (int i = 0; i <= row; i++) {
                int ball = row == 2 && i == 1 ? 8 : order[n++];
                this.x[ball] = W / 2 + (i - row / 2.0F) * gap + (random.nextFloat() - 0.5F) * 0.05F;
                this.y[ball] = FOOT - row * gap * 0.866F + (random.nextFloat() - 0.5F) * 0.03F;
                this.in[ball] = false;
            }
        }

        this.x[0] = W / 2;
        this.y[0] = HEAD;
        this.in[0] = false;
        this.stop();
    }

    public void stop() {
        for (int i = 0; i < 16; i++) {
            this.vx[i] = this.vy[i] = this.wx[i] = this.wy[i] = this.wz[i] = 0;
        }

        this.any = false;
    }

    public boolean free(int ball, float px, float py) {
        if (px < R || py < R || px > W - R || py > H - R) {
            return false;
        }

        for (int i = 0; i < 16; i++) {
            if (i != ball && !this.in[i] && sq(px - this.x[i]) + sq(py - this.y[i]) < sq(R * 2 + 0.1F)) {
                return false;
            }
        }

        return true;
    }

    public void spot(int ball) {
        this.in[ball] = false;
        this.x[ball] = W / 2;
        this.y[ball] = ball == 0 ? HEAD : FOOT;
        for (int i = 1; !this.free(ball, this.x[ball], this.y[ball]) && i < 200; i++) {
            this.x[ball] = W / 2 + (i % 5 - 2) * R;
            this.y[ball] = (ball == 0 ? HEAD : FOOT) + (i % 2 == 0 ? 1 : -1) * i * 0.5F;
        }
    }

    // side and top go from -1 to 1: where the stick hits the cue ball
    public void shoot(float angle, float power, float side, float top) {
        float dx = (float)Math.cos(angle);
        float dy = (float)Math.sin(angle);
        float v = power * TOP_SPEED;
        this.vx[0] = dx * v;
        this.vy[0] = dy * v;
        float spin = 1.25F * v / R;
        this.wx[0] = -dy * spin * top;
        this.wy[0] = dx * spin * top;
        this.wz[0] = -spin * side;
        this.firstHit = 0;
        this.railAfter = false;
        this.fell.clear();
        this.any = true;
    }

    public boolean moving() {
        return this.any;
    }

    public void run(float seconds) {
        while (seconds > 1.0E-5F && this.any) {
            float fast = 0;
            for (int i = 0; i < 16; i++) {
                if (!this.in[i]) {
                    fast = Math.max(fast, this.vx[i] * this.vx[i] + this.vy[i] * this.vy[i]);
                }
            }

            float dt = Math.min(seconds, Math.min(1 / 240.0F, 1.0F / Math.max(1, (float)Math.sqrt(fast))));
            this.step(dt);
            seconds -= dt;
        }
    }

    private void step(float dt) {
        this.any = false;
        for (int i = 0; i < 16; i++) {
            this.moving[i] = !this.in[i] && this.roll(i, dt);
            this.any |= this.moving[i];
        }

        for (int i = 0; i < 16; i++) {
            if (this.moving[i]) {
                this.rails(i);
                this.pockets(i);
            }
        }

        for (int i = 0; i < 15; i++) {
            for (int j = i + 1; j < 16; j++) {
                if ((this.moving[i] || this.moving[j]) && !this.in[i] && !this.in[j]) {
                    this.hit(i, j);
                }
            }
        }
    }

    // a ball slides until its spin has caught up with it, and rolls from then on
    private boolean roll(int i, float dt) {
        float v = (float)Math.hypot(this.vx[i], this.vy[i]);
        float ux = this.vx[i] - R * this.wy[i];
        float uy = this.vy[i] + R * this.wx[i];
        float slip = (float)Math.hypot(ux, uy);
        if (v < 1.5F && slip < 6 && Math.abs(this.wz[i]) < 40) {
            this.vx[i] = this.vy[i] = this.wx[i] = this.wy[i] = this.wz[i] = 0;
            return false;
        }

        if (slip > 3.5F * SLIDE * dt) {
            float a = SLIDE * dt;
            ux /= slip;
            uy /= slip;
            this.vx[i] -= a * ux;
            this.vy[i] -= a * uy;
            this.wx[i] -= 2.5F * a / R * uy;
            this.wy[i] += 2.5F * a / R * ux;
        } else {
            float a = Math.min(v, (21.0F + v * 0.19F) * dt);
            if (v > 0) {
                this.vx[i] -= this.vx[i] / v * a;
                this.vy[i] -= this.vy[i] / v * a;
            }

            this.wy[i] = this.vx[i] / R;
            this.wx[i] = -this.vy[i] / R;
        }

        this.wz[i] -= Math.signum(this.wz[i]) * Math.min(Math.abs(this.wz[i]), 45.0F * dt);
        this.x[i] += this.vx[i] * dt;
        this.y[i] += this.vy[i] * dt;
        return true;
    }

    private void rails(int i) {
        if (this.x[i] > R && this.x[i] < W - R && this.y[i] > R && this.y[i] < H - R) {
            return;
        }

        for (float[] s : RAILS) {
            float ex = s[2] - s[0];
            float ey = s[3] - s[1];
            float t = Math.max(0, Math.min(1, ((this.x[i] - s[0]) * ex + (this.y[i] - s[1]) * ey) / (ex * ex + ey * ey)));
            float nx = this.x[i] - s[0] - ex * t;
            float ny = this.y[i] - s[1] - ey * t;
            float d = (float)Math.hypot(nx, ny);
            if (d >= R || d < 1.0E-4F) {
                continue;
            }

            nx /= d;
            ny /= d;
            this.x[i] += nx * (R - d);
            this.y[i] += ny * (R - d);
            float vn = this.vx[i] * nx + this.vy[i] * ny;
            if (vn >= 0) {
                continue;
            }

            float bounce = 1.78F * -vn;
            this.vx[i] += nx * bounce;
            this.vy[i] += ny * bounce;
            float slip = -this.vx[i] * ny + this.vy[i] * nx - R * this.wz[i];
            float most = 0.16F * bounce;
            float j = Math.max(-most, Math.min(most, -slip * 2 / 7));
            this.vx[i] += -ny * j;
            this.vy[i] += nx * j;
            this.wz[i] -= 2.5F * j / R;
            // the cushion takes most of the roll away
            this.wx[i] = this.wx[i] * 0.15F - this.vy[i] / R * 0.6F;
            this.wy[i] = this.wy[i] * 0.15F + this.vx[i] / R * 0.6F;
            if (this.firstHit != 0) {
                this.railAfter = true;
            }

            if (this.heard != null && -vn > 12) {
                this.heard.add(new Heard(What.RAIL, i, this.x[i], this.y[i], -vn));
            }
        }
    }

    private void pockets(int i) {
        for (float[] p : POCKETS) {
            boolean gone = this.x[i] < -9 || this.y[i] < -9 || this.x[i] > W + 9 || this.y[i] > H + 9;
            if (gone || sq(this.x[i] - p[0]) + sq(this.y[i] - p[1]) < p[2] * p[2]) {
                this.in[i] = true;
                this.fell.add(i);
                if (this.heard != null) {
                    this.heard.add(new Heard(What.POCKET, i, this.x[i], this.y[i], (float)Math.hypot(this.vx[i], this.vy[i])));
                }

                this.vx[i] = this.vy[i] = this.wx[i] = this.wy[i] = this.wz[i] = 0;
                return;
            }
        }
    }

    private void hit(int i, int j) {
        float nx = this.x[j] - this.x[i];
        float ny = this.y[j] - this.y[i];
        float d2 = nx * nx + ny * ny;
        if (d2 >= R * R * 4 || d2 == 0) {
            return;
        }

        float d = (float)Math.sqrt(d2);
        nx /= d;
        ny /= d;
        float push = (R * 2 - d) / 2 + 1.0E-4F;
        this.x[i] -= nx * push;
        this.y[i] -= ny * push;
        this.x[j] += nx * push;
        this.y[j] += ny * push;
        if (i == 0 && this.firstHit == 0) {
            this.firstHit = j;
        }

        float vn = (this.vx[i] - this.vx[j]) * nx + (this.vy[i] - this.vy[j]) * ny;
        if (vn <= 0) {
            return;
        }

        float k = vn * 0.975F;
        this.vx[i] -= nx * k;
        this.vy[i] -= ny * k;
        this.vx[j] += nx * k;
        this.vy[j] += ny * k;
        this.any = this.moving[i] = this.moving[j] = true;
        if (this.heard != null && vn > 6) {
            this.heard.add(new Heard(What.CLACK, j, (this.x[i] + this.x[j]) / 2, (this.y[i] + this.y[j]) / 2, vn));
        }
    }

    // is the way from one point to another clear for a ball, apart from the ones named
    public boolean clear(float x0, float y0, float x1, float y1, int skipA, int skipB) {
        float ex = x1 - x0;
        float ey = y1 - y0;
        float len = ex * ex + ey * ey;
        for (int i = 0; i < 16; i++) {
            if (i == skipA || i == skipB || this.in[i]) {
                continue;
            }

            float t = len == 0 ? 0 : Math.max(0, Math.min(1, ((this.x[i] - x0) * ex + (this.y[i] - y0) * ey) / len));
            if (sq(x0 + ex * t - this.x[i]) + sq(y0 + ey * t - this.y[i]) < sq(R * 2 - 0.15F)) {
                return false;
            }
        }

        return true;
    }

    // where a cue ball shot at this angle first touches something: x, y, the ball or -1 for a cushion
    public float[] look(float angle) {
        float dx = (float)Math.cos(angle);
        float dy = (float)Math.sin(angle);
        float far = 999;
        if (dx > 0) {
            far = Math.min(far, (W - R - this.x[0]) / dx);
        }

        if (dx < 0) {
            far = Math.min(far, (R - this.x[0]) / dx);
        }

        if (dy > 0) {
            far = Math.min(far, (H - R - this.y[0]) / dy);
        }

        if (dy < 0) {
            far = Math.min(far, (R - this.y[0]) / dy);
        }

        far = Math.max(0, far);
        int ball = -1;
        for (int i = 1; i < 16; i++) {
            if (this.in[i]) {
                continue;
            }

            float ox = this.x[i] - this.x[0];
            float oy = this.y[i] - this.y[0];
            float along = ox * dx + oy * dy;
            float off = sq(ox * dy - oy * dx);
            if (along <= 0 || off >= R * R * 4) {
                continue;
            }

            float t = along - (float)Math.sqrt(R * R * 4 - off);
            if (t < far) {
                far = Math.max(0, t);
                ball = i;
            }
        }

        return new float[]{this.x[0] + dx * far, this.y[0] + dy * far, ball};
    }

    private static float sq(float v) {
        return v * v;
    }
}
