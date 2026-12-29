package dev.thephonemod.games.hd;

import dev.thephonemod.games.Bets;
import dev.thephonemod.games.BlockGame;

public final class BlocksStage extends Stage {
    private static final int N = BlockGame.SIZE;
    private static final String[] ORES = {"stone", "redstone_block", "copper_block", "gold_block", "emerald_block", "diamond_block", "lapis_block", "amethyst_block"};
    private static final float CELL = 16, BX = (W - CELL * N) / 2, BY = 62, TRAY_Y = 208, TRAY_H = 44, SLOT = 43, TX = 5.5F;

    private BlockGame game;
    private final Bits bits = new Bits();
    private final float[][] pop = new float[N][N], gone = new float[N][N];
    private final int[][] goneCol = new int[N][N];
    private final float[] deal = new float[3];
    private int pick = -1, coins, lastMoves;
    private boolean dragging, moved, paid;
    private float atX, atY, startX, startY, shown, shake, sayFor;
    private String say = "";

    public BlocksStage(Phone phone) {
        super(phone);
        this.fresh();
    }

    private void fresh() {
        this.game = new BlockGame(System.nanoTime());
        this.pick = -1;
        this.paid = false;
        this.overFor = 0;
        this.shown = 0;
        for (int i = 0; i < 3; i++) this.deal[i] = 1 + i * 0.3F;
    }

    public BlockGame game() {
        return this.game;
    }

    private static Scene3D.Tex ore(int col) {
        return Mc.block(ORES[col]);
    }

    @Override
    public String disc() {
        return "blocks";
    }

    @Override
    public Bets.Round round() {
        Bets.End end = this.game.over() ? Bets.End.LOST : null;
        return Bets.Round.of("Blocks", this.game, this.game.moves() > 0, end, this.game.score(), Bets.reach("points", this.phone.get("blocks"), 400, 1000, 2500));
    }

    @Override
    public boolean busy() {
        return this.dragging;
    }

