package dev.thephonemod.games.hd;

import dev.thephonemod.games.Cards;
import java.util.HashMap;
import java.util.Map;

public final class Troops {
    private static final float PI = (float)Math.PI;
    private static final Map<String, Canvas> ART = new HashMap<>();
    private static int artAge = -1;

    private Troops() {
    }

    static float tall(String id) {
        return switch (id) {
            case "guardian" -> 1.75F;
            case "brass_golem" -> 2.1F;
            case "courier" -> 1.5F;
            case "zombies", "archers", "forged", "flower_mage", "jetpack" -> 1.25F;
            case "brewer" -> 1.4F;
            case "dragon", "wraith", "ballista", "burrow" -> 1.1F;
            case "bees", "wisps", "slimes", "drones" -> 0.7F;
            case "sporeling", "gliders" -> 0.4F;
            default -> 0.9F;
        };
    }

    static Scene3D.Tex sign(String id) {
        return switch (id) {
            case "blaze_bolt" -> Mc.item("fire_charge");
            case "bloom" -> Mc.block("allium");
            case "spark" -> Mc.item("redstone");
            case "tesla" -> Mc.item("glowstone_dust");
            case "frost" -> Mc.item("snowball");
            case "storm" -> Mc.item("trident");
            case "reactor" -> Mc.block("tnt_side");
            case "starfall" -> Mc.item("nether_star");
            default -> null;
        };
    }

    private static void mob(Scene3D s, String kind, String tex, Mob.Act a, float light, float size) {
        s.push().scale(size);
        Mob.draw(s, kind, Mc.tex(tex), a, light);
        s.pop();
    }

