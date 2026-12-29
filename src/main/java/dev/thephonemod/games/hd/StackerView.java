package dev.thephonemod.games.hd;

import dev.thephonemod.games.StackerGame;
import java.util.ArrayList;
import java.util.List;

public final class StackerView extends Stage {
    private static final String[] BLOCKS = {"diamond_block", "gold_block", "amethyst_block", "emerald_block", "redstone_block", "lapis_block", "copper_block", "cobblestone"};
    private static final String[] TIMES = {"", "Single", "Double", "Triple", "Quad"};

    public record Rival(String name, short[] rows, int incoming, boolean out) {
    }

    public record Battle(List<Rival> rivals, int place, int players, String winner) {
    }

    private StackerGame game;
    private Battle battle;
    private float countdown;
    private boolean best;
    private int coins;
    private final Bits bits = new Bits();
    private final int[][] was = new int[StackerGame.VISIBLE][StackerGame.W];
    private final List<float[]> flashes = new ArrayList<>();
    private int[][] last = new int[0][];
    private int seen, pieces;
    private float bump;

    public StackerView(Phone phone) {
        super(phone);
    }

    public void show(StackerGame game, Battle battle, float countdown, boolean best, int coins) {
        if (this.game != game) {
            this.seen = game.clears().size();
            this.pieces = game.pieces();
            this.bits.clear();
            this.flashes.clear();
            this.last = new int[0][];
            this.overFor = 0;
        }
        this.game = game;
        this.battle = battle;
        this.countdown = countdown;
        this.best = best;
        this.coins = coins;
    }

    @Override
    public boolean busy() {
        return this.game != null && !this.game.over();
    }

    public int tapped(float x, float y) {
        if (this.game == null) return 0;
        if (!this.game.over()) return onBack(x, y) ? 1 : 0;
        int b = this.resultsTap(x, y);
        return b == 0 ? 0 : this.battle != null ? 3 : b + 1;
    }

    static String clock(long ms, boolean fine) {
        return fine ? String.format("%d:%02d.%02d", ms / 60000, ms / 1000 % 60, ms / 10 % 100) : String.format("%d:%02d", ms / 60000, ms / 1000 % 60);
    }

    @Override
    public void draw(Canvas c, float dt, boolean running) {
        StackerGame g = this.game;
        if (!running) dt = 0;
        this.time += dt;
        this.bump = Math.max(0, this.bump - dt * 9);
        boolean fight = this.battle != null;
        float cell = Math.round((fight ? 9 : 10.667F) * c.k) / c.k, bw = cell * 10, bh = cell * 20;
        float x0 = Math.round((fight ? 7 : 4) * c.k) / c.k, y0 = 36, side = x0 + bw + 3;
        c.tile(Mc.block("deepslate_tiles"), 0, 0, W, H, 16);
        c.rect(0, 0, W, H, 0x90000000);
        this.head(c, g);
        Ui.window(c, x0 - 4, y0 - 4, W - x0 * 2 + 8, bh + 8);
        Ui.well(c, x0 - 1, y0 - 1, bw + 2, bh + 2);
        c.rect(x0, y0, bw, bh, 0xFF101014);
        c.push().move(0, this.bump * 1.2F);
        for (int i = 1; i < 10; i++) c.rect(x0 + i * cell, y0, 1 / c.k, bh, 0xFF1E1E24);
        for (int i = 1; i < 20; i++) c.rect(x0, y0 + i * cell, bw, 1 / c.k, 0xFF1E1E24);
        this.changes(g, x0, y0, cell);
        for (int y = 0; y < 20; y++) {
            for (int x = 0; x < 10; x++) if (g.cell(x, y) != 0) this.block(c, g.cell(x, y) - 1, x0 + x * cell, y0 + (19 - y) * cell, cell);
        }
        if (!g.over() && this.countdown <= 0) this.piece(c, g, x0, y0, cell);
        c.pop();
        for (int i = this.flashes.size() - 1; i >= 0; i--) {
            float[] f = this.flashes.get(i);
            f[1] -= dt * 5;
            if (f[1] <= 0) this.flashes.remove(i);
            else c.rect(x0, y0 + (19 - f[0]) * cell, bw, cell, Canvas.alpha(0xFFFFFF, f[1] * 0.8F));
        }
        int in = Math.min(20, g.incomingLines());
        if (in > 0) c.rect(x0 - 3, y0 + bh - in * cell, 2, in * cell, 0xFFFF5555);
        this.panel(c, g, side, y0, x0);
        this.bits.draw(c, dt);
        this.said(c, g, x0 + bw / 2, y0 + bh, cell);
        if (fight) this.rivals(c, y0 + bh + 8);
        if (this.countdown > 0 && !g.over()) c.textMid(this.countdown > 1 ? "Ready" : "Go!", x0 + bw / 2, y0 + bh / 2 - 14, 21, 0xFFFFFFFF);
        if (g.over()) this.end(c, g, dt);
        else if (!running) paused(c);
    }

