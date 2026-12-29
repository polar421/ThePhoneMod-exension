package dev.thephonemod.games.hd;

final class Props {
    private Props() {
    }

    static void box(Scene3D s, Scene3D.Tex t, float light, int mode, float x0, float y0, float z0, float x1, float y1, float z1, float su, float sv, float sw, float sh, float tu, float tv, float tw, float th) {
        for (int f = 0; f < 6; f++) {
            boolean flat = f == Scene3D.TOP || f == Scene3D.BOTTOM;
            s.skin(t, 16, 16, light, mode, f, x0, y0, z0, x1, y1, z1, flat ? tu : su, flat ? tv : sv, flat ? tw : sw, flat ? th : sh);
        }
    }

    static void torch(Scene3D s, String name, float light, float x, float y, float z, float lean) {
        s.push().move(x, y, z).turn(2, -lean);
        box(s, Mc.block(name), Math.min(1, light * 1.2F), Scene3D.BRIGHT, -0.0625F, 0, -0.0625F, 0.0625F, 0.625F, 0.0625F, 7, 6, 2, 10, 7, 6, 2, 2);
        s.pop();
    }

    static void lantern(Scene3D s, String name, float x, float y, float z) {
        Scene3D.Tex t = Mc.block(name);
        s.push().move(x, y - 0.625F, z);
        box(s, t, 1, Scene3D.BRIGHT, -0.1875F, 0, -0.1875F, 0.1875F, 0.4375F, 0.1875F, 0, 2, 6, 7, 0, 9, 6, 6);
        box(s, t, 1, Scene3D.BRIGHT, -0.125F, 0.4375F, -0.125F, 0.125F, 0.5625F, 0.125F, 1, 0, 4, 2, 1, 10, 4, 4);
        s.pop();
    }

    static void chain(Scene3D s, float light, float x, float y0, float y1, float z) {
        Scene3D.Tex t = Mc.tex("block/iron_chain|block/chain");
        for (float y = y0; y < y1 - 0.01F; y++) {
            float top = Math.min(y1, y + 1);
            s.push().move(x, y, z).turn(1, 0.785F);
            float h = top - y;
            s.quad(t, light, Scene3D.NORMAL, new float[]{-0.094F, h, 0, 0.094F, h, 0, 0.094F, 0, 0, -0.094F, 0, 0}, 0, 0, 3 / 16F, h);
            s.quad(t, light, Scene3D.NORMAL, new float[]{0, h, -0.094F, 0, h, 0.094F, 0, 0, 0.094F, 0, 0, -0.094F}, 3 / 16F, 0, 6 / 16F, h);
            s.pop();
        }
    }

    static void fence(Scene3D s, Scene3D.Tex planks, float light, float x, float y, float z, boolean arms) {
        s.push().move(x, y, z);
        cut(s, planks, light, -0.125F, 0, -0.125F, 0.125F, 1, 0.125F);
        if (arms) {
            for (int i = 0; i < 2; i++) {
                float y0 = i == 0 ? 0.375F : 0.75F;
                cut(s, planks, light, -0.5F, y0, -0.0625F, -0.125F, y0 + 0.1875F, 0.0625F);
                cut(s, planks, light, 0.125F, y0, -0.0625F, 0.5F, y0 + 0.1875F, 0.0625F);
            }
        }
        s.pop();
    }

    static void cut(Scene3D s, Scene3D.Tex t, float light, float x0, float y0, float z0, float x1, float y1, float z1) {
        float a = (x0 + 0.5F) * 16, b = (z0 + 0.5F) * 16, w = (x1 - x0) * 16, h = (y1 - y0) * 16, d = (z1 - z0) * 16, v = (1 - y1) * 16;
        for (int f = 0; f < 6; f++) {
            boolean flat = f == Scene3D.TOP || f == Scene3D.BOTTOM, side = f < 2;
            s.skin(t, 16, 16, light, Scene3D.NORMAL, f, x0, y0, z0, x1, y1, z1, side ? b : a, flat ? b : v, side ? d : w, flat ? d : h);
        }
    }

    static void chest(Scene3D s, float light, float x, float y, float z, float yaw, float open) {
        Scene3D.Tex t = Mc.tex("entity/chest/normal");
        s.push().move(x, y, z).turn(1, yaw).scale(1 / 16F).move(-7, 0, -7);
        chestBox(s, t, light, 0, 0, 0, 14, 10, 14, 0, 19);
        s.move(0, 9, 14).turn(0, open * 1.5F).move(0, 0, -14);
        chestBox(s, t, light, 0, 0, 0, 14, 5, 14, 0, 0);
        chestBox(s, t, light, 6, -2, -1, 2, 4, 1, 0, 0);
        s.pop();
    }

    private static void chestBox(Scene3D s, Scene3D.Tex t, float light, float x, float y, float z, float w, float h, float d, float u, float v) {
        float x1 = x + w, y1 = y + h, z1 = z + d;
        // the picture is stored upside down
        s.skin(t, 64, 64, light, 0, Scene3D.EAST, x, y, z, x1, y1, z1, u + d, v + d + h, -d, -h);
        s.skin(t, 64, 64, light, 0, Scene3D.FRONT, x, y, z, x1, y1, z1, u + 3 * d + w - d + w - w, v + d + h, w, -h);
        s.skin(t, 64, 64, light, 0, Scene3D.WEST, x, y, z, x1, y1, z1, u + 2 * d + w, v + d + h, -d, -h);
        s.skin(t, 64, 64, light, 0, Scene3D.BACK, x, y, z, x1, y1, z1, u + d, v + d + h, w, -h);
        s.skin(t, 64, 64, light, 0, Scene3D.TOP, x, y, z, x1, y1, z1, u + d + w, v, w, d);
        s.skin(t, 64, 64, light, 0, Scene3D.BOTTOM, x, y, z, x1, y1, z1, u + d, v, w, d);
    }

    static void cart(Scene3D s, float light, float x, float y, float z, Scene3D.Tex top, Scene3D.Tex side, Scene3D.Tex front) {
        s.push().move(x, y - 1.125F, z).turn(1, (float)Math.PI / 2);
        Mob.of("minecart").rest().draw(s, Mc.tex("entity/minecart/minecart|entity/minecart"), light, Scene3D.NORMAL, null);
        s.pop();
        if (top == null) return;
        s.push().move(x, y + 0.31F, z).scale(0.75F).move(-0.5F, 0, -0.5F);
        for (int f = 0; f < 6; f++) s.side(f == Scene3D.TOP || f == Scene3D.BOTTOM ? top : f == Scene3D.FRONT ? front : side, light, f, 0, 0, 0);
        s.pop();
    }
}
