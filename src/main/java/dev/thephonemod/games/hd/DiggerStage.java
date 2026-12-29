package dev.thephonemod.games.hd;

import dev.thephonemod.games.Digger;
import java.util.Locale;

public final class DiggerStage extends Stage {
    private static final float PI = (float)Math.PI, SCENE = 134, LIST = 156, END = 281, ROW = 24;
    private static final String[][] ROCKS = {
        {"stone", "andesite", "cobblestone", "coal_ore", "iron_ore", "gold_ore", "lapis_ore", "emerald_ore", "diamond_ore"},
        {"deepslate", "tuff", "cobbled_deepslate", "deepslate_iron_ore", "deepslate_gold_ore", "deepslate_redstone_ore", "deepslate_lapis_ore", "deepslate_emerald_ore", "deepslate_diamond_ore"},
        {"netherrack", "blackstone", "nether_bricks", "nether_gold_ore", "nether_quartz_ore", "nether_gold_ore", "nether_quartz_ore", "gilded_blackstone", "ancient_debris_side"},
        {"end_stone", "end_stone", "end_stone_bricks", "purpur_block", "amethyst_block", "crying_obsidian", "amethyst_block", "crying_obsidian", "budding_amethyst"},
    };
    private static final String[][] DROPS = {
        {"coal", "raw_iron", "raw_gold", "lapis_lazuli", "emerald", "diamond"},
        {"raw_iron", "raw_gold", "redstone", "lapis_lazuli", "emerald", "diamond"},
        {"gold_nugget", "quartz", "gold_nugget", "quartz", "gold_nugget", "netherite_scrap"},
        {"chorus_fruit", "amethyst_shard", "ender_pearl", "amethyst_shard", "ender_pearl", "amethyst_shard"},
    };
    private static final String[] PICKS = {"wooden", "stone", "iron", "golden", "diamond", "netherite"};
    private static final int[] RARE = {0xFFB8D8FF, 0xFFB070FF, 0xFFFFB060, 0xFFFF6060};
    private static final String[] TABS = {"Miners", "Picks", "Relics"};

    private static final class Thing {
        Scene3D.Tex look;
        float x, y, z, vx, vy, vz, t;
    }

    private static final class Word {
        String s;
        float x, y, t;
    }

    private final Scene3D s = new Scene3D();
    private final Sparks sparks = new Sparks();
    private final java.util.List<Thing> things = new java.util.ArrayList<>();
    private final java.util.List<Word> words = new java.util.ArrayList<>();
    private int tab, hits, block = 3;
    private float swing = 1, scroll, most, pressY = -1, lastY, moved, cart, shake;
    private boolean sure;

    public DiggerStage(Phone phone) {
        super(phone);
    }

    @Override
    public String disc() {
        return "relic";
    }

    @Override
    public boolean busy() {
        return false;
    }

    private static int depth() {
        return Digger.total < 1e5 ? 0 : Digger.total < 1e8 ? 1 : Digger.total < 1e12 ? 2 : 3;
    }

    @Override
    public void press(float x, float y) {
        this.pressY = y;
        this.lastY = y;
        this.moved = 0;
        if (y < 36 && (x < 24 || onMusic(x, y)) || y >= SCENE) return;
        if (Digger.luckyUntil != 0) {
            float[] at = this.lucky();
            if (Math.hypot(x - at[0], y - at[1]) < 14) {
                String got = Digger.catchLucky();
                if (got != null) this.phone.toast(got);
                this.sparks.happy(0, 1.8F, 0.5F, 18, 1);
                this.phone.sound("great");
                return;
            }
        }
        this.dig(x, y);
    }

