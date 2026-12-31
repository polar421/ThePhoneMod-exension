package dev.thephonemod.games.hd;

import dev.thephonemod.games.Bets;
import dev.thephonemod.games.CrossGame;
import dev.thephonemod.games.CrossGame.Ground;
import java.util.IdentityHashMap;
import java.util.Map;

public final class CrossStage extends Stage {
    // Someone to play as, free once you have come this far
    private record Hero(String name, String model, String tex, float size, int need) {
    }

    private static final Hero[] HEROES = {
        new Hero("You", null, null, 1.55F, 0),
        new Hero("Chicken", "chicken", "entity/chicken/chicken_temperate|entity/chicken/temperate_chicken|entity/chicken", 1.3F, 0),
        new Hero("Pig", "pig", "entity/pig/pig_temperate|entity/pig/temperate_pig|entity/pig/pig", 0.95F, 20),
        new Hero("Cat", "cat", "entity/cat/cat_tabby|entity/cat/tabby", 1.25F, 40),
        new Hero("Creeper", "creeper", "entity/creeper/creeper", 0.85F, 60),
        new Hero("Villager", "villager", "entity/villager/villager", 0.78F, 85),
        new Hero("Snow Golem", "snow_golem", "entity/snow_golem/snow_golem|entity/snow_golem", 0.8F, 115),
        new Hero("Piglin", "piglin", "entity/piglin/piglin", 0.78F, 150),
        new Hero("Skeleton", "skeleton", "entity/skeleton/skeleton", 0.78F, 200)
    };

    private record Zone(String name, String[] top, String side, String road, String line, String bed, String log, String[] plants, int sky) {
    }

    private static final int ZONE = 60;
    private static final Zone[] ZONES = {
        new Zone("Plains", a("grass"), "grass", "gray_concrete", "white_concrete", "gravel", "oak_log", a("short_grass", "dandelion", "poppy", "short_grass", "oxeye_daisy"), 0xFF7FB65A),
        new Zone("Cherry Grove", a("grass"), "grass", "gray_concrete", "white_concrete", "gravel", "cherry_log", a("pink_tulip", "short_grass", "short_grass", "allium"), 0xFF7FB65A),
        new Zone("Desert", a("sand"), "sand", "gray_concrete", "yellow_concrete", "gravel", "acacia_log", a("dead_bush"), 0xFFDACFA0),
        new Zone("Snowy Taiga", a("snow"), "grass_block_snow", "gray_concrete", "white_concrete", "gravel", "spruce_log", a("fern"), 0xFFF0F8F8),
        new Zone("The Nether", a("crimson_nylium"), "crimson_nylium_side", "polished_blackstone_bricks", "gilded_blackstone", "soul_sand", "warped_stem", a("crimson_roots", "crimson_fungus"), 0xFF501818)
    };

    private static final String[] PAINT = {"red", "light_blue", "yellow", "orange", "lime", "white", "magenta", "cyan"};

    private final Scene3D s = new Scene3D();
    private final Sparks sparks = new Sparks();
    private final Map<Scene3D.Tex, Scene3D.Tex> lying = new IdentityHashMap<>();
    private final Map<Scene3D.Tex, Scene3D.Tex> filled = new IdentityHashMap<>();
    private final Skin.Pose pose = new Skin.Pose();
    private CrossGame game;
    private float startX, startY, yaw, camX, shake, dieX, dieRow, zoneFor;
    private boolean used, paid;
    private int coins, hero, zoneShown, was;

    private static String[] a(String... s) {
        return s;
    }

    public CrossStage(Phone phone) {
        super(phone);
        this.hero = Math.max(0, Math.min(HEROES.length - 1, phone.get("cross.hero")));
        this.fresh(false);
    }

    private void fresh(boolean go) {
        this.game = new CrossGame(System.nanoTime());
        this.overFor = 0;
        this.paid = false;
        this.yaw = go ? 0 : (float)Math.PI * 0.8F;
        this.camX = 0;
        this.zoneShown = 0;
        this.was = this.best();
        this.sparks.clear();
        if (!this.open(this.hero)) this.hero = 0;
        if (go) this.game.begin();
    }

    public CrossGame game() {
        return this.game;
    }

    private int best() {
        return this.phone.get("cross");
    }

    private boolean open(int hero) {
        return this.best() >= HEROES[hero].need;
    }

    @Override
    public String disc() {
        return "chirp";
    }

    @Override
    public Bets.Round round() {
        CrossGame g = this.game;
        return Bets.Round.of("Jaywalker", g, g.started(), g.over() ? Bets.End.LOST : null, g.score(), Bets.reach("steps", this.best(), 25, 60, 120));
    }

    @Override
    public boolean busy() {
        return !this.game.over();
    }

    // ---- touch and keys ----