    private void head(Canvas c, StackerGame g) {
        this.backButton(c);
        String left = switch (g.mode) {
            case SPRINT -> clock(g.elapsed(), true);
            case BLITZ -> clock(Math.max(0, StackerGame.BLITZ_MS - g.elapsed()), false);
            default -> String.format("%,d", g.score());
        };
        c.text(this.battle != null ? "Battle" : g.mode.title, 23, 15, 7, 0xFFFFFFFF);
        c.text(left, W - 5 - c.textWidth(left, 7), 15, 7, Ui.GOLD);
        float part = switch (g.mode) {
            case SPRINT -> g.lines() / (float)StackerGame.SPRINT_LINES;
            case BLITZ -> 1 - g.elapsed() / (float)StackerGame.BLITZ_MS;
            case MARATHON -> g.lines() % 10 / 10F;
            default -> 0;
        };
        if (this.battle == null) Ui.xpBar(c, 23, 25, W - 28, Math.max(0, part));
    }

    private void block(Canvas c, int kind, float x, float y, float cell) {
        c.pic(Mc.block(BLOCKS[Math.max(0, Math.min(7, kind))]), x, y, cell, cell);
    }

    private void piece(Canvas c, StackerGame g, float x0, float y0, float cell) {
        int[][] cs = StackerGame.cells(g.kind(), g.rot());
        this.last = new int[4][];
        for (int i = 0; i < 4; i++) {
            int x = g.px() + cs[i][0], y = g.ghostY() + cs[i][1];
            this.last[i] = new int[]{x, y, g.kind()};
            if (y >= 20) continue;
            float px = x0 + x * cell, py = y0 + (19 - y) * cell;
            c.pic(Mc.block(BLOCKS[g.kind()]), px, py, cell, cell, 0.3F);
        }
        float t = Math.max(1, Math.round(c.k * 0.5F)) / c.k;
        for (int[] a : this.last) {
            if (a[1] >= 20) continue;
            float px = x0 + a[0] * cell, py = y0 + (19 - a[1]) * cell;
            if (!this.mine(a[0], a[1] + 1)) c.rect(px, py, cell, t, 0xB0FFFFFF);
            if (!this.mine(a[0], a[1] - 1)) c.rect(px, py + cell - t, cell, t, 0xB0FFFFFF);
            if (!this.mine(a[0] - 1, a[1])) c.rect(px, py, t, cell, 0xB0FFFFFF);
            if (!this.mine(a[0] + 1, a[1])) c.rect(px + cell - t, py, t, cell, 0xB0FFFFFF);
        }
        float lock = g.lockProgress();
        for (int[] a : cs) {
            int x = g.px() + a[0], y = g.py() + a[1];
            if (y >= 20) continue;
            this.block(c, g.kind(), x0 + x * cell, y0 + (19 - y) * cell, cell);
            if (lock > 0) c.rect(x0 + x * cell, y0 + (19 - y) * cell, cell, cell, Canvas.alpha(0xFFFFFF, lock * 0.4F));
        }
    }

