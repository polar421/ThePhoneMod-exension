package dev.thephonemod.games.hd;

import dev.thephonemod.games.Bets;
import dev.thephonemod.games.Sweeper;

public final class SweeperStage extends Stage {
    private static final int[] NUMBERS = {0, 0xFF7FA0FF, 0xFF55FF55, 0xFFFF6A6A, 0xFFFFAA00, 0xFFFF55FF, 0xFF55FFFF, 0xFFFFFF55, 0xFFFFFFFF};

    private Sweeper game;
    private final Bits bits = new Bits();
    private float[] wait, open;
    private boolean[] shown;
    private float[] flagPop;
    private boolean flagMode, paid;
    private float cell, bx, by, shake, startX, startY, held;
    private int coins, touched = -1;
    private boolean down, longDone;

    public SweeperStage(Phone phone) {
        super(phone);
        this.fresh(Sweeper.Level.values()[Math.max(0, Math.min(2, phone.get("sweeper")))]);
    }

    private void fresh(Sweeper.Level level) {
        this.game = new Sweeper(level, System.nanoTime());
        this.phone.set("sweeper", level.ordinal());
        int n = level.cols * level.rows;
        this.wait = new float[n];
        this.open = new float[n];
        this.shown = new boolean[n];
        this.flagPop = new float[n];
        this.paid = false;
        this.overFor = 0;
        this.flagMode = false;
        this.cell = Math.min(16, (int)(Math.min(132F / level.cols, 176F / level.rows) * 3) / 3F);
        this.bx = Math.round((W - this.cell * level.cols) / 2 * 3) / 3F;
        this.by = Math.round((66 + (180 - this.cell * level.rows) / 2) * 3) / 3F;
    }

    public Sweeper game() {
        return this.game;
    }

    @Override
    public Bets.Round round() {
        Sweeper g = this.game;
        Bets.End end = !g.over() ? null : g.state == Sweeper.State.WON ? Bets.End.WON : Bets.End.LOST;
        double times = switch (g.level) {
            case EASY -> 1.5;
            case MEDIUM -> 2;
            case HARD -> 4;
        };
        return Bets.Round.of("Creeper Sweeper", g, g.state != Sweeper.State.READY, end, 0, new Bets.Offer("Clear the " + g.level.label + " lawn", times));
    }

    @Override
    public boolean busy() {
        return false;
    }

    private int at(float x, float y) {
        int cx = (int)Math.floor((x - this.bx) / this.cell), cy = (int)Math.floor((y - this.by) / this.cell);
        return cx < 0 || cy < 0 || cx >= this.game.cols || cy >= this.game.rows ? -1 : cy * this.game.cols + cx;
    }

    @Override
    public void press(float x, float y) {
        this.startX = x;
        this.startY = y;
        this.down = true;
        this.longDone = false;
        this.held = 0;
        this.touched = this.game.over() ? -1 : this.at(x, y);
    }

    @Override
    public void second(float x, float y) {
        int i = this.at(x, y);
        if (i >= 0) this.flag(i);
    }

    private void flag(int i) {
        boolean was = this.game.flagged(i);
        this.game.toggleFlag(i);
        if (this.game.flagged(i) != was) {
            this.flagPop[i] = 1;
            this.phone.sound("place");
        }
    }

    @Override
    public void release(float x, float y) {
        this.down = false;
        int i = this.touched;
        this.touched = -1;
        if (this.game.over() && this.overFor > 2.1F) {
            int b = this.resultsTap(x, y);
            if (b == 1) this.fresh(this.game.level);
            if (b == 2) this.phone.back();
            if (b != 0 || y > 60) return;
        }
        if (onBack(x, y)) {
            this.phone.back();
            return;
        }
        for (int l = 0; l < 3; l++) {
            if (in(x, y, 21 + l * 39, 16, 38, 16)) {
                this.fresh(Sweeper.Level.values()[l]);
                this.phone.sound("tap");
                return;
            }
        }
        if (in(x, y, W / 2F - 11, 36, 22, 22)) {
            this.fresh(this.game.level);
            return;
        }
        if (in(x, y, 8, 253, 124, 22)) {
            this.flagMode = x >= 70;
            this.phone.sound("tap");
            return;
        }
        if (this.longDone || i < 0 || this.at(x, y) != i || this.game.over()) return;
        if (this.flagMode && !this.game.open(i) && this.game.state != Sweeper.State.READY) this.flag(i);
        else this.dig(i);
    }