    private int[] spot(BlockGame.Piece p, float x, float y) {
        int cx = Math.round((x - BX) / CELL - p.width() / 2F), cy = Math.round((y - BY) / CELL - p.height() / 2F);
        if (this.game.fits(p, cx, cy)) return new int[]{cx, cy};
        if (x < BX - 12 || x > BX + N * CELL + 12 || y < BY - 14 || y > BY + N * CELL + 12) return null;
        int[] best = null;
        float bd = 0.95F;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                float d = (float)Math.hypot(cx + dx + p.width() / 2F - (x - BX) / CELL, cy + dy + p.height() / 2F - (y - BY) / CELL);
                if (d < bd && this.game.fits(p, cx + dx, cy + dy)) {
                    bd = d;
                    best = new int[]{cx + dx, cy + dy};
                }
            }
        }
        return best;
    }

    @Override
    public void press(float x, float y) {
        this.startX = this.atX = x;
        this.startY = this.atY = y;
        this.moved = false;
        if (this.game.over()) return;
        int i = (int)((x - TX) / SLOT);
        if (y >= TRAY_Y && y < TRAY_Y + TRAY_H && x >= TX && i < 3 && this.game.tray(i) != null) {
            this.dragging = true;
            this.pick = this.pick == i ? -1 : i;
            if (this.pick < 0) this.dragging = false;
            this.phone.sound("tap");
        }
    }

    @Override
    public void drag(float x, float y) {
        this.atX = x;
        this.atY = y;
        if (Math.hypot(x - this.startX, y - this.startY) > 5) this.moved = true;
    }

    @Override
    public void hover(float x, float y) {
        super.hover(x, y);
        if (!this.dragging) {
            this.atX = x;
            this.atY = y;
        }
    }

    @Override
    public void release(float x, float y) {
        this.atX = x;
        this.atY = y;
        boolean was = this.dragging;
        this.dragging = false;
        if (!was && onMusic(x, y)) {
            switchMusic(this.phone, this.disc());
            return;
        }
        if (this.game.over()) {
            int b = this.resultsTap(x, y);
            if (b == 1) this.fresh();
            if (b == 2) this.phone.back();
            return;
        }
        if (onBack(x, y) && !was) {
            this.phone.back();
            return;
        }
        if (this.pick < 0 || was && !this.moved) return;
        BlockGame.Piece p = this.game.tray(this.pick);
        int[] at = p == null ? null : this.spot(p, x, y);
        if (at == null) {
            if (was) {
                this.deal[this.pick] = 0.5F;
                this.pick = -1;
            }
            return;
        }
        this.put(p, at[0], at[1]);
    }

    private void put(BlockGame.Piece p, int x, int y) {
        int[][] before = new int[N][N];
        for (int r = 0; r < N; r++) for (int q = 0; q < N; q++) before[r][q] = this.game.cell(q, r);
        for (int[] q : p.cells()) before[y + q[1]][x + q[0]] = p.color();
        int lines = this.game.linesCleared(), score = this.game.score();
        boolean last = this.trayLeft() == 1;
        if (!this.game.place(this.pick, x, y)) return;
        this.pick = -1;
        for (int[] q : p.cells()) this.pop[y + q[1]][x + q[0]] = 1;
        if (last) for (int i = 0; i < 3; i++) this.deal[i] = 1 + i * 0.3F;
        int n = this.game.linesCleared() - lines;
        this.phone.sound("place");
        if (n == 0) return;
        this.phone.set("lines", n);
        for (int r = 0; r < N; r++) {
            for (int q = 0; q < N; q++) {
                if (!this.game.lastRows().contains(r) && !this.game.lastCols().contains(q)) continue;
                this.goneCol[r][q] = before[r][q];
                this.gone[r][q] = 1 + (float)Math.hypot(q - x, r - y) * 0.12F;
            }
        }
        this.shake = Math.min(1, 0.35F + n * 0.2F);
        int won = this.game.score() - score;
        this.say = (this.game.streak() > 1 ? "Streak x" + this.game.streak() + "  +" : "+") + won;
        this.sayFor = 1.5F;
        this.phone.sound(n > 1 || this.game.streak() > 1 ? "great" : "good");
        if (n > 2) this.bits.firework(W / 2F, BY + 50, 0xFFD83D);
    }

    private int trayLeft() {
        int n = 0;
        for (int i = 0; i < 3; i++) if (this.game.tray(i) != null) n++;
        return n;
    }

    @Override
    public boolean key(int code) {
        if (!this.game.over() || code != SPACE && code != R || this.overFor < 1) return false;
        this.fresh();
        return true;
    }

    @Override
    public void draw(Canvas c, float dt, boolean running) {
        BlockGame g = this.game;
        this.time += dt;
        this.shake = Math.max(0, this.shake - dt * 3);
        this.shown += (g.score() - this.shown) * Math.min(1, dt * 9);
        if (g.score() - this.shown < 0.6F) this.shown = g.score();
        if (g.over()) {
            this.overFor += dt;
            if (!this.paid) {
                this.paid = true;
                this.pick = -1;
                this.coins = this.phone.finished(g);
                this.phone.sound("bad");
            }
        }
        c.tile(Mc.block("dirt"), 0, 0, W, H, 16);
        c.rect(0, 0, W, H, 0xA0000000);
        float mid = W / 2F;
        int best = Math.max(this.phone.get("blocks"), g.score());
        this.backButton(c);
        this.musicButton(c);
        c.label(String.format("%,d", Math.round(this.shown)), mid, 18, 14, Ui.GREEN);
        String b = "Best " + String.format("%,d", best);
        c.textMid(b, mid, 36, 4.67F, 0xFFFFFFFF);
        if (g.streak() > 1) c.text("x" + g.streak(), W - 6 - c.textWidth("x" + g.streak(), 7), 21, 7, Ui.GOLD);
        Ui.window(c, 0, BY - 17, W, TRAY_Y + TRAY_H + 7 - (BY - 17));
        c.text("Chest", 6, BY - 10, 7, Ui.INK);
        c.text("Inventory", 6, TRAY_Y - 10, 7, Ui.INK);
        this.board(c, g, dt);
        this.tray(c, g, dt);
        this.bits.draw(c, dt);
        if (this.sayFor > 0) {
            this.sayFor -= dt;
            c.label(this.say, mid, Math.round(BY + N * CELL / 2 - 5 - (1.5F - this.sayFor) * 14), 14 * Math.min(1, 118 / c.textWidth(this.say, 14)), Canvas.alpha(Ui.GOLD, Math.min(1, this.sayFor * 3)));
        }
        if (g.over()) this.results(c, "Chest full!", false, g.score(), best, g.linesCleared() + " lines, " + g.moves() + " pieces", this.coins);
    }

    private void board(Canvas c, BlockGame g, float dt) {
        BlockGame.Piece held = this.pick >= 0 ? g.tray(this.pick) : null;
        int[] at = held == null ? null : this.spot(held, this.atX, this.atY);
        boolean[][] ghost = new boolean[N][N];
        if (at != null) for (int[] q : held.cells()) ghost[at[1] + q[1]][at[0] + q[0]] = true;
        boolean[] fullR = new boolean[N], fullC = new boolean[N];
        if (at != null) {
            for (int i = 0; i < N; i++) {
                fullR[i] = fullC[i] = true;
                for (int j = 0; j < N; j++) {
                    fullR[i] &= g.cell(j, i) != 0 || ghost[i][j];
                    fullC[i] &= g.cell(i, j) != 0 || ghost[j][i];
                }
            }
        }
        float grey = g.over() ? this.overFor * 14 : -1;
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                float px = BX + x * CELL, py = BY + y * CELL;
                Ui.slot(c, px, py, CELL);
                int col = g.cell(x, y);
                boolean soon = (fullR[y] || fullC[x]) && at != null;
                if (col != 0) {
                    this.pop[y][x] = Math.max(0, this.pop[y][x] - dt * 7);
                    c.pic(N - 1 - y < grey ? Mc.block("cobblestone") : ore(col), px, py - Math.round(this.pop[y][x] * 3), CELL, CELL);
                    if (soon) c.rect(px, py, CELL, CELL, 0x60FFFFFF);
                } else if (ghost[y][x]) {
                    c.pic(ore(held.color()), px, py, CELL, CELL, soon ? 0.85F : 0.5F);
                    if (soon) c.rect(px, py, CELL, CELL, 0x60FFFFFF);
                }
                if (this.gone[y][x] > 0) {
                    float was = this.gone[y][x], now = was - dt * 4;
                    this.gone[y][x] = Math.max(0, now);
                    Scene3D.Tex t = ore(this.goneCol[y][x]);
                    if (now > 0.5F) {
                        c.pic(t, px, py, CELL, CELL);
                        c.pic(Mc.block("destroy_stage_" + Math.max(0, Math.min(9, (int)((1.5F - now) * 10)))), px, py, CELL, CELL, 0.8F);
                    } else if (was > 0.5F) {
                        this.bits.crumbs(t, px + 8, py + 8, 7, 5, 45);
                        this.gone[y][x] = 0;
                    }
                }
            }
        }
    }

    private void tray(Canvas c, BlockGame g, float dt) {
        for (int i = 0; i < 3; i++) {
            float x = TX + SLOT * i;
            Ui.well(c, x, TRAY_Y, SLOT, TRAY_H);
            this.deal[i] = Math.max(0, this.deal[i] - dt * 4);
            BlockGame.Piece p = g.tray(i);
            if (this.pick == i || p != null && this.hot(x, TRAY_Y, SLOT, TRAY_H)) c.rect(x + 1, TRAY_Y + 1, SLOT - 2, TRAY_H - 2, 0x80FFFFFF);
            if (p == null || this.pick == i && this.dragging && this.moved || this.deal[i] > 0.8F) continue;
            this.piece(c, p, x + SLOT / 2, TRAY_Y + TRAY_H / 2, 8, g.fitsAnywhere(p) ? 1 : 0.35F);
        }
        BlockGame.Piece held = this.pick >= 0 ? g.tray(this.pick) : null;
        if (held != null && this.dragging && this.moved) this.piece(c, held, this.atX, this.atY, CELL, 1);
        if (!g.over()) c.textMid(this.pick >= 0 && !this.dragging ? "Now tap a slot" : "Drag a piece, or tap it and a slot", W / 2F, TRAY_Y + TRAY_H + 13, 4.67F, 0xFFFFFFFF);
    }

    private void piece(Canvas c, BlockGame.Piece p, float x, float y, float s, float alpha) {
        float px = Math.round(x - p.width() * s / 2), py = Math.round(y - p.height() * s / 2);
        for (int[] q : p.cells()) c.pic(ore(p.color()), px + q[0] * s, py + q[1] * s, s, s, alpha);
    }
}
