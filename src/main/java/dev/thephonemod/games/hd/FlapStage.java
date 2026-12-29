package dev.thephonemod.games.hd;

import dev.thephonemod.games.Bets;
import dev.thephonemod.games.FlapGame;

public final class FlapStage extends Stage {
    private static final float U = FlapGame.PILLAR_W, GROUND = FlapGame.GROUND;

    private record Biome(String name, String top, String side, String under, String log, String leaves, String[] plants) {
    }

    private static final Biome[] BIOMES = {
        new Biome("Plains", "grass", "grass", "dirt", "oak_log", "oak_leaves", new String[]{"short_grass", "dandelion", "poppy", "short_grass"}),
        new Biome("Cherry Grove", "grass", "grass", "dirt", "cherry_log", "cherry_leaves", new String[]{"short_grass", "pink_tulip", "short_grass"}),
        new Biome("Desert", "sand", "sand", "sandstone", "cactus", null, new String[]{"dead_bush"}),
        new Biome("Snowy Taiga", "snow", "grass_block_snow", "dirt", "spruce_log", "spruce_leaves", new String[]{"fern"})
    };

    private final Scene3D s = new Scene3D();
    private final Sparks sparks = new Sparks();
    private FlapGame game;
    private FlapGame.Pillar mark;
    private float markX, scroll = 7, night, dropY, dropV, shake;
    private int lastFlaps, lastScore, lastEggs, coins;
    private boolean paid, landed;

    public FlapStage(Phone phone) {
        super(phone);
        this.fresh();
    }

    private void fresh() {
        this.game = new FlapGame(System.nanoTime());
        this.mark = null;
        this.overFor = 0;
        this.paid = this.landed = false;
        this.dropV = -120;
        this.lastFlaps = this.lastScore = this.lastEggs = 0;
    }

    public FlapGame game() {
        return this.game;
    }

    @Override
    public String disc() {
        return "cat";
    }

    @Override
    public Bets.Round round() {
        Bets.End end = this.game.over() ? Bets.End.LOST : null;
        return Bets.Round.of("Chicken Flap", this.game, this.game.started(), end, this.game.score(), Bets.reach("pillars", this.phone.get("flap"), 5, 12, 25));
    }

    @Override
    public boolean busy() {
        return !this.game.over();
    }

    @Override
    public void press(float x, float y) {
        if (this.game.over() || !this.game.started() && (onBack(x, y) || onMusic(x, y))) return;
        this.game.flap();
    }

