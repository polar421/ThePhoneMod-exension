package dev.thephonemod.games.hd;

import dev.thephonemod.games.Rhythm;

public final class KeybeatView {
    private static final int W = Stage.W, H = Stage.H;
    private static final float AHEAD = 17;
    private static final int[] JUDGED = {0, 0xFF55FFFF, 0xFF55FF55, 0xFFFFFF55, 0xFFFF5555};

    private final Scene3D s = new Scene3D();
    private final Sparks sparks = new Sparks();
    private double seen = -9;
    private Rhythm.Play last;
    private float time;

    public boolean onExit(float x, float y) {
        return Stage.onBack(x, y);
    }

    public int lane(float x, float y) {
        return y < 60 ? -1 : Math.max(0, Math.min(3, (int)(x / W * 4)));
    }

    public void draw(Canvas c, Rhythm.Play p, double t, float speed, boolean[] down, double[] hit, String[] keys, float dt) {
        if (this.last != p) {
            this.last = p;
            this.seen = -9;
            this.sparks.clear();
        }
        this.time += dt;
        Rhythm.Song song = p.chart.song();
        double beat = Math.max(0, t) * song.bpm() / 60;
        float pulse = Math.max(0, 1 - (float)(beat % 1) * 2.5F);
        c.tile(Mc.tex("environment/end_sky"), 0, 0, W, H, 48, 0, 0);
        c.rect(0, 0, W, H, 0xC4000000);
        c.tint(0xFFFFFFFF);
        Scene3D s = this.s;
        s.begin(c, 58, 0.5F, 0xFF0A0810, 9, AHEAD + 2);
        s.camera(0, 3.7F, -3.5F, 0, 0.42F, 0);
        this.road(t * speed, pulse, (int)beat);
        this.pads(down, hit, t);
        this.notes(p, t, speed);
        this.hits(p, hit, t);
        this.sparks.draw(s, dt);
        s.end();
        for (int l = 0; l < 4; l++) {
            float[] at = s.where(l - 1.5F, 0, -0.95F);
            if (at != null) c.textMid(keys[l], at[0], at[1] - 3, c.textWidth(keys[l], 7) < 24 ? 7 : 4.67F, down[l] ? Ui.GOLD : 0xFFFFFFFF);
        }
        this.numbers(c, p, t);
    }

    private void road(double gone, float pulse, int beat) {
        Scene3D s = this.s;
        int first = (int)Math.floor(gone) - 3;
        for (int i = first; i < first + AHEAD + 6; i++) {
            float z = (float)(i - gone);
            for (int l = 0; l < 4; l++) s.side(Mc.block(l % 3 == 0 ? "polished_blackstone" : "blackstone"), 1, Scene3D.TOP, l - 2, -1, z);
            for (int k = -1; k <= 1; k += 2) {
                float x = k < 0 ? -3 : 2;
                boolean lamp = Math.floorMod(i, 4) == 0, on = lamp && pulse > 0.25F;
                s.cube(Mc.block(lamp ? on ? "redstone_lamp_on" : "redstone_lamp" : Math.floorMod(i, 4) == 2 ? "note_block" : "polished_blackstone_bricks"), on ? 1.2F : 1, x, -0.6F, z);
                if (Math.floorMod(i, 12) == 6) {
                    s.box(Mc.block("obsidian"), 1, x + (k < 0 ? -1.2F : 1.2F), -0.6F, z, x + 1 + (k < 0 ? -1.2F : 1.2F), 3, z + 1);
                    s.cube(Mc.block("sea_lantern"), 0.8F + pulse * 0.4F, x + (k < 0 ? -1.2F : 1.2F), 3, z);
                }
            }
        }
        for (int l = 1; l < 4; l++) s.flat(Mc.flat(0x50FFFFFF), 1, Scene3D.BLEND, l - 2.02F, 0.01F, -3, l - 1.98F, AHEAD);
        if (pulse > 0.95F && beat % 2 == 0) for (int k = -1; k <= 1; k += 2) this.sparks.puff("note", k * 2.5F, 0.7F, 2 + beat % 3 * 2, 1, 0.2F, 0, 0.8F, 0.6F, 0.5F, beat % 4 == 0 ? 0x55FF55 : 0xFF55FF, true);
    }

    private void pads(boolean[] down, double[] hit, double t) {
        for (int l = 0; l < 4; l++) {
            boolean on = down[l] || t - hit[l] < 0.1;
            Scene3D.Tex lamp = Mc.block(on ? "redstone_lamp_on" : "redstone_lamp");
            this.s.box(lamp, lamp, lamp, on ? 1.25F : 1, Scene3D.BRIGHT, l - 1.96F, 0, -0.45F, l - 1.04F, on ? 0.05F : 0.14F, 0.45F, 16);
            if (down[l]) this.s.flat(Mc.flat(0x28FFE080), 1, Scene3D.BLEND, l - 1.98F, 0.012F, 0.45F, l - 1.02F, AHEAD);
        }
    }

