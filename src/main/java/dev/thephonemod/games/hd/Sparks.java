package dev.thephonemod.games.hd;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

final class Sparks {
    private static final class One {
        Scene3D.Tex[] look;
        float x, y, z, vx, vy, vz, life, full, size, fall;
        int tint;
        boolean bright;
    }

    private final List<One> all = new ArrayList<>();
    final Random random = new Random();
    float drift;
    float floor;

    void clear() {
        this.all.clear();
    }

    private One add(Scene3D.Tex[] look, float x, float y, float z, float life, float size) {
        One p = new One();
        p.look = look;
        p.x = x; p.y = y; p.z = z;
        p.life = p.full = life;
        p.size = size;
        p.tint = 0xFFFFFF;
        if (this.all.size() < 320) this.all.add(p);
        return p;
    }

    void crumbs(Scene3D.Tex block, float x, float y, float z, int n, float spread, float force) {
        for (int i = 0; i < n; i++) {
            int k = Math.max(1, block.w() / 4), u = this.random.nextInt(4) * k, v = this.random.nextInt(4) * k;
            Scene3D.Tex bit = piece(block, u, v, k);
            One p = this.add(new Scene3D.Tex[]{bit}, x + this.away(spread), y + this.away(spread), z + this.away(spread), 0.35F + this.random.nextFloat() * 0.5F, 0.08F + this.random.nextFloat() * 0.08F);
            p.vx = this.away(force); p.vz = this.away(force); p.vy = this.random.nextFloat() * force * 1.3F;
            p.fall = 16;
        }
    }

    private static Scene3D.Tex piece(Scene3D.Tex t, int u, int v, int k) {
        int[] p = new int[k * k];
        for (int i = 0; i < p.length; i++) p[i] = t.px()[Math.min(t.px().length - 1, (v + i / k) * t.w() + u + i % k)] | 0xFF000000;
        return new Scene3D.Tex(p, k, k);
    }

    private float away(float by) {
        return (this.random.nextFloat() * 2 - 1) * by;
    }

    void puff(String name, float x, float y, float z, int n, float spread, float force, float rise, float life, float size, int tint, boolean bright) {
        Scene3D.Tex[] look = look(name);
        for (int i = 0; i < n; i++) {
            One p = this.add(look, x + this.away(spread), y + this.away(spread), z + this.away(spread), life * (0.7F + this.random.nextFloat() * 0.6F), size * (0.8F + this.random.nextFloat() * 0.4F));
            p.vx = this.away(force); p.vy = this.away(force) + rise; p.vz = this.away(force);
            p.tint = tint;
            p.bright = bright;
        }
    }

    static Scene3D.Tex[] look(String name) {
        int star = name.indexOf('*');
        if (star < 0) return new Scene3D.Tex[]{Mc.tex("particle/" + name)};
        int n = Integer.parseInt(name.substring(star + 1));
        Scene3D.Tex[] t = new Scene3D.Tex[n];
        boolean up = name.startsWith("explosion") || name.startsWith("sweep") || name.startsWith("sonic");
        for (int i = 0; i < n; i++) t[i] = Mc.tex("particle/" + name.substring(0, star) + (up ? i : n - 1 - i));
        return t;
    }

    void smoke(float x, float y, float z, int n, float spread) {
        this.puff("generic_*8", x, y, z, n, spread, 0.25F, 0.7F, 0.8F, 0.3F, 0x4A4A4A, false);
    }

    void poof(float x, float y, float z, int n, float spread) {
        this.puff("generic_*8", x, y, z, n, spread, 0.6F, 0.3F, 0.7F, 0.32F, 0xE8E8E8, false);
    }

    void crit(float x, float y, float z, int n) {
        this.puff("critical_hit", x, y, z, n, 0.2F, 2.4F, 0.8F, 0.4F, 0.2F, 0xFFFFFF, true);
    }

    void explosion(float x, float y, float z, int n, float spread, float size) {
        this.puff("explosion_*16", x, y, z, n, spread, 0, 0, 0.42F, size, 0xE6E6E6, true);
    }

    void happy(float x, float y, float z, int n, float spread) {
        this.puff("glint", x, y, z, n, spread, 0.2F, 0.4F, 0.8F, 0.2F, 0xFFFFFF, true);
    }

    void draw(Scene3D s, float dt) {
        for (int i = this.all.size() - 1; i >= 0; i--) {
            One p = this.all.get(i);
            p.life -= dt;
            if (p.life <= 0) {
                this.all.remove(i);
                continue;
            }
            p.vy -= p.fall * dt;
            p.x += p.vx * dt; p.y += p.vy * dt; p.z += (p.vz - this.drift) * dt;
            if (p.y < this.floor + p.size / 2 && p.fall > 0) {
                p.y = this.floor + p.size / 2;
                p.vy = 0;
                p.vx *= 0.8F; p.vz *= 0.8F;
            }
            Scene3D.Tex t = p.look[Math.min(p.look.length - 1, (int)((1 - p.life / p.full) * p.look.length))];
            s.tint = p.tint;
            s.card(t, p.bright ? 1 : 0.9F, p.bright ? Scene3D.BRIGHT : Scene3D.NORMAL, p.x, p.y, p.z, p.size, p.size);
        }
        s.tint = 0xFFFFFF;
    }
}
