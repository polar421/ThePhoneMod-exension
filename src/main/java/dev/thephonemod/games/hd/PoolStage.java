package dev.thephonemod.games.hd;

import dev.thephonemod.games.Bets;
import dev.thephonemod.games.PoolBot;
import dev.thephonemod.games.PoolGame;
import dev.thephonemod.games.PoolTable;

public final class PoolStage extends Stage {
    private static final float R = PoolTable.R, TX = 11, TY = 60, TW = PoolTable.W, TH = PoolTable.H, RAIL = 9;
    private static final float PULL_X = 124, PULL_Y = 78, PULL_H = 180, SPIN_Y = 57;
    private static final int GRID = 18;
    private static final String[] PAINT = {"white", "yellow", "blue", "red", "purple", "orange", "lime", "brown", "black"};
    private static final String[] CLOTHS = {"cyan", "green", "blue", "red", "purple", "gray"};
    private static final String[] SKILLS = {"Easy", "Normal", "Hard"};
    private static final int[] SKILL_COLORS = {0xFF55FF55, 0xFFFFFF55, 0xFFFF5555};
    // digits of three by five
    private static final int[] DIGITS = {075557, 026227, 071747, 071717, 055711, 074717, 074757, 071111, 075757, 075717};

    private final float[][] turned = new float[16][];
    private final float[] sunk = new float[16], sunkX = new float[16], sunkY = new float[16];
    private final int[] pixels = new int[GRID * GRID];
    private final Scene3D.Tex ball = new Scene3D.Tex(this.pixels, GRID, GRID);
    private PoolGame game;
    private PoolBot bot;
    private int skill;
    private float angle, shown, power, pull, side, top, botFor, sayFor;
    private boolean paid, spinning, held, moved, dragBall, striking;
    private int hold, coins;
    private String say = "";
    private int sayColor;
    private Scene3D.Tex stick;
    private int stickAge = -1;
    private int[] empty;
    private String emptyOf;

    private static final int NOTHING = 0, AIM = 1, STICK = 2, BALL = 3;

    public PoolStage(Phone phone) {
        super(phone);
    }

    public PoolGame game() {
        return this.game;
    }

    // skill -1 is two people on one phone
    public void start(int skill) {
        this.skill = skill;
        this.game = new PoolGame(System.nanoTime());
        this.game.table.heard = new java.util.ArrayList<>();
        this.bot = null;
        this.angle = this.shown = (float)-Math.PI / 2;
        this.power = this.pull = this.side = this.top = this.overFor = 0;
        this.paid = this.spinning = this.striking = false;
        this.hold = NOTHING;
        for (int i = 0; i < 16; i++) {
            this.turned[i] = upright();
            this.sunk[i] = 0;
        }
        this.tell(skill < 0 ? "Player 1 breaks" : "You break", 0xFFFFFFFF);
    }

    private static float[] upright() {
        return new float[]{1, 0, 0, 0, 1, 0, 0, 0, 1};
    }

    @Override
    public String disc() {
        return "stal";
    }

    @Override
    public Bets.Round round() {
        PoolGame g = this.game;
        if (g == null) return Bets.Round.menu("Pool", new Bets.Offer("Beat the bot in your next game. Easy x1.3, Normal x2, Hard x3", 0));
        Bets.End end = g.phase != PoolGame.Phase.OVER ? null : g.winner == 0 ? Bets.End.WON : Bets.End.LOST;
        if (this.skill < 0) return Bets.Round.of("Pool", g, false, end, 0);
        return Bets.Round.of("Pool", g, g.shots > 0, end, 0, new Bets.Offer("Beat the " + SKILLS[this.skill] + " bot", this.skill == 0 ? 1.3 : this.skill + 1));
    }

    @Override
    public boolean busy() {
        return this.game != null && this.game.phase != PoolGame.Phase.OVER;
    }

    private boolean mine() {
        return this.game.phase == PoolGame.Phase.AIM && !this.striking && (this.skill < 0 || this.game.turn == 0);
    }

    private void tell(String s, int col) {
        this.say = s;
        this.sayColor = col;
        this.sayFor = 2.6F;
    }

    // ---- touch and keys ----