    private boolean mine(int x, int y) {
        for (int[] a : this.last) if (a[0] == x && a[1] == y) return true;
        return false;
    }

    private void changes(StackerGame g, float x0, float y0, float cell) {
        if (g.pieces() != this.pieces) {
            this.pieces = g.pieces();
            boolean cleared = false;
            while (this.seen < g.clears().size()) cleared |= g.clears().get(this.seen++).lines() > 0;
            for (int[] a : this.last) if (a[1] < 20) this.was[a[1]][a[0]] = a[2] + 1;
            if (cleared) {
                for (int y = 0; y < 20; y++) {
                    boolean full = true;
                    for (int x = 0; x < 10; x++) full &= this.was[y][x] != 0;
                    if (!full) continue;
                    this.flashes.add(new float[]{y, 1});
                    for (int x = 0; x < 10; x++) this.bits.crumbs(Mc.block(BLOCKS[this.was[y][x] - 1]), x0 + (x + 0.5F) * cell, y0 + (19.5F - y) * cell, 6, 4, 46);
                }
            } else if (this.last.length > 0) {
                for (int[] a : this.last) if (a[1] < 20 && !this.mine(a[0], a[1] - 1)) this.bits.puff("generic_*8", x0 + (a[0] + 0.5F) * cell, y0 + (20 - a[1]) * cell, 1, 4, 10, 4, 0.35F, 5, 0xFFC8C8C8);
            }
            this.bump = 1;
        }
        for (int y = 0; y < 20; y++) for (int x = 0; x < 10; x++) this.was[y][x] = g.cell(x, y);
    }

    private void mini(Canvas c, int kind, float x, float y, float s, float alpha) {
        int[][] cs = StackerGame.cells(kind, 0);
        int left = 9, right = -9, top = -9, low = 9;
        for (int[] a : cs) {
            left = Math.min(left, a[0]); right = Math.max(right, a[0]);
            top = Math.max(top, a[1]); low = Math.min(low, a[1]);
        }
        float w = (right - left + 1) * s, h = (top - low + 1) * s;
        for (int[] a : cs) c.pic(Mc.block(BLOCKS[kind]), x - w / 2 + (a[0] - left) * s, y - h / 2 + (top - a[1]) * s, s, s, alpha);
    }

    private void panel(Canvas c, StackerGame g, float x, float y, float edge) {
        float w = W - edge - x, mid = x + w / 2, s = Math.min(5, (w - 4) / 4);
        c.textMidInk("Hold", mid, y, Ui.INK);
        Ui.well(c, x, y + 6, w, 15);
        if (g.hold() >= 0) this.mini(c, g.hold(), mid, y + 13.5F, s, g.holdUsed() ? 0.35F : 1);
        c.textMidInk("Next", mid, y + 26, Ui.INK);
        List<Integer> next = g.preview();
        Ui.well(c, x, y + 32, w, next.size() * 14 + 2);
        for (int i = 0; i < next.size(); i++) this.mini(c, next.get(i), mid, y + 40 + i * 14, s, 1);
        float at = y + 32 + next.size() * 14 + 8;
        at = this.stat(c, "Lines", g.mode == StackerGame.Mode.SPRINT ? g.lines() + "/40" : String.valueOf(g.lines()), mid, at);
        if (g.mode == StackerGame.Mode.MARATHON || g.mode == StackerGame.Mode.BLITZ) at = this.stat(c, "Level", String.valueOf(g.level()), mid, at);
        at = this.stat(c, "Speed", String.format("%.1f", g.pps()), mid, at);
        if (this.battle != null) this.stat(c, "Sent", String.valueOf(g.attackSent()), mid, at);
    }