    private static Scene3D.Tex look(int lane) {
        return Mc.block(lane % 3 == 0 ? "gold_block" : "diamond_block");
    }

    private void notes(Rhythm.Play p, double t, float speed) {
        Rhythm.Chart c = p.chart;
        Scene3D s = this.s;
        for (int i = 0; i < c.notes(); i++) {
            float z = (float)((c.time()[i] - t) * speed);
            if (z > AHEAD) break;
            boolean hold = c.end()[i] > c.time()[i];
            float far = (float)((c.end()[i] - t) * speed);
            if (far < -3) continue;
            int l = c.lane()[i];
            float x = l - 1.5F;
            boolean held = p.holding[l] == i, done = p.head[i] != 0, dead = p.head[i] == Rhythm.J_MISS || hold && p.tail[i] == Rhythm.J_MISS;
            Scene3D.Tex t0 = dead ? Mc.block("cobblestone") : look(l);
            if (hold && (p.tail[i] == 0 || dead)) {
                float from = held ? 0 : z, to = Math.min(AHEAD, far);
                if (held) s.wash = 0x50FFFFFF;
                if (to > from) s.box(t0, 1, x - 0.2F, 0.02F, from, x + 0.2F, 0.14F, to);
                if (far < AHEAD) s.box(t0, 1, x - 0.42F, 0.02F, far - 0.12F, x + 0.42F, 0.26F, far + 0.12F);
                if (!done || held) s.box(t0, 1, x - 0.44F, 0.02F, from - 0.25F, x + 0.44F, 0.42F, from + 0.25F);
                s.wash = 0;
            } else if (!hold && !done) {
                s.box(t0, 1, x - 0.44F, 0.02F, z - 0.25F, x + 0.44F, 0.42F, z + 0.25F);
            }
        }
    }

    private void hits(Rhythm.Play p, double[] hit, double t) {
        if (p.lastJudgeAt == this.seen) return;
        this.seen = p.lastJudgeAt;
        if (p.lastJudge == Rhythm.J_MISS || p.lastJudge == 0) return;
        for (int l = 0; l < 4; l++) {
            if (t - hit[l] > 0.05) continue;
            this.sparks.crumbs(look(l), l - 1.5F, 0.3F, 0, 9, 0.3F, 2);
            if (p.lastJudge == Rhythm.J_PERFECT) this.sparks.puff("glint", l - 1.5F, 0.5F, 0, 4, 0.35F, 0.8F, 1, 0.45F, 0.22F, 0xFFFFFF, true);
        }
    }

    private void numbers(Canvas c, Rhythm.Play p, double t) {
        c.rect(0, 0, W, 48, 0xB0000000, 0x00000000);
        Ui.button(c, 3, 16, 16, 16, null, false);
        c.pic(Mc.tex("gui/sprites/widget/page_backward"), 4, 20, 14, 8);
        String score = String.format("%,d", p.score());
        c.text(score, W - 5 - c.textWidth(score, 7), 16, 7, 0xFFFFFFFF);
        c.text(String.format("%.1f%%", p.accuracy()), 23, 16, 7, Ui.GREY);
        Ui.xpBar(c, 23, 27, W - 28, (float)(t / (p.chart.last() + 1)));
        if (p.noFail) c.text("No fail", 23, 36, 7, Ui.GOLD);
        else Ui.hearts(c, W / 2F - 41 + 11, 35, Math.max(p.hp > 0 ? 1 : 0, Math.round(p.hp * 20)), 10);
        double since = t - p.lastJudgeAt;
        if (p.combo >= 2) c.label(String.valueOf(p.combo), W / 2F, 58, 14, Ui.GREEN);
        if (since < 0.45 && p.lastJudge != 0) {
            c.textMid(Rhythm.JUDGE_NAMES[p.lastJudge], W / 2F, 78, 14, JUDGED[p.lastJudge]);
            if (p.lastJudge == Rhythm.J_GREAT || p.lastJudge == Rhythm.J_GOOD) c.textMid(p.lastOffset < 0 ? "early" : "late", W / 2F, 94, 7, Ui.GREY);
        }
        double first = p.chart.notes() > 0 ? p.chart.time()[0] : 0;
        if (t > first - 0.3) return;
        Ui.shade(c, 10, 108, 120, 38);
        c.textMid(p.chart.song().name(), W / 2F, 112, 7, 0xFFFFFFFF);
        c.textMid(p.chart.song().difficulty() + ", " + p.chart.song().bpm() + " BPM", W / 2F, 123, 7, Ui.GREY);
        c.textMid("Get ready: " + (int)Math.ceil(first - t), W / 2F, 134, 7, Ui.GOLD);
    }
}
