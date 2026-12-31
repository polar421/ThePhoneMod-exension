package dev.thephonemod.games.hd;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Mob {
    public static final class Part {
        final String name;
        final float x, y, z, rx, ry, rz;
        final List<float[]> boxes = new ArrayList<>();
        final List<Part> kids = new ArrayList<>();
        public float ax, ay, az, dx, dy, dz, size = 1;
        public boolean hide;

        Part(String name, float[] p) {
            this.name = name;
            this.x = p[0]; this.y = p[1]; this.z = p[2]; this.rx = p[3]; this.ry = p[4]; this.rz = p[5];
        }

        public void turn(float ax, float ay, float az) {
            this.ax = ax; this.ay = ay; this.az = az;
        }
    }

    private static final Map<String, Mob> ALL = new HashMap<>();
    private final Part root;
    private final Map<String, Part> parts = new HashMap<>();
    private final float tw;

    private Mob(Part root, float tw) {
        this.root = root;
        this.tw = tw;
    }

    static {
        Part[] path = new Part[12];
        Mob mob = null;
        for (String line : boxes().split("\n")) {
            String[] cut = line.split(" \\| "), w = cut[0].trim().split(" ");
            if (w[0].equals("@")) {
                Part r = new Part("", new float[6]);
                ALL.put(w[1], mob = new Mob(r, Float.parseFloat(w[2])));
                path[0] = r;
                continue;
            }
            float[] p = new float[6];
            for (int i = 2; i < w.length; i++) p[i - 2] = Float.parseFloat(w[i]);
            Part part = new Part(w[1], p);
            for (int i = 1; i < cut.length; i++) {
                String[] n = cut[i].trim().split(" ");
                float[] b = new float[10];
                for (int j = 0; j < n.length; j++) b[j] = Float.parseFloat(n[j]);
                part.boxes.add(b);
            }
            int d = Integer.parseInt(w[0]);
            path[d].kids.add(part);
            path[d + 1] = part;
            mob.parts.put(w[1], part);
        }
    }

    public static Mob of(String model) {
        return ALL.get(model);
    }

    public Part part(String name) {
        Part p = this.parts.get(name);
        return p != null ? p : new Part(name, new float[6]);
    }

    public Mob rest() {
        for (Part p : this.parts.values()) {
            p.ax = p.ay = p.az = p.dx = p.dy = p.dz = 0;
            p.size = 1;
            p.hide = false;
        }
        return this;
    }

    public void draw(Scene3D s, Scene3D.Tex t, float light, int mode, Scene3D.Tex held) {
        s.push().scale(1 / 16F).move(0, 24, 0);
        this.pieces(s, t, light, mode, held);
        s.pop();
    }

    void pieces(Scene3D s, Scene3D.Tex t, float light, int mode, Scene3D.Tex held) {
        for (Part p : this.root.kids) this.draw(s, p, t, light, mode, held);
    }

    // the boxes are measured with y pointing down, as the game stores them, so heights and two of the turns are flipped
    private void draw(Scene3D s, Part p, Scene3D.Tex t, float light, int mode, Scene3D.Tex held) {
        if (p.hide) return;
        // some pictures got taller in newer versions
        float th = this.tw * t.h() / t.w();
        s.push().move(p.x + p.dx, -p.y - p.dy, p.z + p.dz).turn(2, -p.rz - p.az).turn(1, p.ry + p.ay).turn(0, -p.rx - p.ax);
        if (p.size != 1) s.scale(p.size);
        for (float[] b : p.boxes) {
            float g = b[8], w = b[3], h = b[4], d = b[5], u = b[6], v = b[7];
            float x0 = b[0] - g, x1 = b[0] + w + g, y1 = -b[1] + g, y0 = -b[1] - h - g, z0 = b[2] - g, z1 = b[2] + d + g;
            boolean m = b[9] != 0;
            int f = m ? -1 : 1;
            float fw = m ? w : 0, fd = m ? d : 0;
            if (h != 0 && d != 0) {
                s.skin(t, this.tw, th, light, mode, m ? Scene3D.EAST : Scene3D.WEST, x0, y0, z0, x1, y1, z1, u + fd, v + d, d * f, h);
                if (w != 0) s.skin(t, this.tw, th, light, mode, m ? Scene3D.WEST : Scene3D.EAST, x0, y0, z0, x1, y1, z1, u + d + w + fd, v + d, d * f, h);
            }
            if (w != 0 && h != 0) {
                s.skin(t, this.tw, th, light, mode, Scene3D.FRONT, x0, y0, z0, x1, y1, z1, u + d + fw, v + d, w * f, h);
                if (d != 0) s.skin(t, this.tw, th, light, mode, Scene3D.BACK, x0, y0, z0, x1, y1, z1, u + 2 * d + w + fw, v + d, w * f, h);
            }
            if (w != 0 && d != 0) {
                s.skin(t, this.tw, th, light, mode, Scene3D.TOP, x0, y0, z0, x1, y1, z1, u + d + fw, v, w * f, d);
                if (h != 0) s.skin(t, this.tw, th, light, mode, Scene3D.BOTTOM, x0, y0, z0, x1, y1, z1, u + d + w + fw, v + d, w * f, -d);
            }
        }
        if (held != null && p.name.equals("right_arm")) {
            s.push().move(-1, -9.5F, -1).turn(1, (float)Math.PI / 2).turn(2, -0.9F).move(5.2F, 4.6F, 0);
            s.item(held, light, Scene3D.NORMAL, 14);
            s.pop();
        }
        for (Part k : p.kids) this.draw(s, k, t, light, mode, held);
        s.pop();
    }

    public static final class Act {
        public float walk, speed;
        public float swing;
        public float time;
        public float headYaw, headPitch;
        public Scene3D.Tex held;
        public boolean aims;
        public int mode = Scene3D.NORMAL;
    }

    private static float cos(float a) {
        return (float)Math.cos(a);
    }

    private static float sin(float a) {
        return (float)Math.sin(a);
    }

    private static float saw(float a, float every) {
        return (Math.abs(a % every - every * 0.5F) - every * 0.25F) / (every * 0.25F);
    }

    public static void draw(Scene3D s, String kind, Scene3D.Tex t, Act a, float light) {
        Mob m = of(kind).rest();
        float w = a.walk * 0.6662F, amt = a.speed, age = a.time * 20, pi = (float)Math.PI;
        float leg = cos(w) * 1.4F * amt, gel = cos(w + pi) * 1.4F * amt;
        float hit = a.swing <= 0 ? 0 : sin((1 - (float)Math.pow(1 - a.swing, 4)) * pi), hit2 = a.swing <= 0 ? 0 : sin(a.swing * pi);
        Part head = m.part("head"), ra = m.part("right_arm"), la = m.part("left_arm"), rl = m.part("right_leg"), ll = m.part("left_leg");
        head.turn(a.headPitch, a.headYaw, 0);
        float sway = cos(age * 0.09F) * 0.05F + 0.05F, nod = sin(age * 0.067F) * 0.05F;
        switch (kind) {
            case "zombie", "armor", "piglin", "skeleton", "enderman", "evoker", "vindicator", "pillager" -> {
                rl.ax = leg;
                ll.ax = gel;
                ra.ax = gel / 1.4F;
                la.ax = leg / 1.4F;
                if (kind.equals("enderman")) {
                    for (Part p : new Part[]{rl, ll, ra, la}) p.ax = Math.max(-0.4F, Math.min(0.4F, p.ax * 0.5F));
                    ra.ax -= hit * 1.6F;
                    la.ax -= hit * 1.6F;
                    if (a.swing > 0) {
                        head.dy = -4;
                    }
                } else if (kind.equals("zombie") || kind.equals("armor")) {
                    ra.turn(-pi / 2 - hit * 1.2F + hit2 * 0.4F + nod, -(0.1F - hit * 0.6F), sway);
                    la.turn(-pi / 2 - hit * 1.2F + hit2 * 0.4F - nod, 0.1F - hit * 0.6F, -sway);
                } else if (a.aims) {
                    ra.turn(-pi / 2 + a.headPitch, -0.1F, 0);
                    la.turn(-pi / 2 + a.headPitch, 0.5F, 0);
                } else {
                    ra.az = sway;
                    la.az = -sway;
                    if (a.held != null) ra.ax = ra.ax * 0.5F - pi / 10;
                    ra.ax -= hit * 1.4F + hit2 * 0.6F;
                    ra.ay -= hit * 0.4F;
                    m.part("body").ay = sin((float)Math.sqrt(Math.max(0, a.swing)) * pi * 2) * 0.2F;
                }
                m.part("arms").hide = true;
                m.part("hat").hide = kind.equals("evoker") || kind.equals("vindicator") || kind.equals("pillager");
            }
            case "creeper", "pig" -> {
                m.part("right_hind_leg").ax = m.part("left_front_leg").ax = leg;
                m.part("left_hind_leg").ax = m.part("right_front_leg").ax = gel;
            }
            case "spider" -> {
                String[] rows = {"hind", "middle_hind", "middle_front", "front"};
                for (int i = 0; i < 4; i++) {
                    float at = i == 1 ? pi : i == 2 ? pi / 2 : i == 3 ? pi * 1.5F : 0;
                    float yaw = -cos(w * 2 + at) * 0.4F * amt, lift = Math.abs(sin(w + at) * 0.4F) * amt;
                    Part r = m.part("right_" + rows[i] + "_leg"), l = m.part("left_" + rows[i] + "_leg");
                    r.ay = yaw; l.ay = -yaw; r.az = lift; l.az = -lift;
                }
                head.dz = -hit2 * 3;
            }
            case "iron_golem" -> {
                float q = saw(a.walk, 13) * amt;
                rl.ax = -1.5F * q;
                ll.ax = 1.5F * q;
                if (a.swing > 0) {
                    ra.ax = la.ax = -2 + 1.5F * saw((1 - a.swing) * 10, 10);
                } else {
                    ra.ax = -0.2F * amt + 1.5F * q;
                    la.ax = -0.2F * amt - 1.5F * q;
                }
            }
            case "copper_golem" -> {
                rl.ax = leg * 0.6F;
                ll.ax = gel * 0.6F;
                ra.ax = gel * 0.5F - hit * 1.8F;
                la.ax = leg * 0.5F - hit * 1.8F;
            }
            case "bee" -> {
                float f = cos(age * 2.1F) * pi * 0.15F;
                m.part("right_wing").az = f;
                m.part("left_wing").az = -f;
                for (String l : new String[]{"front_legs", "middle_legs", "back_legs"}) m.part(l).ax = pi / 4;
                m.part("bone").dy = -cos(age * 0.18F) * 0.9F;
                m.part("bone").ax = 0.1F + cos(age * 0.18F) * pi * 0.025F + hit2 * 0.9F;
                m.part("right_antenna").ax = m.part("left_antenna").ax = cos(age * 0.18F) * pi * 0.03F;
            }
            case "villager", "witch" -> {
                rl.ax = leg * 0.5F;
                ll.ax = gel * 0.5F;
                if (a.aims) m.part("nose").turn(-0.9F, 0, 0);
                else if (kind.equals("witch")) m.part("nose").turn(sin(age * 0.05F) * 0.08F, 0, cos(age * 0.05F) * 0.045F);
            }
            case "allay", "vex" -> {
                float f = cos(age * (kind.equals("vex") ? 0.8F : 0.35F) * 2) * 0.35F;
                m.part("body").ax = 0.15F + 0.35F * amt;
                float spread = kind.equals("vex") ? 0.47F : 0.785F;
                m.part("right_wing").ay = -spread - f;
                m.part("left_wing").ay = spread + f;
                m.part("right_wing").ax = m.part("left_wing").ax = 0.25F;
                ra.turn(-0.3F * amt - hit * 2, 0, 0.35F + sway);
                la.turn(-0.3F * amt - hit * 0.5F, 0, -0.35F - sway);
                m.part("root").dy = cos(age * 0.12F) * 0.8F;
            }
            case "phantom" -> {
                float f = age * 0.13F * 1.6F;
                float up = cos(f) * 0.28F;
                m.part("left_wing_base").az = m.part("left_wing_tip").az = up;
                m.part("right_wing_base").az = m.part("right_wing_tip").az = -up;
                m.part("tail_base").ax = m.part("tail_tip").ax = -(5 + cos(f * 2) * 5) * pi / 180;
                m.part("body").ax = hit2 * 0.8F;
            }
            case "breeze" -> {
                m.part("rods").ay = age * 0.25F;
                m.part("eyes").hide = true;
                m.part("body").dy = cos(age * 0.12F);
                head.ax += -hit2 * 0.4F;
            }
            case "silverfish" -> {
                for (int i = 0; i < 7; i++) {
                    Part p = m.part("segment" + i);
                    p.ay = cos(age * 0.9F + i * 0.15F * pi) * pi * 0.05F * (1 + Math.abs(i - 2));
                    p.dx = sin(age * 0.9F + i * 0.15F * pi) * pi * 0.2F * Math.abs(i - 2);
                }
                for (int i = 0; i < 3; i++) {
                    Part p = m.part("layer" + i), q = m.part("segment" + (i == 0 ? 2 : i == 1 ? 4 : 1));
                    p.ay = q.ay;
                    p.dx = i == 0 ? 0 : q.dx;
                }
            }
            case "ender_dragon" -> {
                float f = a.time * 3.4F;
                for (int i = -1; i <= 1; i += 2) {
                    Part wing = m.part(i < 0 ? "right_wing" : "left_wing"), tip = m.part(i < 0 ? "right_wing_tip" : "left_wing_tip");
                    wing.turn(0.125F - cos(f) * 0.2F, -0.25F * i, -(sin(f) + 0.125F) * 0.8F * i);
                    tip.az = (sin(f + 2) + 0.5F) * 0.75F * i;
                }
                m.part("jaw").ax = a.swing > 0 ? hit2 * 0.75F : (sin(f) + 1) * 0.1F;
                for (int i = 0; i < 5; i++) m.part("neck" + i).dy = sin(f * 0.5F + i * 0.4F) * 2 * (i + 1) / 5;
                head.dy = sin(f * 0.5F + 2) * 2;
                for (int i = 0; i < 12; i++) {
                    m.part("tail" + i).dy = sin(f * 0.5F - i * 0.45F) * (1 + i * 0.6F);
                    m.part("tail" + i).dx = cos(f * 0.35F - i * 0.35F) * i * 0.9F;
                }
            }
            case "ravager" -> {
                m.part("right_hind_leg").ax = m.part("left_front_leg").ax = cos(w) * 0.4F * amt;
                m.part("left_hind_leg").ax = m.part("right_front_leg").ax = cos(w + pi) * 0.4F * amt;
                m.part("mouth").ax = 0.12F + hit2 * 0.6F;
                m.part("neck").ax = hit2 * 0.25F;
            }
            case "chicken" -> {
                rl.ax = leg;
                ll.ax = gel;
            }
            case "cat" -> {
                m.part("right_hind_leg").ax = leg * 0.7F;
                m.part("left_hind_leg").ax = gel * 0.7F;
                m.part("right_front_leg").ax = gel * 0.7F;
                m.part("left_front_leg").ax = leg * 0.7F;
            }
            case "blaze" -> {
                for (int i = 0; i < 12; i++) {
                    int ring = i / 4;
                    float at = (ring == 0 ? -0.1F : ring == 1 ? 0.03F : -0.05F) * pi * age + (ring == 0 ? 0 : ring == 1 ? pi / 4 : 0.47F) + i % 4 * pi / 2;
                    Part p = m.part("part" + i);
                    float r = 9 - ring * 2;
                    p.dx = cos(at) * r - p.x;
                    p.dz = sin(at) * r - p.z;
                    p.dy = (ring == 0 ? -2 : ring == 1 ? 2 : 11) + cos((i * (ring == 2 ? 1.5F : 2) + age) * (ring == 2 ? 0.5F : 0.25F)) - p.y;
                }
            }
            case "magma_cube" -> {
                for (int i = 0; i < 8; i++) m.part("cube" + i).dy = -(4 - i) * hit2 * 1.7F;
            }
            case "guardian" -> {
                m.part("tail0").ay = sin(age * 0.2F) * pi * 0.05F;
                m.part("tail1").ay = sin(age * 0.2F) * pi * 0.1F;
                m.part("tail2").ay = sin(age * 0.2F) * pi * 0.15F;
            }
            default -> {
            }
        }
        m.draw(s, t, light, a.mode, a.held);
    }

    private static String boxes() {
        return """
            @ zombie 64 64
            0 root
            1 body | -4 0 -2 8 12 4 16 16
            1 head | -4 -8 -4 8 8 8 0 0
            2 hat | -4 -8 -4 8 8 8 32 0 0.5
            1 left_arm 5 2 | -1 -2 -2 4 12 4 40 16 0 1
            1 left_leg 1.9 12 | -2 0 -2 4 12 4 0 16 0 1
            1 right_arm -5 2 | -3 -2 -2 4 12 4 40 16
            1 right_leg -1.9 12 | -2 0 -2 4 12 4 0 16
            @ armor 64 32
            0 root
            1 body | -4 0 -2 8 12 4 16 16 1
            1 head | -4 -8 -4 8 8 8 0 0 1
            1 left_arm 5 2 | -1 -2 -2 4 12 4 40 16 1 1
            1 left_leg 1.9 12 | -2 0 -2 4 12 4 0 16 0.9 1
            1 right_arm -5 2 | -3 -2 -2 4 12 4 40 16 1
            1 right_leg -1.9 12 | -2 0 -2 4 12 4 0 16 0.9
            @ skeleton 64 32
            0 root
            1 body | -4 0 -2 8 12 4 16 16
            1 head | -4 -8 -4 8 8 8 0 0
            2 hat | -4 -8 -4 8 8 8 32 0 0.5
            1 left_arm 5 2 | -1 -2 -1 2 12 2 40 16 0 1
            1 left_leg 2 12 | -1 0 -1 2 12 2 0 16 0 1
            1 right_arm -5 2 | -1 -2 -1 2 12 2 40 16
            1 right_leg -2 12 | -1 0 -1 2 12 2 0 16
            @ creeper 64 32
            0 root
            1 body 0 6 | -4 0 -2 8 12 4 16 16
            1 head 0 6 | -4 -8 -4 8 8 8 0 0
            1 left_front_leg 2 18 -4 | -2 0 -2 4 6 4 0 16
            1 left_hind_leg 2 18 4 | -2 0 -2 4 6 4 0 16
            1 right_front_leg -2 18 -4 | -2 0 -2 4 6 4 0 16
            1 right_hind_leg -2 18 4 | -2 0 -2 4 6 4 0 16
            @ spider 64 32
            0 root
            1 body0 0 15 | -3 -3 -3 6 6 6 0 0
            1 body1 0 15 9 | -5 -4 -6 10 8 12 0 12
            1 head 0 15 -3 | -4 -4 -8 8 8 8 32 4
            1 left_front_leg 4 15 -1 0 0.7854 0.7854 | -1 -1 -1 16 2 2 18 0 0 1
            1 left_hind_leg 4 15 2 0 -0.7854 0.7854 | -1 -1 -1 16 2 2 18 0 0 1
            1 left_middle_front_leg 4 15 0 0 0.3927 0.5812 | -1 -1 -1 16 2 2 18 0 0 1
            1 left_middle_hind_leg 4 15 1 0 -0.3927 0.5812 | -1 -1 -1 16 2 2 18 0 0 1
            1 right_front_leg -4 15 -1 0 -0.7854 -0.7854 | -15 -1 -1 16 2 2 18 0
            1 right_hind_leg -4 15 2 0 0.7854 -0.7854 | -15 -1 -1 16 2 2 18 0
            1 right_middle_front_leg -4 15 0 0 -0.3927 -0.5812 | -15 -1 -1 16 2 2 18 0
            1 right_middle_hind_leg -4 15 1 0 0.3927 -0.5812 | -15 -1 -1 16 2 2 18 0
            @ iron_golem 128 128
            0 root
            1 body 0 -7 | -9 -2 -6 18 12 11 0 40 | -4.5 10 -3 9 5 6 0 70 0.5
            1 head 0 -7 -2 | -4 -12 -5.5 8 10 8 0 0 | -1 -5 -7.5 2 4 2 24 0
            1 left_arm 0 -7 | 9 -2.5 -3 4 30 6 60 58
            1 left_leg 5 11 | -3.5 -3 -3 6 16 5 60 0 0 1
            1 right_arm 0 -7 | -13 -2.5 -3 4 30 6 60 21
            1 right_leg -4 11 | -3.5 -3 -3 6 16 5 37 0
            @ copper_golem 64 64
            0 root 0 24
            1 body 0 -5 | -4 -6 -3 8 6 6 0 15
            2 head 0 -6 | -4 -5 -5 8 5 10 0 0 0.015 | -1 -2 -6 2 3 2 56 0 | -1 -9 -1 2 4 2 37 8 -0.015 | -2 -13 -2 4 4 4 37 0 -0.015
            2 left_arm 4 -6 | 0 -1 -2 3 10 4 50 16
            2 right_arm -4 -6 | -3 -1 -2 3 10 4 36 16
            1 left_leg 0 -5 | 0 0 -2 4 5 4 16 27
            1 right_leg 0 -5 | -4 0 -2 4 5 4 0 27
            @ bee 64 64
            0 root
            1 bone 0 19
            2 back_legs 1.5 3 2 | -5 0 0 7 2 0 26 5
            2 body | -3.5 -4 -5 7 7 10 0 0
            3 left_antenna 0 -2 -5 | 1.5 -2 -3 1 2 3 2 0
            3 right_antenna 0 -2 -5 | -2.5 -2 -3 1 2 3 2 3
            3 stinger | 0 -1 5 0 1 2 26 7
            2 front_legs 1.5 3 -2 | -5 0 0 7 2 0 26 1
            2 left_wing 1.5 -4 -3 0 0.2618 | 0 0 0 9 0 6 0 18 0.001 1
            2 middle_legs 1.5 3 | -5 0 0 7 2 0 26 3
            2 right_wing -1.5 -4 -3 0 -0.2618 | -9 0 0 9 0 6 0 18 0.001
            @ enderman 64 32
            0 root
            1 body 0 -14 | -4 0 -2 8 12 4 32 16
            1 head 0 -13 | -4 -8 -4 8 8 8 0 0
            2 hat | -4 -8 -4 8 8 8 0 16 -0.5
            1 left_arm 5 -12 | -1 -2 -1 2 30 2 56 0 0 1
            1 left_leg 2 -5 | -1 0 -1 2 30 2 56 0 0 1
            1 right_arm -5 -12 | -1 -2 -1 2 30 2 56 0
            1 right_leg -2 -5 | -1 0 -1 2 30 2 56 0
            @ slime 64 32
            0 root
            1 cube | -3 17 -3 6 6 6 0 16
            1 left_eye | 1.25 18 -3.5 2 2 2 32 4
            1 mouth | 0 21 -3.5 1 1 1 32 8
            1 right_eye | -3.25 18 -3.5 2 2 2 32 0
            @ slime_outer 64 32
            0 root
            1 cube | -4 16 -4 8 8 8 0 0
            @ villager 64 64
            0 root 0 1.501
            1 arms 0 3 -1 -0.75 | -8 -2 -2 4 8 4 44 22 | 4 -2 -2 4 8 4 44 22 0 1 | -4 2 -2 8 4 4 40 38
            1 body | -4 0 -3 8 12 6 16 20
            2 jacket | -4 0 -3 8 20 6 0 38 0.5
            1 head | -4 -10 -4 8 10 8 0 0
            2 hat | -4 -10 -4 8 10 8 32 0 0.51
            3 hat_rim 0 0 0 -1.5708 | -8 -8 -6 16 16 1 30 47
            2 nose 0 -2 | -1 -1 -6 2 4 2 24 0
            1 left_leg 2 12 | -2 0 -2 4 12 4 0 22 0 1
            1 right_leg -2 12 | -2 0 -2 4 12 4 0 22
            @ witch 64 128
            0 root 0 1.501
            1 arms 0 3 -1 -0.75 | -8 -2 -2 4 8 4 44 22 | 4 -2 -2 4 8 4 44 22 0 1 | -4 2 -2 8 4 4 40 38
            1 body | -4 0 -3 8 12 6 16 20
            2 jacket | -4 0 -3 8 20 6 0 38 0.5
            1 head | -4 -10 -4 8 10 8 0 0
            2 hat -5 -10.0312 -5 | 0 0 0 10 2 10 0 64
            3 hat2 1.75 -4 2 -0.0524 0 0.0262 | 0 0 0 7 4 7 0 76
            4 hat3 1.75 -4 2 -0.1047 0 0.0524 | 0 0 0 4 4 4 0 87
            5 hat4 1.75 -2 2 -0.2094 0 0.1047 | 0 0 0 1 2 1 0 95 0.25
            3 hat_rim 0 0 0 -1.5708 | -8 -8 -6 16 16 1 30 47
            2 nose 0 -2 | -1 -1 -6 2 4 2 24 0
            3 mole 0 -2 | 0 3 -6.75 1 1 1 0 0 -0.25
            1 left_leg 2 12 | -2 0 -2 4 12 4 0 22 0 1
            1 right_leg -2 12 | -2 0 -2 4 12 4 0 22
            @ allay 32 32
            0 root
            1 root 0 23.5
            2 body 0 -4 | -1.5 0 -1 3 4 2 0 10 | -1.5 0 -1 3 5 2 0 16 -0.2
            3 left_arm 1.75 0.5 | -0.25 -0.5 -1 1 4 2 23 6 -0.01
            3 left_wing 0.5 0 0.6 | 0 1 0 0 5 8 16 14
            3 right_arm -1.75 0.5 | -0.75 -0.5 -1 1 4 2 23 0 -0.01
            3 right_wing -0.5 0 0.6 | 0 1 0 0 5 8 16 14
            2 head 0 -3.99 | -2.5 -5 -2.5 5 5 5 0 0
            @ vex 32 32
            0 root
            1 root 0 -2.5
            2 body 0 20 | -1.5 0 -1 3 4 2 0 10 | -1.5 1 -1 3 5 2 0 16 -0.2
            3 left_arm 1.75 0.25 | -0.75 -0.5 -1 2 4 2 23 6 -0.1
            3 left_wing 0.5 1 1 | 0 0 0 0 5 8 16 14 0 1
            3 right_arm -1.75 0.25 | -1.25 -0.5 -1 2 4 2 23 0 -0.1
            3 right_wing -0.5 1 1 | 0 0 0 0 5 8 16 14
            2 head 0 20 | -2.5 -5 -2.5 5 5 5 0 0
            @ phantom 64 64
            0 root
            1 body 0 0 0 -0.1 | -3 -2 -8 5 3 9 0 8
            2 head 0 1 -7 0.2 | -4 -2 -5 7 3 5 0 0
            2 left_wing_base 2 -2 -8 0 0 0.1 | 0 0 0 6 2 9 23 12
            3 left_wing_tip 6 0 0 0 0 0.1 | 0 0 0 13 1 9 16 24
            2 right_wing_base -3 -2 -8 0 0 -0.1 | -6 0 0 6 2 9 23 12 0 1
            3 right_wing_tip -6 0 0 0 0 -0.1 | -13 0 0 13 1 9 16 24 0 1
            2 tail_base 0 -2 1 | -2 0 0 3 2 6 3 20
            3 tail_tip 0 0.5 6 | -1 0 0 1 1 6 4 29
            @ breeze 32 32
            0 root
            1 body
            2 head 0 4 | -5 -5 -4.2 10 3 4 4 24 | -4 -8 -4 8 8 8 0 0
            3 eyes | -5 -5 -4.2 10 3 4 4 24 | -4 -8 -4 8 8 8 0 0
            2 rods 0 8
            3 rod_1 2.5981 -3 1.5 -2.7489 -1.0472 3.1416 | -1 0 -3 2 8 2 0 17
            3 rod_2 -2.5981 -3 1.5 -2.7489 1.0472 3.1416 | -1 0 -3 2 8 2 0 17
            3 rod_3 0 -3 -3 0.3927 | -1 0 -3 2 8 2 0 17
            @ silverfish 64 32
            0 root
            1 layer0 0 16 1 | -5 0 -1.5 10 8 3 20 0
            1 layer1 0 20 7 | -3 0 -1.5 6 4 3 20 11
            1 layer2 0 19 -1.5 | -3 0 -1.5 6 5 2 20 18
            1 segment0 0 22 -3.5 | -1.5 0 -1 3 2 2 0 0
            1 segment1 0 21 -1.5 | -2 0 -1 4 3 2 0 4
            1 segment2 0 20 1 | -3 0 -1.5 6 4 3 0 9
            1 segment3 0 21 4 | -1.5 0 -1.5 3 3 3 0 16
            1 segment4 0 22 7 | -1 0 -1.5 2 2 3 0 22
            1 segment5 0 23 9.5 | -1 0 -1 2 1 2 11 0
            1 segment6 0 23 11.5 | -0.5 0 -1 1 1 2 13 4
            @ ender_dragon 256 256
            0 root
            1 body 0 20 8 | -12 -16 -16 24 24 64 0 0 | -1 -22 -10 2 6 12 220 53 | -1 -22 10 2 6 12 220 53 | -1 -22 30 2 6 12 220 53
            2 left_front_leg 12 0 -6 1.3 | -4 -4 -4 8 24 8 112 104
            3 left_front_leg_tip 0 20 -1 -0.5 | -3 -1 -3 6 24 6 226 138
            4 left_front_foot 0 23 0 0.75 | -4 0 -12 8 4 16 144 104
            2 left_hind_leg 16 -4 34 1 | -8 -4 -8 16 32 16 0 0
            3 left_hind_leg_tip 0 32 -4 0.5 | -6 -2 0 12 32 12 196 0
            4 left_hind_foot 0 31 4 0.75 | -9 0 -20 18 6 24 112 0
            2 left_wing 12 -15 -6 | 0 -4 -4 56 8 8 112 88 0 1 | 0 0 2 56 0 56 -56 88 0 1
            3 left_wing_tip 56 | 0 -2 -2 56 4 4 112 136 0 1 | 0 0 2 56 0 56 -56 144 0 1
            2 right_front_leg -12 0 -6 1.3 | -4 -4 -4 8 24 8 112 104
            3 right_front_leg_tip 0 20 -1 -0.5 | -3 -1 -3 6 24 6 226 138
            4 right_front_foot 0 23 0 0.75 | -4 0 -12 8 4 16 144 104
            2 right_hind_leg -16 -4 34 1 | -8 -4 -8 16 32 16 0 0
            3 right_hind_leg_tip 0 32 -4 0.5 | -6 -2 0 12 32 12 196 0
            4 right_hind_foot 0 31 4 0.75 | -9 0 -20 18 6 24 112 0
            2 right_wing -12 -15 -6 | -56 -4 -4 56 8 8 112 88 | -56 0 2 56 0 56 -56 88
            3 right_wing_tip -56 | -56 -2 -2 56 4 4 112 136 | -56 0 2 56 0 56 -56 144
            1 head 0 20 -62 | -6 -1 -24 12 5 16 176 44 | -8 -8 -10 16 16 16 112 30 | -5 -12 -4 2 4 6 0 0 0 1 | -5 -3 -22 2 2 4 112 0 0 1 | 3 -12 -4 2 4 6 0 0 0 1 | 3 -3 -22 2 2 4 112 0 0 1
            2 jaw 0 4 -8 | -6 0 -16 12 4 16 176 65
            1 neck0 0 20 -12 | -5 -5 -5 10 10 10 192 104 | -1 -9 -3 2 4 6 48 0
            1 neck1 0 20 -22 | -5 -5 -5 10 10 10 192 104 | -1 -9 -3 2 4 6 48 0
            1 neck2 0 20 -32 | -5 -5 -5 10 10 10 192 104 | -1 -9 -3 2 4 6 48 0
            1 neck3 0 20 -42 | -5 -5 -5 10 10 10 192 104 | -1 -9 -3 2 4 6 48 0
            1 neck4 0 20 -52 | -5 -5 -5 10 10 10 192 104 | -1 -9 -3 2 4 6 48 0
            1 tail0 0 10 60 | -5 -5 -5 10 10 10 192 104 | -1 -9 -3 2 4 6 48 0
            1 tail1 0 10 70 | -5 -5 -5 10 10 10 192 104 | -1 -9 -3 2 4 6 48 0
            1 tail10 0 10 160 | -5 -5 -5 10 10 10 192 104 | -1 -9 -3 2 4 6 48 0
            1 tail11 0 10 170 | -5 -5 -5 10 10 10 192 104 | -1 -9 -3 2 4 6 48 0
            1 tail2 0 10 80 | -5 -5 -5 10 10 10 192 104 | -1 -9 -3 2 4 6 48 0
            1 tail3 0 10 90 | -5 -5 -5 10 10 10 192 104 | -1 -9 -3 2 4 6 48 0
            1 tail4 0 10 100 | -5 -5 -5 10 10 10 192 104 | -1 -9 -3 2 4 6 48 0
            1 tail5 0 10 110 | -5 -5 -5 10 10 10 192 104 | -1 -9 -3 2 4 6 48 0
            1 tail6 0 10 120 | -5 -5 -5 10 10 10 192 104 | -1 -9 -3 2 4 6 48 0
            1 tail7 0 10 130 | -5 -5 -5 10 10 10 192 104 | -1 -9 -3 2 4 6 48 0
            1 tail8 0 10 140 | -5 -5 -5 10 10 10 192 104 | -1 -9 -3 2 4 6 48 0
            1 tail9 0 10 150 | -5 -5 -5 10 10 10 192 104 | -1 -9 -3 2 4 6 48 0
            @ chest 64 64
            0 root
            1 bottom | 1 0 1 14 10 14 0 19
            1 lid 0 9 1 | 1 0 0 14 5 14 0 0
            1 lock 0 9 1 | 7 -2 14 2 4 1 0 0
            @ ravager 128 128
            0 root
            1 body 0 1 2 1.5708 | -7 -10 -7 14 16 20 0 55 | -6 6 -7 12 13 18 0 91
            1 left_front_leg 8 -13 -5 | -4 0 -4 8 37 8 64 0 0 1
            1 left_hind_leg 8 -13 18 | -4 0 -4 8 37 8 96 0 0 1
            1 neck 0 -7 5.5 | -5 -1 -18 10 10 18 68 73
            2 head 0 16 -17 | -8 -20 -14 16 20 16 0 0 | -2 -6 -18 4 8 4 0 0
            3 left_horn 8 -14 -8 1.0996 | 0 -14 -2 2 14 4 74 55 0 1
            3 mouth 0 -2 2 | -8 0 -16 16 3 16 0 36
            3 right_horn -10 -14 -8 1.0996 | 0 -14 -2 2 14 4 74 55
            1 right_front_leg -8 -13 -5 | -4 0 -4 8 37 8 64 0
            1 right_hind_leg -8 -13 18 | -4 0 -4 8 37 8 96 0
            @ pig 64 64
            0 root
            1 body 0 11 2 1.5708 | -5 -10 -7 10 16 8 28 8
            1 head 0 12 -6 | -4 -4 -8 8 8 8 0 0 | -2 0 -9 4 3 1 16 16
            1 left_front_leg 3 18 -5 | -2 0 -2 4 6 4 0 16 0 1
            1 left_hind_leg 3 18 7 | -2 0 -2 4 6 4 0 16 0 1
            1 right_front_leg -3 18 -5 | -2 0 -2 4 6 4 0 16
            1 right_hind_leg -3 18 7 | -2 0 -2 4 6 4 0 16
            @ piglin 64 64
            0 root
            1 body | -4 0 -2 8 12 4 16 16
            2 jacket | -4 0 -2 8 12 4 16 32 0.25
            1 head | -5 -8 -4 10 8 8 0 0 | -2 -4 -5 4 4 1 31 1 | 2 -2 -5 1 2 1 2 4 | -3 -2 -5 1 2 1 2 0
            2 left_ear 4.5 -6 0 0 0 -0.5236 | 0 0 -2 1 5 4 51 6
            2 right_ear -4.5 -6 0 0 0 0.5236 | -1 0 -2 1 5 4 39 6
            1 left_arm 5 2 | -1 -2 -2 4 12 4 32 48
            1 left_leg 1.9 12 | -2 0 -2 4 12 4 16 48
            1 right_arm -5 2 | -3 -2 -2 4 12 4 40 16
            1 right_leg -1.9 12 | -2 0 -2 4 12 4 0 16
            @ snow_golem 64 64
            0 root
            1 head 0 4 | -4 -8 -4 8 8 8 0 0 -0.5
            1 left_arm 5 6 1 0 0 1 | -1 0 -1 12 2 2 32 0 -0.5
            1 lower_body 0 24 | -6 -12 -6 12 12 12 0 36 -0.5
            1 right_arm -5 6 -1 0 3.1416 -1 | -1 0 -1 12 2 2 32 0 -0.5
            1 upper_body 0 13 | -5 -10 -5 10 10 10 0 16 -0.5
            @ minecart 64 32
            0 root
            1 back 9 4 0 0 1.5708 | -8 -9 -1 16 8 2 0 0
            1 bottom 0 4 0 1.5708 | -10 -8 -1 20 16 2 0 10
            1 front -9 4 0 0 4.7124 | -8 -9 -1 16 8 2 0 0
            1 left 0 4 -7 0 3.1416 | -8 -9 -1 16 8 2 0 0
            1 right 0 4 7 | -8 -9 -1 16 8 2 0 0
            @ chicken 64 32
            0 root
            1 body 0 16 0 1.5708 | -3 -4 -3 6 8 6 0 9
            1 head 0 15 -4 | -2 -6 -2 4 6 3 0 0
            2 beak | -2 -4 -4 4 2 2 14 0
            2 red_thing | -1 -2 -3 2 2 2 14 4
            1 left_leg 1 19 1 | -1 0 -3 3 5 3 26 0
            1 left_wing 4 13 | -1 0 -3 1 4 6 24 13
            1 right_leg -2 19 1 | -1 0 -3 3 5 3 26 0
            1 right_wing -4 13 | 0 0 -3 1 4 6 24 13
            @ magma_cube 64 64
            0 root
            1 cube0 | -4 16 -4 8 1 8 0 0
            1 cube1 | -4 17 -4 8 1 8 0 9
            1 cube2 | -4 18 -4 8 1 8 0 18
            1 cube3 | -4 19 -4 8 1 8 0 27
            1 cube4 | -4 20 -4 8 1 8 32 0
            1 cube5 | -4 21 -4 8 1 8 32 9
            1 cube6 | -4 22 -4 8 1 8 32 18
            1 cube7 | -4 23 -4 8 1 8 32 27
            1 inside_cube | -2 18 -2 4 4 4 24 40
            @ blaze 64 32
            0 root
            1 head | -4 -4 -4 8 8 8 0 0
            1 part0 9 -1 | 0 0 0 2 8 2 0 16
            1 part1 0.0 -1.1224 9 | 0 0 0 2 8 2 0 16
            1 part10 -4.4551 11.3467 -2.2699 | 0 0 0 2 8 2 0 16
            1 part11 2.2699 10.6143 -4.4551 | 0 0 0 2 8 2 0 16
            1 part2 -9 -1.4597 0.0 | 0 0 0 2 8 2 0 16
            1 part3 0 -1.9292 -9 | 0 0 0 2 8 2 0 16
            1 part4 4.9497 1.5839 4.9497 | 0 0 0 2 8 2 0 16
            1 part5 -4.9497 1.1989 4.9497 | 0 0 0 2 8 2 0 16
            1 part6 -4.9497 1.01 -4.9497 | 0 0 0 2 8 2 0 16
            1 part7 4.9497 1.0635 -4.9497 | 0 0 0 2 8 2 0 16
            1 part8 4.4551 11.9602 2.2699 | 0 0 0 2 8 2 0 16
            1 part9 -2.2699 11.893 4.4551 | 0 0 0 2 8 2 0 16
            @ cat 64 32
            0 root 0 4.8032
            1 body 0 12 -10 1.5708 | -2 3 -8 4 16 6 20 0
            1 head 0 15 -9 | -2.5 -2 -3 5 4 5 0 0 | -1.5 -0.001 -4 3 2 2 0 24 | -2 -3 0 1 1 2 0 10 | 1 -3 0 1 1 2 6 10
            1 left_front_leg 1.2 14.1 -5 | -1 0 0 2 10 2 40 0
            1 left_hind_leg 1.1 18 5 | -1 0 1 2 6 2 8 13
            1 right_front_leg -1.2 14.1 -5 | -1 0 0 2 10 2 40 0
            1 right_hind_leg -1.1 18 5 | -1 0 1 2 6 2 8 13
            1 tail1 0 15 8 0.9 | -0.5 0 0 1 8 1 0 15
            1 tail2 0 20 14 | -0.5 0 0 1 8 1 4 15 -0.02
            @ evoker 64 64
            0 root 0 1.501
            1 arms 0 3 -1 -0.75 | -8 -2 -2 4 8 4 44 22 | -4 2 -2 8 4 4 40 38
            2 left_shoulder | 4 -2 -2 4 8 4 44 22 0 1
            1 body | -4 0 -3 8 12 6 16 20 | -4 0 -3 8 20 6 0 38 0.5
            1 head | -4 -10 -4 8 10 8 0 0
            2 hat | -4 -10 -4 8 12 8 32 0 0.45
            2 nose 0 -2 | -1 -1 -6 2 4 2 24 0
            1 left_arm 5 2 | -1 -2 -2 4 12 4 40 46 0 1
            1 left_leg 2 12 | -2 0 -2 4 12 4 0 22 0 1
            1 right_arm -5 2 | -3 -2 -2 4 12 4 40 46
            1 right_leg -2 12 | -2 0 -2 4 12 4 0 22
            @ pillager 64 64
            0 root 0 1.501
            1 arms 0 3 -1 -0.75 | -8 -2 -2 4 8 4 44 22 | -4 2 -2 8 4 4 40 38
            2 left_shoulder | 4 -2 -2 4 8 4 44 22 0 1
            1 body | -4 0 -3 8 12 6 16 20 | -4 0 -3 8 20 6 0 38 0.5
            1 head | -4 -10 -4 8 10 8 0 0
            2 hat | -4 -10 -4 8 12 8 32 0 0.45
            2 nose 0 -2 | -1 -1 -6 2 4 2 24 0
            1 left_arm 5 2 | -1 -2 -2 4 12 4 40 46 0 1
            1 left_leg 2 12 | -2 0 -2 4 12 4 0 22 0 1
            1 right_arm -5 2 | -3 -2 -2 4 12 4 40 46
            1 right_leg -2 12 | -2 0 -2 4 12 4 0 22
            @ vindicator 64 64
            0 root 0 1.501
            1 arms 0 3 -1 -0.75 | -8 -2 -2 4 8 4 44 22 | -4 2 -2 8 4 4 40 38
            2 left_shoulder | 4 -2 -2 4 8 4 44 22 0 1
            1 body | -4 0 -3 8 12 6 16 20 | -4 0 -3 8 20 6 0 38 0.5
            1 head | -4 -10 -4 8 10 8 0 0
            2 hat | -4 -10 -4 8 12 8 32 0 0.45
            2 nose 0 -2 | -1 -1 -6 2 4 2 24 0
            1 left_arm 5 2 | -1 -2 -2 4 12 4 40 46 0 1
            1 left_leg 2 12 | -2 0 -2 4 12 4 0 22 0 1
            1 right_arm -5 2 | -3 -2 -2 4 12 4 40 46
            1 right_leg -2 12 | -2 0 -2 4 12 4 0 22
            @ guardian 64 64
            0 root
            1 head | -6 10 -8 12 12 16 0 0 | -8 10 -6 2 12 12 0 28 | 6 10 -6 2 12 12 0 28 0 1 | -6 8 -6 12 2 12 16 40 | -6 22 -6 12 2 12 16 40
            2 eye 0 0 -8.25 | -1 15 0 2 2 1 8 0
            2 spike0 0 7.92 8.08 5.4978 | -1 -4.5 -1 2 9 2 0 0
            2 spike1 0 7.9568 -8.0432 0.7854 | -1 -4.5 -1 2 9 2 0 0
            2 spike10 7.9329 23.9329 0 0 0 2.3562 | -1 -4.5 -1 2 9 2 0 0
            2 spike11 -8.0004 24.0004 0 0 0 3.927 | -1 -4.5 -1 2 9 2 0 0
            2 spike2 7.9667 8.0333 0 0 0 0.7854 | -1 -4.5 -1 2 9 2 0 0
            2 spike3 -7.9208 8.0792 0 0 0 5.4978 | -1 -4.5 -1 2 9 2 0 0
            2 spike4 -7.9477 16 -7.9477 1.5708 0.7854 | -1 -4.5 -1 2 9 2 0 0
            2 spike5 8.0227 16 -8.0227 1.5708 5.4978 | -1 -4.5 -1 2 9 2 0 0
            2 spike6 8.0768 16 8.0768 1.5708 3.927 | -1 -4.5 -1 2 9 2 0 0
            2 spike7 -8.0603 16 8.0603 1.5708 2.3562 | -1 -4.5 -1 2 9 2 0 0
            2 spike8 0 23.9884 7.9884 3.927 | -1 -4.5 -1 2 9 2 0 0
            2 spike9 0 23.9271 -7.9271 2.3562 | -1 -4.5 -1 2 9 2 0 0
            2 tail0 | -2 14 7 4 4 8 40 0
            3 tail1 -1.5 0.5 14 | 0 14 0 3 3 7 0 54
            4 tail2 0.5 0.5 6 | 0 14 0 2 2 6 41 32 | 1 10.5 3 1 9 9 25 19
            @ elytra 64 32
            0 root
            1 left_wing 5 0 0 0.2618 0 -0.2618 | -10 0 0 10 20 2 22 0 1
            1 right_wing -5 0 0 0.2618 0 0.2618 | 0 0 0 10 20 2 22 0 1 1
            @ end_crystal 64 32
            0 root
            1 base | -6 0 -6 12 4 12 0 16
            1 outer_glass 0 24 | -4 -4 -4 8 8 8 0 0
            2 inner_glass | -4 -4 -4 8 8 8 0 0
            3 cube | -4 -4 -4 8 8 8 32 0
            """;
    }
}
