package dev.thephonemod.games.hd;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

final class Bits {
    private static final class One {
        Scene3D.Tex[] look;
        float x, y, vx, vy, life, full, size, fall;
        int tint = 0xFFFFFFFF;
    }

    private final List<One> all = new ArrayList<>();
    final Random random = new Random();

    void clear() {
        this.all.clear();
    }

    private One add(Scene3D.Tex[] look, float x, float y, float life, float size) {
        One b = new One();
        b.look = look;
        b.x = x; b.y = y;
        b.life = b.full = life;
        b.size = size;
        if (this.all.size() < 420) this.all.add(b);
        return b;
    }

    private float away(float by) {
        return (this.random.nextFloat() * 2 - 1) * by;
    }

    void crumbs(Scene3D.Tex t, float x, float y, int n, float spread, float force) {
        for (int i = 0; i < n; i++) {
            int k = Math.max(1, t.w() / 4), u = this.random.nextInt(4) * k, v = this.random.nextInt(Math.max(1, t.h() / k)) * k;
            int[] p = new int[k * k];
            for (int j = 0; j < p.length; j++) p[j] = t.px()[Math.min(t.px().length - 1, (v + j / k) * t.w() + u + j % k)];
            One b = this.add(new Scene3D.Tex[]{new Scene3D.Tex(p, k, k)}, x + this.away(spread), y + this.away(spread), 0.35F + this.random.nextFloat() * 0.5F, 2 + this.random.nextInt(2));
            b.vx = this.away(force);
            b.vy = this.away(force) - force * 0.6F;
            b.fall = 260;
        }
    }

    void puff(String name, float x, float y, int n, float spread, float force, float rise, float life, float size, int tint) {
        Scene3D.Tex[] look = Sparks.look(name);
        for (int i = 0; i < n; i++) {
            One b = this.add(look, x + this.away(spread), y + this.away(spread), life * (0.7F + this.random.nextFloat() * 0.6F), size);
            b.vx = this.away(force);
            b.vy = this.away(force) - rise;
            b.tint = tint;
        }
    }

    void firework(float x, float y, int col) {
        for (int i = 0; i < 46; i++) {
            double a = this.random.nextFloat() * Math.PI * 2;
            float f = 30 + this.random.nextFloat() * 34;
            One b = this.add(Sparks.look("spark_*8"), x, y, 0.8F + this.random.nextFloat() * 0.6F, 6);
            b.vx = (float)Math.cos(a) * f;
            b.vy = (float)Math.sin(a) * f;
            b.fall = 22;
            b.tint = 0xFF000000 | col;
        }
    }

    void draw(Canvas c, float dt) {
        for (int i = this.all.size() - 1; i >= 0; i--) {
            One b = this.all.get(i);
            b.life -= dt;
            if (b.life <= 0) {
                this.all.remove(i);
                continue;
            }
            b.vy += b.fall * dt;
            b.x += b.vx * dt;
            b.y += b.vy * dt;
            Scene3D.Tex t = b.look[Math.min(b.look.length - 1, (int)((1 - b.life / b.full) * b.look.length))];
            c.tint(b.tint);
            c.pic(t, b.x - b.size / 2, b.y - b.size / 2, b.size, b.size);
            c.tint(0xFFFFFFFF);
        }
    }
}