    private void dig(float x, float y) {
        double worth = Digger.tapValue();
        Digger.tap();
        this.swing = 0;
        String[] rock = ROCKS[depth()];
        Scene3D.Tex t = Mc.block(rock[this.block]);
        this.sparks.crumbs(t, 0, 1, -0.1F, 5, 0.4F, 1.4F);
        this.phone.sound("dig");
        if (++this.hits >= 10) {
            this.hits = 0;
            this.shake = 1;
            this.sparks.crumbs(t, 0, 1, 0.2F, 34, 0.7F, 2.2F);
            for (int i = 0; i < 4; i++) {
                Thing o = new Thing();
                o.look = Mc.item(DROPS[depth()][this.block - 3]);
                o.x = 0.3F * (i - 1.5F); o.y = 1; o.z = -0.2F;
                o.vx = (i - 1.5F) * 0.9F + this.sparks.random.nextFloat() * 0.6F - 0.3F; o.vy = 2.5F + this.sparks.random.nextFloat() * 1.6F; o.vz = -0.8F - this.sparks.random.nextFloat();
                this.things.add(o);
            }
            int r = this.sparks.random.nextInt(100);
            this.block = r < 28 ? 3 : r < 52 ? 4 : r < 70 ? 5 : r < 83 ? 6 : r < 93 ? 7 : 8;
            this.phone.sound("break");
        }
        if (this.words.size() > 18) return;
        Word w = new Word();
        w.s = "+" + Digger.format(worth);
        w.x = Math.max(24, Math.min(W - 24, x + this.sparks.random.nextFloat() * 24 - 12));
        w.y = Math.max(58, y - 6);
        this.words.add(w);
    }

    @Override
    public void drag(float x, float y) {
        if (this.pressY < LIST) return;
        this.scroll -= y - this.lastY;
        this.moved += Math.abs(y - this.lastY);
        this.lastY = y;
        this.keep();
    }

    @Override
    public void wheel(float amount) {
        this.scroll -= amount * 14;
        this.keep();
    }

    private void keep() {
        this.scroll = Math.max(0, Math.min(this.most, this.scroll));
    }

    @Override
    public void release(float x, float y) {
        float from = this.pressY;
        this.pressY = -1;
        if (from < 36 && onMusic(x, y)) {
            switchMusic(this.phone, this.disc());
            return;
        }
        if (onBack(x, y) && from < 36) {
            Digger.save();
            this.phone.back();
            return;
        }
        if (this.moved > 4 || from < SCENE) return;
        for (int i = 0; i < 3; i++) {
            if (in(x, y, 5 + i * 44, SCENE + 5, 42, 15)) {
                this.tab = i;
                this.scroll = 0;
                this.sure = false;
                this.phone.sound("tap");
                return;
            }
        }
        if (y < LIST || y >= END || x > W - 12) return;
        float at = y - LIST + this.scroll;
        if (this.tab == 0) {
            int i = (int)(at / ROW);
            if (i < this.shown() && i < Digger.MINERS.length && (i == 0 || Digger.owned[i - 1] > 0 || Digger.owned[i] > 0)) this.bought(Digger.buy(i));
        } else if (this.tab == 1) {
            if ((int)(at / ROW) + 1 == Digger.pick + 1) this.bought(Digger.buyPick());
        } else if (at >= 26 && at < 50) {
            this.descend();
        } else if (at >= this.heartAt() && at < this.heartAt() + 26 && !Digger.heart) {
            if (Digger.buyHeart()) {
                this.phone.toast("You reached the Heart of the World!");
                this.phone.sound("win");
            } else {
                this.phone.toast("You need " + Digger.format(Digger.HEART_COST - Digger.gems) + " more gems");
            }
        }
    }

    private void bought(boolean yes) {
        if (yes) this.phone.sound("good");
        else this.phone.toast("Not enough gems yet");
    }

    private void descend() {
        if (Digger.relicsToGain() <= 0) {
            this.sure = false;
            this.phone.toast(Digger.total < Digger.DESCEND_AT ? "Dig deeper first" : "No new relics yet");
        } else if (!this.sure) {
            this.sure = true;
        } else {
            this.sure = false;
            long got = Digger.descend();
            if (got <= 0) return;
            this.phone.toast("Descended! +" + String.format(Locale.ROOT, "%,d", got) + " relics");
            this.phone.sound("boom");
            this.tab = 0;
            this.scroll = 0;
        }
    }

