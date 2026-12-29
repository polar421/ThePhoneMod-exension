package dev.thephonemod.games.hd;

import dev.thephonemod.games.BeatHop;
import dev.thephonemod.games.Bets;

public final class HopStage extends Stage {
    private static final float VIEW = 12.6F, LEAD = 3.2F, FAR = VIEW / 2 / (float)Math.tan(Math.toRadians(17));
    private static final int OPEN = 0, CAVE = 1, CITY = 2, END = 3;

    private record Land(int kind, float night, float light, int fog, String top, String side, String under, String deep, String hop, String wall, String log, String leaves, String... plants) {
    }

    private static final Land[] LANDS = {
        new Land(OPEN, 0, 1, 0, "grass", "grass", "dirt", "stone", "oak_planks", "stone", "oak_log", "oak_leaves", "short_grass", "dandelion", "short_grass", "poppy"),
        new Land(OPEN, 0, 1, 0, "grass", "grass", "dirt", "stone", "cherry_planks", "stone", "cherry_log", "cherry_leaves", "pink_tulip", "short_grass", "allium", "azure_bluet"),
        new Land(CAVE, 0, 0.62F, 0xFF0B0B10, "moss_block", "moss_block", "deepslate", "deepslate", "amethyst_block", "deepslate", null, null, "amethyst_cluster", "brown_mushroom", "short_grass"),
        new Land(CAVE, 0, 0.7F, 0xFF140A08, "stone_bricks", "stone_bricks", "stone", "stone", "redstone_lamp", "stone_bricks", null, null, "red_mushroom", "redstone_torch"),
        new Land(CITY, 1, 0.72F, 0, "smooth_stone", "smooth_stone_slab_side", "polished_andesite", "stone", "quartz_bricks", "gray_concrete", null, null, "lantern"),
        new Land(CAVE, 0, 0.8F, 0xFF330808, "netherrack", "netherrack", "netherrack", "netherrack", "polished_blackstone_bricks", "netherrack", null, null, "crimson_fungus", "crimson_roots", "warped_fungus"),
        new Land(END, 1, 0.85F, 0xFF0B0812, "end_stone", "end_stone", "end_stone", "end_stone", "purpur_block", "end_stone", null, null, "chorus"),
        new Land(CAVE, 0, 0.5F, 0xFF040608, "sculk", "sculk", "deepslate", "deepslate", "crying_obsidian", "deepslate_bricks", null, null, "soul_lantern", "sculk_sensor"),
    };
    private static final int[] HARD = {0xFF55FFFF, 0xFF55FF55, 0xFFFFFF55, 0xFFFFAA00, 0xFFFF5555, 0xFFFF55FF, 0xFFAA55FF, 0xFFFF3060};

    private BeatHop game;
    private int level, attempt, beat = -1, coins;
    private boolean practice, paid;
    private float acc, beats, rot, dead, record, step;
    private int lastSpin;
    private boolean lastGround;
    private final Scene3D s = new Scene3D();
    private final Sparks sparks = new Sparks();

    public HopStage(Phone phone) {
        super(phone);
    }

    public BeatHop game() {
        return this.game;
    }

    public void start(int level, boolean practice) {
        this.level = level;
        this.practice = practice;
        this.attempt = 0;
        this.again();
    }

    private void again() {
        this.attempt++;
        this.dead = 0;
        this.acc = 0;
        this.sparks.clear();
        if (this.practice && this.game != null && this.game.dead && this.game.hasCheckpoint()) {
            this.game.respawn();
        } else {
            this.game = new BeatHop(BeatHop.LEVELS.get(this.level), this.practice);
            this.beats = 0;
            this.beat = -1;
        }
        this.lastSpin = (int)this.game.spin;
        this.rot = this.goal();
        this.paid = false;
        this.overFor = 0;
        this.record = 0;
    }

    private float goal() {
        return this.game.spin * 360 + (this.game.gravity < 0 ? 180 : 0);
    }

    @Override
    public Bets.Round round() {
        BeatHop g = this.game;
        if (g == null) {
            return Bets.Round.menu("Beat Hop", new Bets.Offer("Beat the next level on your first try. x1.5 for the first level up to x5 for the last", 0));
        }
        if (g.practice) return Bets.Round.of("Beat Hop", g, false, null, 0);
        Bets.End end = g.won ? Bets.End.WON : g.dead ? Bets.End.LOST : null;
        return Bets.Round.of("Beat Hop", g, true, end, 0, new Bets.Offer("Beat " + g.level.name() + " in one go", 1.5 + this.level * 0.5));
    }

