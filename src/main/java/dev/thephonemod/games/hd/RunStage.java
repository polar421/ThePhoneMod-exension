package dev.thephonemod.games.hd;

import dev.thephonemod.games.Bets;
import dev.thephonemod.games.RunGame;

public final class RunStage extends Stage {
    private record Zone(String name, int fog, String[] floor, String[] wall, String[] ore, String[] roof, String planks, String log, String lamp, String torch, float light) {
    }

    private static final Zone[] ZONES = {
        new Zone("Old Mineshaft", 0xFF0E0C0B, a("stone", "gravel", "cobblestone", "stone"), a("stone", "stone", "andesite", "stone", "cobblestone", "tuff"), a("coal_ore", "iron_ore", "copper_ore", "gold_ore", "coal_ore", "redstone_ore"),
            a("stone", "stone", "andesite"), "oak_planks", "oak_log", "lantern", "torch", 1),
        new Zone("Lush Caves", 0xFF0C140C, a("moss_block", "moss_block", "clay", "moss_block"), a("stone", "moss_block", "mossy_cobblestone", "stone", "moss_block"), a("emerald_ore", "copper_ore", "coal_ore", "shroomlight"),
            a("moss_block", "moss_block", "stone"), "birch_planks", "birch_log", "lantern", "torch", 1),
        new Zone("Deep Dark", 0xFF05090D, a("deepslate_tiles", "sculk", "cobbled_deepslate", "deepslate_bricks"), a("deepslate", "deepslate", "sculk", "cobbled_deepslate", "deepslate_bricks"), a("deepslate_diamond_ore", "deepslate_redstone_ore", "deepslate_lapis_ore", "deepslate_gold_ore"),
            a("deepslate", "sculk", "deepslate"), "dark_oak_planks", "dark_oak_log", "soul_lantern", "soul_torch", 0.95F),
        new Zone("Amethyst Geode", 0xFF140C1E, a("calcite", "smooth_basalt", "calcite", "amethyst_block"), a("amethyst_block", "calcite", "amethyst_block", "budding_amethyst", "smooth_basalt"), a("budding_amethyst", "budding_amethyst"),
            a("amethyst_block", "smooth_basalt", "calcite"), "spruce_planks", "spruce_log", "lantern", "torch", 1),
        new Zone("The Nether", 0xFF330808, a("netherrack", "netherrack", "soul_sand", "blackstone"), a("netherrack", "netherrack", "nether_bricks", "blackstone", "netherrack"), a("nether_quartz_ore", "nether_gold_ore", "glowstone", "magma"),
            a("netherrack", "netherrack", "glowstone", "netherrack"), "crimson_planks", "crimson_stem", "lantern", "torch", 1)
    };

    private static String[] a(String... s) {
        return s;
    }

    private final Scene3D s = new Scene3D();
    private final Sparks sparks = new Sparks();
    private final Skin.Pose pose = new Skin.Pose();
    private RunGame game;
    private float swing, phase, shake, chaser, zoneFor, startX, startY;
    private int zoneShown, coins;
    private boolean paid, used;

    public RunStage(Phone phone) {
        super(phone);
        this.fresh(false);
    }

    private void fresh(boolean go) {
        this.game = new RunGame(System.nanoTime());
        this.overFor = 0;
        this.swing = go ? 1 : 0;
        this.zoneShown = -1;
        this.chaser = -8;
        this.paid = false;
        this.pose.blend(new Skin.Pose(), 1);
        this.sparks.clear();
        if (go) this.game.begin();
    }

    public RunGame game() {
        return this.game;
    }

    @Override
    public String disc() {
        return "lava_chicken|otherside";
    }

    @Override
    public Bets.Round round() {
        Bets.End end = this.game.over() ? Bets.End.LOST : null;
        return Bets.Round.of("Mine Dash", this.game, this.game.started(), end, this.game.score(), Bets.reach("points", this.phone.get("run"), 600, 1500, 3000));
    }

    @Override
    public boolean busy() {
        return !this.game.over();
    }

    @Override
    public void press(float x, float y) {
        this.startX = x;
        this.startY = y;
        this.used = false;
    }