    @Override
    public void release(float x, float y) {
        if ((!this.game.started() || this.overFor > 0.7F) && onMusic(x, y)) {
            switchMusic(this.phone, this.disc());
            return;
        }
        if (this.game.over()) {
            int b = this.resultsTap(x, y);
            if (b > 0) this.phone.sound("tap");
            if (b == 1) this.fresh();
            if (b == 2) this.phone.back();
        } else if (!this.game.started() && onBack(x, y)) {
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
        if (code != SPACE && code != UP && code != W_KEY) return false;
        this.game.flap();
        return true;
    }

    @Override
    public void draw(Canvas c, float dt, boolean running) {
        if (!running) dt = 0;
        FlapGame g = this.game;
        this.time += dt;
        if (dt > 0) g.update(Math.round(dt * 1000));
        this.follow(g, dt);
        this.shake = Math.max(0, this.shake - dt * 3);
        this.events(g, dt);
        float want = g.score() / 20 % 2 == 1 ? 1 : 0;
        this.night += Math.signum(want - this.night) * Math.min(Math.abs(want - this.night), dt * 0.25F);

        skyFill(c, 200, this.night);
        if (this.night > 0.3F) {
            for (int i = 0; i < 60; i++) {
                float z = i % 4 == 0 ? 1 : 0.67F;
                c.rect(Mc.hash(i, 1, 41) % 420 / 3F, Mc.hash(i, 2, 41) % 480 / 3F, z, z, Canvas.alpha(0xFFFFFF, (this.night - 0.3F) * (0.5F + i % 5 * 0.12F)));
            }
        }
        sun(c, 108, 62 + this.night * 260, 44, false);
        sun(c, 34, 330 - this.night * 268, 34, true);

        float light = 1 - this.night * 0.45F;
        this.s.begin(c, 30, 0.5F, sky(0, this.night), 24, 40);
        float q = this.shake * this.shake * 0.12F, view = 50 / U / (float)Math.tan(Math.toRadians(15));
        this.s.camera((float)Math.sin(this.time * 70) * q, 57.9F / U + (float)Math.cos(this.time * 61) * q, -view, 0, 0, 0);
        this.land(light);
        for (FlapGame.Pillar p : g.pillars()) this.pillar(p, light);
        this.chicken(g, light);
        this.sparks.draw(this.s, dt);
        this.s.end();
        this.hud(c, g);
        if (!running && !g.over()) paused(c);
    }

    private void follow(FlapGame g, float dt) {
        if (g.over()) return;
        if (!g.started() || g.pillars().size() < 2) {
            this.scroll += dt * 30 / U;
            return;
        }
        if (this.mark != null && g.pillars().contains(this.mark)) this.scroll += (this.markX - this.mark.x) / U;
        this.mark = g.pillars().get(1);
        this.markX = this.mark.x;
    }

    private void events(FlapGame g, float dt) {
        float x = (FlapGame.BIRD_X - 50) / U, y = (GROUND - g.birdY()) / U;
        this.sparks.drift = 0;
        if (g.flaps() != this.lastFlaps) {
            this.lastFlaps = g.flaps();
            this.phone.sound("flap");
        }
        if (g.score() != this.lastScore) {
            this.lastScore = g.score();
            this.phone.sound("coin");
        }
        if (g.eggs() != this.lastEggs) {
            this.lastEggs = g.eggs();
            this.sparks.puff("heart", x + 0.2F, y + 0.4F, -0.3F, 4, 0.3F, 0.3F, 0.7F, 0.9F, 0.2F, 0xFFFFFF, true);
            this.phone.sound("good");
        }
        if (!g.over()) {
            this.dropY = g.birdY();
            return;
        }
        this.overFor += dt;
        if (!this.paid) {
            this.paid = true;
            this.coins = this.phone.finished(g);
            this.shake = 1;
            this.sparks.crit(x + 0.3F, y, -0.2F, 8);
            this.phone.sound("bad");
        }
        this.dropV += 560 * dt;
        this.dropY = Math.min(GROUND - 1, this.dropY + this.dropV * dt);
        if (this.dropY >= GROUND - 1.5F && !this.landed && this.overFor > 0.55F) {
            this.landed = true;
            this.sparks.poof(x, 0.3F, 0, 18, 0.35F);
        }
    }

    private static Biome biome(int col) {
        return BIOMES[Math.floorMod(Math.floorDiv(col, 44), BIOMES.length)];
    }

    private static Scene3D.Tex tex(String n, boolean top) {
        return n.equals("grass") ? top ? Mc.grassTop() : Mc.grassSide() : Mc.block(n);
    }

    private static Scene3D.Tex leaves(String n) {
        return n.startsWith("oak") ? Mc.tinted("block/" + n, Mc.LEAVES) : n.startsWith("spruce") ? Mc.tinted("block/" + n, 0xFF619961) : Mc.block(n);
    }

    private static int height(int col, int z) {
        if (z < 3) return 0;
        double h = (z - 2) * 0.24 + Math.sin(col * 0.31 + z * 0.2) * 1.1 + Math.sin(col * 0.13 - z * 0.37) * 1.3;
        return Math.max(0, (int)h);
    }

    private void land(float light) {
        Scene3D s = this.s;
        int first = (int)Math.floor(this.scroll), base = first;
        for (int z = -1; z < 19; z++) {
            int half = 5 + z / 2;
            for (int i = -half; i <= half + 1; i++) {
                int col = base + i, h = height(col, z), front = z == -1 ? -4 : height(col, z - 1);
                float x = col - this.scroll - 0.5F;
                Biome b = biome(col);
                Scene3D.Tex top = tex(b.top, true), side = tex(b.side, false);
                s.side(top, light, Scene3D.TOP, x, h - 1, z);
                for (int y = h - 1; y >= front; y--) {
                    int at = Mc.hash(col, y, z);
                    Scene3D.Tex t = y == h - 1 ? side : y >= h - 3 ? Mc.block(b.under) : z == -1 && at % 9 == 0 ? Mc.pick(at / 9, "block/coal_ore", "block/iron_ore", "block/gold_ore", "block/diamond_ore") : Mc.block("stone");
                    s.side(t, light, Scene3D.FRONT, x, y, z);
                }
                if (height(col + 1, z) < h && x < 0) for (int y = height(col + 1, z); y < h; y++) s.side(y == h - 1 ? side : Mc.block(b.under), light, Scene3D.EAST, x, y, z);
                if (height(col - 1, z) < h && x > 0) for (int y = height(col - 1, z); y < h; y++) s.side(y == h - 1 ? side : Mc.block(b.under), light, Scene3D.WEST, x, y, z);
                int k = Mc.hash(col, 77, z);
                if (z != 0 && k % 6 == 0) {
                    String p = b.plants[k / 6 % b.plants.length];
                    s.cross(p.equals("short_grass") || p.equals("fern") ? Mc.tinted("block/" + p, Mc.GRASS) : Mc.block(p), light, x, h, z, 1);
                } else if (z > 3 && z % 3 == 1 && k % 7 == 1) {
                    this.tree(b, x, h, z, light, k / 7);
                }
            }
        }
    }

    private void tree(Biome b, float x, float y, float z, float light, int k) {
        Scene3D s = this.s;
        if (b.leaves == null) {
            for (int i = 0; i < 1 + k % 3; i++) this.logBlock(b, x, y + i, z, light);
            return;
        }
        int tall = 3 + k % 2;
        Scene3D.Tex t = leaves(b.leaves), bark = Mc.block(b.log);
        s.box(bark, bark, bark, light, Scene3D.NORMAL, x, y, z, x + 1, y + tall, z + 1, 16);
        if (b.leaves.startsWith("spruce")) {
            s.box(t, light, x - 2, y + tall - 2, z - 2, x + 3, y + tall - 1, z + 3);
            s.box(t, light, x - 1, y + tall - 1, z - 1, x + 2, y + tall + 1, z + 2);
            s.box(t, light, x, y + tall + 1, z, x + 1, y + tall + 3, z + 1);
        } else {
            s.box(t, light, x - 2, y + tall - 1, z - 2, x + 3, y + tall + 1, z + 3);
            s.box(t, light, x - 1, y + tall + 1, z - 1, x + 2, y + tall + 2.99F, z + 2);
        }
    }

    private void pillar(FlapGame.Pillar p, float light) {
        float x = (p.x - 50) / U, top = (GROUND - p.gapTop) / U, low = top - p.gap / U;
        Biome b = biome((int)Math.floor(this.scroll + x + 0.5F));
        for (float y = low - 1; y > -1; y--) this.logBlock(b, x, y, -0.5F, light);
        for (float y = top; y < 11; y++) this.logBlock(b, x, y, -0.5F, light);
        if (p.egg) {
            this.s.push().move(x + 0.5F, (top + low) / 2 + 0.08F * (float)Math.sin(this.time * 3), 0).turn(1, this.time * 2.4F);
            this.s.item(Mc.item("egg"), light, Scene3D.NORMAL, 0.6F);
            this.s.pop();
        }
    }

    private void logBlock(Biome b, float x, float y, float z, float light) {
        if (b.log.equals("cactus")) {
            Scene3D s = this.s;
            float d = 1 / 16F;
            Scene3D.Tex side = Mc.block("cactus_side");
            s.quad(side, light * 0.8F, Scene3D.NORMAL, new float[]{x, y + 1, z + d, x + 1, y + 1, z + d, x + 1, y, z + d, x, y, z + d}, 0, 0, 1, 1);
            for (int i = 0; i < 2; i++) {
                float at = i == 0 ? x + d : x + 1 - d;
                s.quad(side, light * 0.6F, Scene3D.NORMAL, new float[]{at, y + 1, z, at, y + 1, z + 1, at, y, z + 1, at, y, z}, 0, 0, 1, 1);
            }
            s.flat(Mc.block("cactus_top"), light, Scene3D.NORMAL, x, y + 1, z, x + 1, z + 1);
            s.flat(Mc.block("cactus_bottom"), light * 0.5F, Scene3D.NORMAL, x, y, z, x + 1, z + 1);
            return;
        }
        Scene3D.Tex rings = Mc.block(b.log + "_top");
        this.s.cube(rings, Mc.block(b.log), rings, light, x, y, z);
    }

    private void chicken(FlapGame g, float light) {
        if (this.landed) return;
        boolean over = g.over();
        float y = (GROUND - (over ? this.dropY : g.birdY())) / U;
        float tilt = over ? 0 : Math.max(-0.9F, Math.min(0.4F, -g.velocity() / 300));
        Mob.Act a = new Mob.Act();
        a.time = this.time;
        float beat = g.sinceFlap() < 280 && g.started() ? (float)Math.sin(g.sinceFlap() / 280F * Math.PI * 2) * 0.6F + 1.0F : 0.75F + (float)Math.sin(this.time * 26) * 0.55F;
        Mob m = Mob.of("chicken").rest();
        m.part("right_wing").az = beat;
        m.part("left_wing").az = -beat;
        m.part("right_leg").ax = m.part("left_leg").ax = 0.5F;
        if (over && this.overFor < 0.5F) this.s.wash = 0x59FF0000;
        this.s.push().move((FlapGame.BIRD_X - 50) / U, y, 0).turn(2, tilt).turn(1, -(float)Math.PI / 2 + 0.42F);
        if (over) this.s.turn(2, Math.min(1, this.overFor * 3) * (float)Math.PI / 2);
        this.s.move(0, -0.4F, 0);
        m.draw(this.s, Mc.tex("entity/chicken/chicken_temperate|entity/chicken/temperate_chicken|entity/chicken"), light, Scene3D.NORMAL, null);
        this.s.pop();
        this.s.wash = 0;
        this.s.shadow((FlapGame.BIRD_X - 50) / U, 0.02F, 0, 0.35F * Math.max(0.3F, 1 - y * 0.1F));
    }

    private void hud(Canvas c, FlapGame g) {
        float mid = W / 2F;
        int best = Math.max(this.phone.get("flap"), g.score());
        if (g.over()) {
            this.results(c, "You died!", false, g.score(), best, g.eggs() == 1 ? "1 egg on the way" : g.eggs() > 1 ? g.eggs() + " eggs on the way" : "Chicken flew into a tree", this.coins);
            return;
        }
        if (!g.started()) {
            c.textMid("Chicken Flap", mid, 36, 14, 0xFFFFFFFF);
            Ui.shade(c, 14, 184, 112, 27);
            c.textMid("Tap or press Space", mid, 188, 7, 0xFFFFFFFF);
            c.textMid(best > 0 ? "Best: " + best : "Fly between the logs", mid, 200, 7, Ui.GOLD);
            this.backButton(c);
            this.musicButton(c);
            return;
        }
        c.label(String.valueOf(g.score()), mid, 24, 21, 0xFFFFFFFF);
        if (g.eggs() > 0) {
            c.pic(Mc.item("egg"), W - 30, 17, 14, 14);
            c.text(String.valueOf(g.eggs()), W - 15, 21, 7, 0xFFFFFFFF);
        }
    }
}