    @Override
    public boolean busy() {
        return this.game != null && !this.game.won;
    }

    private static final float ROW0 = 50, ROW = 25, LOW = 255;

    @Override
    public void release(float x, float y) {
        if (this.game == null) {
            if (onBack(x, y)) this.phone.back();
            for (int i = 0; i < 8; i++) {
                if (in(x, y, 4, ROW0 + i * ROW, W - 8, ROW - 1)) {
                    this.phone.sound("tap");
                    this.start(i, this.practice);
                    return;
                }
            }
            if (in(x, y, 10, LOW, 120, 20)) {
                this.practice = !this.practice;
                this.phone.sound("tap");
            }
            return;
        }
        if (this.game.won) {
            int b = this.resultsTap(x, y);
            if (b > 0) this.phone.sound("tap");
            if (b == 1) this.start(Math.min(7, this.level + 1), this.practice);
            if (b == 2) this.game = null;
        } else if (onBack(x, y)) {
            this.game = null;
        }
    }

    @Override
    public boolean key(int code) {
        if (this.game == null) return false;
        if (code != SPACE && code != UP && code != W_KEY) return false;
        if (this.game.won && this.overFor > 1.5F) this.start(Math.min(7, this.level + 1), this.practice);
        return true;
    }

    private void run(float dt) {
        BeatHop g = this.game;
        if (g.won) {
            this.overFor += dt;
            return;
        }
        if (g.dead) {
            this.dead += dt;
            if (this.dead > 0.75F) this.again();
            return;
        }
        this.acc += Math.min(0.1F, dt);
        boolean held = this.phone.held();
        while (this.acc >= BeatHop.DT && !g.dead && !g.won) {
            g.step(held);
            this.acc -= BeatHop.DT;
        }
        this.beats += dt * g.level.bpm() / 60F;
        this.music();
        Land l = LANDS[this.level];
        if ((int)g.spin != this.lastSpin) {
            this.lastSpin = (int)g.spin;
            if (!this.lastGround) this.sparks.puff("glint", g.x + 0.5F, g.y + 0.5F, 0.4F, 5, 0.4F, 1.2F, 0, 0.35F, 0.3F, 0xFFFFFF, true);
        }
        this.lastGround = g.onGround;
        this.step += dt;
        if (g.onGround && this.step > 0.05F) {
            this.step = 0;
            float y = g.gravity > 0 ? g.y : g.y + 1;
            this.sparks.crumbs(y > 0.5F ? Mc.block(l.hop) : tex(l.top, true), g.x + 0.1F, y, 0.5F, 1, 0.2F, 0.6F);
        }
        int part = Math.round(g.progress() * 100);
        String key = "hop." + this.level;
        if (g.dead) {
            this.phone.sound("bad");
            this.sparks.crumbs(this.phone.skin().tex, g.x + 0.5F, g.y + 0.5F, 0.4F, 14, 0.5F, 2.2F);
            this.sparks.poof(g.x + 0.5F, g.y + 0.5F, 0.4F, 12, 0.4F);
            if (!g.practice && part > this.phone.get(key)) {
                this.phone.set(key, Math.min(99, part));
                this.record = 1;
            }
        }
        if (g.won && !this.paid) {
            this.paid = true;
            this.coins = 0;
            if (!g.practice && this.phone.get(key) < 100) {
                this.coins = this.phone.finished(g);
                this.phone.set(key, 100);
            }
            this.phone.sound("win");
        }
    }

