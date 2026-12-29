package dev.thephonemod.games.hd;

import dev.thephonemod.games.Bets;
import dev.thephonemod.games.CatGrid;

public final class CatStage extends Stage {
    private static final float[] LEVEL_X = {4, 34, 64, 106}, LEVEL_W = {29, 29, 41, 30};
    private static final String[] LOOKS = {"tabby", "black", "red", "siamese", "british_shorthair", "calico", "persian", "ragdoll", "white", "jellie", "all_black"};
    private static final String[] WOOL = {"lime", "light_blue", "cyan", "purple", "yellow", "blue", "pink", "red", "green", "magenta", "white"};
    private static final float BOARD = 126, X = 7, Y = 73, PICK_Y = 207;

    private CatGrid game;
    private int at = -1, wrongAt = -1, coins;
    private float wrongFor, solvedFor;
    private boolean notes, paid, record;
    private final Bits bits = new Bits();

    public CatStage(Phone phone) {
        super(phone);
        this.fresh(CatGrid.Level.values()[Math.max(0, Math.min(3, phone.get("purrzle.level")))]);
    }

    public CatGrid game() {
        return this.game;
    }

    public void fresh(CatGrid.Level level) {
        this.game = new CatGrid(level, System.nanoTime());
        this.at = this.wrongAt = -1;
        this.notes = this.paid = false;
        this.solvedFor = 0;
        this.bits.clear();
        if (this.phone.get("purrzle.level") != level.ordinal()) this.phone.set("purrzle.level", level.ordinal());
    }

    @Override
    public Bets.Round round() {
        CatGrid g = this.game;
        boolean begun = g.mistakes + g.hints > 0;
        for (int i = 0; i < g.grid.length && !begun; i++) begun = !g.given[i] && g.grid[i] >= 0;
        Bets.End end = g.mistakes + g.hints > 0 ? Bets.End.LOST : g.solved() ? Bets.End.WON : null;
        double times = switch (g.level) {
            case MINI -> 1.2;
            case EASY -> 1.5;
            case MEDIUM -> 2;
            case HARD -> 3;
        };
        return Bets.Round.of("Purrzle", g, begun, end, 0, new Bets.Offer("Solve it with no hints and no mistakes", times));
    }

    @Override
    public boolean busy() {
        return false;
    }

    private void put(int cat) {
        CatGrid g = this.game;
        if (this.at < 0 || g.given[this.at] || cat >= g.n || g.solved()) return;
        if (this.notes) {
            g.toggleNote(this.at, cat);
            this.phone.sound("tap");
        } else if (g.grid[this.at] == cat) {
            g.place(this.at, -1);
        } else if (g.place(this.at, cat)) {
            float s = BOARD / g.n;
            this.bits.puff("heart", X + (this.at % g.n + 0.5F) * s, Y + (this.at / g.n + 0.5F) * s, 4, s / 3, 12, 22, 0.7F, 7, 0xFFFFFFFF);
            this.phone.sound("place");
        } else {
            this.wrongAt = this.at;
            this.wrongFor = 0.5F;
            this.phone.sound("bad");
        }
        this.check();
    }

    private void check() {
        if (!this.game.solved() || this.paid) return;
        this.paid = true;
        String key = "purrzle.best." + this.game.level.name();
        int took = Math.max(1, Math.round(this.game.seconds(System.currentTimeMillis()) * 10)), best = this.phone.get(key);
        this.record = this.game.hints == 0 && (best == 0 || took < best);
        if (this.record) this.phone.set(key, took);
        this.coins = this.phone.finished(this.game);
        this.phone.sound("win");
    }

    private void erase() {
        if (this.at < 0 || this.game.given[this.at] || this.game.solved()) return;
        this.game.place(this.at, -1);
        this.game.notes[this.at] = 0;
    }

    private int cell(float x, float y) {
        if (!in(x, y, X, Y, BOARD, BOARD)) return -1;
        float s = BOARD / this.game.n;
        return (int)((y - Y) / s) * this.game.n + (int)((x - X) / s);
    }

    private float[] pickSpot(int i) {
        int row = this.game.n > 6 ? 5 : this.game.n > 4 ? 3 : 2;
        return new float[]{5 + i % row * 20, PICK_Y + i / row * 21};
    }

