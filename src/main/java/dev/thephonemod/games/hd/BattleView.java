package dev.thephonemod.games.hd;

import dev.thephonemod.games.CardBattle;
import dev.thephonemod.games.Cards;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class BattleView {
    public record Ending(String title, int color, String line, int coins, String left, String right) {
    }

    public record Drop(int slot, float x, float y) {
    }

    private record Place(String top, String side, String under, String path, String river, String planks, String stone, String log, String leaves, String... plants) {
    }

    public static final int YOU = 0xFF7090FF, THEM = 0xFFFF5555;
    private static final float PI = (float)Math.PI;
    private static final Place[] PLACES = {
        new Place("grass", "grass", "dirt", "dirt_path_top", "water_still", "oak_planks", "stone_bricks", "oak_log", "oak_leaves", "short_grass", "short_grass", "poppy", "dandelion"),
        new Place("sand", "sand", "sandstone", "sandstone_top", "water_still", "acacia_planks", "cut_sandstone", "cactus", null, "dead_bush", "dead_bush"),
        new Place("crimson_nylium", "crimson_nylium_side", "netherrack", "blackstone_top", "lava_still", "crimson_planks", "polished_blackstone_bricks", "crimson_stem", "nether_wart_block", "crimson_fungus", "crimson_roots")
    };

    private static final class Walker {
        float walk, moving, yaw, x, z, swing, lastAnim;
        boolean known, iced, landed;
        final List<float[]> trail = new ArrayList<>();
    }

    private static final class Fallen {
        String id;
        float x, y, z, yaw, t;
        List<float[]> trail;
    }

    private final Scene3D s = new Scene3D();
    private final Sparks sparks = new Sparks();
    private final Map<Integer, Walker> walkers = new HashMap<>();
    private final Map<Integer, String> names = new HashMap<>();
    private final List<Fallen> fallen = new ArrayList<>();
    private final Set<CardBattle.Fx> seen = new HashSet<>();
    private final boolean[] fell = new boolean[6];
    private final float[] fellFor = new float[6];
    private CardBattle battle;
    private float time, shake, sayFor, overFor, pulled;
    private String say = "";
    private int sayColor;
    private boolean saidDouble, saidStorm;
    private int beaconSeen = -1;
    private int me;
    public int slot = -1;
    private boolean dragging;
    private float dragX, dragY, startX, startY, mouseX = -1, mouseY = -1;
    private final float[] lift = new float[4];
    public Skin player;
    public final List<String> heard = new ArrayList<>();
    public String waitTop, waitLow;

    private float wx(float x) {
        return this.me == 1 ? 4.5F - x : x - 4.5F;
    }

    private float wz(float y) {
        return this.me == 1 ? y : 15 - y;
    }

    private static final float HAND_Y = 232, CARD_W = 27, CARD_H = 36;

    private static float cardX(int i) {
        return 25 + i * 28;
    }

    private void camera(Canvas c, float dx, float dy) {
        this.s.begin(c, 26.5F, 0.442F, 0xFF000000, 900, 1000);
        this.s.camera(dx, 19.6F + dy, -3.55F, 0, 1.053F, 0);
    }

    private float[] field(Canvas c, float x, float y) {
        this.camera(c, 0, 0);
        float[] p = this.s.ground(x, y);
        if (p == null) return null;
        return this.me == 1 ? new float[]{4.5F - p[0], p[1]} : new float[]{p[0] + 4.5F, 15 - p[1]};
    }

    public boolean press(Canvas c, float x, float y) {
        this.startX = this.dragX = x;
        this.startY = this.dragY = y;
        this.dragging = false;
        if (this.overFor > 0) return false;
        for (int i = 0; i < 4; i++) {
            if (x >= cardX(i) - 0.5F && x < cardX(i) + CARD_W + 0.5F && y >= HAND_Y - 6 && y < HAND_Y + CARD_H + 2) {
                this.slot = this.slot == i ? -1 : i;
                this.dragging = this.slot >= 0;
                return true;
            }
        }
        return y > 26 && y < HAND_Y - 8;
    }

    public void drag(float x, float y) {
        this.dragX = x;
        this.dragY = y;
    }

    public void hover(float x, float y) {
        this.mouseX = x;
        this.mouseY = y;
    }

    public Drop release(Canvas c, float x, float y) {
        this.dragX = x;
        this.dragY = y;
        boolean dragged = this.dragging && Math.hypot(x - this.startX, y - this.startY) > 8;
        this.dragging = false;
        if (this.slot < 0 || y > HAND_Y - 6 || this.startY > HAND_Y - 6 && !dragged) return null;
        float[] p = this.field(c, x, y);
        return p == null || p[0] < -0.8F || p[0] > 9.8F ? null : new Drop(this.slot, Math.max(0.35F, Math.min(8.65F, p[0])), p[1]);
    }

    public boolean onExit(float x, float y) {
        return this.overFor <= 0 && Stage.in(x, y, 0, 34, 21, 19);
    }

    public static final String DISC = "creator";
    public boolean music = true;

    public boolean onMusic(float x, float y) {
        return this.overFor <= 0 && Stage.in(x, y, 119, 34, 21, 21);
    }

    private static final float END_Y = 172;

    public int tappedEnding(Canvas c, float x, float y) {
        if (this.overFor < 2 || x < 20 || x > 120) return 0;
        return y >= END_Y && y < END_Y + 22 ? 1 : y >= END_Y + 22 && y < END_Y + 46 ? 2 : 0;
    }

    public void draw(Canvas c, CardBattle b, int me, String them, Ending end, float dt) {
        if (b != this.battle) this.fresh(b);
        this.me = me;
        this.time += dt;
        this.shake = Math.max(0, this.shake - dt * 2.2F);
        this.overFor = end == null ? 0 : this.overFor + dt;
        Place p = PLACES[Math.floorMod(b.versus ? 0 : b.botSkill, PLACES.length)];
        c.rect(0, 0, c.width, c.height, 0xFF000000);
        this.notice(b);
        float q = this.shake * this.shake * 0.16F;
        this.camera(c, (float)Math.sin(this.time * 67) * q, (float)Math.cos(this.time * 59) * q);
        this.land(p);
        this.beacon(b);
        for (int i = 0; i < b.towers.size(); i++) this.tower(p, b.towers.get(i), i, dt);
        this.you(b, end);
        this.aim(b);
        for (CardBattle.Unit u : b.units) this.unit(b, u, dt);
        this.dying(dt);
        this.shots(b);
        this.sparks.draw(this.s, dt);
        this.s.end();
        if (b.storm()) c.rect(0, 0, c.width, HAND_Y, this.time % 3.1F < 0.08F ? 0x80FFFFFF : 0x50101428);
        this.over(c, b);
        this.top(c, b, them);
        this.hand(c, b, dt);
        this.words(c, dt);
        if (end == null) {
            Ui.button(c, 2, 37, 16, 14, null, Stage.in(this.mouseX, this.mouseY, 2, 37, 16, 14));
            c.pic(Mc.tex("gui/sprites/widget/page_backward"), 3, 40, 14, 8);
            Stage.musicButton(c, DISC, this.music, 122, 36, Stage.in(this.mouseX, this.mouseY, 122, 36, 16, 16));
        }
        if (this.waitTop != null) {
            c.rect(0, 74, c.width, 44, 0xA0000000);
            c.textMid(this.waitTop, c.width / 2, 80, c.textWidth(this.waitTop, 7) < c.width - 8 ? 7 : 4.67F, 0xFFFFFFFF);
            c.textMid(this.waitLow, c.width / 2, 94, 14, Ui.GOLD);
        }
        if (end != null && this.overFor > 0.9F) this.ending(c, b, end);
        this.walkers.keySet().removeIf(id -> b.units.stream().noneMatch(u -> u.id == id));
    }

    private void fresh(CardBattle b) {
        this.battle = b;
        this.sparks.clear();
        this.walkers.clear();
        this.names.clear();
        this.fallen.clear();
        this.seen.clear();
        java.util.Arrays.fill(this.fell, false);
        java.util.Arrays.fill(this.fellFor, 0);
        this.saidDouble = this.saidStorm = false;
        this.beaconSeen = b.beaconOwner;
        this.slot = -1;
        this.overFor = 0;
        this.tell("Defend your Heart!", 0xFFFFFFFF);
    }

    private void tell(String s, int col) {
        this.say = s;
        this.sayColor = col;
        this.sayFor = 2.2F;
    }

    private void notice(CardBattle b) {
        for (CardBattle.Fx f : b.fx) {
            if (!this.seen.add(f)) continue;
            float x = this.wx(f.x1()), z = this.wz(f.y1());
            switch (f.kind()) {
                case 0, 1 -> {
                }
                case 5 -> {
                    if ("forged".equals(f.by()) || "guardian".equals(f.by())) this.sparks.puff("sweep_*8", x, 0.7F, z, 1, 0, 0, 0, 0.2F, 1.1F, 0xFFFFFF, true);
                    else this.sparks.crit(x, 0.6F, z, 2);
                }
                default -> this.spell(f, x, z);
            }
        }
        this.seen.removeIf(f -> !b.fx.contains(f));
        Set<Integer> now = new HashSet<>();
        for (CardBattle.Unit u : b.units) {
            now.add(u.id);
            this.names.put(u.id, u.card.id());
        }
        for (Iterator<Map.Entry<Integer, String>> it = this.names.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, String> e = it.next();
            if (now.contains(e.getKey())) continue;
            it.remove();
            Walker w = this.walkers.get(e.getKey());
            if (w == null) continue;
            Fallen g = new Fallen();
            Cards.Card card = Cards.card(e.getValue());
            g.id = e.getValue();
            g.x = w.x; g.z = w.z; g.yaw = w.yaw;
            g.y = card != null && card.flying() ? 0.75F : 0;
            g.trail = w.trail;
            this.fallen.add(g);
        }
        for (int i = 0; i < b.towers.size(); i++) {
            CardBattle.Tower t = b.towers.get(i);
            if (t.alive() || this.fell[i]) continue;
            this.fell[i] = true;
            this.shake = 1;
            float x = this.wx(t.x), z = this.wz(t.y);
            this.sparks.explosion(x, 1, z, 10, 0.8F, 2.2F);
            this.sparks.crumbs(Mc.block("stone_bricks"), x, 1, z, 60, 0.6F, 6);
            this.sparks.crumbs(Mc.block(t.side == this.me ? "blue_wool" : "red_wool"), x, 1.3F, z, 20, 0.5F, 5);
            if (!t.core) this.tell(t.side == this.me ? "Spire lost!" : "Spire down!", t.side == this.me ? Ui.RED : Ui.GOLD);
            this.heard.add("fall");
        }
        if (b.beaconOwner != this.beaconSeen) {
            this.beaconSeen = b.beaconOwner;
            boolean mine = b.beaconOwner == this.me;
            this.tell(mine ? "Beacon captured!" : "They took the beacon", mine ? YOU : THEM);
            this.sparks.happy(0, 0.6F, 7.5F, 24, 1);
            this.heard.add("beacon");
        }
        if (b.doubleMana() && !this.saidDouble) {
            this.saidDouble = true;
            this.tell("Double XP!", Ui.GREEN);
        }
        if (b.storm() && !this.saidStorm) {
            this.saidStorm = true;
            this.tell("Thunderstorm! Towers crumble", Ui.GOLD);
            this.heard.add("storm");
        }
    }

    private void spell(CardBattle.Fx f, float x, float z) {
        Sparks p = this.sparks;
        String id = f.by();
        Cards.Card card = Cards.card(id);
        float r = card == null ? 2 : card.radius();
        switch (id) {
            case "bloom" -> {
                p.puff("heart", x, 0.7F, z, 12, r * 0.7F, 0.2F, 0.9F, 1, 0.34F, 0xFFFFFF, true);
                p.puff("glint", x, 0.5F, z, 30, r * 0.8F, 0.2F, 0.6F, 0.9F, 0.24F, 0xFFFFFF, true);
                p.puff("cherry_4", x, 0.9F, z, 24, r * 0.7F, 1, 0.6F, 0.9F, 0.2F, 0xFFFFFF, true);
            }
            case "spark" -> p.puff("generic_*8", x, 0.4F, z, 46, r * 0.75F, 1, 0.6F, 0.6F, 0.24F, 0xFF1A0A, true);
            case "tesla" -> p.puff("spark_*8", x, 0.5F, z, 30, r * 0.7F, 1.6F, 0.6F, 0.6F, 0.24F, 0xFFF27A, true);
            case "storm" -> {
                p.puff("spark_*8", x, 0.4F, z, 26, r * 0.7F, 1.6F, 0.6F, 0.6F, 0.24F, 0xCFE4FF, true);
                p.puff("flame", x, 0.3F, z, 18, r * 0.6F, 0.4F, 0.5F, 0.8F, 0.24F, 0xFFFFFF, true);
            }
            case "frost" -> {
                p.puff("generic_*8", x, 0.6F, z, 70, r * 0.75F, 0.8F, 0.1F, 1, 0.22F, 0xFFFFFF, true);
                p.crumbs(Mc.block("packed_ice"), x, 0.3F, z, 24, r * 0.5F, 4);
                for (CardBattle.Unit u : this.battle.units) {
                    Walker w = this.walkers.get(u.id);
                    if (w != null && u.stun > 0 && Math.hypot(w.x - x, w.z - z) < r + 0.3F) w.iced = true;
                }
            }
            case "reactor" -> {
                p.explosion(x, 0.8F, z, 34, r * 0.6F, 3);
                p.puff("big_smoke_*12", x, 1, z, 20, r * 0.5F, 0.5F, 1.2F, 1.6F, 0.9F, 0x707070, false);
                p.puff("lava", x, 0.6F, z, 20, r * 0.4F, 3, 3, 0.9F, 0.24F, 0xFFFFFF, true);
            }
            case "starfall" -> {
                p.explosion(x, 0.6F, z, 9, r * 0.6F, 1.6F);
                p.puff("spark_*8", x, 0.6F, z, 60, r * 0.7F, 2, 0.8F, 0.9F, 0.24F, 0xFFF9C4, true);
            }
            default -> {
                p.explosion(x, 0.6F, z, 9, r * 0.45F, 2);
                p.puff("flame", x, 0.4F, z, 40, r * 0.6F, 1.2F, 0.7F, 0.8F, 0.26F, 0xFFFFFF, true);
                p.puff("lava", x, 0.4F, z, 8, r * 0.4F, 2, 2.4F, 0.8F, 0.2F, 0xFFFFFF, true);
            }
        }
        if (f.kind() != 3) this.shake = Math.max(this.shake, "reactor".equals(id) ? 1 : "spark".equals(id) ? 0.3F : 0.5F);
        this.heard.add(f.kind() == 3 ? "heal" : "boom");
    }

    private static Scene3D.Tex top(String n) {
        return n.equals("grass") ? Mc.grassTop() : Mc.block(n);
    }

    private static Scene3D.Tex side(String n) {
        return n.equals("grass") ? Mc.grassSide() : Mc.block(n);
    }

    private static boolean path(int i, int r) {
        if (r < 2 || r > 13 || r == 7 || r == 8) return false;
        return Math.abs(i) == 3 && r >= 3 && r <= 12 || i == 0 || (r == 3 || r == 12) && Math.abs(i) < 3;
    }

    private static int hill(int i, int r) {
        int out = Math.max(Math.abs(i) - 5, r - 16);
        if (out < 0 || r == 7 || r == 8) return 0;
        return Math.min(3, (out + Mc.hash(i / 2, r / 2, 61) % 3) / 2);
    }

    private void land(Place p) {
        Scene3D s = this.s;
        Scene3D.Tex top = top(p.top), side = side(p.side), under = Mc.block(p.under), path = Mc.block(p.path);
        for (int r = -1; r < 24; r++) {
            if (r == 7 || r == 8) continue;
            int half = 5 + Math.max(0, r) / 6;
            for (int i = -half; i <= half; i++) {
                float x = i - 0.5F, z = r - 0.5F;
                int h = hill(i, r), k = Mc.hash(i, r, 62);
                boolean way = path(i, r), field = Math.abs(i) <= 4 && r <= 15;
                s.side(way ? path : top, field && (i + r & 1) == 0 ? 0.93F : 1, Scene3D.TOP, x, h - 1, z);
                for (int y = hill(i, r - 1); y < h; y++) s.side(y == h - 1 ? side : under, 1, Scene3D.FRONT, x, y, z);
                if (r == 9) s.side(side, 1, Scene3D.FRONT, x, -1, z);
                if (i > 0) for (int y = hill(i - 1, r); y < h; y++) s.side(y == h - 1 ? side : under, 1, Scene3D.WEST, x, y, z);
                if (i < 0) for (int y = hill(i + 1, r); y < h; y++) s.side(y == h - 1 ? side : under, 1, Scene3D.EAST, x, y, z);
                if (field ? !way && Math.abs(i) != 3 && k % 9 == 0 && Math.abs(i) != 0 : k % 4 == 0) {
                    String n = p.plants[k / 9 % p.plants.length];
                    s.cross(n.equals("short_grass") ? Mc.tinted("block/" + n, Mc.GRASS) : Mc.block(n), 1, x, h, z, field ? 0.7F : 1);
                }
            }
        }
        boolean lava = p.river.startsWith("lava");
        Scene3D.Tex flow = Mc.moving("block/" + p.river, this.time, lava ? 6 : 9);
        s.tint = lava ? 0xFFFFFF : Mc.WATER;
        for (int r = 7; r <= 8; r++) for (int i = -7; i <= 7; i++) s.flat(flow, 1, lava ? Scene3D.BRIGHT : Scene3D.NORMAL, i - 0.5F, -0.3F, r - 0.5F, i + 0.5F, r + 0.5F);
        s.tint = 0xFFFFFF;
        if (lava && this.time % 0.4F < 0.02F) this.sparks.puff("lava", Mc.hash((int)(this.time * 60), 1, 3) % 90 / 10F - 4.5F, 0, 7.5F, 1, 0.8F, 0.5F, 2, 0.8F, 0.16F, 0xFFFFFF, true);
        Scene3D.Tex planks = Mc.block(p.planks), log = p.log.equals("cactus") ? Mc.block("acacia_log") : Mc.block(p.log);
        for (float bx : CardBattle.BRIDGES) {
            if (bx == CardBattle.BEACON_X) continue;
            float x = bx - 4.5F;
            s.box(planks, 1, x - 0.5F, -0.2F, 6.45F, x + 0.5F, 0.02F, 8.55F);
            for (int k = -1; k <= 1; k += 2) {
                s.box(log, 0.95F, x + k * 0.58F - 0.08F, -0.25F, 6.45F, x + k * 0.58F + 0.08F, 0.12F, 8.55F);
                for (int e = 0; e < 2; e++) {
                    s.push().move(x + k * 0.58F, 0, 6.6F + e * 1.8F);
                    Props.cut(s, planks, 1, -0.09F, 0, -0.09F, 0.09F, 0.42F, 0.09F);
                    s.pop();
                }
            }
        }
        float[][] trees = {{-6, 17}, {-3, 18}, {2, 19}, {5, 17}, {-6, 11}, {6, 12}, {6, 5}, {-6, 3}, {0, 21}, {-8, 20}, {7, 21}};
        for (int i = 0; i < trees.length; i++) this.tree(p, (int)trees[i][0], (int)trees[i][1], i);
    }

    private void tree(Place p, int i, int r, int k) {
        Scene3D s = this.s;
        float x = i - 0.5F, z = r - 0.5F, y = hill(i, r);
        if (p.leaves == null) {
            Scene3D.Tex side = Mc.block("cactus_side");
            int tall = 1 + k % 3;
            for (int j = 0; j < tall; j++) {
                s.box(side, 1, x + 0.0625F, y + j, z + 0.0625F, x + 0.9375F, y + j + 1, z + 0.9375F);
            }
            s.flat(Mc.block("cactus_top"), 1, Scene3D.NORMAL, x, y + tall + 0.002F, z, x + 1, z + 1);
            return;
        }
        Scene3D.Tex bark = Mc.block(p.log), t = p.leaves.startsWith("oak") ? Mc.tinted("block/" + p.leaves, Mc.LEAVES) : Mc.block(p.leaves);
        s.box(bark, 1, x, y, z, x + 1, y + 2, z + 1);
        s.box(t, 1, x - 1, y + 1.6F, z - 1, x + 2, y + 2.6F, z + 2);
        s.box(t, 1, x, y + 2.6F, z, x + 1, y + 3.4F, z + 1);
    }

    private void beacon(CardBattle b) {
        Scene3D s = this.s;
        Scene3D.Tex iron = Mc.block("iron_block"), stone = Mc.block("stone_bricks");
        float z = 7.5F, pull = this.me == 1 ? -b.beaconPull : b.beaconPull;
        for (int i = -1; i <= 1; i++) {
            for (int j = 0; j < 2; j++) s.box(i == 0 ? iron : stone, 1, i - 0.5F, -0.6F, 6.5F + j, i + 0.5F, 0.02F, 7.5F + j);
        }
        s.box(Mc.block("obsidian"), 1, -0.4F, 0.02F, z - 0.4F, 0.4F, 0.1F, z + 0.4F);
        s.box(Mc.block("beacon"), Mc.block("beacon"), Mc.block("beacon"), 1, Scene3D.BRIGHT, -0.25F, 0.1F, z - 0.25F, 0.25F, 0.42F, z + 0.25F, 28);
        s.push().move(-0.36F, 0.03F, z - 0.36F).scale(0.72F);
        s.cube(Mc.block("glass"), 1, 0, 0, 0);
        s.pop();
        int own = b.beaconOwner < 0 ? 0xFFFFFF : b.beaconOwner == this.me ? 0x5C7CFF : 0xFF4444;
        Scene3D.Tex beam = Mc.tex("entity/beacon/beacon_beam|entity/beacon_beam");
        s.tint = own;
        s.push().move(0, 0, z).turn(1, this.time * 0.8F);
        float v = -this.time * 0.4F, tall = 3.2F, d = b.beaconOwner < 0 ? 0.5F : 1;
        for (int k = 0; k < 2; k++) {
            float r = k == 0 ? 0.1F : 0.19F;
            s.fade = (k == 0 ? 0.85F : 0.22F) * d;
            for (int f = 0; f < 4; f++) {
                s.turn(1, PI / 2);
                s.quad(beam, 1, Scene3D.BLEND, new float[]{-r, tall, r, r, tall, r, r, 0.4F, r, -r, 0.4F, r}, 0, v, 1, v + tall / 16);
            }
        }
        s.pop();
        s.fade = 1;
        s.tint = 0xFFFFFF;
        this.pulled += (Math.abs(pull) - this.pulled) * 0.3F;
    }

    private void tower(Place p, CardBattle.Tower t, int index, float dt) {
        Scene3D s = this.s;
        float x = this.wx(t.x), z = this.wz(t.y);
        boolean mine = t.side == this.me;
        Scene3D.Tex stone = Mc.block(p.stone), wool = Mc.block(mine ? "blue_wool" : "red_wool");
        float hurt = 1 - (float)t.hp / t.maxHp;
        if (!t.alive()) {
            this.fellFor[index] += dt;
            Scene3D.Tex rubble = Mc.block("cobblestone");
            for (int i = 0; i < (t.core ? 11 : 7); i++) {
                int h = Mc.hash(i, index, 77);
                float r = 0.16F + h % 7 * 0.03F;
                s.push().move(x + (h % 100 / 100F - 0.5F) * (t.core ? 1.7F : 1.1F), 0, z + (h / 100 % 100 / 100F - 0.5F) * 1.1F).turn(1, i);
                s.box(i % 4 == 0 ? wool : rubble, 0.9F, -r, 0, -r, r, r * 1.5F, r);
                s.pop();
            }
            if (this.fellFor[index] < 7) {
                s.cross(Mc.moving("block/fire_0", this.time, 16), 1, x - 0.45F, 0.1F, z - 0.4F, 0.9F);
                if (this.time % 0.25F < dt) this.sparks.puff("big_smoke_*12", x, 0.8F, z, 1, 0.2F, 0.1F, 0.8F, 1.6F, 0.6F, 0x555555, false);
            }
            return;
        }
        if (t.hitFlash > 0) s.wash = 0x40FF0000;
        float light = 1;
        if (t.core) {
            s.box(stone, light, x - 1, 0, z - 0.8F, x + 1, 0.3F, z + 0.8F);
            s.box(wool, light, x - 0.75F, 0.3F, z - 0.55F, x + 0.75F, 0.42F, z + 0.55F);
            for (int k = 0; k < 4; k++) {
                float px = x + (k % 2 == 0 ? -0.84F : 0.84F), pz = z + (k < 2 ? -0.64F : 0.64F);
                s.box(stone, light, px - 0.16F, 0.3F, pz - 0.16F, px + 0.16F, 1, pz + 0.16F);
                s.box(wool, light, px - 0.2F, 1, pz - 0.2F, px + 0.2F, 1.12F, pz + 0.2F);
                Props.torch(s, "torch", 1, px, 1.12F, pz, 0);
            }
            float beat = 1 + 0.08F * (float)Math.pow(Math.max(0, Math.sin(this.time * (2.4F + hurt * 5))), 6), jit = hurt > 0.7F ? 0.04F * (float)Math.sin(this.time * 50) : 0;
            s.push().move(x, 1.1F + jit + 0.05F * (float)Math.sin(this.time * 2), z).turn(1, (float)Math.sin(this.time * 0.9F) * 0.45F).turn(0, 0.7F).scale(beat);
            s.item(Mc.layers("gui/sprites/hud/heart/container", mine ? "gui/sprites/hud/heart/frozen_full" : "gui/sprites/hud/heart/full"), 1, Scene3D.BRIGHT, 1.15F);
            s.pop();
            this.cracks(hurt, x - 1.005F, 0, z - 0.805F, x + 1.005F, 0.305F, z + 0.805F);
        } else {
            s.box(stone, light, x - 0.6F, 0, z - 0.6F, x + 0.6F, 1.1F, z + 0.6F);
            s.box(wool, light, x - 0.62F, 0.72F, z - 0.62F, x + 0.62F, 0.96F, z + 0.62F);
            s.box(stone, light, x - 0.7F, 1.1F, z - 0.7F, x + 0.7F, 1.3F, z + 0.7F);
            for (int k = 0; k < 4; k++) {
                float px = x + (k % 2 == 0 ? -0.54F : 0.54F), pz = z + (k < 2 ? -0.54F : 0.54F);
                s.box(stone, light, px - 0.16F, 1.3F, pz - 0.16F, px + 0.16F, 1.52F, pz + 0.16F);
            }
            s.push().move(x, 1.3F, z);
            Troops.crystal(s, this.time + index, 1, 0.9F, 0.52F);
            s.pop();
            this.cracks(hurt, x - 0.625F, 0, z - 0.625F, x + 0.625F, 1.1F, z + 0.625F);
        }
        s.wash = 0;
        if (hurt > 0.5F && (int)(this.time * 60 + index * 17) % 24 == 0) this.sparks.smoke(x, 1.3F, z, 1, 0.3F);
    }

    private void cracks(float hurt, float x0, float y0, float z0, float x1, float y1, float z1) {
        int n = (int)(hurt * 10) - 1;
        if (n < 0) return;
        Scene3D.Tex t = Mc.block("destroy_stage_" + Math.min(9, n));
        this.s.fade = 0.7F;
        this.s.box(t, t, t, 1, Scene3D.BLEND, x0, y0, z0, x1, y1, z1, 16);
        this.s.fade = 1;
    }

    private void you(CardBattle b, Ending end) {
        Skin skin = this.player != null ? this.player : Skin.plain();
        boolean won = end != null && b.winner == this.me, lost = end != null && b.winner == 1 - this.me;
        Skin.Pose p = won ? Skin.Pose.jump((this.time * 1.6F) % 1) : Skin.Pose.idle(this.time, won);
        if (lost) p.topple = Math.min(1, this.overFor * 2) * PI / 2;
        this.s.shadow(1.62F, 0.03F, 1.2F, 0.3F);
        skin.draw(this.s, p, 1.62F, 0.02F, 1.2F, won ? PI : -0.3F, 1.25F, 1, Mc.item("iron_sword"));
    }

    private void unit(CardBattle b, CardBattle.Unit u, float dt) {
        Walker w = this.walkers.computeIfAbsent(u.id, i -> new Walker());
        float x = this.wx(u.x), z = this.wz(u.y);
        if (!w.known) {
            w.known = true;
            w.x = x;
            w.z = z;
            w.yaw = u.side == this.me ? 0 : PI;
        }
        float dx = x - w.x, dz = z - w.z, d = (float)Math.hypot(dx, dz);
        // the rules move in steps of a twentieth of a second; glide between them
        float k = Math.min(1, dt * 16);
        w.x += dx * k;
        w.z += dz * k;
        boolean busy = u.attackAnim > 0 || u.stun > 0 || u.deploy > 0;
        w.moving += ((d > 0.012F && !busy ? 1 : 0) - w.moving) * Math.min(1, dt * 9);
        w.walk += dt * (6 + u.card.speed() * 6) * w.moving;
        float want = w.yaw;
        if (u.target instanceof CardBattle.Unit o) want = (float)Math.atan2(this.wx(o.x) - x, this.wz(o.y) - z);
        else if (u.target instanceof CardBattle.Tower o && d < 0.02F) want = (float)Math.atan2(this.wx(o.x) - x, this.wz(o.y) - z);
        else if (d > 0.012F) want = (float)Math.atan2(dx, dz);
        float turn = (float)Math.atan2(Math.sin(want - w.yaw), Math.cos(want - w.yaw));
        w.yaw += turn * Math.min(1, dt * 10);
        if (u.attackAnim > w.lastAnim) w.swing = 0.001F;
        w.lastAnim = u.attackAnim;
        if (w.swing > 0) {
            w.swing += dt / 0.36F;
            if (w.swing >= 1) w.swing = 0;
        }
        String id = u.card.id();
        boolean mine = u.side == this.me;
        float drop = Math.max(0, u.deploy - 0.6F) * 4, up = u.flying() ? 0.75F + 0.06F * (float)Math.sin(this.time * 2.4F + u.id) : 0;
        if (u.deploy < 0.6F && !w.landed) {
            w.landed = true;
            this.sparks.poof(w.x, 0.2F, w.z, u.radius() > 0.5F ? 12 : 5, u.radius());
        }
        float r = u.radius() * 1.15F;
        this.ring(w.x, 0.035F, w.z, r, mine ? 0xFF5C7CFF : 0xFFFF4040);
        this.s.shadow(w.x, 0.03F, w.z, r);
        Mob.Act a = new Mob.Act();
        a.time = this.time + u.id * 0.37F;
        a.walk = w.walk;
        a.speed = u.stun > 0 ? 0 : w.moving * 0.8F;
        a.swing = w.swing;
        if (u.stun > 0) a.time = u.id;
        if (u.hitFlash > 0) this.s.wash = 0x70FF0000;
        if (id.equals("serpent")) {
            this.serpent(w, a);
        } else {
            this.s.push().move(w.x, 0.02F + drop + up, w.z).turn(1, w.yaw + (u.building() ? 0 : PI));
            Troops.draw(this.s, id, a, 1);
            this.s.pop();
        }
        this.s.wash = 0;
        if (id.equals("jetpack") && (int)(this.time * 60 + u.id * 7) % 5 == 0) this.sparks.puff("flame", w.x - (float)Math.sin(w.yaw) * 0.15F, up + 0.2F, w.z - (float)Math.cos(w.yaw) * 0.15F, 1, 0.08F, 0.1F, -1.2F, 0.4F, 0.16F, 0xFFFFFF, true);
        if (u.stun <= 0) {
            w.iced = false;
        } else if (w.iced) {
            float e = Math.max(0.36F, u.radius() * 1.05F), tall = Troops.tall(id) + 0.1F;
            this.s.box(Mc.block("ice"), Mc.block("ice"), Mc.block("ice"), 1, Scene3D.BLEND, w.x - e, 0.02F + up, w.z - e, w.x + e, up + tall, w.z + e, 16);
        } else if ((int)(this.time * 60 + u.id * 11) % 9 == 0) {
            this.sparks.puff("spark_*8", w.x, up + 0.7F, w.z, 1, 0.3F, 0.3F, 0.4F, 0.4F, 0.2F, 0xCFE4FF, true);
        }
    }

    private void serpent(Walker w, Mob.Act a) {
        if (w.trail.isEmpty()) for (int i = 0; i < 30; i++) w.trail.add(new float[]{w.x - (float)Math.sin(w.yaw) * i * 0.11F, w.z - (float)Math.cos(w.yaw) * i * 0.11F});
        float[] last = w.trail.get(0);
        if (Math.hypot(last[0] - w.x, last[1] - w.z) > 0.1F) {
            w.trail.add(0, new float[]{w.x, w.z});
            if (w.trail.size() > 34) w.trail.remove(w.trail.size() - 1);
        }
        this.serpentAt(w.trail, w.x, w.z, w.yaw, a);
    }

    private void serpentAt(List<float[]> trail, float x, float z, float yaw, Mob.Act a) {
        float[][] rings = new float[7][];
        rings[0] = new float[]{x, z};
        for (int i = 1; i < 7; i++) {
            float[] t = trail.get(Math.min(trail.size() - 1, i * 4 - 1));
            rings[i] = new float[]{t[0], t[1]};
        }
        this.s.push().move(0, 0.02F, 0);
        Troops.serpent(this.s, rings, yaw + PI, a, 1);
        this.s.pop();
    }

    private void dying(float dt) {
        for (Iterator<Fallen> it = this.fallen.iterator(); it.hasNext(); ) {
            Fallen g = it.next();
            g.t += dt;
            Cards.Card card = Cards.card(g.id);
            boolean block = card != null && card.speed() == 0;
            if (g.t > 0.5F || block) {
                if (block) this.sparks.crumbs(Mc.block(g.id.equals("burrow") ? "red_mushroom_block" : "cobblestone"), g.x, 0.5F, g.z, 26, 0.4F, 4);
                this.sparks.poof(g.x, g.y + 0.3F, g.z, card != null && card.hp() >= 1500 ? 22 : 9, card != null && card.hp() >= 1500 ? 0.7F : 0.3F);
                it.remove();
                continue;
            }
            Mob.Act a = new Mob.Act();
            a.time = g.t;
            this.s.wash = 0x59FF0000;
            if (g.id.equals("serpent") && !g.trail.isEmpty()) {
                this.serpentAt(g.trail, g.x, g.z, g.yaw, a);
            } else {
                float over = Math.min(1, (float)Math.sqrt(g.t / 0.45F * 1.6F)) * PI / 2;
                this.s.push().move(g.x, 0.02F + g.y * Math.max(0, 1 - g.t * 2), g.z).turn(1, g.yaw + PI).turn(2, over);
                Troops.draw(this.s, g.id, a, 1);
                this.s.pop();
            }
            this.s.wash = 0;
        }
    }

    private static final Map<Integer, Scene3D.Tex> RINGS = new HashMap<>();

    private void ring(float x, float y, float z, float r, int col) {
        Scene3D.Tex t = RINGS.computeIfAbsent(col, k -> {
            int[] p = new int[256];
            for (int i = 0; i < 256; i++) {
                double d = Math.hypot(i % 16 - 7.5, i / 16 - 7.5);
                p[i] = d < 8 && d > 6.3 ? k : 0;
            }
            return new Scene3D.Tex(p, 16, 16);
        });
        this.s.flat(t, 1, Scene3D.BLEND, x - r, y, z - r, x + r, z + r);
    }

    private void aim(CardBattle b) {
        if (this.slot < 0 || this.slot >= b.hands.get(this.me).size()) return;
        Cards.Card card = Cards.card(b.hands.get(this.me).get(this.slot));
        if (card == null) return;
        Scene3D s = this.s;
        if (card.kind() == Cards.Kind.UNIT) {
            Scene3D.Tex red = Mc.flat(0x48FF2020);
            for (int r = 0; r <= 15; r++) {
                for (int i = -4; i <= 4; i++) {
                    float fx = this.me == 1 ? 4.5F - i : i + 4.5F, fy = this.me == 1 ? Math.max(0.4F, Math.min(14.6F, r)) : 15 - Math.max(0.4F, Math.min(14.6F, r));
                    if (!b.canDeploy(this.me, card, fx, fy) && r != 7 && r != 8) s.flat(red, 1, Scene3D.BLEND, i - 0.5F, 0.02F, r - 0.5F, i + 0.5F, r + 0.5F);
                }
            }
        }
        float ax = this.dragging ? this.dragX : this.mouseX, ay = this.dragging ? this.dragY : this.mouseY;
        if (ay < 26 || ay > HAND_Y - 6) return;
        float[] g = s.ground(ax, ay);
        if (g == null) return;
        float x = Math.max(-4.2F, Math.min(4.2F, g[0])), z = g[1];
        float fx = this.me == 1 ? 4.5F - x : x + 4.5F, fy = this.me == 1 ? z : 15 - z;
        boolean ok = b.canDeploy(this.me, card, fx, fy) && b.mana[this.me] >= card.cost();
        float r = card.kind() == Cards.Kind.SPELL ? card.radius() : Math.max(0.5F, card.range());
        this.dots(x, z, r, ok ? 0xFFFFFF : 0xFF4040, 0);
        if (card.kind() == Cards.Kind.UNIT) {
            int n = card.count();
            Mob.Act a = new Mob.Act();
            for (int i = 0; i < n; i++) {
                double at = Math.PI * 2 * i / n;
                float o = n == 1 ? 0 : 0.45F;
                a.time = this.time;
                if (!ok) s.wash = 0x90FF2020;
                s.push().move(x + (float)Math.cos(at) * o, 0.1F + (card.flying() ? 0.75F : 0), z + (float)Math.sin(at) * o).turn(1, card.speed() == 0 ? 0 : PI);
                Troops.draw(s, card.id(), a, 0.8F);
                s.pop();
                s.wash = 0;
            }
        }
    }

    private void dots(float x, float z, float r, int tint, float spin) {
        int n = Math.max(14, Math.round(r * 13));
        Scene3D.Tex t = Mc.tex("particle/generic_3");
        this.s.tint = tint;
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n + spin;
            this.s.card(t, 1, Scene3D.BRIGHT, x + (float)Math.cos(a) * r, 0.12F, z + (float)Math.sin(a) * r, 0.17F, 0.17F);
        }
        this.s.tint = 0xFFFFFF;
    }

    private void shots(CardBattle b) {
        Scene3D s = this.s;
        for (CardBattle.Fx f : b.fx) {
            float age = (b.time - f.at()) / 0.35F;
            float x0 = this.wx(f.x0()), z0 = this.wz(f.y0()), x1 = this.wx(f.x1()), z1 = this.wz(f.y1());
            if (f.kind() <= 1) {
                if ("spire".equals(f.by())) {
                    if (age < 0.5F) this.ray(x0, 1.85F, z0, x1, 0.55F, z1);
                    continue;
                }
                float k = Math.min(1, age * 1.7F + 0.12F);
                if (k < 1) this.shot(f.by(), x0, z0, x1, z1, k);
            } else if (f.kind() <= 4 && age < 0.6F) {
                boolean storm = "storm".equals(f.by());
                if (storm || "tesla".equals(f.by())) {
                    Cards.Card card = Cards.card(f.by());
                    float r = card == null ? 2 : card.radius();
                    for (int j = 0; j < (storm ? 5 : 1); j++) {
                        float ox = storm ? (Mc.hash(j, 4, 9) % 100 / 50F - 1) * r * 0.7F : 0, oz = storm ? (Mc.hash(j, 5, 9) % 100 / 50F - 1) * r * 0.7F : 0;
                        this.lightning(x1 + ox, z1 + oz, j + (int)(f.at() * 20));
                    }
                }
            }
        }
        for (CardBattle.Spell sp : b.spells) {
            float x = this.wx(sp.x), z = this.wz(sp.y), left = Math.max(0, sp.wait / 0.6F), r = sp.card.radius();
            String id = sp.card.id();
            this.dots(x, z, r, sp.side == this.me ? 0x5C7CFF : 0xFF4040, -this.time * 2);
            int n = "starfall".equals(id) ? 7 : 1;
            for (int i = 0; i < n; i++) {
                float ox = n == 1 ? 0 : (Mc.hash(i, 1, 3) % 100 / 50F - 1) * r * 0.75F, oz = n == 1 ? 0 : (Mc.hash(i, 2, 3) % 100 / 50F - 1) * r * 0.75F;
                float px = x + ox - left * 1.5F, py = 0.4F + left * (8 + i), pz = z + oz + left;
                s.push().move(px, py, pz);
                if ("reactor".equals(id)) {
                    if ((int)(this.time * 12) % 2 == 0) s.wash = 0xA0FFFFFF;
                    s.scale(1.1F).move(-0.5F, 0, -0.5F);
                    s.cube(Mc.block("tnt_top"), Mc.block("tnt_side"), Mc.block("tnt_bottom"), 1, 0, 0, 0);
                    s.wash = 0;
                } else if ("storm".equals(id)) {
                    s.turn(2, -2.3F);
                    s.item(Troops.sign(id), 1, Scene3D.NORMAL, 1.3F);
                } else {
                    s.turn(1, this.time * 6);
                    s.item(Troops.sign(id), 1, Scene3D.BRIGHT, n > 1 ? 0.6F : 0.95F);
                }
                s.pop();
                if ("blaze_bolt".equals(id) && (int)(this.time * 60) % 2 == 0) this.sparks.puff("flame", px, py, pz, 2, 0.15F, 0.2F, 0.4F, 0.5F, 0.26F, 0xFFFFFF, true);
                if (n > 1 && (int)(this.time * 60 + i) % 4 == 0) this.sparks.puff("spark_*8", px, py, pz, 1, 0.05F, 0.1F, 0.2F, 0.5F, 0.22F, 0xFFF9C4, true);
            }
        }
    }

    private void shot(String by, float x0, float z0, float x1, float z1, float k) {
        Scene3D s = this.s;
        boolean lob = "brewer".equals(by) || "flower_mage".equals(by), bolt = "archers".equals(by) || "ballista".equals(by) || "jetpack".equals(by);
        float dist = (float)Math.hypot(x1 - x0, z1 - z0), from = "heart".equals(by) ? 1.2F : "jetpack".equals(by) || "dragon".equals(by) ? 1.1F : 0.8F;
        float x = x0 + (x1 - x0) * k, z = z0 + (z1 - z0) * k, y = from + (0.5F - from) * k + (lob ? 1.8F : bolt ? 0.4F : 0) * dist * 0.35F * k * (1 - k) * 4 * 0.4F;
        if (bolt) {
            Scene3D.Tex t = Mc.part("entity/projectiles/arrow", 32, 0, 0, 16, 5);
            float l = "ballista".equals(by) ? 0.42F : 0.32F, w = l * 0.32F;
            s.push().move(x, y, z).turn(1, (float)Math.atan2(x1 - x0, z1 - z0)).turn(0, (k - 0.35F) * 0.5F);
            s.quad(t, 1, Scene3D.NORMAL, new float[]{-w, 0, -l, -w, 0, l, w, 0, l, w, 0, -l}, 0, 0, 1, 1);
            s.quad(t, 0.8F, Scene3D.NORMAL, new float[]{0, w, -l, 0, w, l, 0, -w, l, 0, -w, -l}, 0, 0, 1, 1);
            s.pop();
            return;
        }
        Scene3D.Tex t = switch (by) {
            case "brewer" -> Mc.potion(0xFF7FE05A);
            case "flower_mage" -> Mc.block("allium");
            case "drones" -> Mc.item("amethyst_shard");
            case "dragon" -> Mc.tex("entity/enderdragon/dragon_fireball");
            case "wraith" -> Mc.item("wind_charge");
            case "wisps" -> Mc.tex("particle/note");
            default -> Mc.item("fire_charge");
        };
        float size = switch (by) {
            case "dragon" -> 0.85F;
            case "heart", "brewer", "flower_mage" -> 0.6F;
            case "wisps" -> 0.36F;
            default -> 0.42F;
        };
        if (by.equals("wisps")) s.tint = 0x6FD8FF;
        s.card(t, 1, Scene3D.BRIGHT, x, y, z, size, size);
        s.tint = 0xFFFFFF;
        if ((int)(this.time * 60) % 3 != 0) return;
        if (by.equals("heart")) this.sparks.puff("flame", x, y, z, 1, 0.05F, 0.1F, 0.1F, 0.35F, 0.18F, 0xFFFFFF, true);
        if (by.equals("dragon")) this.sparks.puff("generic_*8", x, y, z, 2, 0.15F, 0.1F, 0.1F, 0.6F, 0.24F, 0xC040E0, true);
        if (by.equals("flower_mage")) this.sparks.puff("cherry_4", x, y, z, 2, 0.1F, 0.3F, 0, 0.6F, 0.16F, 0xFFFFFF, true);
    }

    private void ray(float x0, float y0, float z0, float x1, float y1, float z1) {
        Scene3D s = this.s;
        Scene3D.Tex t = Mc.tex("entity/end_crystal/end_crystal_beam");
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0, flat = (float)Math.hypot(dx, dz), l = (float)Math.hypot(flat, dy), v = -this.time * 3, r = 0.055F;
        s.push().move(x0, y0, z0).turn(1, (float)Math.atan2(dx, dz)).turn(0, -(float)Math.atan2(dy, flat));
        for (int k = 0; k < 4; k++) {
            s.turn(2, PI / 2);
            s.quad(t, 1, Scene3D.BRIGHT, new float[]{-r, r, 0, r, r, 0, r * 0.4F, r * 0.4F, l, -r * 0.4F, r * 0.4F, l}, 0, v, 1, v + l);
        }
        s.pop();
    }

    private void lightning(float x, float z, int seed) {
        for (int layer = 0; layer < 3; layer++) {
            float px = x, pz = z, r = 0.05F + layer * 0.06F;
            Scene3D.Tex t = Mc.flat(layer == 0 ? 0xF0FFFFFF : layer == 1 ? 0x70C8D4FF : 0x38A0B4FF);
            for (int i = 0; i < 9; i++) {
                float nx = x + (Mc.hash(i, seed, 7) % 100 / 100F - 0.5F) * 1.1F, nz = z + (Mc.hash(i, seed, 8) % 100 / 100F - 0.5F) * 0.6F, y0 = i * 0.8F, y1 = y0 + 0.8F;
                this.s.quad(t, 1, Scene3D.BLEND, new float[]{nx - r, y1, nz, nx + r, y1, nz, px + r, y0, pz, px - r, y0, pz}, 0, 0, 1, 1);
                this.s.quad(t, 1, Scene3D.BLEND, new float[]{nx, y1, nz - r, nx, y1, nz + r, px, y0, pz + r, px, y0, pz - r}, 0, 0, 1, 1);
                px = nx;
                pz = nz;
            }
        }
    }

    private void over(Canvas c, CardBattle b) {
        for (CardBattle.Tower t : b.towers) {
            if (!t.alive()) continue;
            boolean low = t.core && t.side == this.me;
            float[] p = this.s.where(this.wx(t.x), low ? 0 : t.core ? 1.9F : 2.45F, this.wz(t.y) - (low ? 1.05F : 0));
            if (p == null) continue;
            float w = t.core ? 26 : 20, x = Math.round(p[0] - w / 2), y = Math.max(37, Math.round(p[1] - 5));
            Ui.bossBar(c, t.side == this.me ? "blue" : "red", x, y, w, (float)t.hp / t.maxHp);
            c.textMid(String.valueOf(t.hp), x + w / 2, y - 5.5F, 4.67F, 0xFFFFFFFF);
        }
        for (CardBattle.Unit u : b.units) {
            if (u.hp >= u.maxHp && !u.building()) continue;
            Walker w = this.walkers.get(u.id);
            if (w == null) continue;
            float[] p = this.s.where(w.x, Troops.tall(u.card.id()) + (u.flying() ? 0.95F : 0.2F), w.z);
            if (p != null) this.bar(c, p[0], p[1] - 1.5F, u.radius() > 0.5F ? 14 : 9, u.hp / u.maxHp, u.side == this.me ? YOU : THEM);
        }
        float pull = this.me == 1 ? -b.beaconPull : b.beaconPull;
        if (Math.abs(pull) > 0.02F && Math.abs(pull) < 0.99F) {
            float[] p = this.s.where(0, 0, 6.7F);
            if (p != null) this.bar(c, p[0], p[1], 20, Math.abs(pull), pull > 0 ? YOU : THEM);
        }
    }

    private void bar(Canvas c, float x, float y, float w, float part, int col) {
        x = Math.round(x - w / 2);
        y = Math.round(y * c.k) / c.k;
        c.rect(x - 0.67F, y - 0.67F, w + 1.33F, 3.33F, 0xFF000000);
        c.rect(x, y, w * Math.max(0.06F, Math.min(1, part)), 2, col);
    }

    private void top(Canvas c, CardBattle b, String them) {
        c.rect(0, 0, c.width, 34, 0x90000000);
        int tl = (int)Math.ceil(b.timeLeft());
        String clock = b.storm() ? "Storm" : tl / 60 + ":" + String.format("%02d", tl % 60);
        int col = b.storm() || tl <= 10 ? Ui.RED : b.doubleMana() ? Ui.GOLD : 0xFFFFFFFF;
        float mid = c.width / 2;
        c.textMid(clock, mid, 16, 9.33F, col);
        if (b.doubleMana()) c.textMid(b.storm() ? "Last tower wins" : "Double XP", mid, 27.5F, 4.67F, col);
        for (int side = 0; side < 2; side++) {
            boolean mine = side == 1;
            int n = b.flames(mine ? this.me : 1 - this.me);
            for (int i = 0; i < 3; i++) {
                c.tint(i < n ? 0xFFFFFFFF : 0xFF383838);
                c.pic(Mc.item("blaze_powder"), mine ? c.width - 13 - i * 11 : 3 + i * 11, 14, 10.67F, 10.67F);
            }
        }
        c.tint(0xFFFFFFFF);
        c.text(fit(c, them, 48), 4, 27, 4.67F, THEM);
        c.text("You", c.width - 4 - c.textWidth("You", 4.67F), 27, 4.67F, YOU);
    }

    private static String fit(Canvas c, String s, float w) {
        while (s.length() > 1 && c.textWidth(s, 4.67F) > w) s = s.substring(0, s.length() - 1);
        return s;
    }

    private void hand(Canvas c, CardBattle b, float dt) {
        Ui.window(c, 0, HAND_Y - 6, c.width, c.height - HAND_Y + 12);
        List<String> hand = b.hands.get(this.me);
        float mana = b.mana[this.me];
        for (int i = 0; i < hand.size() && i < 4; i++) {
            Cards.Card card = Cards.card(hand.get(i));
            if (card == null) continue;
            boolean held = this.slot == i;
            this.lift[i] += ((held ? 1 : 0) - this.lift[i]) * Math.min(1, dt * 16);
            float y = HAND_Y - Math.round(this.lift[i] * 4);
            Troops.card(c, card, cardX(i), y, CARD_W, CARD_H, Math.min(1, mana / card.cost()), held, 0);
            if (held && this.dragging && this.dragY < HAND_Y - 6) c.rect(cardX(i) + 1, y + 1, CARD_W - 2, CARD_H - 2, 0xA08B8B8B);
        }
        String next = b.nextCard(this.me);
        if (next != null && Cards.card(next) != null) {
            c.text("Next", 4.5F, HAND_Y + 1, 4.67F, Ui.INK, false);
            Troops.card(c, Cards.card(next), 4, HAND_Y + 8, 18, 22, 1, false, 0);
        }
        if (this.slot >= 0 && this.slot < hand.size()) {
            Cards.Card card = Cards.card(hand.get(this.slot));
            if (card != null && !(this.dragging && this.dragY < HAND_Y - 6)) {
                float w = c.textWidth(card.name(), 7);
                Ui.shade(c, c.width / 2 - w / 2 - 2, HAND_Y - 20, w + 4, 11);
                c.textMid(card.name(), c.width / 2, HAND_Y - 18, 7, Troops.rarity(card.rarity()));
            }
        }
        float y = HAND_Y + CARD_H + 6;
        Ui.xpBar(c, 21, y, c.width - 26, mana / 10);
        c.label(String.valueOf((int)mana), 11, y - 3, 9.33F, b.beaconOwner == this.me ? Ui.AQUA : Ui.GREEN);
    }

    private void words(Canvas c, float dt) {
        if (this.sayFor <= 0) return;
        this.sayFor -= dt;
        float al = Math.min(1, Math.min((2.2F - this.sayFor) * 6, this.sayFor * 2.5F)), size = c.textWidth(this.say, 14) < c.width - 6 ? 14 : c.textWidth(this.say, 9.33F) < c.width - 4 ? 9.33F : 7;
        if (al > 0.03F) c.textMid(this.say, c.width / 2, 92, size, Canvas.alpha(this.sayColor, al));
    }

    private void ending(Canvas c, CardBattle b, Ending e) {
        float mid = c.width / 2;
        boolean lost = b.winner == 1 - this.me;
        c.rect(0, 0, c.width, c.height, lost ? 0x60500000 : 0xA0101010, lost ? 0xA0803030 : 0xC0101010);
        c.textMid(e.title, mid, 78, c.textWidth(e.title, 14) < c.width - 8 ? 14 : 9.33F, e.color);
        for (int i = 0; i < 3; i++) {
            boolean on = i < b.flames(this.me) && this.overFor > 1.2F + i * 0.25F;
            c.tint(on ? 0xFFFFFFFF : 0xFF383838);
            c.pic(Mc.item("blaze_powder"), mid - 32 + i * 21.33F, 100, 21.33F, 21.33F);
        }
        c.tint(0xFFFFFFFF);
        c.textMid(e.line, mid, 129, c.textWidth(e.line, 7) < c.width - 8 ? 7 : 4.67F, 0xFFFFFFFF);
        if (e.coins > 0) {
            String s = "+" + e.coins + " coins";
            float w = c.textWidth(s, 7) + 13, x = mid - w / 2;
            c.pic(Mc.item("gold_nugget"), x - 2, 145, 12, 12);
            c.text(s, x + 12, 148, 7, Ui.GOLD);
        }
        boolean on = this.overFor > 2;
        Ui.button(c, 20, END_Y, 100, 20, e.left, this.overButton(END_Y), on);
        if (e.right != null) Ui.button(c, 20, END_Y + 24, 100, 20, e.right, this.overButton(END_Y + 24), on);
    }

    private boolean overButton(float top) {
        return this.mouseX >= 20 && this.mouseX < 120 && this.mouseY >= top && this.mouseY < top + 20;
    }
}