    @Override
    public void press(float x, float y) {
        this.hold = NOTHING;
        this.moved = false;
        if (this.game == null || !this.mine() || this.spinning) return;
        PoolTable t = this.game.table;
        float bx = TX + t.x[0], by = TY + t.y[0];
        if (this.game.handy && Math.hypot(x - bx, y - by) < 9) {
            this.hold = BALL;
        } else if (x >= PULL_X - 3 && y >= PULL_Y - 4 && y < PULL_Y + PULL_H + 6) {
            this.hold = STICK;
            this.power = 0;
        } else if (in(x, y, TX - RAIL, TY - RAIL, TW + RAIL * 2 + 2, TH + RAIL * 2)) {
            this.hold = AIM;
            this.aim(x, y);
        }
        this.mouseY = y;
        this.pressY = y;
    }

    private float pressY;

    private void aim(float x, float y) {
        PoolTable t = this.game.table;
        float dx = x - TX - t.x[0], dy = y - TY - t.y[0];
        if (dx * dx + dy * dy > 9) this.angle = (float)Math.atan2(dy, dx);
    }

    @Override
    public void drag(float x, float y) {
        this.moved = true;
        switch (this.hold) {
            case AIM -> this.aim(x, y);
            case BALL -> this.game.place(x - TX, y - TY);
            case STICK -> this.power = Math.max(0, Math.min(1, (y - this.pressY - 3) / 105));
            default -> {
            }
        }
    }

    @Override
    public void release(float x, float y) {
        int was = this.hold;
        this.hold = NOTHING;
        if (onMusic(x, y) && was == NOTHING) {
            switchMusic(this.phone, this.disc());
            return;
        }
        if (this.game == null) {
            this.menuTap(x, y);
            return;
        }
        if (this.game.phase == PoolGame.Phase.OVER) {
            int b = this.resultsTap(x, y);
            if (b > 0) this.phone.sound("tap");
            if (b == 1) this.start(this.skill);
            if (b == 2) this.game = null;
            return;
        }
        if (was == STICK) {
            if (this.power > 0.03F) this.strike();
            else this.power = 0;
            return;
        }
        if (was != NOTHING) return;
        if (this.spinning) {
            float dx = (x - W / 2F) / 30, dy = (y - 158) / 30, d = (float)Math.hypot(dx, dy);
            if (d < 1.25F) {
                float k = d > 0.8F ? 0.8F / d : 1;
                this.side = dx * k / 0.8F;
                this.top = -dy * k / 0.8F;
            } else {
                this.spinning = false;
            }
            this.phone.sound("tap");
            return;
        }
        if (onBack(x, y)) {
            this.game = null;
            this.phone.sound("tap");
        } else if (this.mine() && in(x, y, PULL_X - 3, SPIN_Y - 3, 20, 20)) {
            this.spinning = true;
            this.phone.sound("tap");
        }
    }

    private void menuTap(float x, float y) {
        if (onBack(x, y)) {
            this.phone.back();
            return;
        }
        for (int i = 0; i < 4; i++) {
            if (in(x, y, 12, 78 + i * 26, 116, 22)) {
                this.phone.sound("tap");
                this.start(i == 3 ? -1 : i);
                return;
            }
        }
        for (int i = 0; i < CLOTHS.length; i++) {
            if (in(x, y, 13 + i * 19, 204, 19, 20)) {
                this.phone.set("pool.cloth", i);
                this.phone.sound("tap");
            }
        }
    }

    @Override
    public void wheel(float amount) {
        if (this.game != null && this.mine()) this.angle += amount * 0.006F;
    }