    @Override
    public void release(float x, float y) {
        if (onBack(x, y)) {
            this.phone.back();
            return;
        }
        for (int i = 0; i < 4; i++) {
            if (in(x, y, LEVEL_X[i], 37, LEVEL_W[i], 14)) {
                this.fresh(CatGrid.Level.values()[i]);
                this.phone.sound("tap");
                return;
            }
        }
        if (this.game.solved()) {
            if (in(x, y, 20, 226, 100, 20)) this.fresh(this.game.level);
            return;
        }
        if (in(x, y, 104, 54, 32, 14)) {
            int h = this.game.hint(this.at);
            if (h >= 0) this.at = h;
            this.phone.sound("good");
            this.check();
        } else if (in(x, y, 107, PICK_Y, 29, 18)) {
            this.notes = !this.notes;
            this.phone.sound("tap");
        } else if (in(x, y, 107, PICK_Y + 21, 29, 18)) {
            this.erase();
        } else if (this.cell(x, y) >= 0) {
            this.at = this.cell(x, y);
        } else {
            for (int i = 0; i < this.game.n; i++) {
                float[] p = this.pickSpot(i);
                if (in(x, y, p[0], p[1], 19, 19)) this.put(i);
            }
        }
    }

    @Override
    public void second(float x, float y) {
        if (this.cell(x, y) < 0) return;
        this.at = this.cell(x, y);
        this.notes = !this.notes;
    }

    @Override
    public boolean key(int code) {
        int n = this.game.n;
        if (code >= 30 && code <= 38) this.put(code - 30);
        else if (code == 17) this.notes = !this.notes;
        else if (code == 39 || code == 76 || code == 42) this.erase();
        else if (code >= RIGHT && code <= UP) {
            int r = Math.max(0, this.at) / n, c = Math.max(0, this.at) % n;
            if (this.at >= 0) {
                if (code == UP) r = (r + n - 1) % n;
                if (code == DOWN) r = (r + 1) % n;
                if (code == LEFT) c = (c + n - 1) % n;
                if (code == RIGHT) c = (c + 1) % n;
            }
            this.at = r * n + c;
        } else return false;
        return true;
    }

    private static Scene3D.Tex face(int breed) {
        return Mc.catFace("entity/cat/cat_" + LOOKS[breed] + "|entity/cat/" + LOOKS[breed]);
    }

    private static void cat(Canvas c, int breed, float x, float y, float size) {
        c.pic(Mc.block(WOOL[breed] + "_wool"), x, y, size, size);
        float u = Math.max(1, (float)Math.floor(size * c.k * 0.9F / 10)) / c.k * 10;
        c.pic(face(breed), Math.round((x + (size - u) / 2) * c.k) / c.k, Math.round((y + (size - u) / 2) * c.k) / c.k, u, u);
    }

    private static String clock(int tenths) {
        return tenths / 600 + ":" + (tenths / 10 % 60 < 10 ? "0" : "") + tenths / 10 % 60;
    }