    private void music() {
        int eighth = (int)Math.floor(this.beats * 2);
        if (eighth == this.beat) return;
        this.beat = eighth;
        int at = eighth % 16;
        if (at % 2 == 0) this.phone.note("basedrum", 1, 0.6F);
        else this.phone.note("hat", 1.4F, 0.25F);
        int seed = this.game.level.name().hashCode() ^ eighth / 16 % 4 * 7919;
        int[] scale = {0, 2, 4, 7, 9, 12, 14};
        if ((seed >> at & 1) == 0 && at % 4 != 0) return;
        int note = scale[Math.floorMod(seed * 31 + at * 17, scale.length)];
        this.phone.note("pling", (float)Math.pow(2, (note - 6) / 12.0), 0.35F);
        float hue = note / 24F;
        int col = channel(hue) << 16 | channel(hue + 1 / 3F) << 8 | channel(hue + 2 / 3F);
        int first = (int)Math.floor(this.game.x - LEAD) - 1;
        for (int c = first; c < first + 18; c++) if (Math.floorMod(c, 7) == 3) this.sparks.puff("note", c + 0.5F, 1.35F, 3.5F, 1, 0.1F, 0, 0.8F, 0.6F, 0.55F, col, true);
    }

    private static int channel(float hue) {
        return (int)(Math.max(0, Math.sin(hue * Math.PI * 2) * 0.65 + 0.35) * 255);
    }

    @Override
    public void draw(Canvas c, float dt, boolean running) {
        this.time += dt;
        if (this.game == null) {
            this.levels(c);
            return;
        }
        if (!running) dt = 0;
        else this.run(dt);
        BeatHop g = this.game;
        Land l = LANDS[this.level];
        this.back(c, l, g.x);
        this.s.begin(c, 34, 0.5F, l.fog == 0 ? sky(0, l.night) : l.fog, 24, l.kind == CAVE ? 38 : 60);
        this.s.camera(g.x - LEAD + VIEW / 2, 4.6F, -FAR, 0, 0, 0);
        this.land(l, g);
        this.track(l, g);
        this.head(g, dt);
        this.sparks.draw(this.s, dt);
        this.s.end();
        if (g.dead) c.rect(0, 0, W, H, Canvas.alpha(0xFF0000, 0.25F * Math.max(0, 1 - this.dead * 2)));
        this.hud(c, g);
        if (!running && !g.won) paused(c);
    }

    private void back(Canvas c, Land l, float x) {
        if (l.kind == END) {
            c.tile(Mc.tex("environment/end_sky"), 0, 0, W, H, 42, x * 0.6F, 0);
            c.rect(0, 0, W, H, 0xC4000000);
            c.tint(0xFFFFFFFF);
        } else if (l.kind == CAVE) {
            c.clear(l.fog);
        } else {
            skyFill(c, 190, l.night);
            if (l.night > 0) for (int i = 0; i < 70; i++) c.rect(Mc.hash(i, 1, 41) % 420 / 3F, Mc.hash(i, 2, 41) % 480 / 3F, 0.67F, 0.67F, Canvas.alpha(0xFFFFFF, 0.4F + i % 5 * 0.12F));
            sun(c, 108, 62, 40, l.night > 0);
        }
    }

    private static Scene3D.Tex tex(String n, boolean top) {
        return n.equals("grass") ? top ? Mc.grassTop() : Mc.grassSide() : Mc.block(n);
    }

    private static int height(Land l, int col, int z) {
        if (z < 4) return 0;
        return switch (l.kind) {
            case OPEN -> Math.max(0, (int)((z - 3) * 0.3 + Math.sin(col * 0.31 + z * 0.2) * 1.1 + Math.sin(col * 0.13 - z * 0.37) * 1.3));
            case CITY -> z < 7 || Math.floorMod(col, 8) > 5 ? 0 : 5 + Mc.hash(Math.floorDiv(col, 8), 3, z / 4) % 11;
            case END -> z < 6 ? 0 : Math.max(0, (int)(Math.sin(col * 0.4) * 2 + Math.sin(col * 0.17 + z) * 1.5));
            default -> z < 7 ? (z > 4 ? Mc.hash(col / 2, 5, z) % 2 : 0) : 20;
        };
    }