    private void dig(int i) {
        Sweeper g = this.game;
        boolean[] was = new boolean[this.shown.length];
        for (int j = 0; j < was.length; j++) was[j] = g.open(j);
        g.dig(i, System.currentTimeMillis());
        int n = 0;
        for (int j = 0; j < was.length; j++) {
            if (was[j] || !g.open(j)) continue;
            n++;
            this.wait[j] = (float)Math.hypot(j % g.cols - i % g.cols, j / g.cols - i / g.cols) * 0.035F;
        }
        if (n > 0) this.phone.sound(n > 6 ? "good" : "tap");
        if (g.state == Sweeper.State.LOST) {
            for (int j = 0; j < was.length; j++) if (g.creeper(j) && j != g.boom && !g.flagged(j)) this.wait[j] = 0.35F + (float)Math.hypot(j % g.cols - g.boom % g.cols, j / g.cols - g.boom / g.cols) * 0.11F;
        }
    }

    @Override
    public void draw(Canvas c, float dt, boolean running) {
        Sweeper g = this.game;
        this.time += dt;
        this.shake = Math.max(0, this.shake - dt * 2.4F);
        if (this.down && this.touched >= 0 && !this.longDone) {
            this.held += dt;
            if (this.held > 0.42F && g.state == Sweeper.State.PLAYING && !g.open(this.touched)) {
                this.longDone = true;
                this.flag(this.touched);
            }
        }
        if (g.over()) {
            this.overFor += dt;
            if (!this.paid) {
                this.paid = true;
                if (g.state == Sweeper.State.WON) {
                    this.coins = this.phone.finished(g);
                    for (int i = 0; i < 4; i++) this.bits.firework(25 + i * 30, 80 + i % 2 * 60, new int[]{0x55FF55, 0xFFFF55, 0xFF5555, 0x55FFFF}[i]);
                    this.phone.sound("win");
                } else {
                    this.coins = 0;
                }
            }
        }
        c.tile(Mc.block("dirt"), 0, 0, W, H, 16);
        c.rect(0, 0, W, H, 0xA0000000);
        this.top(c, g);
        float q = this.shake * this.shake * 4;
        c.push().move(Math.round(Math.sin(this.time * 73) * q), Math.round(Math.cos(this.time * 67) * q));
        this.field(c, g, dt);
        this.bits.draw(c, dt);
        c.pop();
        if (!g.over()) this.tools(c);
        if (g.over() && this.overFor > 1.2F) {
            boolean won = g.state == Sweeper.State.WON;
            int tenths = Math.max(1, Math.round(g.seconds(System.currentTimeMillis()) * 10)), best = this.phone.get("sweeper." + g.level.ordinal());
            float keep = this.overFor;
            this.overFor = keep - 0.6F;
            this.results(c, won ? "Lawn cleared!" : "You blew up!", won, null, won && tenths <= best, best > 0 ? "Best: " + time(best) : "No best time yet",
                won ? g.level.creepers + " creepers in " + time(tenths) : "Creeper? Aw man", this.coins, "Play again");
            this.overFor = keep;
        }
    }

    static String time(int tenths) {
        return tenths / 10 + "." + tenths % 10 + "s";
    }

    private static Scene3D.Tex creeper() {
        return Mc.part("entity/creeper/creeper", 64, 8, 8, 8, 8);
    }

    private void top(Canvas c, Sweeper g) {
        this.backButton(c);
        for (int l = 0; l < 3; l++) Ui.button(c, 21 + l * 39, 16, 38, 16, Sweeper.Level.values()[l].label, g.level.ordinal() == l || this.hot(21 + l * 39, 16, 38, 16));
        c.pic(creeper(), 9, 41, 12, 12);
        c.text(String.valueOf(g.creepersLeft()), 25, 44, 7, 0xFFFFFFFF);
        String t = String.valueOf((int)g.seconds(System.currentTimeMillis()));
        c.pic(Mc.tex("item/clock_00"), 116, 39, 16, 16);
        c.text(t, 114 - c.textWidth(t, 7), 44, 7, 0xFFFFFFFF);
        Ui.button(c, W / 2F - 11, 36, 22, 22, null, this.hot(W / 2F - 11, 36, 22, 22));
        if (g.state == Sweeper.State.LOST) c.pic(Mc.block("tnt_side"), W / 2F - 8, 39, 16, 16);
        else if (g.state == Sweeper.State.WON) c.pic(Mc.item("diamond"), W / 2F - 8, 39, 16, 16);
        else c.pic(creeper(), W / 2F - 8, 39, 16, 16);
    }