    @Override
    public void draw(Canvas c, float dt, boolean running) {
        CatGrid g = this.game;
        this.time += dt;
        this.wrongFor = Math.max(0, this.wrongFor - dt);
        c.tile(Mc.block("spruce_planks"), 0, 0, W, H, 16);
        c.rect(0, 0, W, H, 0x70000000);
        this.backButton(c);
        c.textMid("Purrzle", W / 2F, 17, 14, 0xFFFFFFFF);
        String t = clock(Math.round(g.seconds(System.currentTimeMillis()) * 10));
        c.text(t, W - 5 - c.textWidth(t, 7), 21, 7, Ui.GOLD);
        for (int i = 0; i < 4; i++) Ui.button(c, LEVEL_X[i], 37, LEVEL_W[i], 14, CatGrid.Level.values()[i].label, g.level.ordinal() == i || this.hot(LEVEL_X[i], 37, LEVEL_W[i], 14));
        c.text(g.mistakes == 0 ? "No mistakes" : g.mistakes == 1 ? "1 mistake" : g.mistakes + " mistakes", 7, 58, 7, g.mistakes == 0 ? 0xFFFFFFFF : Ui.RED);
        if (!g.solved()) Ui.button(c, 104, 54, 32, 14, "Hint", this.hot(104, 54, 32, 14));

        Ui.window(c, X - 5, Y - 5, BOARD + 10, BOARD + 10);
        float s = BOARD / g.n;
        int same = this.at >= 0 ? g.grid[this.at] : -1;
        for (int i = 0; i < g.n * g.n; i++) {
            float x = X + i % g.n * s, y = Y + i / g.n * s;
            boolean dark = (i / g.n / g.level.boxR + i % g.n / g.level.boxC) % 2 == 0;
            c.pic(Mc.block(dark ? "oak_planks" : "birch_planks"), x, y, s, s);
            if (g.grid[i] >= 0) {
                cat(c, g.cats[g.grid[i]], x + 1, y + 1, s - 2);
                if (!g.given[i]) c.rect(x + s - 3.5F, y + s - 3.5F, 2.5F, 2.5F, g.wrong(i) ? 0xFFFF5555 : 0xFF55FFFF);
            } else {
                int per = g.n > 4 ? 3 : 2;
                float u = (s - 2) / per;
                for (int v = 0; v < g.n; v++) if ((g.notes[i] >> v & 1) != 0) c.pic(face(g.cats[v]), x + 1 + v % per * u, y + 1 + v / per * u, u - 0.33F, u - 0.33F);
            }
            if (this.at >= 0 && i != this.at && g.sees(i, this.at)) c.rect(x, y, s, s, 0x30FFFFFF);
            if (same >= 0 && g.grid[i] == same) c.rect(x, y, s, s, 0x50FFFF55);
            if (g.wrong(i) || i == this.wrongAt && this.wrongFor > 0 && (int)(this.wrongFor * 12) % 2 == 0) c.rect(x, y, s, s, 0x80FF2020);
        }
        for (int k = 0; k <= g.n; k++) {
            boolean col = k % g.level.boxC == 0, row = k % g.level.boxR == 0;
            c.rect(X + k * s - (col ? 0.67F : 0.17F), Y, col ? 1.33F : 0.33F, BOARD, col ? 0xFF2A1A0C : 0x80402810);
            c.rect(X, Y + k * s - (row ? 0.67F : 0.17F), BOARD, row ? 1.33F : 0.33F, row ? 0xFF2A1A0C : 0x80402810);
        }
        if (this.at >= 0 && !g.solved()) c.slices(Mc.tex("gui/sprites/hud/hotbar_selection"), 24, X + this.at % g.n * s - 2, Y + this.at / g.n * s - 2, s + 4, s + 4, 4);
        this.bits.draw(c, dt);
        if (g.solved()) this.won(c, dt);
        else this.tools(c);
        if (!running) paused(c);
    }

    private void tools(Canvas c) {
        CatGrid g = this.game;
        for (int i = 0; i < g.n; i++) {
            float[] p = this.pickSpot(i);
            Ui.well(c, p[0], p[1], 19, 19);
            cat(c, g.cats[i], p[0] + 1.5F, p[1] + 1.5F, 16);
            if (g.placed(i) >= g.n) c.rect(p[0] + 1, p[1] + 1, 17, 17, 0xB0202020);
            else if (this.hot(p[0], p[1], 19, 19)) c.rect(p[0] + 1, p[1] + 1, 17, 17, 0x60FFFFFF);
        }
        Ui.button(c, 107, PICK_Y, 29, 18, "Notes", this.notes || this.hot(107, PICK_Y, 29, 18));
        Ui.button(c, 107, PICK_Y + 21, 29, 18, "Erase", this.hot(107, PICK_Y + 21, 29, 18));
        String s = this.at < 0 ? "Each cat once in every line and box" : g.grid[this.at] >= 0 ? CatGrid.BREEDS[g.cats[g.grid[this.at]]] : this.notes ? "Notes are on" : "Pick a cat";
        c.textMid(s, W / 2F, 254, this.at < 0 ? 4.67F : 7, 0xFFFFFFFF);
    }

    private void won(Canvas c, float dt) {
        float was = this.solvedFor;
        this.solvedFor += dt;
        for (int i = 0; i < 4; i++) if (was <= i * 0.5F && this.solvedFor > i * 0.5F) this.bits.firework(30 + i * 27, 90 + i % 2 * 40, new int[]{0xFF5555, 0x55FF55, 0x55FFFF, 0xFFFF55}[i]);
        c.textMid(this.record ? "New best time!" : "Solved!", W / 2F, 206, 7, this.record ? Ui.GREEN : 0xFFFFFFFF);
        if (this.coins > 0) c.textMid("+" + this.coins + " coins", W / 2F, 216, 7, Ui.GOLD);
        Ui.button(c, 20, 226, 100, 20, "New puzzle", this.hot(20, 226, 100, 20));
        int best = this.phone.get("purrzle.best." + this.game.level.name());
        if (best > 0) c.textMid("Best: " + clock(best), W / 2F, 252, 7, Ui.GREY);
    }
}