    private float stat(Canvas c, String name, String value, float mid, float y) {
        c.textMidInk(name, mid, y, Ui.INK);
        c.text(value, mid - c.textWidth(value, c.textWidth(value, 7) > 25 ? 4.67F : 7) / 2, y + 7, c.textWidth(value, 7) > 25 ? 4.67F : 7, 0xFFFFFFFF);
        return y + 20;
    }

    private void said(Canvas c, StackerGame g, float mid, float low, float cell) {
        StackerGame.Clear l = g.lastClear();
        if (l == null || g.elapsed() - l.at() > 1500) return;
        float al = Math.min(1, (1500 - (g.elapsed() - l.at())) / 500F);
        String s = l.perfect() ? "Perfect clear!" : l.tspin() ? (l.mini() ? "Mini T-spin " : "T-spin ") + TIMES[Math.min(4, l.lines())] : l.lines() < 2 ? "" : TIMES[Math.min(4, l.lines())] + "!";
        if (al < 0.05F) return;
        float y = this.battle != null ? low - 34 : low + 7;
        if (!s.isEmpty()) c.textMid((l.b2b() ? "Back to back " : "") + s, this.battle != null ? mid : W / 2F, y, 7, Canvas.alpha(l.perfect() || l.lines() == 4 ? 0xFFFF55 : l.tspin() ? 0xFF55FF : 0xFFFFFF, al));
        if (l.combo() >= 1) c.textMid("Combo x" + l.combo(), this.battle != null ? mid : W / 2F, y + 10, 7, Canvas.alpha(0x55FFFF, al));
    }

    private void rivals(Canvas c, float y) {
        List<Rival> all = this.battle.rivals();
        int n = Math.max(1, all.size());
        float u = n <= 4 ? 2 : n <= 5 ? 1.67F : 1.33F, w = u * 10, gap = (W - n * w) / (n + 1);
        for (int i = 0; i < all.size(); i++) {
            Rival r = all.get(i);
            float x = gap + i * (w + gap);
            Ui.well(c, x - 1, y - 1, w + 2, u * 20 + 2);
            c.rect(x, y, w, u * 20, r.out() ? 0xFF301010 : 0xFF101014);
            for (int b = 0; b < 20; b++) for (int a = 0; a < 10; a++) if ((r.rows()[b] >> a & 1) != 0) c.pic(Mc.block(r.out() ? "netherrack" : "stone"), x + a * u, y + (19 - b) * u, u, u);
            if (r.incoming() > 0) c.rect(x - 3, y + (20 - Math.min(20, r.incoming())) * u, 1, Math.min(20, r.incoming()) * u, 0xFFFF5555);
            String name = r.name();
            while (name.length() > 2 && c.textWidth(name, 4.67F) > w + gap - 2) name = name.substring(0, name.length() - 1);
            c.textMid(name, x + w / 2, y + u * 20 + 3, 4.67F, r.out() ? 0xFF808080 : 0xFFFFFFFF);
        }
    }

    private void end(Canvas c, StackerGame g, float dt) {
        this.overFor += dt;
        String line = g.lines() + " lines, " + String.format("%.2f", g.pps()) + " a second";
        if (this.battle != null) {
            int p = this.battle.place();
            this.results(c, p == 1 ? "You win!" : p > 0 ? "#" + p + " of " + this.battle.players() : "Knocked out", p == 1, null, false, this.battle.winner() == null ? "Others still play..." : p == 1 ? "" : this.battle.winner() + " won", g.lines() + " lines, " + g.attackSent() + " sent", 0, "Leave battle");
            return;
        }
        boolean sprint = g.mode == StackerGame.Mode.SPRINT;
        String score = sprint ? g.won() ? clock(g.elapsed(), true) : g.lines() + "/40 lines" : String.format("%,d", g.score());
        this.results(c, !g.won() ? "Game over!" : sprint ? "Sprint complete!" : g.mode == StackerGame.Mode.BLITZ ? "Time's up!" : "Marathon complete!", g.won(), score, this.best, g.mode.title, line, this.coins, "Play again");
    }
}
