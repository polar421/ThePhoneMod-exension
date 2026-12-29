package dev.thephonemod.games.hd;

import dev.thephonemod.games.Bets;
import dev.thephonemod.games.SnakeGame;
import java.util.ArrayList;
import java.util.List;

public final class SnakeStage extends Stage {
    private static final int COLS = SnakeGame.W, ROWS = SnakeGame.H;

    private record Field(String top, String second, String side, String wood, String[] plants) {
    }

    private static final Field[] FIELDS = {
        new Field("grass", "grass", "grass", "oak", new String[]{"dandelion", "poppy", "cornflower"}),
        new Field("mycelium_top", "mycelium_top", "mycelium_side", "dark_oak", new String[]{"red_mushroom", "brown_mushroom"}),
        new Field("sand", "sand", "sand", "acacia", new String[]{"dead_bush"}),
        new Field("snow", "snow", "grass_block_snow", "spruce", new String[]{"spruce_sapling"})
    };

    private final Scene3D s = new Scene3D();
    private final Sparks sparks = new Sparks();
    private final List<Integer> cells = new ArrayList<>();
    private SnakeGame game;
    private int tailFrom, coins, lastScore, lastGold, popped;
    private boolean paid, swiped;
    private float shake, startX, startY;

    public SnakeStage(Phone phone) {
        super(phone);
        this.fresh();
    }

    private void fresh() {
        this.game = new SnakeGame(System.nanoTime());
        this.cells.clear();
        this.overFor = 0;
        this.paid = false;
        this.popped = 0;
        this.lastScore = this.lastGold = 0;
        this.sync();
        this.tailFrom = this.cells.get(this.cells.size() - 1);
    }

    public SnakeGame game() {
        return this.game;
    }

    private void sync() {
        if (!this.cells.isEmpty() && this.cells.get(0) == this.game.head()) return;
        if (!this.cells.isEmpty()) this.tailFrom = this.cells.get(this.cells.size() - 1);
        this.cells.clear();
        for (int i : this.game.body()) this.cells.add(i);
    }

    @Override
    public Bets.Round round() {
        Bets.End end = this.game.over() ? Bets.End.LOST : null;
        return Bets.Round.of("Snake", this.game, this.game.started(), end, this.game.score(), Bets.reach("points", this.phone.get("snake"), 80, 200, 400));
    }

    @Override
    public boolean busy() {
        return !this.game.over();
    }

    private void turn(int d) {
        int was = this.game.direction();
        this.game.turn(d);
        if (d != was) this.phone.sound("turn");
    }

    @Override
    public void press(float x, float y) {
        this.startX = x;
        this.startY = y;
        this.swiped = false;
        if (this.game.over()) return;
        int d = pad(x, y);
        if (d >= 0) {
            this.turn(d);
            this.swiped = true;
        }
    }

    @Override
    public void drag(float x, float y) {
        float dx = x - this.startX, dy = y - this.startY;
        if (this.game.over() || this.swiped && Math.hypot(dx, dy) < 16 || Math.hypot(dx, dy) < 9) return;
        this.turn(Math.abs(dx) > Math.abs(dy) ? dx > 0 ? 1 : 3 : dy > 0 ? 2 : 0);
        this.swiped = true;
        this.startX = x;
        this.startY = y;
    }

    @Override
    public void release(float x, float y) {
        if (this.game.over()) {
            int b = this.resultsTap(x, y);
            if (b > 0) this.phone.sound("tap");
            if (b == 1) this.fresh();
            if (b == 2) this.phone.back();
        } else if (onBack(x, y) && !this.busy()) {
            this.phone.back();
        }
    }

    @Override
    public boolean key(int code) {
        if (this.game.over()) {
            if (code != SPACE && code != R || this.overFor < 1) return false;
            this.fresh();
            return true;
        }
        int d = switch (code) {
            case A, LEFT -> 3;
            case D, RIGHT -> 1;
            case S, DOWN -> 2;
            case W_KEY, UP -> 0;
            default -> -1;
        };
        if (d >= 0) this.turn(d);
        return d >= 0;
    }

    private static final float PAD_X = 60, PAD_Y = 236;

    private static float[] key4(int d) {
        return new float[]{PAD_X + (d == 1 ? 21 : d == 3 ? -21 : 0), PAD_Y + (d == 0 ? 0 : 21)};
    }

    private static int pad(float x, float y) {
        for (int d = 0; d < 4; d++) if (in(x, y, key4(d)[0], key4(d)[1], 20, 20)) return d;
        return -1;
    }

    private static float x(int cell) {
        return cell % COLS - COLS / 2F + 0.5F;
    }

    private static float z(int cell) {
        return ROWS / 2F - 0.5F - cell / COLS;
    }

