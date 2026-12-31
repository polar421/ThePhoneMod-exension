package dev.thephonemod.games;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

// Tries shots on a copy of the table, a few each frame, and plays the best one with a bit of an unsteady hand
public final class PoolBot {
    private static final float[] SHAKE = {0.042F, 0.0125F, 0.0028F};
    private static final int[] TRIES = {4, 22, 70};

    public record Shot(float angle, float power, float side, float top) {
    }

    private record Plan(Shot shot, float ease) {
    }

    private final PoolGame game;
    private final int skill;
    private final Random random;
    private final List<Plan> plans = new ArrayList<>();
    private int next;
    private int wild;
    private Shot best;
    private float bestWorth = -1.0E9F;
    private Shot done;

    public PoolBot(PoolGame game, int skill) {
        this.game = game;
        this.skill = skill;
        this.random = game.random;
        if (game.handy && !game.breaking) {
            this.put();
        }

        if (!game.breaking) {
            this.plan();
        }
    }

    private static float hypot(float a, float b) {
        return (float)Math.sqrt(a * a + b * b);
    }

    // how good a straight pot is, 0 when it can't be done; also gives back the angle
    private static float[] pot(PoolTable t, int ball, int pocket, float cx, float cy) {
        float[] p = PoolTable.POCKETS[pocket];
        boolean middle = pocket == 2 || pocket == 3;
        float ax = p[0] + (p[0] < 0 ? 1 : -1) * (middle ? 3.4F : 3.0F);
        float ay = middle ? p[1] : p[1] + (p[1] < 0 ? 1 : -1) * 3.0F;
        float dx = ax - t.x[ball];
        float dy = ay - t.y[ball];
        float far = hypot(dx, dy);
        dx /= far;
        dy /= far;
        if (middle && Math.abs(dx) < 0.55F) {
            return null;
        }

        float gx = t.x[ball] - dx * PoolTable.R * 2;
        float gy = t.y[ball] - dy * PoolTable.R * 2;
        float ex = gx - cx;
        float ey = gy - cy;
        float way = hypot(ex, ey);
        float cut = way < 0.1F ? 1 : (ex * dx + ey * dy) / way;
        if (cut < 0.22F || gx < PoolTable.R || gy < PoolTable.R || gx > PoolTable.W - PoolTable.R || gy > PoolTable.H - PoolTable.R) {
            return null;
        }

        if (!t.clear(cx, cy, gx, gy, 0, ball) || !t.clear(t.x[ball], t.y[ball], ax, ay, 0, ball)) {
            return null;
        }

        float ease = cut * cut / (1 + far / 90) / (1 + way / 220) * (middle ? Math.abs(dx) : 1);
        return new float[]{ease, (float)Math.atan2(ey, ex), Math.min(1, 0.17F + (far / cut + way) / 620)};
    }

    private float ease(PoolTable t, float cx, float cy, List<Plan> into) {
        float most = 0;
        for (int b = 1; b < 16; b++) {
            if (!this.game.legal(b) || t.in[b]) {
                continue;
            }

            for (int p = 0; p < 6; p++) {
                float[] s = pot(t, b, p, cx, cy);
                if (s == null) {
                    continue;
                }

                most = Math.max(most, s[0]);
                if (into != null) {
                    into.add(new Plan(new Shot(s[1], s[2], 0, 0), s[0]));
                }
            }
        }

        return most;
    }

    private void put() {
        PoolTable t = this.game.table;
        float most = -1;
        float bx = t.x[0];
        float by = t.y[0];
        for (int i = 0; i < (this.skill == 0 ? 6 : 90); i++) {
            float x = PoolTable.R + this.random.nextFloat() * (PoolTable.W - PoolTable.R * 2);
            float y = PoolTable.R + this.random.nextFloat() * (PoolTable.H - PoolTable.R * 2);
            if (!t.free(0, x, y)) {
                continue;
            }

            float e = this.ease(t, x, y, null);
            if (e > most) {
                most = e;
                bx = x;
                by = y;
            }
        }

        this.game.place(bx, by);
    }