    static void draw(Scene3D s, String id, Mob.Act a, float light) {
        switch (id) {
            case "zombies" -> mob(s, "zombie", "entity/zombie/zombie", a, light, 0.62F);
            case "archers" -> {
                a.held = Mc.item(a.swing > 0.05F ? "bow_pulling_2" : "bow");
                a.aims = true;
                mob(s, "skeleton", "entity/skeleton/skeleton", a, light, 0.62F);
            }
            case "guardian" -> mob(s, "iron_golem", "entity/iron_golem/iron_golem", a, light, 0.64F);
            case "bees" -> mob(s, "bee", a.swing > 0 ? "entity/bee/bee_angry" : "entity/bee/bee", a, light, 0.78F);
            case "courier" -> {
                mob(s, "enderman", "entity/enderman/enderman", a, light, 0.52F);
                mob(s, "enderman", "entity/enderman/enderman_eyes", glowing(a), 1, 0.522F);
                a.mode = Scene3D.NORMAL;
            }
            case "drill" -> drill(s, a, light);
            case "slimes" -> {
                float hop = a.speed * Math.abs((float)Math.sin(a.walk * 0.7F)), flat = 1 - 0.25F * a.speed * (1 - hop);
                s.push().move(0, hop * 0.35F, 0).scale(1.05F * (2 - flat), 1.05F * flat, 1.05F * (2 - flat));
                Mob.of("slime").rest().draw(s, Mc.tex("entity/slime/slime"), light, Scene3D.NORMAL, null);
                Mob.of("slime_outer").rest().draw(s, Mc.tex("entity/slime/slime"), light, Scene3D.BLEND, null);
                s.pop();
            }
            case "flower_mage" -> {
                a.held = Mc.block("allium");
                mob(s, "evoker", "entity/illager/evoker", a, light, 0.62F);
            }
            case "forged" -> {
                a.held = Mc.item("diamond_sword");
                mob(s, "vindicator", "entity/illager/vindicator", a, light, 0.64F);
            }
            case "jetpack" -> {
                a.held = Mc.item("crossbow_standby");
                a.aims = true;
                a.speed = 0;
                s.push().turn(0, -0.25F);
                mob(s, "pillager", "entity/illager/pillager", a, light, 0.6F);
                Mob w = Mob.of("elytra").rest();
                float beat = 0.7F + 0.08F * (float)Math.sin(a.time * 5);
                w.part("left_wing").turn(0.1F, 0, -beat);
                w.part("right_wing").turn(0.1F, 0, beat);
                s.scale(0.6F / 16).move(0, 24, 2.4F);
                w.pieces(s, Mc.tex("entity/equipment/wings/elytra|entity/elytra"), light, Scene3D.NORMAL, null);
                s.pop();
            }
            case "drones" -> crystal(s, a.time, light, 0.62F, 0.3F);
            case "brewer" -> {
                a.held = Mc.potion(0xFF7FE05A);
                mob(s, "witch", "entity/witch/witch|entity/witch", a, light, 0.62F);
            }
            case "spider" -> mob(s, "spider", "entity/spider/cave_spider", a, light, 0.72F);
            case "gliders" -> {
                s.push().move(0, -0.55F, 0);
                mob(s, "phantom", "entity/phantom/phantom|entity/phantom", a, light, 0.42F);
                mob(s, "phantom", "entity/phantom/phantom_eyes|entity/phantom_eyes", glowing(a), 1, 0.421F);
                s.pop();
                a.mode = Scene3D.NORMAL;
            }
            case "brass_golem" -> {
                // copper golems came after 1.21.1; there an iron golem wears copper's colour
                if (Mc.has("entity/copper_golem/copper_golem")) {
                    mob(s, "copper_golem", "entity/copper_golem/copper_golem", a, light, 1.7F);
                } else {
                    s.tint = 0xFFB08A;
                    mob(s, "iron_golem", "entity/iron_golem/iron_golem", a, light, 0.76F);
                    s.tint = 0xFFFFFF;
                }
            }
            case "wisps" -> mob(s, "allay", "entity/allay/allay", a, Math.min(1, light * 1.15F), 1);
            case "serpent" -> {
                float[][] rings = new float[7][];
                for (int i = 0; i < 7; i++) rings[i] = new float[]{(float)Math.sin(i * 0.9F + a.time * 2) * 0.16F * Math.min(1, i * 0.6F), i * 0.42F - 1.1F};
                serpent(s, rings, 0, a, light);
            }
            case "mimic" -> {
                float hop = a.speed * Math.abs((float)Math.sin(a.walk * 0.6F)) * 0.3F, bite = a.swing > 0 ? (float)Math.sin(a.swing * PI) : 0;
                float open = Math.max(bite * 0.9F, 0.16F + 0.12F * (float)Math.sin(a.time * 6) + hop * 0.8F);
                Props.chest(s, light, 0, hop, 0, 0, open);
            }
            case "wraith" -> {
                mob(s, "breeze", "entity/breeze/breeze", a, light, 0.7F);
                s.push().move(0, 0.05F, 0).turn(1, a.time * 5);
                for (int i = 0; i < 3; i++) {
                    float r = 0.16F + i * 0.09F, y = i * 0.17F;
                    s.flat(Mc.part("entity/breeze/breeze_wind", 128, 0, 0, 24, 24), 1, Scene3D.BLEND, -r, y, -r, r, r);
                }
                s.pop();
            }
            case "dragon" -> {
                s.push().move(0, -0.1F, -0.15F);
                mob(s, "ender_dragon", "entity/enderdragon/dragon", a, light, 0.21F);
                mob(s, "ender_dragon", "entity/enderdragon/dragon_eyes", glowing(a), 1, 0.2102F);
                s.pop();
                a.mode = Scene3D.NORMAL;
            }
            case "ballista" -> {
                Scene3D.Tex low = Mc.block("cobblestone"), log = Mc.block("stripped_oak_log"), side = Mc.block("dispenser_front"), top = Mc.block("furnace_top");
                s.box(low, light, -0.55F, 0, -0.55F, 0.55F, 0.22F, 0.55F);
                for (int i = 0; i < 4; i++) {
                    float x = i % 2 == 0 ? -0.4F : 0.4F, z = i < 2 ? -0.4F : 0.4F;
                    s.box(log, light, x - 0.08F, 0.22F, z - 0.08F, x + 0.08F, 0.34F, z + 0.08F);
                }
                float kick = a.swing > 0 ? 0.05F * (float)Math.sin(a.swing * PI) : 0;
                s.push().move(0, 0.34F, kick).scale(0.8F).move(-0.5F, 0, -0.5F);
                s.cube(top, side, top, light, 0, 0, 0);
                s.pop();
            }
            case "burrow" -> {
                Scene3D.Tex stem = Mc.block("mushroom_stem"), cap = Mc.block("red_mushroom_block"), dirt = Mc.block("mycelium_side");
                s.push().scale(1, 0.4F, 1).move(-0.5F, 0, -0.5F);
                s.cube(Mc.block("mycelium_top"), dirt, dirt, light, 0, 0, 0);
                s.pop();
                float puff = 1 + 0.03F * (float)Math.sin(a.time * 3);
                s.box(stem, light, -0.17F, 0.4F, -0.17F, 0.17F, 0.72F, 0.17F);
                s.push().move(0, 0.68F, 0).scale(puff);
                s.box(cap, light, -0.46F, 0, -0.46F, 0.46F, 0.26F, 0.46F);
                s.box(cap, light, -0.3F, 0.26F, -0.3F, 0.3F, 0.42F, 0.3F);
                s.pop();
            }
            case "sporeling" -> mob(s, "silverfish", "entity/silverfish/silverfish|entity/silverfish", a, light, 0.95F);
            default -> mob(s, "slime", "entity/slime/slime", a, light, 1);
        }
    }