    private void land(Land l, BeatHop g) {
        Scene3D s = this.s;
        int base = (int)Math.floor(g.x - LEAD + VIEW / 2);
        boolean lit = this.beats % 1 < 0.4F;
        int deepest = l.kind == CAVE ? 8 : l.kind == CITY ? 10 : 15;
        Scene3D.Tex top = tex(l.top, true), side = tex(l.side, false), under = Mc.block(l.under), deep = Mc.block(l.deep);
        for (int z = 0; z < deepest; z++) {
            int half = 7 + z / 3;
            for (int x = base - half; x <= base + half; x++) {
                int h = height(l, x, z), front = z == 0 ? -10 : height(l, x, z - 1);
                float light = z == 0 ? 1 : l.light;
                if (h < 19) s.side(l.kind == CITY && h > 0 ? Mc.block(l.wall) : top, light, Scene3D.TOP, x, h - 1, z);
                for (int y = h - 1; y >= front; y--) {
                    int at = Mc.hash(x, y, z);
                    Scene3D.Tex t = z >= 7 && l.kind == CAVE || l.kind == CITY && y >= 0 ? this.wall(l, x, y, z, at, lit) : y == h - 1 ? side : y >= h - 3 ? under : z == 0 && at % 9 == 0 ? this.ore(l, at / 9) : deep;
                    boolean glow = t == Mc.block("redstone_lamp_on") || t == Mc.block("glowstone") || t == Mc.block("sea_lantern") || t == Mc.block("shroomlight");
                    s.side(t, glow ? 1.2F : light, Scene3D.FRONT, x, y, z);
                }
                if (z > 0 && h < 19) {
                    for (int y = height(l, x + 1, z); y < h && x < base; y++) s.side(l.kind == CITY ? Mc.block(l.wall) : y == h - 1 ? side : under, light, Scene3D.EAST, x, y, z);
                    for (int y = height(l, x - 1, z); y < h && x > base; y++) s.side(l.kind == CITY ? Mc.block(l.wall) : y == h - 1 ? side : under, light, Scene3D.WEST, x, y, z);
                }
                int k = Mc.hash(x, 77, z);
                if (z == 3 && Math.floorMod(x, 7) == 3) {
                    s.cube(Mc.block("note_block"), l.light, x, 0, z);
                } else if (z == 3 && Math.floorMod(x, 7) == 6) {
                    s.cube(Mc.block(lit ? "redstone_lamp_on" : "redstone_lamp"), lit ? 1.25F : l.light, x, 0, z);
                } else if (z > 0 && h < 12 && (l.kind != CITY || h == 0) && k % 7 == 0) {
                    this.plant(l, l.plants[k / 7 % l.plants.length], x, h, z, k / 7);
                } else if (l.leaves != null && z > 4 && z % 3 == 1 && k % 6 == 1) {
                    this.tree(l, x, h, z, k / 6);
                }
            }
        }
        if (l.kind != CAVE) return;
        for (int x = base - 9; x <= base + 9; x++) {
            int low = 13 - Mc.hash(x, 9, 1) % 3;
            for (int y = low; y < 19; y++) s.side(this.wall(l, x, y, 2, Mc.hash(x, y, 2), lit), l.light * 0.8F, Scene3D.FRONT, x, y, 2);
            for (int z = 2; z < 8; z++) s.side(Mc.block(l.wall), l.light, Scene3D.BOTTOM, x, low, z);
            int k = Mc.hash(x, 31, 2);
            if (this.level == 2 && k % 3 == 0) for (int y = 1; y < 2 + k / 3 % 4; y++) s.cross(Mc.block(k / 3 % 4 + 1 == y ? "cave_vines_lit" : "cave_vines_plant" + (y % 2 == 0 ? "_lit" : "")), 0.9F, x, low - y, 3, 1);
            if (this.level == 7 && k % 5 == 0) Props.lantern(s, "soul_lantern", x + 0.5F, low, 3.5F);
            if (this.level == 5 && k % 4 == 0) s.cube(Mc.block("glowstone"), 1.1F, x, low - 1, 3);
        }
    }

    private Scene3D.Tex ore(Land l, int k) {
        return switch (this.level) {
            case 5 -> Mc.pick(k, "block/nether_gold_ore", "block/nether_quartz_ore", "block/magma");
            case 6 -> Mc.block("end_stone");
            case 2, 7 -> Mc.pick(k, "block/deepslate_diamond_ore", "block/deepslate_gold_ore", "block/deepslate_redstone_ore");
            default -> Mc.pick(k, "block/coal_ore", "block/iron_ore", "block/gold_ore", "block/diamond_ore");
        };
    }