    @Override
    public boolean key(int code) {
        if (code != SPACE) return false;
        this.dig(W / 2F, 90);
        return true;
    }

    @Override
    public void draw(Canvas c, float dt, boolean running) {
        Digger.open();
        if (Digger.welcome != null) {
            this.phone.toast(Digger.welcome);
            Digger.welcome = null;
        }
        this.time += dt;
        this.swing = Math.min(1, this.swing + dt * 4.5F);
        this.shake = Math.max(0, this.shake - dt * 5);
        c.rect(0, 0, W, H, 0xFF000000);
        c.clip(0, 0, W, SCENE + 4);
        this.mine(c, dt);
        c.noClip();
        this.numbers(c, dt);
        Ui.window(c, 0, SCENE, W, H - SCENE + 6);
        for (int i = 0; i < 3; i++) {
            Ui.button(c, 5 + i * 44, SCENE + 5, 42, 15, TABS[i], this.tab == i || this.hot(5 + i * 44, SCENE + 5, 42, 15), true);
            if (i == 2 && Digger.relicsToGain() > 0) c.pic(Mc.item("echo_shard"), 5 + i * 44 + 34, SCENE + 2, 9, 9);
        }
        float tall = this.tab == 0 ? this.shown() * ROW : this.tab == 1 ? (Digger.PICKS.length - 1) * ROW + 22 : this.heartAt() + 40;
        this.most = Math.max(0, tall - (END - LIST));
        this.keep();
        Ui.well(c, 4, LIST - 1, W - 8, END - LIST + 2);
        c.clip(5, LIST, W - 10, END - LIST);
        if (this.tab == 0) this.miners(c);
        else if (this.tab == 1) this.picks(c);
        else this.relics(c);
        c.noClip();
        if (this.most > 0) {
            float h = END - LIST, bar = Math.max(16, h * h / tall);
            c.rect(W - 10, LIST, 5, h, 0xFF000000);
            c.slices(Mc.tex("gui/sprites/widget/scroller"), 6, W - 10, LIST + (h - bar) * this.scroll / this.most, 5, bar, 1);
        }
    }

    private static Scene3D.Tex rock(int x, int y, int z, String[] r) {
        int k = Mc.hash(x, y, z);
        return Mc.block(k % 17 == 0 ? r[3 + k / 17 % 6] : k % 17 < 4 ? r[1] : r[0]);
    }

