package dev.thephonemod.games.hd;

public final class Skin {
    public final Scene3D.Tex tex;
    public final boolean slim;

    public Skin(int[] argb, int w, int h, boolean slim) {
        int[] p = argb;
        if (w != 64 || h != 64) p = upgrade(argb, w, h);
        this.tex = new Scene3D.Tex(p, 64, 64);
        this.slim = slim;
    }

    private static int[] upgrade(int[] s, int w, int h) {
        int[] p = new int[64 * 64];
        int step = Math.max(1, w / 64);
        boolean old = h * 2 == w;
        for (int y = 0; y < (old ? 32 : 64); y++) {
            for (int x = 0; x < 64; x++) p[y * 64 + x] = s[Math.min(s.length - 1, y * step * w + x * step)];
        }
        if (old) {
            mirror(p, 0, 16, 16, 48);
            mirror(p, 40, 16, 32, 48);
        }
        return p;
    }

    private static void mirror(int[] p, int sx, int sy, int dx, int dy) {
        int[][] parts = {{4, 0, 4, 4}, {8, 0, 4, 4}, {0, 4, 4, 12}, {4, 4, 4, 12}, {8, 4, 4, 12}, {12, 4, 4, 12}};
        int[] to = {4, 8, 8, 4, 0, 12};
        for (int i = 0; i < parts.length; i++) {
            int[] r = parts[i];
            for (int y = 0; y < r[3]; y++) {
                for (int x = 0; x < r[2]; x++) p[(dy + r[1] + y) * 64 + dx + to[i] + r[2] - 1 - x] = p[(sy + r[1] + y) * 64 + sx + r[0] + x];
            }
        }
    }

    public static final class Pose {
        public float lean, twist, roll, spin, lift, squash = 1;
        public float headNod, headLook;
        public float armR, armL, armOutR = 0.05F, armOutL = 0.05F;
        public float legR, legL, hips, topple;
        public float wings;

        private float mixTo(float a, float b, float t) {
            return a + (b - a) * t;
        }

        public void blend(Pose p, float t) {
            this.lean = mixTo(this.lean, p.lean, t); this.twist = mixTo(this.twist, p.twist, t); this.roll = mixTo(this.roll, p.roll, t);
            this.spin = p.spin; this.lift = mixTo(this.lift, p.lift, t); this.squash = mixTo(this.squash, p.squash, t);
            this.headNod = mixTo(this.headNod, p.headNod, t); this.headLook = mixTo(this.headLook, p.headLook, t);
            this.armR = mixTo(this.armR, p.armR, t); this.armL = mixTo(this.armL, p.armL, t);
            this.armOutR = mixTo(this.armOutR, p.armOutR, t); this.armOutL = mixTo(this.armOutL, p.armOutL, t);
            this.legR = mixTo(this.legR, p.legR, t); this.legL = mixTo(this.legL, p.legL, t);
            this.wings = mixTo(this.wings, p.wings, t);
            this.hips = mixTo(this.hips, p.hips, t); this.topple = mixTo(this.topple, p.topple, t);
        }

        public static Pose run(float phase, float effort) {
            Pose p = new Pose();
            float s = (float)Math.sin(phase);
            p.legR = 1.15F * s * effort;
            p.legL = -1.15F * s * effort;
            p.armR = -1.1F * s * effort;
            p.armL = 1.1F * s * effort;
            p.lean = 0.16F * effort;
            p.twist = 0.1F * s * effort;
            p.headLook = -0.1F * s * effort;
            p.headNod = -0.1F * effort;
            p.lift = 1.1F * Math.abs((float)Math.cos(phase)) * effort;
            return p;
        }

        public static Pose jump(float t) {
            Pose p = new Pose();
            p.legR = 0.75F; p.legL = -0.6F;
            p.armR = -0.8F; p.armL = 0.9F;
            p.armOutR = p.armOutL = 0.3F;
            p.lean = 0.12F;
            return p;
        }

        public static Pose flip(float t) {
            Pose p = new Pose();
            p.armR = p.armL = 1.5F;
            p.legL = p.legR = 1.2F;
            p.spin = (float)(Math.PI * 2 * t * t * (3 - 2 * t));
            return p;
        }

        public static Pose slide(float t) {
            Pose p = new Pose();
            p.lean = -1.2F;
            p.legR = 0.2F; p.legL = 0.05F;
            p.armR = -0.7F; p.armL = 0.9F; p.armOutR = 0.5F; p.armOutL = 0.3F;
            p.headNod = 0.7F;
            p.lift = -9.4F;
            return p;
        }

        public static Pose glide(float time) {
            Pose p = new Pose();
            p.lean = 1.25F + (float)Math.sin(time * 3) * 0.05F;
            p.headNod = -0.8F;
            p.armOutR = p.armOutL = 0.18F;
            p.hips = 1.2F;
            p.wings = 1;
            p.legR = 0.04F; p.legL = -0.04F;
            return p;
        }

        public static Pose idle(float time, boolean wave) {
            Pose p = new Pose();
            float b = (float)Math.sin(time * 1.8F);
            p.armR = 0.05F * b; p.armL = -0.05F * b;
            p.headLook = 0.3F * (float)Math.sin(time * 0.7F);
            if (wave) p.armOutR = 2.5F + 0.3F * (float)Math.sin(time * 9);
            return p;
        }

