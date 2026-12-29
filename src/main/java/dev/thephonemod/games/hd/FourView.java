package dev.thephonemod.games.hd;

import dev.thephonemod.games.ConnectFour;

public final class FourView {
    private static final String[] BLOCK = {null, "redstone_block", "gold_block"};
    private ConnectFour shown;
    private final int[][] cells = new int[ConnectFour.ROWS][ConnectFour.COLS];
    private final float[][] y = new float[ConnectFour.ROWS][ConnectFour.COLS], v = new float[ConnectFour.ROWS][ConnectFour.COLS];
    private final Bits bits = new Bits();
    private float time, won;
    public boolean landed;

    public static void disc(Canvas c, float x, float y, float size, int who, float alpha) {
        c.pic(Mc.block(BLOCK[who]), x, y, size, size, alpha);
    }

    public static final float EDGE = 7;

    public void draw(Canvas c, float x, float top, float cell, ConnectFour g, int hover, int next, float dt) {
        this.time += dt;
        int R = ConnectFour.ROWS, C = ConnectFour.COLS;
        boolean fresh = g != this.shown;
        this.shown = g;
        if (fresh) {
            this.won = 0;
            this.bits.clear();
        }
        float by = top + cell;
        for (int r = 0; r < R; r++) {
            for (int q = 0; q < C; q++) {
                int now = g.cells[r][q];
                if (now != this.cells[r][q]) {
                    this.cells[r][q] = now;
                    this.y[r][q] = fresh ? 0 : -(r + 1);
                    this.v[r][q] = 0;
                }
                if (now == 0 || this.y[r][q] == 0) continue;
                this.v[r][q] += 42 * dt;
                this.y[r][q] += this.v[r][q] * dt;
                if (this.y[r][q] < 0) continue;
                this.y[r][q] = 0;
                this.landed = true;
                this.bits.crumbs(Mc.block(BLOCK[now]), x + (q + 0.5F) * cell, by + (r + 0.9F) * cell, 6, 6, 26);
            }
        }
        if (g.line != null) this.won += dt;
        Ui.window(c, x - EDGE, by - EDGE, C * cell + EDGE * 2, R * cell + EDGE * 2);
        boolean over = g.line != null && this.won > 0.4F;
        for (int r = 0; r < R; r++) for (int q = 0; q < C; q++) Ui.slot(c, x + q * cell, by + r * cell, cell);
        if (hover >= 0 && next > 0 && g.canDrop(hover)) {
            for (int r = 0; r < R; r++) if (g.cells[r][hover] == 0) c.rect(x + hover * cell + 1, by + r * cell + 1, cell - 2, cell - 2, 0x80FFFFFF);
            disc(c, x + hover * cell + 1, top - EDGE + Math.round(Math.sin(this.time * 4)), cell - 2, next, 1);
        }
        for (int r = 0; r < R; r++) {
            for (int q = 0; q < C; q++) {
                if (g.cells[r][q] == 0) continue;
                boolean in = false;
                if (over) for (int[] l : g.line) in |= l[0] == r && l[1] == q;
                float px = x + q * cell + 1, py = by + (r + this.y[r][q]) * cell + 1;
                disc(c, px, py, cell - 2, g.cells[r][q], 1);
                if (over && !in) c.rect(px, py, cell - 2, cell - 2, 0x90000000);
                if (in && (int)(this.time * 4) % 2 == 0) c.rect(px, py, cell - 2, cell - 2, 0x60FFFFFF);
            }
        }
        if (over && this.won - dt <= 0.4F) for (int[] l : g.line) this.bits.firework(x + (l[1] + 0.5F) * cell, by + (l[0] + 0.5F) * cell, g.winner == 1 ? 0xFF5555 : 0xFFFF55);
        this.bits.draw(c, dt);
    }
}
