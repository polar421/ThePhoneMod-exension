package dev.thephonemod.games.hd;

import dev.thephonemod.games.Bets;
import dev.thephonemod.games.SiegeGame;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class SiegeStage extends Stage {
    private static final float PI = (float)Math.PI, FIELD_LOW = 222;
    private static final int C = SiegeGame.COLS, R = SiegeGame.ROWS;

    private record Land(String top, String side, String under, String path, String log, String leaves, int leafTint, String... plants) {
    }

    private static Land land(SiegeGame.Deco d) {
        return switch (d) {
            case OAK -> new Land("grass", "grass", "dirt", "dirt_path_top", "oak_log", "oak_leaves", Mc.LEAVES, "short_grass", "poppy", "dandelion", "short_grass");
            case BIRCH -> new Land("grass", "grass", "dirt", "dirt_path_top", "birch_log", "birch_leaves", 0xFF80A755, "short_grass", "lily_of_the_valley", "short_grass", "oxeye_daisy");
            case CACTUS -> new Land("sand", "sand", "sandstone", "cut_sandstone", "cactus", null, 0, "dead_bush");
            case LILY -> new Land("swamp", "swamp", "mud", "packed_mud", "oak_log", "oak_leaves", 0xFF6A7039, "short_grass", "blue_orchid", "brown_mushroom");
            case SPRUCE -> new Land("snow", "grass_block_snow", "dirt", "gravel", "spruce_log", "spruce_leaves", 0xFF619961, "spruce_sapling");
            case NETHERRACK -> new Land("netherrack", "netherrack", "netherrack", "soul_sand", "crimson_stem", "nether_wart_block", 0, "crimson_fungus", "crimson_roots", "fire_0");
        };
    }

    private static final class Walker {
        float walk, yaw, x, z;
        boolean known;
        SiegeGame.MobType type;
    }

    private static final class Fallen {
        SiegeGame.MobType type;
        float x, z, yaw, t;
    }

    private SiegeGame game;
    private Land land;
    private final Scene3D s = new Scene3D();
    private final Sparks sparks = new Sparks();
    private final Map<SiegeGame.Mob, Walker> walkers = new IdentityHashMap<>();
    private final List<Fallen> fallen = new ArrayList<>();
    private final Set<Object> seen = new HashSet<>();
    private SiegeGame.TowerType pick = SiegeGame.TowerType.ARCHER;
    private SiegeGame.Tower chosen;
    private float shake, hurt, sayFor;
    private String say = "";
    private int coins, lastLives, lastKills, lastWave, waveSize = 1;
    private boolean paid, ready;

    public SiegeStage(Phone phone) {
        super(phone);
    }

    public SiegeGame game() {
        return this.game;
    }

    public void start(int level) {
        this.game = new SiegeGame(level);
        this.land = land(this.game.level().deco());
        this.walkers.clear();
        this.fallen.clear();
        this.seen.clear();
        this.sparks.clear();
        this.chosen = null;
        this.pick = SiegeGame.TowerType.ARCHER;
        this.paid = false;
        this.overFor = 0;
        this.lastLives = this.game.lives();
        this.lastKills = this.lastWave = 0;
        this.sayFor = 0;
    }

    @Override
    public String disc() {
        return "pigstep";
    }

    @Override
    public Bets.Round round() {
        SiegeGame g = this.game;
        if (g == null) {
            return Bets.Round.menu("Mob Siege", new Bets.Offer("Beat the next raid. Easy x1.3, Normal x2, Hard x3, Expert x4", 0));
        }
        Bets.End end = !g.over() ? null : g.won() ? Bets.End.WON : Bets.End.LOST;
        double times = switch (g.level().difficulty()) {
            case EASY -> 1.3;
            case NORMAL -> 2;
            case HARD -> 3;
            case EXPERT -> 4;
        };
        return Bets.Round.of("Mob Siege", g, g.wave() > 0, end, 0, new Bets.Offer("Beat the raid on " + g.level().name(), times));
    }

    @Override
    public boolean busy() {
        return this.game != null && !this.game.over();
    }

    private int open() {
        return Math.max(1, Math.min(SiegeGame.LEVELS.size(), this.phone.get("siege.open")));
    }

    private static final float ROW0 = 62, ROW = 34, SLOT_Y = 229, SLOT = 25, ACT_Y = 260;

    private int[] cell(float x, float y) {
        if (!this.ready || y < 36 || y > FIELD_LOW) return null;
        this.camera(null, 0, 0);
        float[] g = this.s.ground(x, y);
        if (g == null) return null;
        int c = (int)Math.floor(g[0] + C / 2F), r = (int)Math.floor(R - g[1]);
        return c < 0 || r < 0 || c >= C || r >= R ? null : new int[]{c, r};
    }

    @Override
    public void release(float x, float y) {
        if (onMusic(x, y)) {
            switchMusic(this.phone, this.disc());
            return;
        }
        SiegeGame g = this.game;
        if (g == null) {
            if (onBack(x, y)) this.phone.back();
            for (int i = 0; i < SiegeGame.LEVELS.size(); i++) {
                if (in(x, y, 4, ROW0 + i * ROW, W - 8, ROW - 2) && i < this.open()) {
                    this.start(i);
                    this.phone.sound("tap");
                    return;
                }
            }
            return;
        }
        if (g.over()) {
            int b = this.resultsTap(x, y);
            if (b == 1) this.start(g.won() ? Math.min(SiegeGame.LEVELS.size() - 1, g.levelIndex() + 1) : g.levelIndex());
            if (b == 2) this.game = null;
            if (b > 0) this.phone.sound("tap");
            return;
        }
        if (onBack(x, y)) {
            this.game = null;
            return;
        }
        if (this.chosen == null) {
            for (int i = 0; i < 4; i++) {
                if (in(x, y, this.slotX(i), SLOT_Y, SLOT, SLOT)) {
                    this.pick = SiegeGame.TowerType.values()[i];
                    this.phone.sound("tap");
                    return;
                }
            }
            if (in(x, y, 5, ACT_Y, 98, 18)) this.wave();
        } else {
            if (in(x, y, 5, ACT_Y, 64, 18)) {
                if (g.upgrade(this.chosen)) {
                    this.sparks.happy(this.tx(this.chosen), 1, this.tz(this.chosen), 14, 0.5F);
                    this.phone.sound("good");
                } else if (this.chosen.upgradeCost() > 0) {
                    this.phone.toast("Not enough emeralds");
                }
                return;
            }
            if (in(x, y, 71, ACT_Y, 32, 18)) {
                this.sparks.poof(this.tx(this.chosen), 0.4F, this.tz(this.chosen), 8, 0.3F);
                g.sell(this.chosen);
                this.chosen = null;
                this.phone.sound("coin");
                return;
            }
        }
        if (in(x, y, 105, ACT_Y, 30, 18)) {
            g.toggleFast();
            this.phone.sound("tap");
            return;
        }
        int[] at = this.cell(x, y);
        if (at == null) return;
        SiegeGame.Tower t = g.towerAt(at[0], at[1]);
        if (t != null) {
            this.chosen = this.chosen == t ? null : t;
            this.phone.sound("tap");
        } else if (this.chosen != null) {
            this.chosen = null;
        } else if (g.canBuild(at[0], at[1])) {
            if (g.build(this.pick, at[0], at[1])) {
                this.sparks.poof(at[0] + 0.5F - C / 2F, 0.2F, R - at[1] - 0.5F, 7, 0.4F);
                this.phone.sound("place");
            } else {
                this.phone.toast("Not enough emeralds");
            }
        }
    }

    private void wave() {
        if (this.game.startWave()) {
            this.waveSize = Math.max(1, this.game.queued());
            this.tell(this.game.wave() == this.game.waves() ? "Final wave!" : "Wave " + this.game.wave());
            this.phone.sound("turn");
        }
    }

    private void tell(String s) {
        this.say = s;
        this.sayFor = 1.8F;
    }

    @Override
    public boolean key(int code) {
        SiegeGame g = this.game;
        if (g == null) return false;
        if (code >= 30 && code <= 33) {
            this.pick = SiegeGame.TowerType.values()[code - 30];
            this.chosen = null;
            return true;
        }
        if (code == F) {
            g.toggleFast();
            return true;
        }
        if (code != SPACE) return false;
        if (!g.over()) this.wave();
        else if (this.overFor > 1.5F) this.start(g.won() ? Math.min(SiegeGame.LEVELS.size() - 1, g.levelIndex() + 1) : g.levelIndex());
        return true;
    }

    @Override
    public void draw(Canvas c, float dt, boolean running) {
        this.time += dt;
        if (this.game == null) {
            this.levels(c);
            return;
        }
        SiegeGame g = this.game;
        if (!running) dt = 0;
        else g.update(Math.round(dt * 1000));
        this.shake = Math.max(0, this.shake - dt * 3);
        this.hurt = Math.max(0, this.hurt - dt * 2);
        this.events(g, dt);
        c.rect(0, 0, W, H, 0xFF000000);
        float q = this.shake * this.shake * 0.14F;
        this.camera(c, (float)Math.sin(this.time * 71) * q, (float)Math.cos(this.time * 63) * q);
        this.field(g);
        this.gate(g);
        this.village(g, dt);
        for (SiegeGame.Tower t : g.towers()) this.tower(g, t);
        this.hint(g);
        for (SiegeGame.Mob m : g.mobs()) this.mob(g, m, dt);
        this.dying(dt);
        for (SiegeGame.Shot f : g.shots()) this.shot(g, f);
        this.sparks.draw(this.s, dt);
        this.s.end();
        this.bars(c, g);
        this.top(c, g);
        this.tools(c, g);
        if (this.sayFor > 0) {
            this.sayFor -= dt;
            float al = Math.min(1, Math.min((1.8F - this.sayFor) * 6, this.sayFor * 2.5F));
            if (al > 0.03F) c.textMid(this.say, W / 2F, 82, 14, Canvas.alpha(0xFFFFFF, al));
        }
        if (g.over()) this.end(c, g, dt);
        else if (!running) paused(c);
    }

    private void camera(Canvas c, float dx, float dy) {
        if (c != null) this.s.begin(c, 22, 0.447F, 0xFF000000, 900, 1000);
        this.ready |= c != null;
        this.s.camera(dx, 27.2F + dy, -4.3F, 0, 1.2F, 0);
    }

    private float tx(SiegeGame.Tower t) {
        return t.col + 0.5F - C / 2F;
    }

    private float tz(SiegeGame.Tower t) {
        return R - t.row - 0.5F;
    }

    private void events(SiegeGame g, float dt) {
        if (g.lives() < this.lastLives) {
            this.lastLives = g.lives();
            this.hurt = 1;
            this.shake = Math.max(this.shake, 0.6F);
            int[] v = g.village();
            this.sparks.puff("angry", v[0] + 0.5F - C / 2F, 1.2F, R - v[1] - 0.5F, 5, 0.4F, 0.2F, 0.5F, 0.9F, 0.35F, 0xFFFFFF, true);
            this.phone.sound("bad");
        }
        for (Object o : new ArrayList<Object>(g.blasts())) {
            if (!this.seen.add(o)) continue;
            SiegeGame.Blast b = (SiegeGame.Blast)o;
            this.sparks.explosion(b.x() - C / 2F, 0.6F, R - b.y(), 6, b.radius() * 0.5F, 1.5F);
            this.shake = Math.max(this.shake, 0.4F);
            this.phone.sound("boom");
        }
        this.seen.removeIf(o -> !g.blasts().contains(o));
        boolean killed = g.kills() > this.lastKills;
        this.lastKills = g.kills();
        for (Iterator<Map.Entry<SiegeGame.Mob, Walker>> it = this.walkers.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<SiegeGame.Mob, Walker> e = it.next();
            if (g.mobs().contains(e.getKey())) continue;
            Walker w = e.getValue();
            boolean fell = killed && e.getKey().hp <= 0;
            it.remove();
            if (!fell) continue;
            Fallen f = new Fallen();
            f.type = w.type; f.x = w.x; f.z = w.z; f.yaw = w.yaw;
            this.fallen.add(f);
        }
        if (this.chosen != null && !g.towers().contains(this.chosen)) this.chosen = null;
        if (!g.waveRunning() && g.wave() != this.lastWave) {
            this.lastWave = g.wave();
            if (!g.over()) this.phone.sound("good");
        }
        if (!g.over()) return;
        this.overFor += dt;
        if (this.paid) return;
        this.paid = true;
        this.coins = this.phone.finished(g);
        this.phone.sound(g.won() ? "win" : "bad");
    }

    private static Scene3D.Tex top(String n) {
        return n.equals("grass") ? Mc.grassTop() : n.equals("swamp") ? Mc.tinted("block/grass_block_top", 0xFF6A7039) : Mc.block(n);
    }

    private static Scene3D.Tex side(String n) {
        return n.equals("grass") || n.equals("swamp") ? Mc.grassSide() : Mc.block(n);
    }

    private static int rise(int c, int r) {
        int out = Math.max(Math.max(-c, c - C + 1), Math.max(-r, r - R + 1));
        return out <= 0 ? 0 : out == 1 ? 1 : Math.min(3, 1 + (out + Mc.hash(c / 2, r / 2, 71) % 3) / 3);
    }

    private void field(SiegeGame g) {
        Scene3D s = this.s;
        Land l = this.land;
        Scene3D.Tex top = top(l.top), side = side(l.side), under = Mc.block(l.under), path = Mc.block(l.path);
        int seed = g.levelIndex() * 13 + 5;
        for (int r = -5; r < R + 2; r++) {
            for (int c = -3; c < C + 3; c++) {
                float x = c - C / 2F, z = R - r - 1;
                boolean inside = c >= 0 && r >= 0 && c < C && r < R, way = inside && g.isPath(c, r);
                int h = this.gap(g, c, r) ? 0 : rise(c, r), k = Mc.hash(c, r, seed);
                boolean pond = inside && g.isDeco(c, r) && g.level().deco() == SiegeGame.Deco.LILY;
                if (pond) {
                    s.tint = 0x617B64;
                    s.flat(Mc.moving("block/water_still", this.time, 9), 1, Scene3D.NORMAL, x, -0.12F, z, x + 1, z + 1);
                    s.tint = 0x208030;
                    s.flat(Mc.block("lily_pad"), 1, Scene3D.NORMAL, x, -0.08F, z, x + 1, z + 1);
                    s.tint = 0xFFFFFF;
                    s.side(under, 1, Scene3D.FRONT, x, -1, z + 1);
                    s.side(under, 1, Scene3D.EAST, x - 1, -1, z);
                    s.side(under, 1, Scene3D.WEST, x + 1, -1, z);
                    continue;
                }
                s.side(way ? path : top, inside && !way && (c + r & 1) == 0 ? 0.93F : 1, Scene3D.TOP, x, h - 1, z);
                if (h > 0) {
                    int front = this.gap(g, c, r + 1) ? 0 : rise(c, r + 1), left = this.gap(g, c - 1, r) ? 0 : rise(c - 1, r), right = this.gap(g, c + 1, r) ? 0 : rise(c + 1, r);
                    for (int y = front; y < h; y++) s.side(y == h - 1 ? side : under, 1, Scene3D.FRONT, x, y, z);
                    for (int y = left; y < h; y++) s.side(y == h - 1 ? side : under, 1, Scene3D.WEST, x, y, z);
                    for (int y = right; y < h; y++) s.side(y == h - 1 ? side : under, 1, Scene3D.EAST, x, y, z);
                }
                if (inside && g.isDeco(c, r)) this.deco(g, l, x, 0, z, k, 0.8F);
                else if (!inside && h > 0 && k % 5 == 0) this.deco(g, l, x, h, z, k / 5, 1);
                else if (!way && k % (inside ? 8 : 4) == 0 && (!inside || g.towerAt(c, r) == null)) {
                    String n = l.plants[k / 8 % l.plants.length];
                    Scene3D.Tex t = n.equals("short_grass") ? Mc.tinted("block/" + n, l.top.equals("swamp") ? 0xFF6A7039 : Mc.GRASS) : n.equals("fire_0") ? Mc.moving("block/fire_0", this.time, 16) : Mc.block(n);
                    s.cross(t, 1, x + 0.15F, h, z + 0.15F, 0.7F);
                }
            }
        }
    }

    private boolean gap(SiegeGame g, int c, int r) {
        int[] a = g.start(), b = g.level().path()[1];
        int dc = Integer.signum(a[0] - b[0]), dr = Integer.signum(a[1] - b[1]);
        return (c == a[0] + dc && r == a[1] + dr || c == a[0] + 2 * dc && r == a[1] + 2 * dr) && rise(c, r) > 0;
    }

    private void deco(SiegeGame g, Land l, float x, float y, float z, int k, float size) {
        Scene3D s = this.s;
        s.push().move(x + 0.5F, y, z + 0.5F).scale(size);
        if (l.leaves == null) {
            Scene3D.Tex side = Mc.block("cactus_side");
            int tall = 1 + k % 2;
            for (int j = 0; j < tall; j++) s.box(side, 1, -0.4375F, j, -0.4375F, 0.4375F, j + 1, 0.4375F);
            s.flat(Mc.block("cactus_top"), 1, Scene3D.NORMAL, -0.5F, tall + 0.003F, -0.5F, 0.5F, 0.5F);
        } else if (g.level().deco() == SiegeGame.Deco.NETHERRACK && k % 2 == 0) {
            Scene3D.Tex t = Mc.block(k % 4 == 0 ? "glowstone" : "magma");
            s.box(t, t, t, 1, Scene3D.BRIGHT, -0.5F, 0, -0.5F, 0.5F, 0.8F, 0.5F, 16);
        } else {
            Scene3D.Tex bark = Mc.block(l.log), leaf = l.leafTint == 0 ? Mc.block(l.leaves) : Mc.tinted("block/" + l.leaves, l.leafTint);
            s.box(bark, 1, -0.16F, 0, -0.16F, 0.16F, 0.6F, 0.16F);
            s.box(leaf, 1, -0.56F, 0.5F, -0.56F, 0.56F, 1.05F, 0.56F);
            s.box(leaf, 1, -0.32F, 1.05F, -0.32F, 0.32F, 1.5F, 0.32F);
            if (l.top.equals("snow")) s.box(Mc.block("snow"), 1, -0.33F, 1.5F, -0.33F, 0.33F, 1.56F, 0.33F);
        }
        s.pop();
    }

    private void gate(SiegeGame g) {
        float[] p = g.at(0);
        float x = p[0] - C / 2F, z = R - p[1];
        int[] a = g.start(), b = g.level().path()[1];
        x += 0.95F * Integer.signum(a[0] - b[0]);
        z -= 0.95F * Integer.signum(a[1] - b[1]);
        Scene3D s = this.s;
        s.push().move(x, 0.3F, z).turn(1, this.time * (g.waveRunning() && g.queued() > 0 ? 6 : 1.4F)).scale(0.26F);
        Mob.draw(s, "zombie", Mc.tex("entity/zombie/zombie"), new Mob.Act(), 1);
        s.pop();
        s.push().move(x - 0.5F, 0, z - 0.5F);
        s.cube(Mc.block("spawner"), 1, 0, 0, 0);
        s.pop();
        if ((int)(this.time * 60) % 9 == 0) this.sparks.puff("flame", x, 0.6F, z, 1, 0.45F, 0.02F, 0.3F, 0.7F, 0.16F, 0xFFFFFF, true);
        if ((int)(this.time * 60) % 13 == 0) this.sparks.smoke(x, 0.8F, z, 1, 0.4F);
    }

    private void village(SiegeGame g, float dt) {
        Scene3D s = this.s;
        int[] v = g.village(), b = g.level().path()[g.level().path().length - 2];
        float x = v[0] + 0.5F - C / 2F, z = R - v[1] - 0.5F, dx = Integer.signum(v[0] - b[0]), dz = -Integer.signum(v[1] - b[1]);
        Scene3D.Tex planks = Mc.block("oak_planks"), log = Mc.block("oak_log"), roof = Mc.block("dark_oak_planks"), stone = Mc.block("cobblestone");
        float hx = x + dx * 0.75F, hz = z + dz * 0.75F;
        if (this.hurt > 0.5F) s.wash = 0x50FF0000;
        s.push().move(hx, 0, hz).turn(1, (float)Math.atan2(dx, dz)).scale(1.15F);
        s.box(stone, 1, -0.55F, 0, -0.45F, 0.55F, 0.2F, 0.45F);
        s.box(planks, 1, -0.5F, 0.2F, -0.4F, 0.5F, 0.85F, 0.4F);
        for (int k = 0; k < 4; k++) {
            float px = k % 2 == 0 ? -0.48F : 0.48F, pz = k < 2 ? -0.38F : 0.38F;
            s.box(log, 1, px - 0.09F, 0, pz - 0.09F, px + 0.09F, 0.9F, pz + 0.09F);
        }
        for (int k = 0; k < 4; k++) s.box(roof, 1, -0.68F + k * 0.17F, 0.85F + k * 0.15F, -0.56F, 0.68F - k * 0.17F, 1 + k * 0.15F, 0.56F);
        s.quad(Mc.block("oak_door_bottom"), 0.9F, Scene3D.NORMAL, new float[]{-0.16F, 0.4F, -0.46F, 0.16F, 0.4F, -0.46F, 0.16F, 0.02F, -0.46F, -0.16F, 0.02F, -0.46F}, 0, 0, 1, 1);
        s.quad(Mc.block("oak_door_top"), 0.9F, Scene3D.NORMAL, new float[]{-0.16F, 0.76F, -0.46F, 0.16F, 0.76F, -0.46F, 0.16F, 0.4F, -0.46F, -0.16F, 0.4F, -0.46F}, 0, 0, 1, 1);
        s.pop();
        for (int k = -1; k <= 1; k += 2) {
            Mob.Act a = new Mob.Act();
            boolean scared = this.hurt > 0 || g.mobs().stream().anyMatch(m -> m.dist > 0 && this.near(g, m));
            a.time = this.time + k;
            a.walk = this.time * (scared ? 16 : 0);
            a.speed = scared ? 0.8F : 0;
            a.headYaw = scared ? (float)Math.sin(this.time * 14 + k) * 0.5F : (float)Math.sin(this.time * 0.8F + k) * 0.4F;
            float px = x + (dz != 0 ? k * 0.62F : 0) - dx * 0.05F, pz = z + (dx != 0 ? k * 0.62F : 0) - dz * 0.05F;
            s.shadow(px, 0.02F, pz, 0.22F);
            s.push().move(px, scared ? 0.05F * Math.abs((float)Math.sin(this.time * 12 + k)) : 0, pz).turn(1, (float)Math.atan2(-dx, -dz) + PI).scale(0.42F);
            Mob.draw(s, "villager", Mc.layers("entity/villager/villager", "entity/villager/type/" + (g.level().deco() == SiegeGame.Deco.CACTUS ? "desert" : g.level().deco() == SiegeGame.Deco.SPRUCE ? "snow" : g.level().deco() == SiegeGame.Deco.LILY ? "swamp" : "plains")), a, 1);
            s.pop();
        }
        s.wash = 0;
    }

    private boolean near(SiegeGame g, SiegeGame.Mob m) {
        float[] p = g.at(m.dist);
        int[] v = g.village();
        return Math.hypot(p[0] - v[0] - 0.5F, p[1] - v[1] - 0.5F) < 2.5F;
    }

    private static final String[] BASE = {"cobblestone", "iron_block", "diamond_block"};

    private void tower(SiegeGame g, SiegeGame.Tower t) {
        Scene3D s = this.s;
        s.push().move(this.tx(t), 0, this.tz(t));
        if (t == this.chosen) s.wash = 0x40FFFFFF;
        build(s, t.type, t.level, t.sinceShot, (float)Math.atan2(t.aimX - t.col - 0.5F, -(t.aimY - t.row - 0.5F)), this.time);
        s.wash = 0;
        s.pop();
        if (t.type == SiegeGame.TowerType.LIGHTNING && (int)(this.time * 60 + t.col * 7) % 22 == 0) this.sparks.puff("spark_*8", this.tx(t), 1.3F, this.tz(t), 1, 0.15F, 0.2F, 0.2F, 0.5F, 0.16F, 0xCFE4FF, true);
    }

    private static void build(Scene3D s, SiegeGame.TowerType type, int level, float since, float yaw, float time) {
        Scene3D.Tex base = Mc.block(BASE[Math.min(2, level - 1)]);
        float kick = Math.max(0, 1 - since * 5) * 0.08F;
        s.box(base, 1, -0.46F, 0, -0.46F, 0.46F, 0.3F, 0.46F);
        switch (type) {
            case ARCHER -> {
                s.push().move(0, 0.3F, 0).turn(1, yaw + PI).move(0, 0, kick).scale(0.72F).move(-0.5F, 0, -0.5F);
                for (int f = 0; f < 6; f++) s.side(f == Scene3D.TOP || f == Scene3D.BOTTOM ? Mc.block("furnace_top") : f == Scene3D.FRONT ? Mc.block("dispenser_front") : Mc.block("furnace_side"), 1, f, 0, 0, 0);
                s.pop();
            }
            case FROST -> {
                s.push().move(0, 0.3F, 0).turn(1, yaw + PI).scale(0.55F);
                Mob m = Mob.of("snow_golem").rest();
                float swing = Math.max(0, 1 - since * 4);
                m.part("upper_body").ay = (float)Math.sin(time * 1.3F) * 0.1F;
                m.part("right_arm").dz = -swing * 4;
                m.draw(s, Mc.tex("entity/snow_golem/snow_golem|entity/snow_golem"), 1, Scene3D.NORMAL, null);
                s.push().move(0, 1.52F, 0).scale(0.625F).move(-0.5F, -0.3F, -0.5F);
                for (int f = 0; f < 6; f++) s.side(f == Scene3D.TOP || f == Scene3D.BOTTOM ? Mc.block("pumpkin_top") : f == Scene3D.FRONT ? Mc.block("carved_pumpkin") : Mc.block("pumpkin_side"), 1, f, 0, 0, 0);
                s.pop();
                s.pop();
            }
            case TNT -> {
                Scene3D.Tex wall = Mc.block("obsidian");
                for (int k = 0; k < 4; k++) {
                    s.push().turn(1, k * PI / 2);
                    s.box(wall, 1, -0.44F, 0.3F, -0.44F, 0.3F, 0.72F, -0.3F);
                    s.pop();
                }
                float up = 0.2F - Math.max(0, 1 - since * 1.4F) * 0.45F;
                s.push().move(0, 0.3F + up, 0).scale(0.56F).move(-0.5F, 0, -0.5F);
                s.cube(Mc.block("tnt_top"), Mc.block("tnt_side"), Mc.block("tnt_bottom"), 1, 0, 0, 0);
                s.pop();
            }
            case LIGHTNING -> {
                Scene3D.Tex rod = Mc.block("lightning_rod"), copper = Mc.block("copper_block");
                s.box(copper, 1, -0.36F, 0.3F, -0.36F, 0.36F, 0.52F, 0.36F);
                if (since < 0.15F) s.wash = 0xA0FFFFFF;
                s.push().move(0, 0.52F, 0).scale(1.1F);
                Props.box(s, rod, 1, Scene3D.NORMAL, -0.0625F, 0, -0.0625F, 0.0625F, 0.75F, 0.0625F, 0, 4, 2, 12, 0, 4, 2, 2);
                Props.box(s, rod, 1, Scene3D.NORMAL, -0.125F, 0.75F, -0.125F, 0.125F, 1, 0.125F, 0, 0, 4, 4, 0, 0, 4, 4);
                s.pop();
                if (since < 0.15F) s.wash = 0;
            }
        }
    }

    private void hint(SiegeGame g) {
        if (g.over()) return;
        Scene3D s = this.s;
        if (this.chosen != null) {
            this.reach(this.tx(this.chosen), this.tz(this.chosen), this.chosen.range(), 0xFFFFFF);
            return;
        }
        int[] at = this.cell(this.mouseX, this.mouseY);
        if (at == null || g.isPath(at[0], at[1]) || g.towerAt(at[0], at[1]) != null) return;
        boolean ok = g.canBuild(at[0], at[1]) && g.emeralds() >= this.pick.cost;
        float x = at[0] - C / 2F, z = R - at[1] - 1;
        s.flat(Mc.flat(ok ? 0x60FFFFFF : 0x60FF2020), 1, Scene3D.BLEND, x, 0.02F, z, x + 1, z + 1);
        if (ok) this.reach(x + 0.5F, z + 0.5F, this.pick.range, 0xFFFFFF);
    }

    private void reach(float x, float z, float r, int tint) {
        int n = Math.round(r * 13);
        Scene3D.Tex t = Mc.tex("particle/generic_3");
        this.s.tint = tint;
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n + this.time * 0.3;
            this.s.card(t, 1, Scene3D.BRIGHT, x + (float)Math.cos(a) * r, 0.12F, z + (float)Math.sin(a) * r, 0.17F, 0.17F);
        }
        this.s.tint = 0xFFFFFF;
    }

    private void shot(SiegeGame g, SiegeGame.Shot f) {
        Scene3D s = this.s;
        float k = Math.min(1, (g.time() - f.born()) / 0.18F), x0 = f.x1() - C / 2F, z0 = R - f.y1(), x1 = f.x2() - C / 2F, z1 = R - f.y2();
        float x = x0 + (x1 - x0) * k, z = z0 + (z1 - z0) * k, y = 0.8F - 0.4F * k;
        switch (f.type()) {
            case ARCHER -> {
                Scene3D.Tex t = Mc.part("entity/projectiles/arrow", 32, 0, 0, 16, 5);
                float l = 0.34F, w = 0.11F;
                s.push().move(x, y, z).turn(1, (float)Math.atan2(x1 - x0, z1 - z0));
                s.quad(t, 1, Scene3D.NORMAL, new float[]{-w, 0, -l, -w, 0, l, w, 0, l, w, 0, -l}, 0, 0, 1, 1);
                s.quad(t, 0.8F, Scene3D.NORMAL, new float[]{0, w, -l, 0, w, l, 0, -w, l, 0, -w, -l}, 0, 0, 1, 1);
                s.pop();
            }
            case FROST -> {
                s.card(Mc.item("snowball"), 1, Scene3D.BRIGHT, x, y + 0.2F, z, 0.36F, 0.36F);
                if (k > 0.8F) this.sparks.puff("generic_*8", x1, 0.5F, z1, 2, 0.2F, 0.5F, 0.3F, 0.4F, 0.16F, 0xFFFFFF, true);
            }
            case TNT -> {
                s.push().move(x, y + 1.6F * k * (1 - k) * 4 * 0.5F, z).scale(0.45F).move(-0.5F, -0.5F, -0.5F);
                s.wash = 0x80FFFFFF;
                s.cube(Mc.block("tnt_top"), Mc.block("tnt_side"), Mc.block("tnt_bottom"), 1, 0, 0, 0);
                s.wash = 0;
                s.pop();
            }
            case LIGHTNING -> {
                for (int layer = 0; layer < 3; layer++) {
                    float px = x0, py = 1.5F, pz = z0, r = 0.03F + layer * 0.045F;
                    Scene3D.Tex t = Mc.flat(layer == 0 ? 0xF0FFFFFF : layer == 1 ? 0x70C8D4FF : 0x38A0B4FF);
                    int seed = (int)(f.born() * 50);
                    for (int i = 1; i <= 7; i++) {
                        float e = i / 7F, j = i == 7 ? 0 : 0.5F;
                        float nx = x0 + (x1 - x0) * e + (Mc.hash(i, seed, 7) % 100 / 100F - 0.5F) * j, nz = z0 + (z1 - z0) * e + (Mc.hash(i, seed, 8) % 100 / 100F - 0.5F) * j, ny = 1.5F - 1.1F * e;
                        s.quad(t, 1, Scene3D.BLEND, new float[]{nx - r, ny, nz - r, nx + r, ny, nz + r, px + r, py, pz + r, px - r, py, pz - r}, 0, 0, 1, 1);
                        s.quad(t, 1, Scene3D.BLEND, new float[]{nx + r, ny, nz - r, nx - r, ny, nz + r, px - r, py, pz + r, px + r, py, pz - r}, 0, 0, 1, 1);
                        px = nx; py = ny; pz = nz;
                    }
                }
            }
        }
    }

    private static void figure(Scene3D s, SiegeGame.MobType t, Mob.Act a) {
        String kind = switch (t) {
            case ZOMBIE, IRON_ZOMBIE -> "zombie";
            case SPIDER -> "spider";
            case SKELETON -> "skeleton";
            case CREEPER -> "creeper";
            case RAVAGER -> "ravager";
        };
        String tex = switch (t) {
            case ZOMBIE, IRON_ZOMBIE -> "entity/zombie/zombie";
            case SPIDER -> "entity/spider/spider";
            case SKELETON -> "entity/skeleton/skeleton";
            case CREEPER -> "entity/creeper/creeper";
            case RAVAGER -> "entity/illager/ravager";
        };
        if (t == SiegeGame.MobType.SKELETON) a.held = Mc.item("bow");
        s.push().scale(t == SiegeGame.MobType.RAVAGER ? 0.68F : t == SiegeGame.MobType.SPIDER ? 0.55F : 0.52F);
        Mob.draw(s, kind, Mc.tex(tex), a, 1);
        if (t == SiegeGame.MobType.IRON_ZOMBIE) Mob.draw(s, "armor", Mc.tex("entity/equipment/humanoid/iron|models/armor/iron_layer_1"), a, 1);
        s.pop();
    }

    private void mob(SiegeGame g, SiegeGame.Mob m, float dt) {
        float[] p = g.at(m.dist), q = g.at(m.dist + 0.12F);
        Walker w = this.walkers.computeIfAbsent(m, k -> new Walker());
        float x = p[0] - C / 2F, z = R - p[1], want = Math.abs(q[0] - p[0]) + Math.abs(q[1] - p[1]) < 0.01F ? w.yaw : (float)Math.atan2(q[0] - p[0], -(q[1] - p[1]));
        if (!w.known) {
            w.known = true;
            w.yaw = want;
            w.type = m.type;
        }
        w.yaw += (float)Math.atan2(Math.sin(want - w.yaw), Math.cos(want - w.yaw)) * Math.min(1, dt * 9);
        w.x = x;
        w.z = z;
        float rate = m.type.speed * m.slow * (g.fast() ? 2 : 1);
        w.walk += dt * rate * (m.type == SiegeGame.MobType.RAVAGER ? 9 : 13);
        Mob.Act a = new Mob.Act();
        a.time = this.time;
        a.walk = w.walk;
        a.speed = Math.min(1, 0.45F + rate * 0.3F);
        this.s.shadow(x, 0.02F, z, m.type == SiegeGame.MobType.RAVAGER ? 0.6F : 0.28F);
        if (m.sinceHit < 0.16F) this.s.wash = 0x70FF0000;
        else if (m.slow < 1) this.s.wash = 0x50A0D8FF;
        this.s.push().move(x, 0, z).turn(1, w.yaw + PI);
        figure(this.s, m.type, a);
        this.s.pop();
        this.s.wash = 0;
        if (m.slow < 1 && (int)(this.time * 60 + x * 20) % 16 == 0) this.sparks.puff("generic_*8", x, 0.6F, z, 1, 0.2F, 0.1F, -0.3F, 0.6F, 0.12F, 0xFFFFFF, true);
    }

    private void dying(float dt) {
        for (Iterator<Fallen> it = this.fallen.iterator(); it.hasNext(); ) {
            Fallen f = it.next();
            f.t += dt;
            if (f.t > 0.45F) {
                this.sparks.poof(f.x, 0.3F, f.z, f.type == SiegeGame.MobType.RAVAGER ? 20 : 7, f.type == SiegeGame.MobType.RAVAGER ? 0.6F : 0.25F);
                this.sparks.puff("glint", f.x, 0.5F, f.z, 2, 0.2F, 0.2F, 0.9F, 0.6F, 0.2F, 0xFFFFFF, true);
                it.remove();
                continue;
            }
            Mob.Act a = new Mob.Act();
            this.s.wash = 0x59FF0000;
            this.s.push().move(f.x, 0, f.z).turn(1, f.yaw + PI).turn(2, Math.min(1, (float)Math.sqrt(f.t / 0.4F)) * PI / 2);
            figure(this.s, f.type, a);
            this.s.pop();
            this.s.wash = 0;
        }
    }

    private void bars(Canvas c, SiegeGame g) {
        for (SiegeGame.Mob m : g.mobs()) {
            if (m.hp >= m.maxHp || m.dist < 0) continue;
            float[] p = g.at(m.dist), q = this.s.where(p[0] - C / 2F, m.type == SiegeGame.MobType.RAVAGER ? 1.9F : 1.25F, R - p[1]);
            if (q == null) continue;
            float w = m.type == SiegeGame.MobType.RAVAGER ? 16 : 9, x = Math.round(q[0] - w / 2), y = Math.round(q[1] * c.k) / c.k, part = m.hp / m.maxHp;
            c.rect(x - 0.67F, y - 0.67F, w + 1.33F, 3.33F, 0xFF000000);
            c.rect(x, y, w * Math.max(0.06F, part), 2, part > 0.6F ? 0xFF55FF55 : part > 0.3F ? 0xFFFFFF55 : 0xFFFF5555);
        }
    }

    private void top(Canvas c, SiegeGame g) {
        c.rect(0, 0, W, 36, 0x90000000);
        this.backButton(c);
        this.musicButton(c);
        int left = g.queued() + g.mobs().size();
        String name = g.wave() == 0 ? g.level().name() : "Raid - Wave " + g.wave() + "/" + g.waves();
        c.textMid(name, W / 2F, 15, 7, 0xFFFFFFFF);
        Ui.bossBar(c, "red", 23, 24, 94, g.waveRunning() ? left / (float)this.waveSize : g.wave() == 0 ? 1 : 0);
        boolean low = g.lives() * 4 <= g.level().lives();
        float jit = low && (int)(this.time * 10) % 2 == 0 ? 0.67F : 0;
        c.pic(Mc.tex("gui/sprites/hud/heart/container"), 5, FIELD_LOW - 13 + jit, 9, 9);
        c.pic(Mc.tex(low ? "gui/sprites/hud/heart/half" : "gui/sprites/hud/heart/full"), 5, FIELD_LOW - 13 + jit, 9, 9);
        c.text(String.valueOf(g.lives()), 16, FIELD_LOW - 12, 7, low ? Ui.RED : 0xFFFFFFFF);
        String e = String.valueOf(g.emeralds());
        c.pic(Mc.item("emerald"), W - 17, FIELD_LOW - 15, 12, 12);
        c.text(e, W - 19 - c.textWidth(e, 7), FIELD_LOW - 12, 7, Ui.GREEN);
        if (g.wave() == 0 && g.towers().isEmpty()) {
            Ui.shade(c, 16, 116, 108, 24);
            c.textMid("Tap beside the path", W / 2F, 119, 7, 0xFFFFFFFF);
            c.textMid("to build a defence", W / 2F, 129, 7, 0xFFFFFFFF);
        }
    }

    private float slotX(int i) {
        return 5 + i * (SLOT + 1);
    }

    private void icon(Canvas c, SiegeGame.TowerType t, float x, float y, float size) {
        switch (t) {
            case ARCHER -> Ui.blockItem(c, Mc.block("furnace_top"), Mc.block("dispenser_front"), x, y, size);
            case FROST -> Ui.blockItem(c, Mc.block("pumpkin_top"), Mc.block("carved_pumpkin"), x, y, size);
            case TNT -> Ui.blockItem(c, Mc.block("tnt_top"), Mc.block("tnt_side"), x, y, size);
            case LIGHTNING -> {
                float u = size / 16;
                Scene3D.Tex rod = Mc.block("lightning_rod");
                c.pic(Mc.part("block/lightning_rod", 16, 0, 0, 4, 4), x + 6 * u, y, 4 * u, 4 * u);
                c.pic(Mc.part("block/lightning_rod", 16, 0, 4, 2, 12), x + 7 * u, y + 4 * u, 2 * u, 12 * u);
            }
        }
    }

    private void tools(Canvas c, SiegeGame g) {
        Ui.window(c, 0, FIELD_LOW, W, H - FIELD_LOW + 8);
        if (this.chosen == null) {
            for (int i = 0; i < 4; i++) {
                SiegeGame.TowerType t = SiegeGame.TowerType.values()[i];
                float x = this.slotX(i);
                boolean can = g.emeralds() >= t.cost;
                Ui.well(c, x, SLOT_Y, SLOT, SLOT);
                if (this.hot(x, SLOT_Y, SLOT, SLOT)) c.rect(x + 1, SLOT_Y + 1, SLOT - 2, SLOT - 2, 0x80FFFFFF);
                this.icon(c, t, x + 5, SLOT_Y + 2, 16);
                if (!can) c.rect(x + 1, SLOT_Y + 1, SLOT - 2, SLOT - 2, 0x80202020);
                String n = String.valueOf(t.cost);
                c.text(n, x + SLOT - 1 - c.textWidth(n, 7), SLOT_Y + SLOT - 8.5F, 7, can ? Ui.GREEN : Ui.RED);
                if (this.pick == t) c.slices(Mc.tex("gui/sprites/hud/hotbar_selection"), 24, x - 2, SLOT_Y - 2, SLOT + 4, SLOT + 4, 4);
            }
            c.text(this.pick == SiegeGame.TowerType.LIGHTNING ? "Rod" : this.pick == SiegeGame.TowerType.TNT ? "TNT" : this.pick == SiegeGame.TowerType.FROST ? "Snow" : "Arrows", 111, SLOT_Y + 1, 4.67F, Ui.INK, false);
            c.text("Dmg " + Math.round(this.pick.damage), 111, SLOT_Y + 9, 4.67F, Ui.INK, false);
            c.text("Rng " + this.pick.range, 111, SLOT_Y + 17, 4.67F, Ui.INK, false);
            String s = g.waveRunning() ? "Wave " + g.wave() + " is on" : g.wave() == 0 ? "Start wave 1" : "Send wave " + (g.wave() + 1);
            Ui.button(c, 5, ACT_Y, 98, 18, s, this.hot(5, ACT_Y, 98, 18), !g.waveRunning());
        } else {
            SiegeGame.Tower t = this.chosen;
            int cost = t.upgradeCost();
            Ui.well(c, 5, SLOT_Y, SLOT, SLOT);
            this.icon(c, t.type, 10, SLOT_Y + 5, 16);
            c.text(t.type.label, 35, SLOT_Y, 7, Ui.INK, false);
            c.text("Level " + t.level + (cost == 0 ? " (max)" : " of 3"), 35, SLOT_Y + 10, 4.67F, Ui.INK, false);
            c.text(String.format("Damage %.0f   Range %.1f", t.damage(), t.range()), 35, SLOT_Y + 18, 4.67F, Ui.INK, false);
            Ui.button(c, 5, ACT_Y, 64, 18, cost == 0 ? "Max level" : "Upgrade " + cost, this.hot(5, ACT_Y, 64, 18), cost > 0 && g.emeralds() >= cost);
            Ui.button(c, 71, ACT_Y, 32, 18, "Sell " + t.sellValue(), this.hot(71, ACT_Y, 32, 18));
        }
        Ui.button(c, 105, ACT_Y, 30, 18, g.fast() ? "2x" : "1x", g.fast() || this.hot(105, ACT_Y, 30, 18));
    }

    private void end(Canvas c, SiegeGame g, float dt) {
        boolean last = g.levelIndex() == SiegeGame.LEVELS.size() - 1;
        this.results(c, g.won() ? "Raid defeated!" : "The village fell", g.won(), null, false, g.won() ? "" : "Wave " + g.wave() + " of " + g.waves(), g.kills() + " mobs stopped", this.coins, g.won() ? last ? "Play again" : "Next level" : "Try again");
        if (g.won() && this.overFor > 0.7F) this.stars(c, W / 2F - 27, 104, 18, this.overFor > 1 ? Math.min(g.stars(), (int)((this.overFor - 1) * 3) + 1) : 0);
    }

    private void stars(Canvas c, float x, float y, float size, int n) {
        for (int i = 0; i < 3; i++) {
            c.tint(i < n ? 0xFFFFFFFF : 0xFF303030);
            c.pic(Mc.item("nether_star"), x + i * size, y, size, size);
        }
        c.tint(0xFFFFFFFF);
    }

    private void levels(Canvas c) {
        c.tile(Mc.block("dirt"), 0, 0, W, H, 16);
        c.rect(0, 0, W, H, 0xA0000000);
        c.rect(0, ROW0 - 5, W, ROW * 6 + 8, 0x80000000);
        this.backButton(c);
        this.musicButton(c);
        c.textMid("Mob Siege", W / 2F, 32, 14, 0xFFFFFFFF);
        c.textMid("Defend the village from raids", W / 2F, 49, 4.67F, Ui.GREY);
        for (int i = 0; i < SiegeGame.LEVELS.size(); i++) {
            SiegeGame.Level l = SiegeGame.LEVELS.get(i);
            boolean open = i < this.open();
            float y = ROW0 + i * ROW;
            if (open && this.hot(4, y, W - 8, ROW - 2)) {
                c.rect(4, y, W - 8, ROW - 2, 0xFF808080);
                c.rect(5, y + 1, W - 10, ROW - 4, 0xFF000000);
            }
            Land d = land(l.deco());
            Ui.blockItem(c, top(d.top), side(d.side), 7, y + 4, 24);
            if (!open) c.rect(7, y + 3, 24, 26, 0xB0000000);
            c.text(l.name(), 36, y + 4, 7, open ? 0xFFFFFFFF : 0xFF707070);
            int col = switch (l.difficulty()) {
                case EASY -> 0xFF55FF55;
                case NORMAL -> 0xFFFFFF55;
                case HARD -> 0xFFFFAA00;
                case EXPERT -> 0xFFFF5555;
            };
            c.text(l.difficulty().label, 36, y + 14, 4.67F, open ? col : 0xFF505050);
            c.text(l.waves() + " waves", 36, y + 21, 4.67F, open ? Ui.GREY : 0xFF505050);
            if (open) this.stars(c, W - 41, y + 14, 11, this.phone.get("siege.stars." + i));
            else c.text("Locked", W - 9 - c.textWidth("Locked", 4.67F), y + 18, 4.67F, 0xFF707070);
        }
    }
}