    private void mine(Canvas c, float dt) {
        Scene3D s = this.s;
        String[] r = ROCKS[depth()];
        s.begin(c, 62, 0.262F, 0xFF050506, 5, 13);
        float q = this.shake * this.shake * 0.05F;
        s.camera((float)Math.sin(this.time * 80) * q, 1.62F + (float)Math.cos(this.time * 71) * q, -2.9F, 0, 0.06F, 0);
        Scene3D.Tex floor = Mc.block(r[2]);
        for (int z = -3; z < 7; z++) {
            float light = 1 - Math.max(0, z) * 0.06F;
            for (int x = -3; x < 3; x++) s.side(floor, light, Scene3D.TOP, x, -1, z);
            for (int x = -3; x < 3; x++) s.side(rock(x, 4, z, r), light * 0.9F, Scene3D.BOTTOM, x, 4, z);
            for (int y = 0; y < 4; y++) {
                s.side(rock(-4, y, z, r), light, Scene3D.EAST, -4, y, z);
                s.side(rock(3, y, z, r), light, Scene3D.WEST, 3, y, z);
            }
            s.flat(Mc.block("rail"), light, Scene3D.NORMAL, 1.4F, 0.03F, z, 2.4F, z + 1);
        }
        for (int x = -3; x < 3; x++) for (int y = 0; y < 4; y++) s.side(rock(x, y, 7, r), 0.6F, Scene3D.FRONT, x, y, 7);
        Scene3D.Tex planks = Mc.block("oak_planks"), log = Mc.block("oak_log");
        for (int z = 1; z < 7; z += 4) {
            for (int k = -1; k <= 1; k += 2) s.box(log, 1, k * 2.6F - 0.15F, 0, z, k * 2.6F + 0.15F, 3.4F, z + 0.3F);
            s.box(planks, 1, -3, 3.4F, z, 3, 3.75F, z + 0.3F);
            Props.lantern(s, depth() == 0 ? "lantern" : "soul_lantern", -1.4F, 3.4F, z + 0.15F);
        }
        this.crew(dt);
        float size = 1.35F, pop = this.swing < 0.3F ? 1 - 0.05F * (float)Math.sin(this.swing / 0.3F * PI) : 1;
        s.push().move(0, 0.35F, 0.4F).scale(size * pop).move(-0.5F, 0, -0.5F);
        Scene3D.Tex t = Mc.block(r[this.block]);
        s.cube(t, 1, 0, 0, 0);
        if (this.hits > 0) {
            Scene3D.Tex crack = Mc.block("destroy_stage_" + Math.min(9, this.hits - 1));
            s.tint = 0x383838;
            s.quad(crack, 1, Scene3D.BLEND, new float[]{0, 1, -0.004F, 1, 1, -0.004F, 1, 0, -0.004F, 0, 0, -0.004F}, 0, 0, 1, 1);
            s.flat(crack, 1, Scene3D.BLEND, 0, 1.004F, 0, 1, 1);
            s.tint = 0xFFFFFF;
        }
        s.pop();
        s.box(Mc.block(r[2]), 1, -0.9F, 0, -0.3F, 0.9F, 0.35F, 1.3F);
        for (int i = this.things.size() - 1; i >= 0; i--) {
            Thing o = this.things.get(i);
            o.t += dt;
            o.vy -= 9 * dt;
            o.x += o.vx * dt; o.y += o.vy * dt; o.z += o.vz * dt;
            if (o.y < 0.25F) {
                o.y = 0.25F;
                o.vx = o.vy = o.vz = 0;
            }
            if (o.t > 1.5F) {
                this.things.remove(i);
                continue;
            }
            s.push().move(o.x, o.y + 0.05F * (float)Math.sin(o.t * 4), o.z).turn(1, o.t * 3);
            s.item(o.look, 1, Scene3D.NORMAL, 0.34F);
            s.pop();
        }
        if (Digger.luckyUntil != 0) {
            float[] g = this.luckyAt();
            s.push().move(g[0], g[1], g[2]).turn(1, this.time * 2);
            s.item(Mc.item("nether_star"), 1, Scene3D.BRIGHT, 0.7F);
            s.pop();
            if ((int)(this.time * 60) % 6 == 0) this.sparks.puff("glint", g[0], g[1], g[2], 1, 0.35F, 0.2F, 0, 0.5F, 0.16F, 0xFFFFFF, true);
        }
        this.sparks.draw(s, dt);
        this.pick();
        s.end();
    }

    private float[] luckyAt() {
        return new float[]{-1.5F + Digger.luckyX * 2.4F, 1.5F + Digger.luckyY * 1.1F + 0.08F * (float)Math.sin(this.time * 3), 0.1F};
    }

    private float[] lucky() {
        float[] g = this.luckyAt(), at = this.s.where(g[0], g[1], g[2]);
        return at == null ? new float[]{-99, -99} : at;
    }