    private Scene3D.Tex wall(Land l, int x, int y, int z, int k, boolean lit) {
        switch (this.level) {
            case 2:
                return Mc.block(k % 13 == 0 ? "amethyst_block" : k % 13 < 3 ? "tuff" : k % 31 == 5 ? "deepslate_diamond_ore" : "deepslate");
            case 3:
                return Mc.block(x % 6 == 0 && y % 4 == 2 && z > 5 ? lit ? "redstone_lamp_on" : "redstone_lamp" : k % 6 == 0 ? "cracked_stone_bricks" : k % 23 == 1 ? "redstone_ore" : "stone_bricks");
            case 4: {
                int col = Math.floorMod(x, 8);
                boolean pane = col % 2 == 0 && col < 6 && y % 2 == 1;
                return Mc.block(pane ? k % 3 == 0 ? "sea_lantern" : "cyan_terracotta" : Mc.hash(Math.floorDiv(x, 8), 3, z / 4) % 2 == 0 ? "gray_concrete" : "polished_andesite");
            }
            case 5:
                return Mc.block(k % 19 == 0 ? "glowstone" : k % 19 < 4 ? "blackstone" : k % 29 == 7 ? "nether_gold_ore" : "netherrack");
            default:
                return Mc.block(k % 5 == 0 ? "sculk" : k % 11 == 0 ? "cracked_deepslate_bricks" : l.wall);
        }
    }

    private void plant(Land l, String n, float x, float y, float z, int k) {
        Scene3D s = this.s;
        switch (n) {
            case "lantern", "soul_lantern" -> Props.lantern(s, n, x + 0.5F, y + 0.625F, z + 0.5F);
            case "redstone_torch" -> Props.torch(s, n, 1, x + 0.5F, y, z + 0.5F, 0);
            case "chorus" -> {
                int tall = 1 + k % 4;
                for (int i = 0; i < tall; i++) s.box(Mc.block("chorus_plant"), l.light, x + 0.25F, y + i, z + 0.25F, x + 0.75F, y + i + 1, z + 0.75F);
                s.box(Mc.block("chorus_flower"), l.light, x + 0.1F, y + tall, z + 0.1F, x + 0.9F, y + tall + 0.8F, z + 0.9F);
            }
            case "sculk_sensor" -> {
                Scene3D.Tex t = Mc.block("sculk_sensor_side");
                Props.box(s, t, l.light, Scene3D.NORMAL, x, y, z, x + 1, y + 0.5F, z + 1, 0, 8, 16, 8, 0, 8, 16, 8);
                s.flat(Mc.block("sculk_sensor_top"), l.light, Scene3D.NORMAL, x, y + 0.505F, z, x + 1, z + 1);
                s.cross(Mc.block(this.beats % 1 < 0.4F ? "sculk_sensor_tendril_active" : "sculk_sensor_tendril_inactive"), 1, x, y + 0.5F, z, 1);
            }
            case "fire_0" -> s.cross(Mc.moving("block/fire_0", this.time, 16), 1, x, y, z, 1);
            case "short_grass" -> s.cross(Mc.tinted("block/short_grass", Mc.GRASS), l.light, x, y, z, 1);
            default -> s.cross(Mc.block(n), n.equals("amethyst_cluster") ? 1 : l.light, x, y, z, 1);
        }
    }

    private void tree(Land l, float x, float y, float z, int k) {
        Scene3D s = this.s;
        int tall = 3 + k % 3;
        Scene3D.Tex t = l.leaves.startsWith("oak") ? Mc.tinted("block/" + l.leaves, Mc.LEAVES) : Mc.block(l.leaves);
        s.box(Mc.block(l.log), 1, x, y, z, x + 1, y + tall, z + 1);
        s.box(t, 1, x - 2, y + tall - 1, z - 2, x + 3, y + tall + 1, z + 3);
        s.box(t, 1, x - 1, y + tall + 1, z - 1, x + 2, y + tall + 2.99F, z + 2);
    }