    private static Mob.Act glowing(Mob.Act a) {
        a.mode = Scene3D.BRIGHT;
        a.held = null;
        return a;
    }

    private static void drill(Scene3D s, Mob.Act a, float light) {
        s.push().scale(0.82F);
        Props.cart(s, light, 0, 0.02F, 0, null, null, null);
        s.move(0, 0.34F + 0.02F * (float)Math.sin(a.time * 40) * a.speed, 0);
        Scene3D.Tex side = Mc.block("stonecutter_side"), saw = Mc.moving("block/stonecutter_saw", a.time, 20);
        for (int f = 0; f < 6; f++) {
            boolean flat = f == Scene3D.TOP || f == Scene3D.BOTTOM;
            s.skin(flat ? Mc.block("stonecutter_top") : side, 16, 16, light, Scene3D.NORMAL, f, -0.4F, 0, -0.4F, 0.4F, 0.45F, 0.4F, 0, flat ? 0 : 7, 16, flat ? 16 : 9);
        }
        float out = a.swing > 0 ? 0.2F * (float)Math.sin(a.swing * PI) : 0;
        s.quad(saw, light, Scene3D.NORMAL, new float[]{-0.45F, 0.95F, -0.1F - out, 0.45F, 0.95F, -0.1F - out, 0.45F, 0.45F, -0.1F - out, -0.45F, 0.45F, -0.1F - out}, 0, 0, 1, 0.5F);
        s.pop();
    }

    static void crystal(Scene3D s, float time, float light, float size, float up) {
        Mob m = Mob.of("end_crystal").rest();
        m.part("base").hide = true;
        float spin = time * 1.6F;
        m.part("outer_glass").turn(0.9F, spin, 0);
        m.part("inner_glass").turn(0.9F, spin, 0);
        m.part("inner_glass").size = 0.875F;
        m.part("cube").turn(0.9F, spin, 0);
        m.part("cube").size = 0.765F;
        s.push().move(0, up + 0.05F * (float)Math.sin(time * 2.4F), 0).scale(size);
        m.draw(s, Mc.tex("entity/end_crystal/end_crystal"), light, Scene3D.NORMAL, null);
        s.pop();
    }

    static void serpent(Scene3D s, float[][] rings, float yaw, Mob.Act a, float light) {
        Scene3D.Tex skin = Mc.part("entity/creeper/creeper", 64, 20, 20, 8, 8), low = Mc.part("entity/creeper/creeper", 64, 20, 24, 8, 8);
        for (int i = rings.length - 1; i > 0; i--) {
            float r = 0.27F - i * 0.018F, dx = rings[i - 1][0] - rings[i][0], dz = rings[i - 1][1] - rings[i][1];
            float lift = 0.05F * Math.max(0, (float)Math.sin(a.time * 6 - i)) * a.speed;
            s.push().move(rings[i][0], lift, rings[i][1]).turn(1, (float)Math.atan2(-dx, -dz)).scale(r * 2).move(-0.5F, 0, -0.5F);
            s.cube(skin, low, low, light, 0, 0, 0);
            s.pop();
        }
        float bite = a.swing > 0 ? (float)Math.sin(a.swing * PI) : 0;
        s.push().move(rings[0][0], 0.1F + bite * 0.12F, rings[0][1]).turn(1, yaw).turn(0, 0.1F - bite * 0.35F).scale(1.35F);
        Mob m = Mob.of("creeper").rest();
        for (String p : new String[]{"body", "left_front_leg", "left_hind_leg", "right_front_leg", "right_hind_leg"}) m.part(p).hide = true;
        m.part("head").dy = 18;
        m.part("head").dz = -bite * 3;
        m.draw(s, Mc.tex("entity/creeper/creeper"), light, Scene3D.NORMAL, null);
        s.pop();
    }