    private void crew(float dt) {
        Scene3D s = this.s;
        if (Digger.owned[0] > 0) {
            for (int i = 0; i < Math.min(3, 1 + Digger.owned[0] / 25); i++) {
                Mob.Act a = new Mob.Act();
                a.time = this.time + i;
                float nod = (float)Math.sin(this.time * 6 + i * 2);
                float x = -2.2F, z = 0.9F + i * 1.7F;
                s.shadow(x, 0.02F, z, 0.4F);
                s.push().move(x, 0, z).turn(1, PI / 2 + 0.35F).turn(0, nod * 0.06F).scale(0.9F);
                Mob.draw(s, "villager", Mc.layers("entity/villager/villager", "entity/villager/type/plains"), a, 1);
                s.pop();
                if (nod > 0.98F) this.sparks.crumbs(Mc.block(ROCKS[depth()][0]), -2.9F, 1.1F, z, 2, 0.2F, 0.8F);
            }
        }
        if (Digger.owned[1] > 0) {
            this.cart = (this.cart + dt * 1.7F) % 13;
            String[] r = ROCKS[depth()];
            Scene3D.Tex load = Mc.block(r[3 + (int)(this.time / 7.6F) % 6]);
            Props.cart(s, 1, 1.9F, 0.05F, 7 - this.cart, load, load, load);
        }
        if (Digger.owned[6] > 0) {
            Scene3D.Tex o = Mc.block("obsidian");
            for (int y = 0; y < 4; y++) for (int x = -2; x < 2; x++) if (y == 0 || y == 3 || x == -2 || x == 1) s.cube(o, 0.8F, x, y, 5.6F);
            Scene3D.Tex p = Mc.moving("block/nether_portal", this.time, 20);
            for (int y = 1; y < 3; y++) for (int x = -1; x < 1; x++) s.side(p, 1, Scene3D.FRONT, x, y, 6);
        }
        if (Digger.owned[12] > 0) {
            Mob.Act a = new Mob.Act();
            a.time = this.time;
            a.walk = this.time * 5;
            a.speed = 0.35F;
            s.push().move(-0.9F, 0, 3.2F).turn(1, PI * 0.1F).scale(0.8F);
            Mob.draw(s, "iron_golem", Mc.tex("entity/iron_golem/iron_golem"), a, 0.9F);
            s.pop();
        }
    }

    static Scene3D.Tex pickLook(int i) {
        return i < 6 ? Mc.item(PICKS[i] + "_pickaxe") : Mc.tinted("item/iron_pickaxe", RARE[Math.min(3, i - 6)]);
    }

    private void pick() {
        Scene3D s = this.s;
        float f = this.swing, a = (float)Math.sin(Math.sqrt(f) * PI), b = (float)Math.sin(f * PI);
        s.push().move(0.92F - 0.5F * a, 0.86F + 0.22F * (float)Math.sin(Math.sqrt(f) * PI * 2) + 0.012F * (float)Math.sin(this.time * 2), -1.35F + 0.35F * b);
        s.turn(1, 0.75F - 0.3F * a).turn(2, 0.3F + 0.85F * a).turn(0, 0.5F * a);
        s.scale(-1, 1, 1);
        s.item(pickLook(Digger.pick), 1, Scene3D.NORMAL, 0.95F);
        s.pop();
    }

    private void numbers(Canvas c, float dt) {
        c.rect(0, 0, W, 40, 0xA0000000, 0x00000000);
        this.backButton(c);
        this.musicButton(c);
        String n = Digger.format(Digger.gems);
        float w = c.textWidth(n, 14) + 16, x = W / 2F - w / 2 + 4;
        c.pic(Mc.item("diamond"), x, 15, 14, 14);
        c.text(n, x + 17, 16, 14, 0xFFFFFFFF);
        if (Digger.frenzy()) {
            float left = (Digger.frenzyUntil - System.currentTimeMillis()) / (float)Digger.FRENZY_MS;
            Ui.bossBar(c, "yellow", 20, 42, 100, left);
            c.textMid("Gem rush x" + Digger.frenzyMult(), W / 2F, 32, 7, Ui.GOLD);
        } else {
            c.textMid(Digger.format(Digger.rate()) + " per second", W / 2F + 4, 32, 7, Ui.GREY);
        }
        for (int i = this.words.size() - 1; i >= 0; i--) {
            Word o = this.words.get(i);
            o.t += dt * 1.3F;
            if (o.t >= 1) this.words.remove(i);
            else c.textMid(o.s, o.x, o.y - o.t * 22, 7, Canvas.alpha(Ui.GREEN & 0xFFFFFF, Math.min(1, (1 - o.t) * 2)));
        }
    }

    private int shown() {
        int n = 1;
        while (n < Digger.MINERS.length && (Digger.owned[n - 1] > 0 || Digger.owned[n] > 0)) n++;
        return Math.min(Digger.MINERS.length, n + 1);
    }