    private void track(Land l, BeatHop g) {
        Scene3D s = this.s;
        boolean lit = this.beats % 1 < 0.4F;
        String name = l.hop.equals("redstone_lamp") && lit ? "redstone_lamp_on" : l.hop;
        Scene3D.Tex block = Mc.block(name);
        int first = Math.max(0, (int)Math.floor(g.x - LEAD) - 1);
        for (int x = first; x < Math.min(g.length, first + 16); x++) {
            for (int y = 0; y < BeatHop.HEIGHT; y++) {
                switch (g.cells[x][y]) {
                    case BeatHop.BLOCK -> s.cube(block, name.endsWith("_on") ? 1.15F : 1, x, y, 0);
                    case BeatHop.SPIKE -> this.spike(x, y, false);
                    case BeatHop.SPIKE_DOWN -> this.spike(x, y, true);
                    case BeatHop.PAD -> {
                        boolean fresh = g.fresh(x, y);
                        float h = fresh ? 0.35F : 0.15F;
                        Props.cut(s.push().move(x + 0.5F, y, 0.5F), Mc.block("slime_block"), 1.1F, -0.5F, 0, -0.5F, 0.5F, h, 0.5F);
                        s.pop();
                    }
                    case BeatHop.ORB -> {
                        float f = this.time * 10;
                        int red = (int)((Math.sin(f) + 1) * 127), blue = (int)((Math.sin(f + 4.19) + 1) * 25);
                        s.tint = red << 16 | 0xFF00 | blue;
                        s.fade = g.fresh(x, y) ? 1 : 0.25F;
                        float size = 1.15F + 0.12F * (float)Math.sin(this.time * 6);
                        s.card(Mc.part("entity/experience/experience_orb|entity/experience_orb", 64, 0, 32, 16, 16), 1, g.fresh(x, y) ? Scene3D.BRIGHT : Scene3D.BLEND, x + 0.5F, y + 0.5F, 0.3F, size, size);
                        s.tint = 0xFFFFFF;
                        s.fade = 1;
                    }
                    case BeatHop.FLIP -> this.gate(x, 0x55C8FF, Mc.item("feather"), true);
                    case BeatHop.NORMAL -> this.gate(x, 0xFFE040, Mc.item("iron_ingot"), false);
                    case BeatHop.FASTER -> this.gate(x, 0xFF8020, Mc.item("sugar"), true);
                    case BeatHop.SLOWER -> this.gate(x, 0x60FF60, Mc.item("honey_bottle"), true);
                    default -> {
                    }
                }
            }
        }
        float at = g.checkpointX();
        if (at >= 0) Props.torch(s, "soul_torch", 1, at + 0.5F, 0, 1.3F, 0);
        if (g.x > g.length - 16) {
            for (int i = 0; i < 3; i++) {
                s.box(Mc.block("black_concrete"), 1, g.length + i, 0, 1, g.length + i + 0.5F, 9, 1.5F);
                s.box(Mc.block("white_concrete"), 1, g.length + i + 0.5F, 0, 1, g.length + i + 1, 9, 1.5F);
            }
        }
    }

    private void spike(int x, int y, boolean down) {
        this.s.cross(Mc.block(down ? "pointed_dripstone_down_tip" : "pointed_dripstone_up_tip"), 1.1F, x, y, 0, 1);
    }

    private void gate(int x, int col, Scene3D.Tex sign, boolean up) {
        Scene3D s = this.s;
        s.push().move(x + 0.5F, 0, 0.9F).turn(1, this.time);
        Scene3D.Tex beam = Mc.tex("entity/beacon/beacon_beam|entity/beacon_beam");
        s.tint = col;
        float v = -this.time * 0.8F % 1;
        for (int i = 0; i < 2; i++) {
            float r = i == 0 ? 0.2F : 0.42F;
            s.fade = i == 0 ? 1 : 0.35F;
            for (int f = 0; f < 4; f++) {
                s.push().turn(1, f * (float)Math.PI / 2);
                for (int y = 0; y < 20; y += 2) s.quad(beam, 1, i == 0 ? Scene3D.BRIGHT : Scene3D.BLEND, new float[]{-r, y + 2, -r, r, y + 2, -r, r, y, -r, -r, y, -r}, 0, 0, 1, 1);
                s.pop();
            }
        }
        s.pop();
        s.tint = 0xFFFFFF;
        s.fade = 1;
        s.card(sign, 1, Scene3D.BRIGHT, x + 0.5F, 4.6F + 0.15F * (float)Math.sin(this.time * 4), -0.3F, 1.5F, 1.5F);
    }