    @Override
    public void draw(Canvas c, float dt, boolean running) {
        if (!running) dt = 0;
        SnakeGame g = this.game;
        this.time += dt;
        this.shake = Math.max(0, this.shake - dt * 3);
        if (dt > 0) g.update(Math.round(dt * 1000));
        this.sync();
        this.events(g, dt);
        c.clear(0xFF000000);
        Field f = FIELDS[g.apples() / 15 % FIELDS.length];
        this.s.begin(c, 27, 0.47F, 0, 900, 1000);
        float q = this.shake * this.shake * 0.35F;
        this.s.camera((float)Math.sin(this.time * 70) * q, 32.2F, -16.6F + (float)Math.cos(this.time * 60) * q, 0, 1.1F, 0);
        this.field(f);
        this.food(g);
        this.snake(g);
        this.sparks.draw(this.s, dt);
        this.s.end();
        this.hud(c, g);
        if (!running && !g.over()) paused(c);
    }

    private void events(SnakeGame g, float dt) {
        float hx = x(g.head()), hz = z(g.head());
        if (g.score() != this.lastScore) {
            boolean gold = g.goldEaten() != this.lastGold;
            this.lastScore = g.score();
            this.lastGold = g.goldEaten();
            this.sparks.crumbs(Mc.part(gold ? "item/golden_apple" : "item/apple", 16, 4, 5, 8, 8), hx, 0.8F, hz, gold ? 22 : 12, 0.25F, 4);
            if (gold) this.sparks.happy(hx, 1, hz, 14, 0.8F);
            this.phone.sound(gold ? "good" : "coin");
        }
        if (!g.over()) return;
        this.overFor += dt;
        if (!this.paid) {
            this.paid = true;
            this.coins = this.phone.finished(g);
            this.phone.sound("bad");
        }
        int want = Math.min(this.cells.size(), (int)(Math.max(0, this.overFor - 0.45F) * Math.max(18, this.cells.size() * 2.2F)));
        while (this.popped < want) {
            int cell = this.cells.get(this.popped);
            if (this.popped % 3 == 0) {
                this.sparks.explosion(x(cell), 0.7F, z(cell), 2, 0.5F, 2.2F);
                this.shake = Math.max(this.shake, 0.6F);
                if (this.popped % 9 == 0) this.phone.sound("boom");
            }
            this.popped++;
        }
    }

    private static Scene3D.Tex tex(String n, boolean top) {
        return n.equals("grass") ? top ? Mc.grassTop() : Mc.grassSide() : Mc.block(n);
    }

    private void field(Field f) {
        Scene3D s = this.s;
        float w = COLS / 2F, h = ROWS / 2F;
        Scene3D.Tex top = tex(f.top, true), planks = Mc.block(f.wood + "_planks");
        for (int j = -7; j < ROWS + 11; j++) {
            for (int i = -5; i < COLS + 5; i++) {
                boolean in = i >= 0 && j >= 0 && i < COLS && j < ROWS;
                float x = i - w, z = j - h;
                s.side(top, in ? (i + j) % 2 == 0 ? 1 : 0.88F : 0.8F, Scene3D.TOP, x, -1, z);
                int k = Mc.hash(i, j, 12);
                if (!in && (i < -1 || j < -1 || i > COLS || j > ROWS) && k % 5 == 0) s.cross(Mc.block(f.plants[k / 5 % f.plants.length]), 0.9F, x, 0, z, 1);
            }
        }
        for (int i = -1; i <= COLS; i++) {
            this.rail(planks, i - w + 0.5F, -h - 0.5F, i > -1, i < COLS, false);
            this.rail(planks, i - w + 0.5F, h + 0.5F, i > -1, i < COLS, false);
        }
        for (int j = 0; j < ROWS; j++) {
            this.rail(planks, -w - 0.5F, j - h + 0.5F, true, true, true);
            this.rail(planks, w + 0.5F, j - h + 0.5F, true, true, true);
        }
    }

    private void rail(Scene3D.Tex t, float x, float z, boolean before, boolean after, boolean deep) {
        this.s.push().move(x, 0, z);
        Props.cut(this.s, t, 1, -0.125F, 0, -0.125F, 0.125F, 1, 0.125F);
        for (int i = 0; i < 2; i++) {
            float y0 = i == 0 ? 0.375F : 0.75F, y1 = y0 + 0.1875F;
            if (deep) {
                Props.cut(this.s, t, 1, -0.0625F, y0, -0.5F, 0.0625F, y1, 0.5F);
            } else {
                Props.cut(this.s, t, 1, before ? -0.5F : 0, y0, -0.0625F, after ? 0.5F : 0, y1, 0.0625F);
            }
        }
        this.s.pop();
    }

    private void food(SnakeGame g) {
        if (g.apple() >= 0) this.lying(Mc.item("apple"), x(g.apple()), z(g.apple()), 1.05F, 2);
        if (g.gold() >= 0 && (g.goldLeft() > 1500 || (int)(this.time * 7) % 2 == 0)) {
            this.lying(Mc.item("golden_apple"), x(g.gold()), z(g.gold()), 1.3F, 3.5F);
            if ((int)(this.time * 60) % 8 == 0) this.sparks.happy(x(g.gold()), 0.8F, z(g.gold()), 1, 0.6F);
        }
    }

    private void lying(Scene3D.Tex t, float x, float z, float size, float spin) {
        this.s.shadow(x, 0.02F, z, 0.38F);
        this.s.push().move(x, 0.62F + 0.08F * (float)Math.sin(this.time * 3), z).turn(0, 0.75F).turn(1, 0.6F * (float)Math.sin(this.time * spin));
        this.s.item(t, 1, Scene3D.NORMAL, size);
        this.s.pop();
    }