    private static float[] frame(String id) {
        return switch (id) {
            case "guardian" -> new float[]{2.0F, 0.9F};
            case "brass_golem" -> new float[]{2.4F, 1};
            case "dragon" -> new float[]{2.9F, 0.45F};
            case "courier" -> new float[]{1.65F, 0.78F};
            case "bees", "wisps" -> new float[]{0.95F, 0.36F};
            case "slimes" -> new float[]{0.95F, 0.27F};
            case "drones" -> new float[]{0.85F, 0.3F};
            case "gliders" -> new float[]{1.35F, 0};
            case "sporeling" -> new float[]{0.85F, 0.12F};
            case "serpent" -> new float[]{2.5F, 0.2F};
            case "spider" -> new float[]{1.5F, 0.3F};
            case "mimic", "burrow", "drill", "ballista" -> new float[]{1.5F, 0.5F};
            case "wraith" -> new float[]{1.3F, 0.5F};
            case "jetpack" -> new float[]{1.7F, 0.65F};
            default -> new float[]{1.5F, 0.66F};
        };
    }

    public static void art(Canvas c, Cards.Card card, float x, float y, float size) {
        if (artAge != Mc.age()) {
            artAge = Mc.age();
            ART.clear();
        }
        Scene3D.Tex sign = sign(card.id());
        if (sign != null) {
            float w = Math.max(1, Math.round(size * 0.8F * c.k / 16)) * 16 / c.k;
            if (w > size) w = size;
            float px = x + (size - w) / 2, py = y + (size - w) / 2;
            if (card.id().equals("reactor")) Ui.blockItem(c, Mc.block("tnt_top"), sign, px, py, w);
            else c.pic(sign, px, py, w, w);
            return;
        }
        int px = Math.max(12, Math.round(size * c.k));
        Canvas a = ART.computeIfAbsent(card.id() + px, k -> {
            Canvas n = new Canvas(32, 32, px / 32F);
            Scene3D s = new Scene3D();
            float[] f = frame(card.id());
            float back = f[0] / 2 / (float)Math.tan(Math.toRadians(13)), tip = card.id().equals("gliders") || card.id().equals("dragon") ? 0.7F : 0.3F;
            s.begin(n, 26, 0.5F, 0, 900, 1000);
            s.camera(0, f[1] + back * (float)Math.sin(tip), -back * (float)Math.cos(tip), 0, tip, 0);
            Mob.Act act = new Mob.Act();
            act.time = 0.35F;
            act.walk = 2.2F;
            act.speed = 0.35F;
            s.push().turn(1, card.id().equals("serpent") ? -0.9F : 0.5F);
            draw(s, card.id(), act, 1);
            s.pop();
            s.end();
            return n;
        });
        c.picture(a.px, a.w, a.h, x, y, size, size, 1);
    }

    public static int rarity(Cards.Rarity r) {
        return switch (r) {
            case COMMON -> 0xFFFFFFFF;
            case RARE -> 0xFFFFFF55;
            case EPIC -> 0xFFFF55FF;
            case LEGENDARY -> 0xFF55FFFF;
        };
    }

    public static void card(Canvas c, Cards.Card card, float x, float y, float w, float h, float ready, boolean picked, int level) {
        int rare = rarity(card.rarity());
        Ui.well(c, x, y, w, h);
        c.rect(x + 1, y + 1, w - 2, h - 2, 0x60000000);
        if (card.rarity() != Cards.Rarity.COMMON) {
            c.rect(x + 1, y + 1, w - 2, h - 2, Canvas.alpha(rare, 0.14F));
            c.rect(x + 1, y + h - 2, w - 2, 1, rare);
        }
        float a = Math.min(w - 2, h - 2);
        art(c, card, x + (w - a) / 2, y + (h - a) / 2 + (level > 0 ? -1 : 1), a);
        if (ready < 1) c.rect(x + 1, y + 1, w - 2, Math.round((h - 2) * (1 - ready) * c.k) / c.k, 0xA0000000);
        float size = w >= 22 ? 7 : 4.67F;
        c.text(String.valueOf(card.cost()), x + 2.5F, y + 2.5F, size, ready < 1 ? 0xFF8A8A8A : Ui.GREEN, true);
        if (level > 0) {
            String l = "Lv" + level;
            c.text(l, x + w - 1.5F - c.textWidth(l, 4.67F), y + h - 7.5F, 4.67F, 0xFFFFFFFF, true);
        }
        if (picked) c.slices(Mc.tex("gui/sprites/hud/hotbar_selection"), 24, x - 2, y - 2, w + 4, h + 4, 4);
    }
}