    @Override
    public void drag(float x, float y) {
        float dx = x - this.startX, dy = y - this.startY;
        if (this.used || this.game.over() || !this.game.started() || Math.max(Math.abs(dx), Math.abs(dy)) < 11) return;
        this.used = true;
        if (Math.abs(dx) > Math.abs(dy)) this.game.move(dx > 0 ? 1 : -1);
        else if (dy < 0) this.game.jump();
        else this.game.slide();
    }

    @Override
    public void release(float x, float y) {
        if ((!this.game.started() || this.overFor > 0.7F) && onMusic(x, y)) {
            switchMusic(this.phone, this.disc());
            return;
        }
        if (!this.game.started() && onBack(x, y)) {
            this.phone.back();
        } else if (this.game.over()) {
            int b = this.resultsTap(x, y);
            if (b > 0) this.phone.sound("tap");
            if (b == 1) this.fresh(true);
            if (b == 2) this.phone.back();
        } else if (!this.game.started()) {
            if (in(x, y, 20, 206, 100, 24)) {
                this.phone.sound("tap");
                this.game.begin();
            }
        } else if (!this.used) {
            if (x < 46) this.game.move(-1);
            else if (x > 94) this.game.move(1);
            else this.game.jump();
        }
    }

    @Override
    public boolean key(int code) {
        RunGame g = this.game;
        if (g.over()) {
            if (code != SPACE && code != R || this.overFor < 1) return false;
            this.fresh(true);
            return true;
        }
        switch (code) {
            case A, LEFT -> g.move(-1);
            case D, RIGHT -> g.move(1);
            case W_KEY, UP -> g.jump();
            case S, DOWN -> g.slide();
            case SPACE -> {
                if (g.started()) g.jump();
                else g.begin();
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    public void draw(Canvas c, float dt, boolean running) {
        if (!running) dt = 0;
        RunGame g = this.game;
        this.time += dt;
        if (dt > 0) g.update(Math.round(dt * 1000));
        this.events(g);
        this.shake = Math.max(0, this.shake - dt * 2.6F);
        if (g.over()) this.overFor += dt;
        if (g.over() && !this.paid) {
            this.paid = true;
            this.coins = this.phone.finished(g);
        }
        this.swing += ((g.started() ? 1 : 0) - this.swing) * Math.min(1, dt * 3.4F);
        this.world(c, g, dt);
        this.hud(c, g, dt);
        if (!running && !g.over()) paused(c);
    }

    private void events(RunGame g) {
        for (RunGame.Event e : g.takeEvents()) {
            float x = e.x(), y = e.y();
            switch (e.type()) {
                case TAKE -> {
                    if (e.kind() == RunGame.Kind.EMERALD) {
                        this.phone.sound("coin");
                    } else {
                        this.sparks.happy(x, y, 0.3F, 12, 0.6F);
                        this.phone.sound("great");
                    }
                }
                case BREAK -> {
                    for (int i = 0; i < 2; i++) this.sparks.puff("glitter_*8", x, 1.2F, 0.4F, 26, 0.4F, 3.4F, 1.6F, 1.1F, 0.22F, i == 0 ? 0xD9E04A : 0x5BD13A, true);
                    this.sparks.crumbs(Mc.block("oak_planks"), x, 0.6F, 0.5F, 24, 0.4F, 4);
                    this.shake = 0.6F;
                    this.phone.sound("boom");
                }
                case STUMBLE -> {
                    this.sparks.crit(x, 1, 0.3F, 10);
                    this.shake = 0.6F;
                    this.phone.sound("bad");
                }
                case CRASH -> {
                    this.sparks.crit(x, 1, 0.4F, 14);
                    this.shake = 1;
                    this.phone.sound("bad");
                }
                case LAND -> this.sparks.crumbs(this.under(g), g.laneX(), 0.1F, 0, 7, 0.2F, 1.6F);
                case JUMP -> this.phone.sound("flap");
                case SLIDE -> this.phone.sound("turn");
                default -> {
                }
            }
        }
    }

    private Scene3D.Tex under(RunGame g) {
        return Mc.block(ZONES[zoneAt(g.exactDistance())].floor[0]);
    }

    private static int zoneAt(float d) {
        return (int)(Math.max(0, d) / RunGame.ZONE) % ZONES.length;
    }

    private void world(Canvas c, RunGame g, float dt) {
        float dist = g.exactDistance(), part = Math.max(0, dist) % RunGame.ZONE / RunGame.ZONE;
        Zone here = ZONES[zoneAt(dist)], next = ZONES[zoneAt(dist + RunGame.ZONE)];
        int fog = Canvas.mix(here.fog, next.fog, Math.max(0, part * 8 - 7));
        c.clear(fog);
        Scene3D s = this.s;
        s.begin(c, 58, 0.5F, fog, 16, 58);
        float px = g.laneX(), h = g.height();
        float e = this.swing * this.swing * (3 - 2 * this.swing);
        float wob = this.shake * this.shake * 0.14F;
        float sx = (float)Math.sin(this.time * 61) * wob, sy = (float)Math.cos(this.time * 53) * wob;
        double ang = Math.PI * (1 - e) + (1 - e) * 0.3 * Math.sin(this.time * 0.6);
        float back = 2.9F + 1.0F * e + 1.3F * Math.min(1, this.overFor);
        float focus = px * (0.7F * e + 1 - e);
        s.camera(focus - (float)Math.sin(ang) * back + sx, 1.45F + 1.55F * e + h * 0.4F + sy, -(float)Math.cos(ang) * back, (float)ang, 0.03F + 0.21F * e, 0);
        int first = (int)Math.floor(dist - 5);
        if (this.swing < 0.97F) for (int i = first; i > first - 44; i--) this.slice(g, dist, i);
        for (int i = first; i < first + 64; i++) this.slice(g, dist, i);
        for (RunGame.Thing t : g.things()) if (!t.gone && t.z < 60) this.thing(g, t);
        this.chaser(g, dt);
        this.runner(g, px, h, dt);
        this.sparks.drift = g.over() || !g.started() ? 0 : g.speed();
        this.sparks.draw(s, dt);
        s.end();
    }

    private static float light(int i, Zone z) {
        int far = Math.abs(Math.floorMod(i, 6) - 3);
        return z.light * (1 - 0.06F * (3 - far));
    }

    private void slice(RunGame g, float dist, int i) {
        Scene3D s = this.s;
        float z0 = i - dist;
        Zone z = ZONES[zoneAt(i)];
        float lt = light(i, z);
        for (int x = -2; x <= 2; x++) {
            int h = Mc.hash(x, 0, i);
            boolean lane = x > -2 && x < 2;
            if (lane && this.pit(g, x, z0)) {
                this.hole(z, x, i, z0, lt, h);
                continue;
            }
            s.side(this.pick(z.floor, h), lt, Scene3D.TOP, x - 0.5F, -1, z0);
            if (lane) s.flat(Mc.block(h % 23 == 0 ? "powered_rail_on" : "rail"), lt, Scene3D.NORMAL, x - 0.5F, 0.05F, z0, x + 0.5F, z0 + 1);
        }
        for (int side = -1; side <= 1; side += 2) {
            for (int y = 0; y < 5; y++) s.side(this.wall(z, side, y, i), lt * (y == 4 ? 0.9F : 1), side < 0 ? Scene3D.EAST : Scene3D.WEST, side * 3 - 0.5F, y, z0);
            this.side(z, side, i, z0, lt);
        }
        for (int x = -2; x <= 2; x++) s.side(this.pick(z.roof, Mc.hash(x, 5, i)), lt, Scene3D.BOTTOM, x - 0.5F, 5, z0);
        if (Math.floorMod(i, 12) == 6) this.support(z, z0, lt);
    }

    private Scene3D.Tex pick(String[] from, int h) {
        String n = from[h / 7 % from.length];
        if (n.equals("sculk") || n.equals("magma")) return Mc.moving("block/" + n, this.time, 6);
        return Mc.block(n);
    }

    private Scene3D.Tex wall(Zone z, int side, int y, int i) {
        int vein = Mc.hash(side, y / 2, Math.floorDiv(i, 3)), h = Mc.hash(side * 7, y, i);
        return vein % 9 == 0 && h % 3 > 0 ? this.pick(z.ore, vein) : this.pick(z.wall, h);
    }

    private boolean pit(RunGame g, int lane, float z0) {
        for (RunGame.Thing t : g.things()) {
            if (t.kind == RunGame.Kind.PIT && t.lane == lane && z0 + 0.5F > t.z - 1.6F && z0 + 0.5F < t.z + 1.6F) return true;
        }
        return false;
    }

    private void hole(Zone z, int x, int i, float z0, float lt, int h) {
        Scene3D s = this.s;
        boolean lava = z == ZONES[4] || z == ZONES[0];
        int deep = lava ? 2 : 4;
        for (int y = 1; y <= deep; y++) {
            float l = lava ? lt * 0.95F : lt * (1 - y * 0.22F);
            Scene3D.Tex t = this.pick(z.wall, h + y * 13);
            s.side(t, l, Scene3D.EAST, x - 1.5F, -y, z0);
            s.side(t, l, Scene3D.WEST, x + 0.5F, -y, z0);
            s.side(t, l, Scene3D.FRONT, x - 0.5F, -y, z0 + 1);
        }
        if (lava) s.flat(Mc.moving("block/lava_still", this.time, 10), 1, Scene3D.BRIGHT, x - 0.5F, -1.12F, z0, x + 0.5F, z0 + 1);
    }

    private void side(Zone z, int side, int i, float z0, float lt) {
        Scene3D s = this.s;
        float x = side * 2, mid = z0 + 0.5F;
        int h = Mc.hash(side * 3, 9, i);
        if (Math.floorMod(i, 6) == 3 && Math.floorMod(i / 6, 2) == (side < 0 ? 0 : 1)) {
            Props.torch(s, z.torch, 1, side * 2.42F, 1.75F, mid, -side * 0.39F);
            return;
        }
        if (Math.floorMod(i, 12) == 6) return;
        int zone = java.util.Arrays.asList(ZONES).indexOf(z);
        switch (h % 26) {
            case 0 -> s.cross(Mc.block("cobweb"), lt, x - 0.5F, zone == 0 ? 4 : 0, z0, 1);
            case 1 -> {
                Scene3D.Tex t = Mc.block("barrel_top"), b = Mc.block("barrel_side");
                s.cube(t, b, b, lt, x - 0.5F, 0, z0);
            }
            case 2 -> Props.chest(s, lt, x, 0, mid, -side * (float)Math.PI / 2, 0);
            case 3, 4 -> {
                switch (zone) {
                    case 0 -> s.cross(Mc.block(h % 2 == 0 ? "red_mushroom" : "brown_mushroom"), lt, x - 0.5F, 0, z0, 1);
                    case 1 -> {
                        s.cross(Mc.block("azalea_plant"), lt, x - 0.5F, 0, z0, 1);
                        s.box(Mc.block("azalea_top"), Mc.block("azalea_side"), Mc.block("azalea_top"), lt, Scene3D.NORMAL, x - 0.5F, 0.32F, z0, x + 0.5F, 1, z0 + 1, 16);
                    }
                    case 2 -> s.box(Mc.block("sculk_sensor_top"), Mc.block("sculk_sensor_side"), Mc.block("sculk_sensor_bottom"), lt, Scene3D.NORMAL, x - 0.5F, 0, z0, x + 0.5F, 0.5F, z0 + 1, 16);
                    case 3 -> s.cross(Mc.block("amethyst_cluster"), 1, x - 0.5F, 0, z0, 1);
                    default -> s.cross(Mc.block("crimson_fungus"), lt, x - 0.5F, 0, z0, 1);
                }
            }
            case 5, 6, 7 -> {
                if (zone == 1) {
                    for (int y = 4; y > 4 - h / 26 % 3; y--) s.cross(Mc.block(y == 4 - h / 26 % 3 + 1 ? "cave_vines_lit" : "cave_vines_plant_lit"), 1, x - 0.5F, y, z0, 1);
                } else if (zone == 3) {
                    s.cross(Mc.block(h % 2 == 0 ? "large_amethyst_bud" : "amethyst_cluster"), 1, x - 0.5F, 0, z0, 1);
                } else if (zone == 4) {
                    s.cross(Mc.moving("block/fire_0", this.time, 20), 1, x - 0.5F, 0, z0, 1);
                }
            }
            case 8 -> {
                Scene3D.Tex t = this.pick(z.wall, h);
                s.cube(t, lt, x - 0.5F, 0, z0);
            }
            default -> {
            }
        }
    }

    private void support(Zone z, float z0, float lt) {
        Scene3D s = this.s;
        Scene3D.Tex planks = Mc.block(z.planks);
        for (int side = -1; side <= 1; side += 2) {
            for (int y = 0; y < 4; y++) Props.fence(s, planks, lt, side * 2, y, z0 + 0.5F, false);
        }
        for (int x = -2; x <= 2; x++) s.cube(planks, lt, x - 0.5F, 4, z0);
        for (int side = -1; side <= 1; side += 2) Props.lantern(s, z.lamp, side * 1.0F, 4, z0 + 0.5F);
    }

    private void thing(RunGame g, RunGame.Thing t) {
        Scene3D s = this.s;
        int world = Math.round(g.exactDistance() + t.z - 0.5F);
        Zone z = ZONES[zoneAt(world)];
        float x = t.lane, at = t.z, lt = light(world, z), z0 = at - 0.5F;
        Scene3D.Tex planks = Mc.block(z.planks);
        switch (t.kind) {
            case FENCE -> Props.fence(s, planks, lt, x, 0, at, true);
            case BEAM -> {
                Scene3D.Tex bark = Mc.block(z.log), rings = Mc.block(z.log + "_top");
                for (int f = 0; f < 6; f++) s.side(f < 2 ? rings : f == Scene3D.TOP || f == Scene3D.BOTTOM ? bark : this.turned(bark), lt, f, x - 0.5F, 1, z0);
                s.cube(planks, lt, x - 0.5F, 2, z0);
                Props.chain(s, lt, x - 0.3F, 3, 5, at);
                Props.chain(s, lt, x + 0.3F, 3, 5, at);
            }
            case CRATES -> this.stack(Mc.hash(t.lane, 3, world), x, z0, lt);
            case CART -> {
                Props.cart(s, lt, x, 0.06F, at, Mc.block("furnace_top"), Mc.block("furnace_side"), Mc.block("furnace_front_on"));
                if (at < 24 && at > 0 && Mc.hash((int)(this.time * 30), t.lane, 2) % 3 == 0) this.sparks.smoke(x, 1.25F, at, 1, 0.1F);
            }
            case EMERALD -> {
                float y = t.y + 0.05F * (float)Math.sin(this.time * 3 + world);
                if (at > 26) s.card(Mc.item("emerald"), 1, Scene3D.NORMAL, t.x, y, at, 0.5F, 0.5F);
                else this.lying(Mc.item("emerald"), t.x, y, at, 0.5F, world);
            }
            case PIT -> {
            }
            default -> {
                float y = t.y + 0.1F * (float)Math.sin(this.time * 3);
                if (t.kind == RunGame.Kind.MAGNET) {
                    s.push().move(x, y, at).turn(1, this.time * 1.6F).scale(0.6F).move(-0.5F, -0.5F, -0.5F);
                    s.cube(Mc.block("lodestone_top"), Mc.block("lodestone_side"), Mc.block("lodestone_top"), 1, 0, 0, 0);
                    s.pop();
                } else {
                    this.lying(gift(t.kind), x, y, at, 0.85F, 0);
                }
            }
        }
    }

    private static Scene3D.Tex gift(RunGame.Kind k) {
        return Mc.item(k == RunGame.Kind.SHIELD ? "totem_of_undying" : k == RunGame.Kind.GLIDE ? "elytra" : "experience_bottle");
    }

    private void lying(Scene3D.Tex t, float x, float y, float z, float size, int off) {
        this.s.push().move(x, y, z).turn(1, this.time * 2.4F + off * 0.35F);
        this.s.item(t, 1, Scene3D.NORMAL, size);
        this.s.pop();
    }

    private final java.util.Map<Scene3D.Tex, Scene3D.Tex> laid = new java.util.IdentityHashMap<>();

    private Scene3D.Tex turned(Scene3D.Tex t) {
        return this.laid.computeIfAbsent(t, k -> {
            int[] p = new int[t.w() * t.h()];
            for (int y = 0; y < t.w(); y++) for (int x = 0; x < t.h(); x++) p[y * t.h() + x] = t.px()[x * t.w() + y];
            return new Scene3D.Tex(p, t.h(), t.w());
        });
    }

    private void stack(int h, float x, float z0, float lt) {
        for (int y = 0; y < 2; y++) {
            String[] b = switch ((h / 3 + y * (h % 2)) % 6) {
                case 0 -> a("barrel_top", "barrel_side");
                case 1 -> a("tnt_top", "tnt_side");
                case 2 -> a("crafting_table_top", "crafting_table_front");
                case 3 -> a("hay_block_top", "hay_block_side");
                case 4 -> a("bookshelf", "bookshelf");
                default -> a("melon_top", "melon_side");
            };
            this.s.cube(Mc.block(b[0]), Mc.block(b[1]), Mc.block(b[0]), lt, x - 0.5F, y, z0);
        }
    }

    private void chaser(RunGame g, float dt) {
        float want = !g.started() ? -9 : g.over() ? -2.4F : -8 + 5.2F * g.danger();
        this.chaser += (want - this.chaser) * Math.min(1, dt * 2.6F);
        if (this.chaser < -6.6F) return;
        Mob.Act a = new Mob.Act();
        a.walk = this.time * 22;
        a.speed = g.over() ? Math.max(0, 1 - this.overFor) : 1;
        a.swing = g.over() && this.overFor > 0.5F ? (this.overFor * 1.1F) % 1 : 0;
        this.s.push().move(g.laneX() * 0.6F, 0, this.chaser).turn(1, (float)Math.PI);
        Mob.draw(this.s, "ravager", Mc.tex("entity/illager/ravager"), a, 1);
        this.s.pop();
        this.s.shadow(g.laneX() * 0.6F, 0.06F, this.chaser, 1.1F);
    }

    private void runner(RunGame g, float px, float h, float dt) {
        Skin.Pose want;
        float quick = 16;
        if (!g.started()) {
            want = Skin.Pose.idle(this.time, this.time % 5 < 1.8F);
        } else if (g.over()) {
            want = Skin.Pose.fall(this.overFor);
            quick = 60;
        } else if (g.gliding()) {
            want = Skin.Pose.glide(this.time);
            quick = 9;
        } else if (g.sliding()) {
            want = Skin.Pose.slide(g.slidePart());
            quick = 24;
        } else if (g.jumpPart() >= 0) {
            want = g.flips() ? Skin.Pose.flip(g.jumpPart()) : Skin.Pose.jump(g.jumpPart());
            quick = 20;
        } else {
            this.phase += dt * (8.5F + g.speed() * 0.36F);
            want = Skin.Pose.run(this.phase, 1);
            quick = 26;
        }
        this.pose.blend(want, Math.min(1, dt * quick));
        float turn = g.over() ? 0 : (g.lane() - g.laneX()) * 0.7F;
        if (!this.overPit(g, px)) this.s.shadow(px, 0.07F, 0, 0.42F * Math.max(0.3F, 1 - h * 0.25F));
        boolean hurt = g.over() && this.overFor < 0.5F;
        if (g.flashing() && (int)(this.time * 14) % 2 == 0) return;
        if (hurt) this.s.wash = 0x59FF0000;
        float sink = g.over() && g.hitBy() == RunGame.Kind.PIT ? Math.min(6, this.overFor * this.overFor * 14) : 0;
        this.phone.skin().draw(this.s, this.pose, px, h + 0.06F - sink, 0, turn, 1.8F, 1);
        this.s.wash = 0;
        if (g.started() && !g.over() && g.height() == 0 && !g.gliding() && (int)(this.time * 24) % 2 == 0) {
            this.sparks.crumbs(this.under(g), px, 0.1F, -0.1F, 1, 0.15F, g.sliding() ? 2.4F : 1.1F);
        }
        if (g.left(RunGame.Power.MAGNET) > 0 && !g.over() && (int)(this.time * 20) % 2 == 0) this.sparks.puff("enchanted_hit", px, h + 1, 0.3F, 1, 0.6F, 0.4F, 0.2F, 0.3F, 0.14F, 0xFFFFFF, true);
    }

    private boolean overPit(RunGame g, float px) {
        return this.pit(g, Math.round(px), -0.5F);
    }

    private void hud(Canvas c, RunGame g, float dt) {
        float mid = W / 2F;
        int best = Math.max(this.phone.get("run"), g.score());
        if (!g.started()) {
            c.textMid("Mine Dash", mid, 34, 14, 0xFFFFFFFF);
            float p = 1 - Math.abs((float)Math.sin(this.time * Math.PI)) * 0.08F;
            c.textMid("Mind the ravager!", mid, 53, 7 * p, Ui.GOLD);
            Ui.button(c, 20, 208, 100, 20, "Play", this.hot(20, 208, 100, 20));
            c.textMid("Best: " + String.format("%,d", best), mid, 234, 7, Ui.GOLD);
            c.textMid("Swipe, WASD or arrow keys", mid, 248, 4.67F, 0xFFFFFFFF);
            this.backButton(c);
            this.musicButton(c);
            return;
        }
        if (g.over()) {
            String why = switch (g.hitBy()) {
                case FENCE -> "You tripped over a fence";
                case BEAM -> "You hit your head on a log";
                case CART -> "You met a minecart";
                case PIT -> "You fell out of the world";
                default -> "You ran into a wall of blocks";
            };
            this.results(c, "You died!", false, String.format("%,d", g.score()), g.score() > 0 && g.score() >= best, "Best: " + String.format("%,d", best), why, this.coins, "Respawn");
            return;
        }
        String score = String.format("%,d", g.score());
        c.label(score, mid, score.length() > 5 ? 20 : 18, score.length() > 5 ? 9.33F : 14, Ui.GREEN);
        Ui.xpBar(c, mid - 30, 35, 60, g.chainPart());
        c.textMid(g.distance() + "m", mid, 43, 4.67F, 0xFFFFFFFF);
        c.pic(Mc.item("emerald"), 4, 17, 12, 12);
        c.text(String.valueOf(g.emeralds()), 18, 20, 7, 0xFFFFFFFF);
        int m = g.multiplier();
        if (m > 1) c.text("x" + m, W - 6 - c.textWidth("x" + m, 7), 20, 7, m >= 5 ? 0xFFFF55FF : m >= 3 ? 0xFFFFAA00 : Ui.AQUA);
        float y = 33;
        for (RunGame.Power p : RunGame.Power.values()) {
            float left = g.left(p);
            if (left > 0) {
                c.pic(Mc.tex("gui/sprites/hud/effect_background"), W - 22, y, 20, 20);
                if (p == RunGame.Power.MAGNET) Ui.blockItem(c, Mc.block("lodestone_top"), Mc.block("lodestone_side"), W - 18, y + 4, 12);
                else c.pic(gift(p == RunGame.Power.GLIDE ? RunGame.Kind.GLIDE : RunGame.Kind.DOUBLE), W - 18, y + 4, 12, 12);
                String s = String.valueOf((int)Math.ceil(left));
                c.text(s, W - 24 - c.textWidth(s, 7), y + 7, 7, 0xFFFFFFFF);
                y += 22;
            }
        }
        if (g.shielded()) {
            c.pic(Mc.tex("gui/sprites/hud/effect_background"), W - 22, y, 20, 20);
            c.pic(gift(RunGame.Kind.SHIELD), W - 18, y + 4, 12, 12);
        }
        int zone = zoneAt(g.exactDistance());
        if (zone != this.zoneShown) {
            this.zoneShown = zone;
            this.zoneFor = 2.4F;
        }
        if (this.zoneFor > 0) {
            this.zoneFor -= dt;
            float al = Math.max(0.05F, Math.min(1, Math.min(this.zoneFor * 2, (2.4F - this.zoneFor) * 4)));
            String n = ZONES[zone].name;
            c.textMid(n, mid, 74, c.textWidth(n, 14) < W - 6 ? 14 : 9.33F, Canvas.alpha(0xFFFFFF, al));
        }
        if (g.danger() > 0.05F && (int)(this.time * 5) % 2 == 0) c.textMid("Behind you!", mid, H - 46, 7, Ui.RED);
    }
}