    private void field(Canvas c, Sweeper g, float dt) {
        float s = this.cell;
        Scene3D.Tex grass = Mc.grassTop(), dirt = Mc.block("dirt");
        float fr = Math.min(4, this.bx);
        c.tile(Mc.block("oak_planks"), this.bx - fr, this.by - fr, s * g.cols + fr * 2, s * g.rows + fr * 2, 16);
        c.rect(this.bx - 1, this.by - 1, s * g.cols + 2, s * g.rows + 2, 0xFF2A1C0E);
        for (int i = 0; i < g.cols * g.rows; i++) {
            int cx = i % g.cols, cy = i / g.cols;
            float x = this.bx + cx * s, y = this.by + cy * s;
            boolean creeper = g.creeper(i) && (g.open(i) || g.state == Sweeper.State.LOST && !g.flagged(i));
            if ((g.open(i) || creeper) && !this.shown[i]) {
                this.wait[i] -= dt;
                if (this.wait[i] <= 0) {
                    this.shown[i] = true;
                    this.open[i] = 1;
                    if (creeper) {
                        this.bits.puff("explosion_*16", x + s / 2, y + s / 2, i == g.boom ? 6 : 1, i == g.boom ? 10 : 2, 0, 0, 0.45F, i == g.boom ? 34 : 26, 0xFFE6E6E6);
                        this.shake = Math.max(this.shake, i == g.boom ? 1 : 0.55F);
                        this.phone.sound("boom");
                    } else {
                        this.bits.crumbs(grass, x + s / 2, y + s / 2, 4, s * 0.3F, 30);
                    }
                }
            }
            if (!this.shown[i]) {
                c.pic(grass, x, y, s, s);
                if ((cx + cy) % 2 == 1) c.rect(x, y, s, s, 0x1A000000);
                if (this.down && this.touched == i) c.rect(x, y, s, s, 0x50000000);
                else if (this.at(this.mouseX, this.mouseY) == i && !g.over()) c.rect(x, y, s, s, 0x40FFFFFF);
                if (g.flagged(i)) {
                    this.flagPop[i] = Math.max(0, this.flagPop[i] - dt * 5);
                    c.pic(Mc.block("redstone_torch"), x, y - Math.round(this.flagPop[i] * 4), s, s);
                    if (g.state == Sweeper.State.LOST && !g.creeper(i)) c.pic(Mc.item("barrier"), x, y, s, s);
                }
                continue;
            }
            this.open[i] = Math.max(0, this.open[i] - dt * 4);
            c.pic(dirt, x, y, s, s);
            c.rect(x, y, s, s, (cx + cy) % 2 == 1 ? 0x5C000000 : 0x44000000);
            float px = Math.round(s / 16 * c.k) / c.k * 2;
            if (cy > 0 && !this.shown[i - g.cols]) c.rect(x, y, s, px, 0x70000000);
            if (creeper) {
                if (i == g.boom) c.rect(x, y, s, s, 0x90FF3020);
                float in = Math.round(s / 8 * c.k) / c.k;
                c.pic(creeper(), x + in, y + in, s - in * 2, s - in * 2);
                if (this.open[i] > 0) c.rect(x, y, s, s, Canvas.alpha(0xFFFFFF, this.open[i] * 0.8F));
            } else if (g.near(i) > 0) {
                float size = s >= 10 ? 7 : 4.67F;
                String t = String.valueOf(g.near(i));
                c.text(t, x + (s - c.textWidth(t, size)) / 2, y + (s - size) / 2, size, NUMBERS[g.near(i)], true);
            }
        }
    }

    private void tools(Canvas c) {
        for (int i = 0; i < 2; i++) {
            boolean on = this.flagMode == (i == 1);
            float x = 9 + i * 62;
            Ui.button(c, x, 254, 60, 20, null, on);
            c.pic(i == 0 ? Mc.item("iron_shovel") : Mc.block("redstone_torch"), x + 5, 256, 16, 16);
            c.text(i == 0 ? "Dig" : "Mark", x + 26, 260.5F, 7, on ? Ui.GOLD : 0xFFFFFFFF);
        }
    }
}