    @Override
    public void press(float x, float y) {
        this.startX = x;
        this.startY = y;
        this.used = false;
    }

    @Override
    public void drag(float x, float y) {
        float dx = x - this.startX, dy = y - this.startY;
        if (this.used || this.game.over() || !this.game.started() || Math.max(Math.abs(dx), Math.abs(dy)) < 10) return;
        this.used = true;
        if (Math.abs(dx) > Math.abs(dy)) this.game.move(dx > 0 ? 1 : -1, 0);
        else this.game.move(0, dy < 0 ? 1 : -1);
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
            if (b == 1) this.fresh(false);
            if (b == 2) this.phone.back();
        } else if (!this.game.started()) {
            if (onBack(x, y)) this.phone.back();
            else if (in(x, y, 4, 196, 26, 26)) this.other(-1);
            else if (in(x, y, W - 30, 196, 26, 26)) this.other(1);
            else this.go();
        } else if (!this.used) {
            this.game.move(0, 1);
        }
    }

    private void other(int by) {
        this.hero = Math.floorMod(this.hero + by, HEROES.length);
        this.phone.sound("tap");
        if (this.open(this.hero)) this.phone.set("cross.hero", this.hero);
    }

    private void go() {
        if (!this.open(this.hero)) {
            this.phone.toast("Reach " + HEROES[this.hero].need + " steps first");
            return;
        }
        this.phone.sound("tap");
        this.game.move(0, 1);
    }

    @Override
    public boolean key(int code) {
        CrossGame g = this.game;
        if (g.over()) {
            if (code != SPACE && code != R || this.overFor < 1) return false;
            this.fresh(false);
            return true;
        }
        int dx = code == LEFT || code == A ? -1 : code == RIGHT || code == D ? 1 : 0;
        int dr = code == UP || code == W_KEY || code == SPACE ? 1 : code == DOWN || code == S ? -1 : 0;
        if (dx == 0 && dr == 0) return false;
        if (g.started()) g.move(dx, dr);
        else if (dx != 0) this.other(dx);
        else if (dr > 0) this.go();
        return true;
    }

    // ---- drawing ----

    @Override
    public void draw(Canvas c, float dt, boolean running) {
        if (!running) dt = 0;
        CrossGame g = this.game;
        this.time += dt;
        if (dt > 0) g.update(dt);
        this.events(g);
        this.shake = Math.max(0, this.shake - dt * 3);
        if (g.over()) {
            this.overFor += dt;
            if (!this.paid) {
                this.paid = true;
                this.coins = this.phone.finished(g);
            }
        }
        this.world(c, g, dt);
        this.hud(c, g, dt);
        if (!running && !g.over()) paused(c);
    }

    private void events(CrossGame g) {
        for (CrossGame.Event e : g.takeEvents()) {
            switch (e) {
                case HOP -> this.phone.note("hat", 1.3F + 0.2F * (g.row() % 3), 0.16F);
                case BUMP -> this.phone.note("basedrum", 1.2F, 0.25F);
                case EMERALD -> {
                    this.phone.sound("coin");
                    this.sparks.happy(g.exactX(), 0.6F, g.exactRow(), 8, 0.4F);
                }
                case BELL -> this.phone.note("pling", 1.6F, 0.5F);
                case SPLASH -> {
                    this.phone.sound("flap");
                    this.sparks.puff("splash_*4", g.exactX(), 0, g.exactRow(), 26, 0.35F, 1.4F, 2.2F, 0.6F, 0.24F, this.zone(g.row()) == ZONES[4] ? 0xFF7A20 : 0x6FA8FF, true);
                }
                case END -> {
                    this.dieX = g.exactX();
                    this.dieRow = g.exactRow();
                    boolean hit = g.end() == CrossGame.End.CAR || g.end() == CrossGame.End.TRAIN;
                    this.phone.sound("bad");
                    if (hit) {
                        this.shake = 1;
                        this.sparks.crit(this.dieX, 0.5F, this.dieRow, 14);
                    }
                }
                default -> {
                }
            }
        }
    }

    private Zone zone(int row) {
        return ZONES[Math.max(0, row) / ZONE % ZONES.length];
    }

    private void world(Canvas c, CrossGame g, float dt) {
        Zone z = this.zone(g.row() + 8);
        c.clear(z.sky);
        float cam = g.camera(), px = g.over() ? this.dieX : g.exactX();
        this.camX += (px * 0.62F - this.camX) * (g.started() ? Math.min(1, dt * 5) : 1);
        Scene3D s = this.s;
        s.begin(c, 10.7F, 0.5F, z.sky, 900, 1000);
        float yaw = -0.32F, pitch = 0.86F, far = 44, q = this.shake * this.shake * 0.12F;
        float tx = this.camX + (float)Math.sin(this.time * 71) * q, tz = cam + 3.6F + (float)Math.cos(this.time * 63) * q;
        float fx = (float)(Math.sin(yaw) * Math.cos(pitch)), fy = (float)-Math.sin(pitch), fz = (float)(Math.cos(yaw) * Math.cos(pitch));
        s.camera(tx - fx * far, -fy * far, tz - fz * far, yaw, pitch, 0);
        int low = (int)Math.floor(cam) - 9, high = low + 29;
        for (int n = high; n >= low; n--) {
            CrossGame.Row r = g.row(n);
            if (r != null) this.row(g, r);
        }
        this.hero(g, px, dt);
        this.phantom(g);
        this.sparks.draw(s, dt);
        s.end();
    }

    private static Scene3D.Tex top(String n) {
        return n.equals("grass") ? Mc.grassTop() : Mc.block(n);
    }

    private static Scene3D.Tex side(String n) {
        return n.equals("grass") ? Mc.grassSide() : Mc.block(n);
    }

    // the same picture with its grain going sideways
    private Scene3D.Tex across(Scene3D.Tex t) {
        return this.lying.computeIfAbsent(t, k -> {
            int[] p = new int[t.w() * t.h()];
            for (int y = 0; y < t.w(); y++) for (int x = 0; x < t.h(); x++) p[y * t.h() + x] = t.px()[x * t.w() + y];
            return new Scene3D.Tex(p, t.h(), t.w());
        });
    }

    // leaves without holes, as with fast graphics
    private Scene3D.Tex solid(Scene3D.Tex t) {
        return this.filled.computeIfAbsent(t, k -> {
            int[] p = t.px().clone();
            long r = 0, g = 0, b = 0, n = 1;
            for (int col : p) {
                if (col >>> 24 < 128) continue;
                r += col >> 16 & 255;
                g += col >> 8 & 255;
                b += col & 255;
                n++;
            }
            int dark = 0xFF000000 | (int)(r / n * 0.62F) << 16 | (int)(g / n * 0.62F) << 8 | (int)(b / n * 0.62F);
            for (int i = 0; i < p.length; i++) if (p[i] >>> 24 < 128) p[i] = dark;
            return new Scene3D.Tex(p, t.w(), t.h());
        });
    }

    // the ground of one row: the part you can walk on is lit, both sides lie in the shade
    private void strip(Scene3D.Tex top, Scene3D.Tex side, float y, float z, float light, float deep) {
        float e = CrossGame.SIDE + 0.5F;
        this.s.box(top, side, side, light, Scene3D.NORMAL, -e, y - deep, z - 0.5F, e, y, z + 0.5F, 16);
        this.s.box(top, side, side, light * 0.78F, Scene3D.NORMAL, -13.5F, y - deep, z - 0.5F, -e, y, z + 0.5F, 16);
        this.s.box(top, side, side, light * 0.78F, Scene3D.NORMAL, e, y - deep, z - 0.5F, 13.5F, y, z + 0.5F, 16);
    }

    private void row(CrossGame g, CrossGame.Row r) {
        Scene3D s = this.s;
        int n = r.number;
        Zone z = this.zone(n);
        float light = Math.floorMod(n, 2) == 0 ? 1 : 0.94F;
        switch (r.ground) {
            case GRASS -> {
                this.strip(top(z.top[0]), side(z.side), 0, n, light, 1);
                for (int col = -CrossGame.WIDE; col <= CrossGame.WIDE; col++) this.scenery(z, r, col, n, Math.abs(col) > CrossGame.SIDE ? light * 0.8F : light);
            }
            case ROAD -> {
                Scene3D.Tex road = Mc.block(z.road);
                this.strip(road, road, -0.12F, n, 1, 0.8F);
                CrossGame.Row next = g.row(n + 1);
                if (next != null && next.ground == Ground.ROAD) {
                    Scene3D.Tex line = Mc.block(z.line);
                    for (int i = -6; i <= 6; i++) s.box(line, line, line, Math.abs(i * 2) > 5 ? 0.78F : 1, Scene3D.NORMAL, i * 2 - 0.45F, -0.12F, n + 0.45F, i * 2 + 0.45F, -0.105F, n + 0.55F, 16);
                }
                for (int i = 0; i < r.at.length; i++) {
                    float x = r.where(i, g.time());
                    if (Math.abs(x) < 12) this.car(z, r, i, x, n);
                }
            }
            case RAIL -> this.rail(g, r, z);
            case RIVER, PADS -> this.water(g, r, z);
        }
        if (r.emerald < 99) {
            s.push().move(r.emerald, (r.ground == Ground.PADS ? 0.42F : 0.5F) + 0.06F * (float)Math.sin(this.time * 3 + n), n).turn(1, this.time * 2.4F);
            s.item(Mc.item("emerald"), 1, Scene3D.NORMAL, 0.62F);
            s.pop();
        }
    }

    private void scenery(Zone z, CrossGame.Row r, int col, int n, float lt) {
        Scene3D s = this.s;
        int h = Mc.hash(col, 7, n);
        if (!r.full(col)) {
            if (h % 6 == 0) {
                String p = z.plants[h / 6 % z.plants.length];
                Scene3D.Tex t = p.equals("short_grass") || p.equals("fern") ? Mc.tinted("block/" + p, z == ZONES[3] ? 0xFF80B497 : Mc.GRASS) : Mc.block(p);
                s.cross(t, lt, col - 0.35F, 0, n - 0.35F, 0.7F);
            }
            return;
        }
        s.shadow(col, 0.02F, n, 0.62F);
        if (h % 7 == 0) {
            this.rock(z, col, n, lt, h);
            return;
        }
        int tall = 1 + h / 7 % 3;
        switch (z.name) {
            case "Desert" -> {
                Scene3D.Tex t = Mc.block("cactus_top"), b = Mc.block("cactus_side");
                for (int y = 0; y < Math.min(2, tall); y++) s.box(t, b, t, lt, Scene3D.NORMAL, col - 0.38F, y * 0.85F, n - 0.38F, col + 0.38F, y * 0.85F + 0.85F, n + 0.38F, 16);
            }
            case "Snowy Taiga" -> {
                this.tree(Mc.block("spruce_log"), Mc.tinted("block/spruce_leaves", 0xFF619961), col, n, lt, tall);
                Scene3D.Tex snow = Mc.block("snow");
                s.box(snow, snow, snow, lt, Scene3D.NORMAL, col - 0.43F, 0.75F + tall * 0.42F, n - 0.43F, col + 0.43F, 0.87F + tall * 0.42F, n + 0.43F, 16);
            }
            case "The Nether" -> this.tree(Mc.block(h % 2 == 0 ? "crimson_stem" : "warped_stem"), Mc.block(h % 2 == 0 ? "nether_wart_block" : "warped_wart_block"), col, n, lt, tall);
            case "Cherry Grove" -> this.tree(Mc.block("cherry_log"), Mc.block("cherry_leaves"), col, n, lt, tall);
            default -> this.tree(Mc.block(h % 3 == 0 ? "birch_log" : "oak_log"), Mc.tinted(h % 3 == 0 ? "block/birch_leaves" : "block/oak_leaves", h % 3 == 0 ? 0xFF80A755 : Mc.LEAVES), col, n, lt, tall);
        }
    }

    private void tree(Scene3D.Tex log, Scene3D.Tex leaf, float x, float z, float lt, int tall) {
        Scene3D.Tex leaves = this.solid(leaf);
        this.s.box(log, log, log, lt, Scene3D.NORMAL, x - 0.17F, 0, z - 0.17F, x + 0.17F, 0.36F, z + 0.17F, 16);
        this.s.box(leaves, leaves, leaves, lt, Scene3D.NORMAL, x - 0.43F, 0.33F, z - 0.43F, x + 0.43F, 0.75F + tall * 0.42F, z + 0.43F, 16);
    }

    private void rock(Zone z, float x, float n, float lt, int h) {
        boolean flat = h / 7 % 2 == 0;
        String[] t = switch (z.name) {
            case "Desert" -> flat ? a("sandstone_top", "sandstone") : a("melon_top", "melon_side");
            case "Snowy Taiga" -> flat ? a("packed_ice", "packed_ice") : a("cobblestone", "cobblestone");
            case "The Nether" -> flat ? a("blackstone_top", "blackstone") : a("magma", "magma");
            default -> flat ? a("cobblestone", "mossy_cobblestone") : a("pumpkin_top", "pumpkin_side");
        };
        this.s.box(Mc.block(t[0]), Mc.block(t[1]), Mc.block(t[0]), lt, Scene3D.NORMAL, x - 0.42F, 0, n - 0.42F, x + 0.42F, flat ? 0.6F : 0.84F, n + 0.42F, 16 / 0.84F);
    }

    private void part(Scene3D.Tex t, float lt, float x0, float y0, float z0, float x1, float y1, float z1) {
        this.s.box(t, lt, x0, y0, z0, x1, y1, z1);
    }

    // cars and trucks, built the way people build them out of blocks; in the Nether they are ravagers
    private void car(Zone z, CrossGame.Row r, int i, float x, int n) {
        Scene3D s = this.s;
        int look = r.look[i];
        float half = r.length[i] / 2, y = -0.12F, lt = Math.abs(x) > CrossGame.SIDE + 0.9F ? 0.82F : 1;
        s.push().move(x, y, n);
        if (r.dir < 0) s.turn(1, (float)Math.PI);
        for (int k = 0; k < (half > 1 ? 2 : 1); k++) s.shadow(half > 1 ? k * half - half / 2 : 0, 0.015F, 0, 0.75F);
        if (z == ZONES[4]) {
            Mob.Act act = new Mob.Act();
            act.walk = this.time * r.speed * 7 + look;
            act.speed = 1;
            s.turn(1, (float)-Math.PI / 2).scale(half > 1 ? 0.72F : 0.52F);
            Mob.draw(s, "ravager", Mc.tex("entity/illager/ravager"), act, lt);
            s.pop();
            return;
        }
        Scene3D.Tex paint = Mc.block(PAINT[look % PAINT.length] + "_concrete"), tyre = Mc.block("black_concrete"), hub = Mc.block("light_gray_concrete");
        Scene3D.Tex glass = Mc.block("light_blue_concrete"), lamp = Mc.block("glowstone"), red = Mc.block("redstone_block");
        for (float wx : half > 1 ? new float[]{-half + 0.4F, -half + 1.0F, half - 0.42F} : new float[]{-half + 0.36F, half - 0.36F}) {
            this.part(tyre, lt, wx - 0.17F, 0, -0.41F, wx + 0.17F, 0.32F, 0.41F);
            this.part(hub, lt, wx - 0.07F, 0.09F, -0.42F, wx + 0.07F, 0.23F, 0.42F);
        }
        if (half <= 1) {
            this.part(paint, lt, -half, 0.13F, -0.38F, half, 0.46F, 0.38F);
            this.part(glass, lt, -half + 0.28F, 0.46F, -0.33F, half - 0.5F, 0.72F, 0.33F);
            this.part(paint, lt, -half + 0.24F, 0.72F, -0.35F, half - 0.56F, 0.79F, 0.35F);
            for (float px : new float[]{-half + 0.26F, -0.08F, half - 0.56F}) this.part(paint, lt, px - 0.035F, 0.46F, -0.34F, px + 0.035F, 0.74F, 0.34F);
            if (look / 8 % 5 == 0) this.part(Mc.block("oak_planks"), lt, -half + 0.3F, 0.79F, -0.25F, half - 0.65F, 0.95F, 0.25F);
        } else {
            this.part(paint, lt, half - 0.78F, 0.13F, -0.38F, half, 0.62F, 0.38F);
            this.part(glass, lt, half - 0.66F, 0.62F, -0.35F, half - 0.08F, 0.88F, 0.35F);
            this.part(paint, lt, half - 0.76F, 0.88F, -0.37F, half - 0.12F, 0.97F, 0.37F);
            this.part(Mc.block("stripped_dark_oak_log"), lt, -half, 0.16F, -0.38F, half - 0.78F, 0.32F, 0.38F);
            String[] load = switch (look / 8 % 5) {
                case 0 -> a("hay_block_top", "hay_block_side");
                case 1 -> a("barrel_top", "barrel_side");
                case 2 -> a("tnt_top", "tnt_side");
                case 3 -> a("oak_planks", "oak_planks");
                default -> a("melon_top", "melon_side");
            };
            for (int k = 0; k < 2; k++) {
                float x0 = -half + 0.05F + k * 0.88F;
                s.box(Mc.block(load[0]), Mc.block(load[1]), Mc.block(load[0]), lt, Scene3D.NORMAL, x0, 0.32F, -0.4F, x0 + 0.84F, 1.12F, 0.4F, 16 / 0.82F);
            }
        }
        for (int k = -1; k <= 1; k += 2) {
            this.part(lamp, 1, half - 0.02F, 0.24F, k * 0.25F - 0.08F, half + 0.025F, 0.38F, k * 0.25F + 0.08F);
            this.part(red, lt, -half - 0.025F, 0.24F, k * 0.27F - 0.07F, -half + 0.02F, 0.36F, k * 0.27F + 0.07F);
        }
        s.pop();
    }

    private void rail(CrossGame g, CrossGame.Row r, Zone z) {
        Scene3D s = this.s;
        int n = r.number;
        Scene3D.Tex bed = Mc.block(z.bed), rail = this.across(Mc.block("rail"));
        this.strip(bed, bed, -0.06F, n, 1, 0.8F);
        for (int x = -11; x <= 11; x++) s.flat(rail, Math.abs(x) > CrossGame.SIDE ? 0.78F : 1, Scene3D.NORMAL, x - 0.5F, -0.045F, n - 0.5F, x + 0.5F, n + 0.5F);
        boolean bell = r.bell(g.time());
        for (int k = -1; k <= 1; k += 2) {
            float x = k * 3.5F;
            Props.fence(s, Mc.block("dark_oak_planks"), 1, x, -0.06F, n - 0.46F, false);
            boolean on = bell && (int)(this.time * 6 + (k > 0 ? 1 : 0)) % 2 == 0;
            Scene3D.Tex lamp = Mc.block(on ? "redstone_lamp_on" : "redstone_lamp");
            s.box(lamp, lamp, lamp, 1, Scene3D.NORMAL, x - 0.2F, 0.9F, n - 0.66F, x + 0.2F, 1.3F, n - 0.26F, 40);
        }
        float front = r.train(g.time());
        if (front > 90) return;
        String[][] load = {a("furnace_top", "furnace_side", "furnace_front_on"), a("tnt_top", "tnt_side", "tnt_side"), a("barrel_top", "barrel_side", "barrel_side"), a("hay_block_top", "hay_block_side", "hay_block_side"),
            a("gold_ore", "gold_ore", "gold_ore"), a("diamond_ore", "diamond_ore", "diamond_ore"), a("coal_block", "coal_block", "coal_block")};
        int carts = Math.round(CrossGame.TRAIN / 1.3F);
        for (int i = 0; i < carts; i++) {
            float x = front - r.dir * (0.6F + i * 1.3F);
            if (Math.abs(x) > 12) continue;
            String[] l = load[i == 0 ? 0 : 1 + (i + n) % 6];
            s.push().move(x, -0.02F, n).turn(1, r.dir > 0 ? (float)-Math.PI / 2 : (float)Math.PI / 2);
            Props.cart(s, 1, 0, 0, 0, Mc.block(l[0]), Mc.block(l[1]), Mc.block(l[2]));
            s.pop();
            if (i == 0 && Mc.hash((int)(this.time * 40), 1, n) % 2 == 0) this.sparks.smoke(x, 1.3F, n, 1, 0.1F);
        }
    }

    private void water(CrossGame g, CrossGame.Row r, Zone z) {
        Scene3D s = this.s;
        int n = r.number;
        boolean lava = z == ZONES[4];
        Scene3D.Tex flow = lava ? Mc.moving("block/lava_still", this.time, 8) : Mc.moving("block/water_still", this.time, 10);
        for (int k = 0; k < 3; k++) {
            float x0 = k == 0 ? -4.5F : k == 1 ? -13.5F : 4.5F, x1 = k == 0 ? 4.5F : k == 1 ? -4.5F : 13.5F, lt = k == 0 ? 1 : 0.78F;
            // one block of water is one picture; the blue comes from the game's own tint
            for (float x = x0; x < x1; x++) {
                s.tint = lava ? 0xFFFFFF : 0x6FA3FF;
                s.flat(flow, lt * (lava ? 1 : 1.15F), Scene3D.NORMAL, x, -0.26F, n - 0.5F, x + 1, n + 0.5F);
                s.tint = 0xFFFFFF;
            }
        }
        if (r.ground == Ground.PADS) {
            for (int col = -CrossGame.WIDE; col <= CrossGame.WIDE; col++) {
                if (!r.full(col)) continue;
                int h = Mc.hash(col, 3, n);
                if (z == ZONES[3] || lava) {
                    Scene3D.Tex t = Mc.block(lava ? "blackstone_top" : "packed_ice");
                    s.box(t, 1, col - 0.44F, -0.3F, n - 0.44F, col + 0.44F, -0.08F, n + 0.44F);
                } else {
                    s.push().move(col, -0.16F, n).turn(1, h % 4 * (float)Math.PI / 2);
                    s.flat(Mc.tinted("block/lily_pad", 0xFF3E9A3E), 1.1F, Scene3D.NORMAL, -0.5F, 0, -0.5F, 0.5F, 0.5F);
                    s.pop();
                }
            }
            return;
        }
        Scene3D.Tex bark = this.across(Mc.block(z.log)), rings = Mc.block(z.log + "_top");
        for (int i = 0; i < r.at.length; i++) {
            float x = r.where(i, g.time()), half = r.length[i] / 2 - 0.05F;
            if (Math.abs(x) > 14) continue;
            float bob = 0.025F * (float)Math.sin(this.time * 2.4F + r.look[i]), lt = Math.abs(x) > CrossGame.SIDE + 1 ? 0.85F : 1, y = -0.02F + bob - this.press(g, r, i);
            for (int k = 0; k < Math.round(r.length[i]); k++) {
                float x0 = x - half + k * (half * 2 / Math.round(r.length[i])), x1 = x - half + (k + 1) * (half * 2 / Math.round(r.length[i]));
                s.box(bark, bark, bark, lt, Scene3D.NORMAL, x0, y - 0.5F, n - 0.36F, x1, y, n + 0.36F, 16);
            }
            s.box(rings, rings, rings, lt, Scene3D.NORMAL, x - half - 0.01F, y - 0.5F, n - 0.35F, x - half + 0.02F, y - 0.01F, n + 0.35F, 22);
            s.box(rings, rings, rings, lt, Scene3D.NORMAL, x + half - 0.02F, y - 0.5F, n - 0.35F, x + half + 0.01F, y - 0.01F, n + 0.35F, 22);
        }
    }

    // a log dips a little under whoever stands on it
    private float press(CrossGame g, CrossGame.Row r, int i) {
        return g.row() == r.number && g.hop() >= 1 && Math.abs(g.exactX() - r.where(i, g.time())) < r.length[i] / 2 ? 0.06F : 0;
    }

    private static float floor(CrossGame.Row r) {
        return r == null ? 0 : switch (r.ground) {
            case ROAD -> -0.12F;
            case RAIL -> -0.05F;
            case RIVER -> -0.07F;
            case PADS -> -0.12F;
            default -> 0;
        };
    }

    private void hero(CrossGame g, float px, float dt) {
        float row = g.over() ? this.dieRow : g.exactRow(), hop = g.hop(), y = floor(g.row(Math.round(row)));
        CrossGame.End end = g.end();
        float flat = 1, turn, up = 0;
        if (!g.started()) {
            this.yaw += dt * 1.1F;
            turn = this.yaw;
        } else {
            float want = g.faceX() > 0 ? (float)Math.PI / 2 : g.faceX() < 0 ? (float)-Math.PI / 2 : g.faceRow() < 0 ? (float)Math.PI : 0;
            float off = (float)Math.IEEEremainder(want - this.yaw, Math.PI * 2);
            this.yaw += off * Math.min(1, dt * 22);
            turn = this.yaw;
        }
        if (hop < 1 && !g.over()) {
            up = (float)Math.sin(hop * Math.PI) * 0.55F;
            flat = 1 + 0.12F * (float)Math.sin(hop * Math.PI);
        } else if (!g.over()) {
            flat = 1 + 0.02F * (float)Math.sin(this.time * 5);
        }
        if (g.over()) {
            float t = this.overFor;
            switch (end) {
                case CAR -> flat = Math.max(0.12F, 1 - t * 12);
                case TRAIN -> {
                    px += t * 14 * g.row(Math.round(row)).dir;
                    up = t * 5 - t * t * 6;
                    turn += t * 14;
                }
                case WATER -> up = -t * 1.8F;
                case CARRIED -> px += t * 2 * Math.signum(px);
                default -> {
                    if (t > 0.35F) {
                        up = (t - 0.35F) * 9;
                        row -= (t - 0.35F) * 6;
                    }
                }
            }
        }
        if (Math.abs(px) > 14 || up > 12 || up < -1.6F) return;
        if (up >= 0 && (end == null || end == CrossGame.End.CAR)) this.s.shadow(px, y + 0.03F, row, 0.42F);
        Hero h = HEROES[this.hero];
        boolean locked = !this.open(this.hero);
        this.s.push().move(px, y + up, row).turn(1, turn);
        this.s.scale(1 / (float)Math.sqrt(flat), flat, 1 / (float)Math.sqrt(flat));
        if (locked) this.s.wash = 0xF0000000;
        if (end == CrossGame.End.CAR && this.overFor < 0.4F || end == CrossGame.End.TRAIN) this.s.wash = 0x59FF0000;
        float swing = hop < 1 ? (float)Math.sin(hop * Math.PI) : 0;
        if (h.model == null) {
            Skin.Pose p = !g.started() ? Skin.Pose.idle(this.time, this.time % 4 < 1.6F) : hop < 1 && !g.over() ? Skin.Pose.jump(hop) : Skin.Pose.idle(this.time, false);
            this.pose.blend(p, Math.min(1, dt * 24));
            this.phone.skin().draw(this.s, this.pose, 0, 0, 0, 0, h.size, 1);
        } else {
            Mob.Act a = new Mob.Act();
            a.time = this.time;
            a.walk = 2.4F;
            a.speed = swing * 0.8F;
            this.s.turn(1, (float)Math.PI).scale(h.size);
            Mob.draw(this.s, h.model, Mc.tex(h.tex), a, 1);
        }
        this.s.pop();
        this.s.wash = 0;
    }

    // circles above whoever stands still for too long, then dives
    private void phantom(CrossGame g) {
        float near = g.phantom();
        boolean took = g.end() == CrossGame.End.PHANTOM;
        if (near <= 0 && !took || g.over() && !took) return;
        float t = this.overFor, a = this.time * 1.7F, x, y, z, yaw, dive = 0;
        if (!took) {
            float r = 3.4F - near * 1.6F;
            x = g.exactX() + (float)Math.sin(a) * r;
            z = g.exactRow() + (float)Math.cos(a) * r;
            y = 7 - near * 3.2F;
            yaw = a + (float)Math.PI / 2;
        } else {
            float k = (t - 0.35F) * 2.6F;
            x = this.dieX;
            y = 1.1F + (k < 0 ? -k * 6.5F : k * 3.45F);
            z = this.dieRow - (t - 0.35F) * (k < 0 ? 14 : 6);
            yaw = (float)Math.PI;
            dive = k < 0 ? 0.6F : -0.3F;
        }
        if (y > 16) return;
        Mob.Act act = new Mob.Act();
        act.time = this.time;
        this.s.push().move(x, y, z).turn(1, yaw + (float)Math.PI).turn(0, dive).scale(1.15F);
        Mob.draw(this.s, "phantom", Mc.tex("entity/phantom/phantom|entity/phantom"), act, 1);
        this.s.pop();
        if (!took) this.s.shadow(x, 0.05F, z, 0.8F);
    }

    // ---- words ----

    private void hud(Canvas c, CrossGame g, float dt) {
        float mid = W / 2F;
        int best = Math.max(this.best(), g.score());
        if (!g.started()) {
            Hero h = HEROES[this.hero];
            boolean open = this.open(this.hero);
            c.rect(0, 194, W, 80, 0x70000000);
            c.textMid("Jaywalker", mid, 36, 14, 0xFFFFFFFF);
            c.textMid("Look left, look right", mid, 55, 7, Ui.GOLD);
            for (int k = 0; k < 2; k++) {
                float x = k == 0 ? 4 : W - 30;
                Ui.button(c, x, 196, 26, 26, null, this.hot(x, 196, 26, 26));
                c.pic(Mc.tex(k == 0 ? "gui/sprites/widget/page_backward" : "gui/sprites/widget/page_forward"), x + 2, 202, 23, 13);
            }
            c.textMid(h.name, mid, 200, 7, open ? 0xFFFFFFFF : Ui.GREY);
            c.textMid(open ? this.hero + 1 + " of " + HEROES.length : "Reach " + h.need + " steps", mid, 212, 4.67F, open ? 0xFFFFFFFF : Ui.RED);
            c.textMid("Best: " + String.format("%,d", best), mid, 232, 7, Ui.GOLD);
            if (this.time % 1.2F < 0.8F) c.textMid(open ? "Tap to hop" : "Locked", mid, 250, 7, 0xFFFFFFFF);
            c.textMid("Swipe, WASD or arrow keys", mid, 264, 4.67F, 0xFFFFFFFF);
            this.backButton(c);
            this.musicButton(c);
            return;
        }
        if (g.over()) {
            String why = switch (g.end()) {
                case CAR -> this.zone(Math.round(this.dieRow)) == ZONES[4] ? "Flattened by a ravager" : "Flattened by a car";
                case TRAIN -> "You missed the train. It didn't miss you";
                case WATER -> this.zone(g.row()) == ZONES[4] ? "You tried to swim in lava" : "You can't swim with a phone";
                case CARRIED -> "You floated away";
                case PHANTOM -> "A phantom took you";
            };
            int free = 0;
            for (Hero h : HEROES) if (h.need > this.was && h.need <= best) free++;
            this.results(c, "You died!", false, String.format("%,d", g.score()), g.score() > 0 && g.score() > this.was, "Best: " + String.format("%,d", best), why, this.coins, "Respawn");
            if (free > 0 && this.overFor > 1) c.textMid(free == 1 ? "Someone new to play as!" : free + " new ones to play as!", mid, 230, 7, Ui.GREEN);
            return;
        }
        c.label(String.valueOf(g.score()), mid, 18, 14, Ui.GREEN);
        c.pic(Mc.item("emerald"), 4, 17, 12, 12);
        c.text(String.valueOf(g.emeralds()), 18, 20, 7, 0xFFFFFFFF);
        String b = "Best " + best;
        c.text(b, W - 5 - c.textWidth(b, 4.67F), 21, 4.67F, 0xFFFFFFFF);
        int zone = Math.max(0, g.row()) / ZONE;
        if (zone != this.zoneShown) {
            this.zoneShown = zone;
            this.zoneFor = 2.4F;
        }
        if (this.zoneFor > 0) {
            this.zoneFor -= dt;
            float al = Math.max(0.05F, Math.min(1, Math.min(this.zoneFor * 2, (2.4F - this.zoneFor) * 4)));
            String n = ZONES[zone % ZONES.length].name;
            c.textMid(n, mid, 74, c.textWidth(n, 14) < W - 6 ? 14 : 9.33F, Canvas.alpha(0xFFFFFF, al));
        }
        if (g.phantom() > 0.3F && (int)(this.time * 5) % 2 == 0) c.textMid("Keep moving!", mid, H - 46, 7, Ui.RED);
    }
}