    private float line(Canvas c, int i, boolean on) {
        float y = LIST + i * ROW - this.scroll;
        if (y > END || y + ROW < LIST) return -1;
        float w = this.most > 0 ? W - 16 : W - 10;
        boolean hot = this.hot(5, Math.max(LIST, y), w, ROW) && this.mouseY < END;
        Ui.button(c, 5, y, w, ROW - 1, null, hot && on, on);
        return y;
    }

    private void cost(Canvas c, String s, float y, boolean can) {
        float w = c.textWidth(s, 7), right = this.most > 0 ? W - 15 : W - 9;
        c.text(s, right - w, y, 7, can ? Ui.GREEN : Ui.RED);
        c.pic(Mc.item("diamond"), right - w - 9, y - 1, 8, 8);
    }

    private static void minerIcon(Canvas c, int i, float x, float y) {
        switch (i) {
            case 0 -> Ui.item(c, "iron_shovel", x, y, 16);
            case 1 -> Ui.item(c, "minecart", x, y, 16);
            case 2 -> Ui.blockItem(c, Mc.block("piston_top"), Mc.block("piston_side"), x, y, 16);
            case 3 -> Ui.blockItem(c, Mc.block("tnt_top"), Mc.block("tnt_side"), x, y, 16);
            case 4 -> Ui.blockItem(c, Mc.block("lodestone_top"), Mc.block("lodestone_side"), x, y, 16);
            case 5 -> Ui.blockItem(c, Mc.block("blast_furnace_top"), Mc.block("blast_furnace_front_on"), x, y, 16);
            case 6 -> Ui.blockItem(c, Mc.block("obsidian"), Mc.block("nether_portal"), x, y, 16);
            case 7 -> Ui.item(c, "nether_star", x, y, 16);
            case 8 -> Ui.blockItem(c, Mc.block("budding_amethyst"), Mc.block("budding_amethyst"), x, y, 16);
            case 9 -> Ui.item(c, "end_crystal", x, y, 16);
            case 10 -> Ui.item(c, "ender_eye", x, y, 16);
            case 11 -> Ui.item(c, "clock_00", x, y, 16);
            case 12 -> Ui.blockItem(c, Mc.block("pumpkin_top"), Mc.block("carved_pumpkin"), x, y, 16);
            case 13 -> Ui.item(c, "mace", x, y, 16);
            case 14 -> Ui.item(c, "dragon_breath", x, y, 16);
            default -> Ui.blockItem(c, Mc.block("respawn_anchor_top"), Mc.block("respawn_anchor_side4"), x, y, 16);
        }
    }

    private void miners(Canvas c) {
        int n = this.shown();
        for (int i = 0; i < n; i++) {
            boolean known = i == 0 || Digger.owned[i - 1] > 0 || Digger.owned[i] > 0;
            double cost = Digger.cost(i);
            boolean can = known && Digger.gems >= cost;
            float y = this.line(c, i, can);
            if (y < 0) continue;
            if (!known) {
                c.text("???", 28, y + 8, 7, Ui.GREY);
                continue;
            }
            minerIcon(c, i, 8, y + 3);
            int have = Digger.owned[i];
            if (have > 0) c.text(String.valueOf(have), 26 - c.textWidth(String.valueOf(have), 7), y + 14, 7, 0xFFFFFFFF);
            c.text(Digger.MINERS[i].name(), 30, y + 4, 7, can ? 0xFFFFFFFF : Ui.GREY);
            c.text(Digger.format(Digger.minerRate(i)) + " a second", 30, y + 15, 4.67F, 0xFFC0C0C0);
            this.cost(c, Digger.format(cost), y + 13, can);
        }
    }