    @Override
    public boolean key(int code) {
        if (this.game == null) return false;
        if (this.game.phase == PoolGame.Phase.OVER) {
            if (code != SPACE && code != R_KEY || this.overFor < 1.5F) return false;
            this.start(this.skill);
            return true;
        }
        switch (code) {
            case LEFT, A -> this.turn(-0.008F);
            case RIGHT, D -> this.turn(0.008F);
            case UP, W_KEY -> this.more(0.05F);
            case DOWN, S -> this.more(-0.05F);
            case SPACE -> {
                if (this.mine() && !this.spinning) {
                    if (this.power < 0.03F) this.power = 0.5F;
                    this.strike();
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private static final int R_KEY = Stage.R;

    private void turn(float by) {
        if (this.mine()) this.angle += by;
    }

    private void more(float by) {
        if (this.mine()) this.power = Math.max(0, Math.min(1, this.power + by));
    }

    private void strike() {
        this.striking = true;
        this.shown = this.angle;
        this.pull = this.power;
    }

    // ---- the game running ----

    private void step(float dt) {
        PoolGame g = this.game;
        this.sayFor -= dt;
        if (g.phase == PoolGame.Phase.AIM && !this.striking && !this.mine()) this.bot(dt);
        if (this.striking) {
            this.pull -= dt * (2 + this.power * 7);
            if (this.pull <= 0) {
                this.striking = false;
                this.phone.sound("place");
                g.shoot(this.angle, 0.04F + 0.96F * this.power * (0.35F + 0.65F * this.power), this.side, this.top);
                this.power = this.side = this.top = 0;
            }
        } else if (g.phase == PoolGame.Phase.AIM) {
            float off = (float)Math.IEEEremainder(this.angle - this.shown, Math.PI * 2);
            this.shown += off * Math.min(1, dt * (this.mine() ? 30 : 7));
            this.pull = this.power;
        }
        if (g.phase == PoolGame.Phase.ROLL) {
            int turn = g.turn, kind = g.kind[turn];
            boolean first = g.breaking;
            this.roll(dt);
            g.update(dt);
            this.listen(g);
            if (g.phase == PoolGame.Phase.AIM) this.after(turn, kind, first);
        } else {
            this.settle(dt);
        }
        for (int i = 0; i < 16; i++) if (this.sunk[i] > 0) this.sunk[i] -= dt * 3.6F;
        if (g.phase == PoolGame.Phase.OVER) {
            this.overFor += dt;
            if (!this.paid) {
                this.paid = true;
                if (this.skill >= 0) this.coins = this.phone.finished(new Result(g.winner == 0, this.skill));
                this.phone.sound(this.skill < 0 || g.winner == 0 ? "win" : "bad");
            }
        }
    }

    public record Result(boolean won, int skill) {
    }

    private void bot(float dt) {
        PoolGame g = this.game;
        if (this.bot == null) {
            this.bot = new PoolBot(g, this.skill);
            this.botFor = 0;
        }
        this.bot.think(3000000);
        this.botFor += dt;
        PoolBot.Shot s = this.bot.shot();
        if (s == null || this.botFor < 0.5F) return;
        this.angle = s.angle();
        float t = (this.botFor - 1.3F) / 0.5F;
        float want = (float)Math.sqrt(Math.max(0, s.power() - 0.04F) / 0.96F + 0.0725F) * 1.24F - 0.334F;
        this.power = Math.max(0.05F, Math.min(1, want)) * Math.max(0, Math.min(1, t));
        if (t < 1.2F) return;
        this.power = Math.max(0.05F, Math.min(1, want));
        this.side = s.side();
        this.top = s.top();
        this.bot = null;
        this.strike();
    }

    private void after(int turn, int kind, boolean first) {
        PoolGame g = this.game;
        this.shown = this.angle;
        this.bot = null;
        String who = this.name(g.turn);
        if (g.foul) {
            this.tell(g.said, Ui.RED);
            this.phone.sound("bad");
        } else if (kind == 0 && g.kind[turn] != 0) {
            this.tell((this.skill < 0 ? "Player " + (turn + 1) + " has " : turn == 0 ? "You have " : "The bot has ") + (g.kind[turn] == 1 ? "solids" : "stripes"), Ui.GOLD);
        } else if (g.turn != turn || first) {
            this.tell(this.skill < 0 ? who + "'s turn" : g.turn == 0 ? "Your turn" : "The bot's turn", 0xFFFFFFFF);
        }
    }

    private String name(int player) {
        return this.skill < 0 ? "Player " + (player + 1) : player == 0 ? "You" : SKILLS[this.skill] + " bot";
    }

    private void listen(PoolGame g) {
        for (PoolTable.Heard h : g.table.heard) {
            switch (h.what()) {
                case CLACK -> this.phone.note("hat", 0.8F + Math.min(0.5F, h.force() / 500), Math.min(0.9F, 0.06F + h.force() / 420));
                case RAIL -> this.phone.note("basedrum", 0.9F, Math.min(0.5F, h.force() / 900));
                case POCKET -> {
                    this.sunk[h.ball()] = 1;
                    this.sunkX[h.ball()] = h.x();
                    this.sunkY[h.ball()] = h.y();
                    this.phone.sound(h.ball() == 0 ? "fall" : "coin");
                }
            }
        }
        g.table.heard.clear();
    }

    private void roll(float dt) {
        PoolTable t = this.game.table;
        for (int i = 0; i < 16; i++) {
            if (t.in[i]) continue;
            float w = (float)Math.sqrt(t.wx[i] * t.wx[i] + t.wy[i] * t.wy[i] + t.wz[i] * t.wz[i]);
            if (w > 0.01F) this.turned[i] = spin(this.turned[i], t.wx[i] / w, t.wy[i] / w, t.wz[i] / w, w * dt);
        }
    }

    // lying still, a ball slowly shows its number
    private void settle(float dt) {
        for (int i = 1; i < 16; i++) {
            float[] m = this.turned[i];
            float x = m[7] - m[5], y = m[2] - m[6], z = m[3] - m[1], s = (float)Math.sqrt(x * x + y * y + z * z);
            float a = (float)Math.atan2(s, m[0] + m[4] + m[8] - 1);
            if (a < 0.02F) this.turned[i] = upright();
            else if (s > 1.0E-4F) this.turned[i] = spin(m, x / s, y / s, z / s, -Math.min(a, dt * (0.6F + a * 5)));
            else this.turned[i] = spin(m, 0, 1, 0, 0.05F);
        }
    }

    private static float[] spin(float[] m, float x, float y, float z, float a) {
        float c = (float)Math.cos(a), s = (float)Math.sin(a), k = 1 - c;
        float[] r = {c + x * x * k, x * y * k - z * s, x * z * k + y * s, y * x * k + z * s, c + y * y * k, y * z * k - x * s, z * x * k - y * s, z * y * k + x * s, c + z * z * k};
        float[] o = new float[9];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) o[i * 3 + j] = r[i * 3] * m[j] + r[i * 3 + 1] * m[3 + j] + r[i * 3 + 2] * m[6 + j];
        return o;
    }

    // ---- drawing ----

    @Override
    public void draw(Canvas c, float dt, boolean running) {
        this.time += dt;
        if (this.game == null) {
            this.menu(c);
            return;
        }
        if (running) this.step(dt);
        PoolGame g = this.game;
        this.table(c);
        for (int i = 0; i < 16; i++) {
            if (this.sunk[i] > 0) this.sinking(c, i);
        }
        for (int i = 0; i < 16; i++) {
            if (!g.table.in[i]) c.pic(Mc.tex("misc/shadow"), TX + g.table.x[i] - R - 0.4F, TY + g.table.y[i] - R + 0.8F, R * 2 + 1.8F, R * 2 + 1.8F, 0.75F);
        }
        if (g.phase == PoolGame.Phase.AIM && !this.striking && this.mine() && this.hold != BALL) this.guide(c);
        for (int i = 0; i < 16; i++) {
            if (!g.table.in[i]) this.ball(c, i, this.turned[i], TX + g.table.x[i], TY + g.table.y[i], R, 1);
        }
        if (g.phase == PoolGame.Phase.AIM && this.hold != BALL) this.stick(c);
        if (g.phase == PoolGame.Phase.AIM && g.handy && this.mine()) this.hand(c);
        this.side(c);
        this.top(c);
        if (this.spinning) this.spinner(c);
        if (g.phase == PoolGame.Phase.OVER) {
            boolean won = this.skill < 0 || g.winner == 0;
            String t = this.skill < 0 ? "Player " + (g.winner + 1) + " wins!" : won ? "You win!" : "You lost!";
            int wins = this.phone.get("pool.wins");
            if (this.overFor > 0.7F) c.rect(0, 0, W, H, 0xA0000000);
            this.results(c, t, won, null, false, this.skill < 0 ? "Good game" : "Wins: " + wins, g.said, this.coins, "Play again");
        } else if (!running) {
            paused(c);
        }
    }

    private String cloth() {
        return CLOTHS[Math.max(0, Math.min(CLOTHS.length - 1, this.phone.get("pool.cloth")))] + "_wool";
    }

    // the empty table never changes, so it is only painted once
    private void table(Canvas c) {
        String of = this.cloth() + Mc.age() + "x" + c.w;
        if (of.equals(this.emptyOf)) {
            System.arraycopy(this.empty, 0, c.px, 0, this.empty.length);
            return;
        }
        this.paintTable(c);
        this.empty = c.px.clone();
        this.emptyOf = of;
    }

    private void paintTable(Canvas c) {
        c.tile(Mc.block("spruce_planks"), 0, 0, W, H, 16);
        c.rect(0, 0, W, H, 0xA0000000);
        float x0 = TX - RAIL, y0 = TY - RAIL, w = TW + RAIL * 2, h = TH + RAIL * 2;
        c.rect(x0 + 1.5F, y0 + 2, w, h, 0x70000000);
        c.tile(Mc.block("dark_oak_planks"), x0, y0, w, h, 16);
        c.rect(x0, y0, w, 1, 0x30FFFFFF);
        c.rect(x0, y0 + h - 1, w, 1, 0x50000000);
        Scene3D.Tex wool = Mc.block(this.cloth());
        // the cushions are the same wool, a shade darker
        c.tile(wool, TX - 4, TY - 4, TW + 8, TH + 8, 16);
        c.rect(TX - 4, TY - 4, TW + 8, TH + 8, 0x48000000);
        c.tile(wool, TX, TY, TW, TH, 16);
        c.rect(TX, TY, TW, 1, 0x28000000);
        c.rect(TX, TY + 1, 1, TH - 1, 0x28000000);
        c.rect(TX, TY + PoolTable.HEAD, TW, 0.67F, 0x38FFFFFF);
        c.rect(TX + TW / 2 - 0.7F, TY + PoolTable.H * 0.26F - 0.7F, 1.4F, 1.4F, 0x70FFFFFF);
        Scene3D.Tex dot = Mc.block("quartz_block_top");
        for (int i = 1; i < 8; i++) {
            if (i == 4) continue;
            c.pic(dot, TX - 7.4F, TY + TH * i / 8 - 0.7F, 1.4F, 1.4F);
            c.pic(dot, TX + TW + 6, TY + TH * i / 8 - 0.7F, 1.4F, 1.4F);
        }
        for (int i = 1; i < 4; i++) {
            c.pic(dot, TX + TW * i / 4 - 0.7F, TY - 7.4F, 1.4F, 1.4F);
            c.pic(dot, TX + TW * i / 4 - 0.7F, TY + TH + 6, 1.4F, 1.4F);
        }
        for (float[] p : PoolTable.POCKETS) this.pocket(c, TX + p[0], TY + p[1]);
    }

    // every pocket is a hopper
    private void pocket(Canvas c, float x, float y) {
        float in = 6;
        boolean left = x < W / 2F - 10;
        x += (left ? -1 : 1) * (Math.abs(y - TY - TH / 2) < 2 ? -1.6F : -0.4F);
        c.pic(Mc.block("hopper_inside"), x - in - 0.5F, y - in - 0.5F, in * 2 + 1, in * 2 + 1);
        c.rect(x - in, y - in, in * 2, in * 2, 0xA0000000);
        c.pic(Mc.block("hopper_top"), x - in - 1.8F, y - in - 1.8F, in * 2 + 3.6F, in * 2 + 3.6F);
    }

    private void sinking(Canvas c, int i) {
        float best = 1e9F, px = 0, py = 0;
        for (float[] p : PoolTable.POCKETS) {
            float d = (float)Math.hypot(p[0] - this.sunkX[i], p[1] - this.sunkY[i]);
            if (d < best) {
                best = d;
                px = p[0];
                py = p[1];
            }
        }
        float t = 1 - this.sunk[i], k = Math.min(1, t * 2.4F);
        this.ball(c, i, this.turned[i], TX + this.sunkX[i] + (px - this.sunkX[i]) * k, TY + this.sunkY[i] + (py - this.sunkY[i]) * k, R * (1 - t * 0.35F), 1 - t);
    }

    // one ball the size of an item's picture, turned the way it has rolled
    private void ball(Canvas c, int n, float[] m, float x, float y, float r, float light) {
        this.paint(n, m);
        c.picture(this.pixels, GRID, GRID, x - r, y - r, r * 2, r * 2, 1);
        if (light < 1) c.dot(x, y, r, (int)(255 * (1 - light) * 0.8F) << 24);
    }

    private void paint(int n, float[] m) {
        Scene3D.Tex white = Mc.block("white_concrete"), col = n == 0 ? white : Mc.block(PAINT[n > 8 ? n - 8 : n] + "_concrete");
        int half = GRID / 2;
        for (int j = 0; j < GRID; j++) {
            for (int i = 0; i < GRID; i++) {
                float x = (i + 0.5F - half) / half, y = (j + 0.5F - half) / half, d = x * x + y * y;
                if (d > 1) {
                    this.pixels[j * GRID + i] = 0;
                    continue;
                }
                float z = (float)Math.sqrt(1 - d);
                // where this pixel is on the ball itself; its number faces up at rest
                float u = m[0] * x + m[3] * y + m[6] * z, v = m[1] * x + m[4] * y + m[7] * z, q = m[2] * x + m[5] * y + m[8] * z;
                Scene3D.Tex t = n > 8 && Math.abs(v) > 0.52F ? white : col;
                int out = t.px()[(j & 15) * t.h() / 16 * t.w() + (i & 15) * t.w() / 16];
                if (n == 0) {
                    if (u * u + v * v < 0.03F && q > 0) out = Mc.block("red_concrete").px()[0];
                } else if (Math.abs(q) > (n > 9 ? 0.885F : 0.93F)) {
                    out = white.px()[0];
                    if (this.digit(n, Math.round((q > 0 ? u : -u) * half - 0.5F), Math.round(v * half - 0.5F))) out = 0xFF15151A;
                }
                if (d > 0.79F) out = Canvas.mix(out, 0xFF000000, y > 0.2F ? 0.42F : 0.24F);
                else if (x < -0.2F && y < -0.3F && x > -0.52F && y > -0.62F) out = Canvas.mix(out, 0xFFFFFFFF, 0.55F);
                this.pixels[j * GRID + i] = out | 0xFF000000;
            }
        }
    }

    private boolean digit(int n, int x, int y) {
        int row = y + 3, wide = n > 9 ? 7 : 3, at = x + (n > 9 ? 4 : 2);
        if (row < 0 || row > 4 || at < 0 || at >= wide || at == 3) return false;
        int d = at > 3 ? n % 10 : n > 9 ? n / 10 : n;
        return (DIGITS[d] >> (4 - row) * 3 >> 2 - at % 4 & 1) != 0;
    }

    private void guide(Canvas c) {
        PoolTable t = this.game.table;
        float dx = (float)Math.cos(this.shown), dy = (float)Math.sin(this.shown);
        float[] hit = t.look(this.shown);
        float x0 = TX + t.x[0], y0 = TY + t.y[0], x1 = TX + hit[0], y1 = TY + hit[1];
        float far = (float)Math.hypot(x1 - x0, y1 - y0);
        for (float d = R + 1.5F; d < far - R - 0.5F; d += 4) c.line(x0 + dx * d, y0 + dy * d, x0 + dx * Math.min(far - R, d + 2.4F), y0 + dy * Math.min(far - R, d + 2.4F), 0.7F, 0xD0FFFFFF);
        int b = (int)hit[2];
        boolean ok = b < 0 || this.game.legal(b);
        c.ring(x1, y1, R - 0.35F, 0.7F, ok ? 0xE0FFFFFF : 0xE0FF5555);
        if (b < 0) return;
        if (!ok) {
            c.line(x1 - 2, y1 - 2, x1 + 2, y1 + 2, 0.9F, 0xE0FF5555);
            c.line(x1 - 2, y1 + 2, x1 + 2, y1 - 2, 0.9F, 0xE0FF5555);
            return;
        }
        float bx = TX + t.x[b], by = TY + t.y[b], nx = (bx - x1) / R / 2, ny = (by - y1) / R / 2, full = dx * nx + dy * ny;
        float len = 5 + 20 * full;
        c.line(bx + nx * R, by + ny * R, bx + nx * (R + len), by + ny * (R + len), 0.7F, 0xD0FFFFFF);
        float sx = dx - nx * full, sy = dy - ny * full;
        c.line(x1 + sx * R, y1 + sy * R, x1 + sx * (R + 12), y1 + sy * (R + 12), 0.7F, 0x90FFFFFF);
    }

    // birch with a dark oak grip, put together from their blocks
    private Scene3D.Tex cue() {
        if (this.stick == null || this.stickAge != Mc.age()) {
            this.stickAge = Mc.age();
            int l = 96;
            int[] p = new int[l * 4];
            for (int x = 0; x < l; x++) {
                String n = x < 2 ? "lapis_block" : x < 5 ? "quartz_block_top" : x > 90 ? "gold_block" : x > 62 ? "dark_oak_log" : x > 59 ? "gold_block" : "stripped_birch_log";
                Scene3D.Tex t = Mc.block(n);
                for (int y = 0; y < 4; y++) {
                    int col = t.px()[(x & 15) * t.h() / 16 * t.w() + (y * 3 + 2) * t.w() / 16];
                    if (y == 0 && x > 5) col = Canvas.mix(col, 0xFFFFFFFF, 0.18F);
                    if (y == 3) col = Canvas.mix(col, 0xFF000000, 0.35F);
                    if ((y == 0 || y == 3) && x < 30) col = 0;
                    p[y * l + x] = col;
                }
            }
            this.stick = new Scene3D.Tex(p, l, 4);
        }
        return this.stick;
    }

    private void stick(Canvas c) {
        PoolTable t = this.game.table;
        float back = R + 2.5F + this.pull * 26 + (this.mine() && this.hold != STICK && !this.striking ? 0.8F * (float)Math.sin(this.time * 3) : 0);
        c.push().move(TX + t.x[0], TY + t.y[0]).turn(this.shown + (float)Math.PI);
        c.pic(this.cue(), back, -1.5F, 96, 3.6F);
        c.pop();
    }

    private void hand(Canvas c) {
        PoolTable t = this.game.table;
        float x = TX + t.x[0], y = TY + t.y[0], d = R + 3.5F + 0.7F * (float)Math.sin(this.time * 5);
        for (int i = 0; i < 4; i++) {
            float ax = i == 0 ? -d : i == 1 ? d : 0, ay = i == 2 ? -d : i == 3 ? d : 0;
            c.dot(x + ax, y + ay, 1, Ui.GOLD);
        }
    }

    private void side(Canvas c) {
        Ui.button(c, PULL_X - 1, SPIN_Y, 16, 16, null, this.hot(PULL_X - 1, SPIN_Y, 16, 16), this.mine());
        this.ball(c, 0, facing(), PULL_X + 7, SPIN_Y + 8, 5.5F, 1);
        c.dot(PULL_X + 7 + this.side * 3.6F, SPIN_Y + 8 - this.top * 3.6F, 1.1F, 0xFFE02020);
        Ui.well(c, PULL_X, PULL_Y, 14, PULL_H);
        boolean on = this.mine() || this.striking;
        c.clip(PULL_X + 1, PULL_Y + 1, 12, PULL_H - 2);
        for (int i = 0; i < 10; i++) {
            float y = PULL_Y + PULL_H - 6 - i * 6;
            c.rect(PULL_X + 3, y, 8, 3, this.power > i / 10F ? i < 5 ? 0xFF55FF55 : i < 8 ? 0xFFFFFF55 : 0xFFFF5555 : 0x50000000);
        }
        c.push().move(PULL_X + 7, PULL_Y + 5 + this.pull * 78).turn((float)Math.PI / 2);
        c.pic(this.cue(), 0, -2.2F, 96, 4.4F);
        c.pop();
        if (!on) c.rect(PULL_X + 1, PULL_Y + 1, 12, PULL_H - 2, 0x70000000);
        c.noClip();
    }

    // turned away so that the red dot is out of sight
    private static float[] facing() {
        return new float[]{1, 0, 0, 0, -1, 0, 0, 0, -1};
    }

    private void top(Canvas c) {
        PoolGame g = this.game;
        this.backButton(c);
        this.musicButton(c);
        for (int p = 0; p < 2; p++) {
            float x = p == 0 ? 22 : 71;
            boolean on = g.phase != PoolGame.Phase.OVER && g.turn == p;
            c.rect(x, 16, 47, 21, on ? 0xC0000000 : 0x70000000);
            if (on) {
                c.rect(x, 16, 47, 1, Ui.GOLD);
                c.rect(x, 36, 47, 1, Ui.GOLD);
                c.rect(x, 16, 1, 21, Ui.GOLD);
                c.rect(x + 46, 16, 1, 21, Ui.GOLD);
            }
            c.textMid(this.name(p), x + 23.5F, 19, 4.67F, on ? 0xFFFFFFFF : Ui.GREY);
            int k = g.kind[p];
            if (k == 0) {
                c.textMid("-", x + 23.5F, 28, 4.67F, Ui.GREY);
            } else if (g.onEight(p)) {
                this.ball(c, 8, upright(), x + 23.5F, 30.5F, 4.2F, 1);
            } else {
                for (int i = 0; i < 7; i++) {
                    int b = i + (k == 1 ? 1 : 9);
                    float bx = x + 5 + i * 6.2F;
                    if (g.table.in[b]) c.dot(bx, 30.5F, 1.2F, 0x60FFFFFF);
                    else this.ball(c, b, upright(), bx, 30.5F, 2.9F, 1);
                }
            }
        }
        if (this.sayFor > 0 && g.phase != PoolGame.Phase.OVER) {
            float al = Math.max(0.04F, Math.min(1, this.sayFor * 2.5F));
            c.textMid(this.say, W / 2F, 41, c.textWidth(this.say, 7) < W - 6 ? 7 : 4.67F, Canvas.alpha(this.sayColor & 0xFFFFFF, al));
        } else if (this.mine()) {
            String s = g.handy ? "Drag the cue ball where you like" : this.hold == STICK ? Math.round(this.power * 100) + "%" : g.shots < 6 ? "Aim, then pull the stick down" : "";
            c.textMid(s, W / 2F, 42, 4.67F, Ui.GREY);
        }
    }

    private void spinner(Canvas c) {
        c.rect(0, 0, W, H, 0x90000000);
        Ui.window(c, 24, 104, 92, 104);
        c.textMidInk("Where the stick hits", W / 2F, 111, Ui.INK);
        this.ball(c, 0, facing(), W / 2F, 158, 30, 1);
        float x = W / 2F + this.side * 24, y = 158 - this.top * 24;
        c.dot(x, y, 4, 0xFFE02020);
        c.dot(x, y, 1.6F, 0xFFFFFFFF);
        c.textMidInk("Tap outside to close", W / 2F, 196, Ui.INK);
    }

    private void menu(Canvas c) {
        c.tile(Mc.block("dirt"), 0, 0, W, H, 16);
        c.rect(0, 0, W, H, 0xA0000000);
        this.backButton(c);
        this.musicButton(c);
        c.textMid("Pool", W / 2F, 36, 14, 0xFFFFFFFF);
        c.textMid("Pot your seven, then the 8", W / 2F, 56, 4.67F, Ui.GREY);
        for (int i = 0; i < 4; i++) {
            float y = 78 + i * 26;
            Ui.button(c, 12, y, 116, 22, i == 3 ? "Two players" : SKILLS[i] + " bot", this.hot(12, y, 116, 22));
            int b = i == 0 ? 1 : i == 1 ? 5 : i == 2 ? 3 : 8;
            this.ball(c, b, upright(), 24, y + 11, 6, 1);
        }
        c.textMid("Wins: " + this.phone.get("pool.wins"), W / 2F, 186, 7, Ui.GOLD);
        c.textMid("Cloth", W / 2F, 197, 4.67F, Ui.GREY);
        int on = this.phone.get("pool.cloth");
        for (int i = 0; i < CLOTHS.length; i++) {
            float x = 13 + i * 19;
            Ui.slot(c, x + 0.5F, 205, 18);
            c.pic(Mc.block(CLOTHS[i] + "_wool"), x + 2.5F, 207, 14, 14);
            if (i == on) c.pic(Mc.tex("gui/sprites/hud/hotbar_selection"), x - 2, 202.5F, 23, 23);
        }
        c.textMid("Aim by dragging on the table", W / 2F, 240, 4.67F, 0xFFFFFFFF);
        c.textMid("Pull the stick on the right to shoot", W / 2F, 249, 4.67F, 0xFFFFFFFF);
    }
}