    private void head(BeatHop g, float dt) {
        if (g.dead) return;
        float goal = this.goal(), left = goal - this.rot;
        this.rot = left < 0 ? goal : this.rot + Math.min(left, Math.max(860 * dt, g.onGround ? left * Math.min(1, dt * 20) : 0));
        float floor = 0;
        for (int y = Math.min(BeatHop.HEIGHT - 1, (int)Math.floor(g.y + 0.1F) - 1); y >= 0; y--) {
            int x = Math.min(g.length - 1, (int)(g.x + 0.5F));
            if (g.cells[x][y] == BeatHop.BLOCK) {
                floor = y + 1;
                break;
            }
        }
        if (g.gravity > 0) this.s.shadow(g.x + 0.5F, floor + 0.02F, 0.5F, 0.5F * Math.max(0.3F, 1 - (g.y - floor) * 0.15F));
        this.s.push().move(g.x + 0.5F, g.y + 0.5F, 0.5F).turn(2, -this.rot * (float)Math.PI / 180).turn(1, -0.2F).scale(0.94F);
        this.phone.skin().head(this.s, 1);
        this.s.pop();
    }

    private void hud(Canvas c, BeatHop g) {
        int best = this.phone.get("hop." + this.level), part = Math.round(g.progress() * 100);
        if (g.won) {
            this.results(c, "Level complete!", true, null, false, g.level.name(), this.attempt == 1 ? "On the first attempt" : this.attempt + " attempts", this.coins, this.level < 7 ? "Next level" : "Play again");
            return;
        }
        this.backButton(c);
        Ui.xpBar(c, 26, 27, 106, g.progress());
        c.label(part + "%", 79, 17, 7, Ui.GREEN);
        if (g.x < 9 || g.practice && g.x - g.checkpointX() < 5 && this.dead == 0) {
            float al = Math.min(1, (9 - (g.x < 9 ? g.x : 5)) / 3);
            if (al > 0.05F && g.x < 9) c.textMid("Attempt " + this.attempt, W / 2F, 56, 14, Canvas.alpha(0xFFFFFF, al));
        }
        if (g.x < 9 && this.attempt == 1) {
            Ui.shade(c, 8, 232, 124, 27);
            c.textMid("Tap or press Space to hop", W / 2F, 236, 7, 0xFFFFFFFF);
            c.textMid("Hold to keep hopping", W / 2F, 247, 7, Ui.GREY);
        } else if (g.practice) {
            c.textMid("Practice", W / 2F, 258, 7, Ui.GREY);
        } else if (best > 0) {
            c.textMid("Best: " + best + "%", W / 2F, 258, 7, Ui.GREY);
        }
        if (g.dead) {
            c.textMid(part + "%", W / 2F, 72, 21, 0xFFFFFFFF);
            if (this.record > 0) c.textMid("New best!", W / 2F, 96, 7, Ui.GREEN);
        }
    }

    private void levels(Canvas c) {
        c.tile(Mc.block("dirt"), 0, 0, W, H, 16);
        c.rect(0, 0, W, H, 0xA0000000);
        c.rect(0, ROW0 - 4, W, ROW * 8 + 6, 0x80000000);
        this.backButton(c);
        c.textMid("Beat Hop", W / 2F + 6, 17, 14, 0xFFFFFFFF);
        for (int i = 0; i < 8; i++) {
            BeatHop.Level l = BeatHop.LEVELS.get(i);
            float y = ROW0 + i * ROW;
            int best = this.phone.get("hop." + i);
            if (this.hot(4, y, W - 8, ROW - 1)) {
                c.rect(4, y, W - 8, ROW - 1, 0xFF808080);
                c.rect(5, y + 1, W - 10, ROW - 3, 0xFF000000);
            }
            Scene3D.Tex t = Mc.block(LANDS[i].hop);
            Ui.blockItem(c, t, t, 8, y + 3, 18);
            c.text(l.name(), 31, y + 4, 7, 0xFFFFFFFF);
            c.text(l.difficulty(), 31, y + 15, 4.67F, HARD[i]);
            if (best >= 100) {
                c.pic(Mc.tex("gui/sprites/icon/checkmark"), W - 18, y + 8, 9, 8);
            } else {
                String s = best + "%";
                c.text(s, W - 9 - c.textWidth(s, 7), y + 9, 7, best > 0 ? Ui.GREEN : 0xFF707070);
            }
        }
        Ui.button(c, 10, LOW, 120, 20, "Practice: " + (this.practice ? "ON" : "OFF"), this.hot(10, LOW, 120, 20));
    }
}