    private void picks(Canvas c) {
        for (int i = 1; i < Digger.PICKS.length; i++) {
            Digger.Pick p = Digger.PICKS[i];
            boolean have = Digger.pick >= i, can = Digger.pick == i - 1 && Digger.gems >= p.cost();
            float y = this.line(c, i - 1, can || have);
            if (y < 0) continue;
            c.pic(pickLook(i), 8, y + 3, 16, 16);
            c.text(p.name(), 30, y + 4, 7, have ? Ui.GREEN : can ? 0xFFFFFFFF : Ui.GREY);
            c.text("Taps x2" + (p.ofRate() > 0 ? " +" + Math.round(p.ofRate() * 100) + "%/s" : ""), 30, y + 15, 4.67F, 0xFFC0C0C0);
            if (have) c.pic(Mc.tex("gui/sprites/icon/checkmark"), W - 27, y + 7, 9, 8);
            else this.cost(c, Digger.format(p.cost()), y + 13, can);
        }
        float y = LIST + (Digger.PICKS.length - 1) * ROW - this.scroll + 3;
        c.text("Each tap: " + Digger.format(Digger.tapValue()) + " gems", 9, y, 4.67F, 0xFFFFFFFF);
        c.text("Dug this run: " + Digger.format(Digger.total), 9, y + 8, 4.67F, 0xFFFFFFFF);
    }

    private float heartAt() {
        return 62 + Digger.PERKS.length * 13 + 3;
    }

    private void relics(Canvas c) {
        float y = LIST - this.scroll, w = W - 16;
        c.pic(Mc.item("echo_shard"), 8, y + 4, 16, 16);
        c.text(String.format(Locale.ROOT, "%,d relics", Digger.relics), 30, y + 5, 7, 0xFFFFFFFF);
        c.text("All gems x" + Digger.format(Digger.relicBonus()), 30, y + 16, 4.67F, 0xFFE0E0E0);
        long gain = Digger.relicsToGain();
        boolean can = gain > 0;
        Ui.button(c, 5, y + 26, w, 23, null, can && this.hot(5, y + 26, w, 23), can);
        c.textMid(!can ? "Descend" : this.sure ? "Tap again to start over" : "Descend: +" + (gain < 100000 ? String.format(Locale.ROOT, "%,d", gain) : Digger.format(gain)), 5 + w / 2, y + 30, this.sure && can ? 4.67F : 7, can ? 0xFFFFFFFF : Ui.GREY);
        c.textMid(can ? "Relics stay, the rest starts over" : Digger.total < Digger.DESCEND_AT ? "Dig 1B this run (" + Digger.format(Digger.total) + ")" : "Next at " + Digger.format(Digger.nextRelicAt()) + " in all", 5 + w / 2, y + 41, 4.67F, 0xFFC0C0C0);
        c.text("Perks", 8, y + 53, 4.67F, 0xFFFFFFFF);
        for (int i = 0; i < Digger.PERKS.length; i++) {
            Digger.Perk p = Digger.PERKS[i];
            boolean on = Digger.relics >= p.relics();
            float at = y + 62 + i * 13;
            c.rect(6, at, w - 2, 12, on ? 0xFF2C4A1C : 0xFF3A3A3A);
            c.text(String.valueOf(p.relics()), 9, at + 4, 4.67F, on ? Ui.GREEN : Ui.GREY);
            c.text(p.text(), 27, at + 4, 4.67F, on ? 0xFFFFFFFF : Ui.GREY);
        }
        float at = y + this.heartAt();
        boolean rich = Digger.gems >= Digger.HEART_COST;
        Ui.button(c, 5, at, w, 25, null, this.hot(5, at, w, 25) && rich, Digger.heart || rich);
        c.pic(Mc.item("heart_of_the_sea"), 8, at + 4, 16, 16);
        c.text("Heart of the World", 28, at + 4, c.textWidth("Heart of the World", 7) < w - 28 ? 7 : 4.67F, 0xFFFFFFFF);
        c.text(Digger.heart ? "Reached! New charm in Style" : "The end: " + Digger.format(Digger.HEART_COST) + " gems", 28, at + 15, 4.67F, 0xFFC0C0C0);
        c.text("Dug in all: " + Digger.format(Digger.allTotal) + ", descents: " + Digger.descents, 8, at + 29, 4.67F, 0xFFFFFFFF);
    }
}