        public static Pose fall(float t) {
            Pose p = new Pose();
            p.topple = (float)Math.sqrt(Math.min(1, t * 2.2F)) * (float)Math.PI / 2;
            return p;
        }
    }

    public void draw(Scene3D s, Pose p, float x, float y, float z, float yaw, float size, float light) {
        this.draw(s, p, x, y, z, yaw, size, light, null);
    }

    public void draw(Scene3D s, Pose p, float x, float y, float z, float yaw, float size, float light, Scene3D.Tex held) {
        s.push().move(x, y, z).turn(1, yaw).scale(size / 32).turn(2, p.topple).move(0, p.lift, 0);
        if (p.spin != 0) s.move(0, 15, 0).turn(0, p.spin).move(0, -15, 0);
        s.scale(1, p.squash, 1).move(0, 12, 0);
        s.push().turn(0, p.hips);
        this.leg(s, light, true, p.legR);
        this.leg(s, light, false, p.legL);
        s.pop();
        s.turn(0, p.lean).turn(1, p.twist).turn(2, p.roll);
        this.box(s, light, 16, 16, 8, 12, 4, -4, 0, -2, 0);
        this.box(s, light, 16, 32, 8, 12, 4, -4, 0, -2, 0.25F);
        s.push().move(0, 12, 0).turn(1, p.headLook).turn(0, p.headNod);
        this.box(s, light, 0, 0, 8, 8, 8, -4, 0, -4, 0);
        this.box(s, light, 32, 0, 8, 8, 8, -4, 0, -4, 0.5F);
        s.pop();
        if (p.wings > 0.02F) {
            Mob m = Mob.of("elytra").rest();
            m.part("left_wing").turn(0.1F * p.wings, 0, -1.3F * p.wings);
            m.part("right_wing").turn(0.1F * p.wings, 0, 1.3F * p.wings);
            s.push().move(0, 12, 0).turn(1, (float)Math.PI).move(0, 0, 2);
            m.pieces(s, Mc.tex("entity/equipment/wings/elytra|entity/elytra"), light, Scene3D.NORMAL, null);
            s.pop();
        }
        this.arm(s, light, true, p.armR, p.armOutR, held);
        this.arm(s, light, false, p.armL, p.armOutL, null);
        s.pop();
    }

    public void head(Scene3D s, float light) {
        s.push().turn(1, (float)Math.PI).scale(1 / 8F);
        this.box(s, light, 0, 0, 8, 8, 8, -4, -4, -4, 0);
        this.box(s, light, 32, 0, 8, 8, 8, -4, -4, -4, 0.35F);
        s.pop();
    }

    private void leg(Scene3D s, float light, boolean right, float swing) {
        s.push().move(right ? 1.9F : -1.9F, 0, 0).turn(0, -swing);
        this.box(s, light, right ? 0 : 16, right ? 16 : 48, 4, 12, 4, -2, -12, -2, 0);
        this.box(s, light, 0, right ? 32 : 48, 4, 12, 4, -2, -12, -2, 0.25F);
        s.pop();
    }

    private void arm(Scene3D s, float light, boolean right, float swing, float out, Scene3D.Tex held) {
        int w = this.slim ? 3 : 4;
        float x0 = right ? -1 : 1 - w;
        s.push().move(right ? 5 : -5, 10, 0).turn(2, right ? out : -out).turn(0, -swing);
        this.box(s, light, right ? 40 : 32, right ? 16 : 48, w, 12, 4, x0, -10, -2, 0);
        this.box(s, light, right ? 40 : 48, right ? 32 : 48, w, 12, 4, x0, -10, -2, 0.25F);
        if (held != null) {
            s.move(1, -9.5F, 1).turn(1, (float)-Math.PI / 2).turn(2, -0.9F).move(5.2F, 4.6F, 0);
            s.item(held, light, Scene3D.NORMAL, 14);
        }
        s.pop();
    }

    private void box(Scene3D s, float light, int u, int v, int w, int h, int d, float x, float y, float z, float grow) {
        float x0 = x - grow, y0 = y - grow, z0 = z - grow, x1 = x + w + grow, y1 = y + h + grow, z1 = z + d + grow;
        Scene3D.Tex t = this.tex;
        int n = Scene3D.NORMAL;
        s.skin(t, 64, 64, light, n, Scene3D.EAST, x0, y0, z0, x1, y1, z1, u, v + d, d, h);
        s.skin(t, 64, 64, light, n, Scene3D.BACK, x0, y0, z0, x1, y1, z1, u + d, v + d, w, h);
        s.skin(t, 64, 64, light, n, Scene3D.WEST, x0, y0, z0, x1, y1, z1, u + d + w, v + d, d, h);
        s.skin(t, 64, 64, light, n, Scene3D.FRONT, x0, y0, z0, x1, y1, z1, u + 2 * d + w, v + d, w, h);
        s.skin(t, 64, 64, light, n, Scene3D.TOP, x0, y0, z0, x1, y1, z1, u + d + w, v + d, -w, -d);
        s.skin(t, 64, 64, light, n, Scene3D.BOTTOM, x0, y0, z0, x1, y1, z1, u + d + 2 * w, v, -w, d);
    }

    public static Skin plain() {
        Scene3D.Tex t = Mc.tex("entity/player/wide/steve");
        if (plain == null || steve != t) {
            steve = t;
            plain = new Skin(t.px(), t.w(), t.h(), false);
        }
        return plain;
    }

    private static Skin plain;
    private static Scene3D.Tex steve;
}