    private void plan() {
        PoolTable t = this.game.table;
        List<Plan> straight = new ArrayList<>();
        this.ease(t, t.x[0], t.y[0], straight);
        straight.sort((a, b) -> Float.compare(b.ease, a.ease));
        int keep = Math.min(straight.size(), this.skill == 0 ? 3 : this.skill == 1 ? 5 : 8);
        float[][] ways = this.skill == 2
            ? new float[][]{{1, 0}, {1.35F, 0}, {1, -0.7F}, {1.5F, -0.7F}, {1.2F, 0.7F}, {0.8F, 0}, {2, 0}}
            : new float[][]{{1, 0}, {1.35F, 0}, {1.2F, -0.4F}, {0.85F, 0}};
        for (float[] w : ways) {
            for (int i = 0; i < keep; i++) {
                Plan p = straight.get(i);
                this.plans.add(new Plan(new Shot(p.shot.angle, Math.max(0.12F, Math.min(1, p.shot.power * w[0])), 0, w[1]), p.ease));
            }
        }
    }

    public Shot shot() {
        return this.done;
    }

    // call every frame until shot() is there
    public void think(long nanos) {
        if (this.done != null) {
            return;
        }

        if (this.game.breaking) {
            float aim = (float)Math.atan2(this.game.table.y[1] - this.game.table.y[0], 0);
            this.done = new Shot(aim + (this.random.nextFloat() - 0.5F) * 0.02F, 0.93F + this.random.nextFloat() * 0.07F, 0, 0);
            return;
        }

        long until = System.nanoTime() + nanos;
        int most = Math.min(TRIES[this.skill], this.plans.size());
        while (this.next < most) {
            Plan p = this.plans.get(this.next++);
            this.judge(p.shot, p.ease);
            if (System.nanoTime() > until) {
                return;
            }
        }

        // nothing goes in: look for any shot that isn't a foul
        while (this.bestWorth < 20 && this.wild < (this.skill == 0 ? 40 : 160)) {
            this.wild++;
            this.judge(new Shot(this.random.nextFloat() * (float)Math.PI * 2, 0.2F + this.random.nextFloat() * 0.45F, 0, 0), 0);
            if (System.nanoTime() > until) {
                return;
            }
        }

        Shot s = this.best != null ? this.best : new Shot(this.random.nextFloat() * 6.28F, 0.4F, 0, 0);
        float off = (float)this.random.nextGaussian() * SHAKE[this.skill];
        this.done = new Shot(s.angle + off, Math.max(0.1F, Math.min(1, s.power * (1 + (float)this.random.nextGaussian() * SHAKE[this.skill] * 3))), s.side, s.top);
    }

    private void judge(Shot s, float ease) {
        PoolTable t = new PoolTable(this.game.table);
        t.shoot(s.angle, s.power, s.side, s.top);
        for (int i = 0; i < 160 && t.moving(); i++) {
            t.run(0.1F);
        }

        int me = this.game.turn;
        int mine = this.game.kind[me];
        boolean eight = this.game.onEight(me);
        boolean foul = PoolGame.wrong(t, false, mine, eight) != null;
        float worth = foul ? -120 : 0;
        if (t.fell.contains(8)) {
            worth += eight && !foul ? 1000 : -1000;
        }

        boolean again = false;
        for (int b : t.fell) {
            int k = PoolGame.kindOf(b);
            if (k != 0) {
                boolean good = mine == 0 || k == mine;
                again |= good;
                worth += good ? 60 : -25;
            }
        }

        if (again && !foul && this.skill > 0) {
            worth += 45 * this.ease(t, t.x[0], t.y[0], null);
        }

        worth += ease * 40;
        if (worth > this.bestWorth) {
            this.bestWorth = worth;
            this.best = s;
        }
    }
}