    private void snake(SnakeGame g) {
        int n = this.cells.size(), from = g.over() ? this.popped : 0;
        float t = g.over() || !g.started() ? 1 : g.progress();
        Scene3D.Tex skin = Mc.part("entity/creeper/creeper", 64, 20, 20, 8, 8), low = Mc.part("entity/creeper/creeper", 64, 20, 24, 8, 8);
        boolean flash = g.over() && (int)(this.overFor * 9) % 2 == 0;
        if (flash) this.s.wash = 0x90FFFFFF;
        float px = 0, pz = 0;
        for (int i = n - 1; i >= from; i--) {
            int a = i + 1 < n ? this.cells.get(i + 1) : this.tailFrom, b = this.cells.get(i);
            float cx = x(a) + (x(b) - x(a)) * t, cz = z(a) + (z(b) - z(a)) * t;
            float r = i == n - 1 ? 0.22F : i == n - 2 ? 0.3F : 0.36F;
            if (i > 0) this.stretch(i % 2 == 0 ? skin : low, cx, cz, x(b), z(b), r, i);
            if (i < n - 1) this.stretch(i % 2 == 0 ? skin : low, x(a), z(a), cx, cz, r, i);
            px = cx;
            pz = cz;
        }
        if (from == 0) {
            float swell = g.over() ? 1 + Math.min(0.35F, this.overFor * 0.6F) : 1;
            this.s.shadow(px, 0.03F, pz, 0.6F);
            this.s.push().move(px, 0.02F, pz).turn(1, (float)Math.PI + g.direction() * (float)Math.PI / 2).scale(1.9F * swell).move(0, -18 / 16F, 0);
            Mob m = Mob.of("creeper").rest();
            for (String p : new String[]{"body", "left_front_leg", "left_hind_leg", "right_front_leg", "right_hind_leg"}) m.part(p).hide = true;
            m.part("head").ax = -0.5F;
            m.draw(this.s, Mc.tex("entity/creeper/creeper"), 1, Scene3D.NORMAL, null);
            this.s.pop();
        }
        this.s.wash = 0;
    }

    private void stretch(Scene3D.Tex t, float x0, float z0, float x1, float z1, float r, int i) {
        float a = Math.min(x0, x1) - r, b = Math.max(x0, x1) + r, c = Math.min(z0, z1) - r, d = Math.max(z0, z1) + r;
        // each second piece a hair lower, so pieces that overlap don't flicker
        this.s.box(t, t, t, 1, Scene3D.NORMAL, a, 0.02F, c, b, r * 1.9F - i % 2 * 0.004F, d, 24);
    }

    private void hud(Canvas c, SnakeGame g) {
        float mid = W / 2F;
        int best = Math.max(this.phone.get("snake"), g.score());
        if (g.over()) {
            if (this.overFor > 1.1F) {
                float real = this.overFor;
                this.overFor -= 0.4F;
                this.results(c, "You blew up!", false, g.score(), best, g.apples() + " apples, " + g.length() + " blocks long", this.coins);
                this.overFor = real;
            }
            return;
        }
        c.rect(0, 0, W, 34, 0x80000000);
        c.label(String.valueOf(g.score()), mid, 17, 14, Ui.GREEN);
        String b = "Best " + best;
        c.text(b, W - 5 - c.textWidth(b, 4.67F), 21, 4.67F, 0xFFFFFFFF);
        if (!this.busy()) this.backButton(c);
        for (int d = 0; d < 4; d++) {
            float[] k = key4(d);
            boolean on = this.busy() && g.direction() == d;
            Ui.button(c, k[0], k[1], 20, 20, null, on || this.hot(k[0], k[1], 20, 20));
            this.arrow(c, k[0] + 10, k[1] + 10, d);
        }
        if (!g.started()) {
            Ui.shade(c, 16, 92, 108, 40);
            c.textMid("Snake", mid, 97, 14, 0xFFFFFFFF);
            c.textMid("Swipe, WASD or arrows", mid, 118, 4.67F, Ui.GOLD);
        }
    }

    private void arrow(Canvas c, float x, float y, int d) {
        for (int pass = 0; pass < 2; pass++) {
            float o = pass == 0 ? 1 : 0;
            for (int i = 0; i < 4; i++) {
                float half = i + 0.5F, at = i - 2;
                if (d == 0) c.rect(x - half + o, y + at + o, half * 2, 1, pass == 0 ? 0xFF383838 : 0xFFFFFFFF);
                if (d == 2) c.rect(x - half + o, y - at + o, half * 2, 1, pass == 0 ? 0xFF383838 : 0xFFFFFFFF);
                if (d == 1) c.rect(x - at + o, y - half + o, 1, half * 2, pass == 0 ? 0xFF383838 : 0xFFFFFFFF);
                if (d == 3) c.rect(x + at + o, y - half + o, 1, half * 2, pass == 0 ? 0xFF383838 : 0xFFFFFFFF);
            }
        }
    }
}
