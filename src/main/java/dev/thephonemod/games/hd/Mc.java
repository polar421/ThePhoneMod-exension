package dev.thephonemod.games.hd;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class Mc {
    public interface Source {
        Scene3D.Tex read(String path);
    }

    public static final int GRASS = 0xFF91BD59, LEAVES = 0xFF77AB2F, WATER = 0xFF3F76E4;
    private static final Map<String, Scene3D.Tex[]> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Scene3D.Tex> CUT = new ConcurrentHashMap<>();
    private static Source source = path -> null;
    private static Scene3D.Tex missing;
    private static int age;

    private Mc() {
    }

    public static void source(Source s) {
        source = s;
        CACHE.clear();
        CUT.clear();
        age++;
    }

    public static int age() {
        return age;
    }

    public static Scene3D.Tex missing() {
        if (missing == null) {
            int[] p = new int[256];
            for (int i = 0; i < 256; i++) p[i] = i % 16 < 8 == i / 16 < 8 ? 0xFFF800F8 : 0xFF000000;
            missing = new Scene3D.Tex(p, 16, 16);
        }
        return missing;
    }

    private static Scene3D.Tex[] frames(String names) {
        Scene3D.Tex[] f = CACHE.get(names);
        if (f != null) return f;
        for (String n : names.split("\\|")) {
            Scene3D.Tex t = null;
            try {
                t = source.read(n);
            } catch (RuntimeException e) {
            }
            if (t == null) continue;
            int w = t.w(), h = t.h();
            if ((n.startsWith("block/") || n.startsWith("item/")) && h > w && h % w == 0) {
                f = new Scene3D.Tex[h / w];
                for (int i = 0; i < f.length; i++) f[i] = new Scene3D.Tex(java.util.Arrays.copyOfRange(t.px(), i * w * w, (i + 1) * w * w), w, w);
            } else {
                f = new Scene3D.Tex[]{t};
            }
            break;
        }
        if (f == null) f = new Scene3D.Tex[]{missing()};
        CACHE.put(names, f);
        return f;
    }

    public static Scene3D.Tex tex(String names) {
        return frames(names)[0];
    }

    public static boolean has(String names) {
        return tex(names) != missing;
    }

    public static Scene3D.Tex moving(String names, float time, float fps) {
        Scene3D.Tex[] f = frames(names);
        return f[Math.floorMod((int)(time * fps), f.length)];
    }

    public static Scene3D.Tex block(String name) {
        return tex("block/" + name);
    }

    public static Scene3D.Tex item(String name) {
        return tex("item/" + name);
    }

    public static Scene3D.Tex tinted(String names, int tint) {
        return CUT.computeIfAbsent(names + "#" + Integer.toHexString(tint), k -> {
            Scene3D.Tex t = tex(names);
            int[] p = t.px().clone();
            for (int i = 0; i < p.length; i++) p[i] = times(p[i], tint);
            return new Scene3D.Tex(p, t.w(), t.h());
        });
    }

    public static Scene3D.Tex grassSide() {
        return CUT.computeIfAbsent("#grass", k -> {
            Scene3D.Tex t = tex("block/grass_block_side"), o = tex("block/grass_block_side_overlay");
            int[] p = t.px().clone();
            if (o.w() == t.w() && o.h() == t.h()) {
                for (int i = 0; i < p.length; i++) if (o.px()[i] >>> 24 > 127) p[i] = times(o.px()[i], GRASS);
            }
            return new Scene3D.Tex(p, t.w(), t.h());
        });
    }

    public static Scene3D.Tex grassTop() {
        return tinted("block/grass_block_top", GRASS);
    }

    public static Scene3D.Tex part(String names, int of, int x, int y, int w, int h) {
        return CUT.computeIfAbsent(names + "@" + x + "," + y + "," + w + "," + h, k -> {
            Scene3D.Tex t = tex(names);
            if (t == missing()) return t;
            int s = Math.max(1, t.w() / of);
            int[] p = new int[w * s * h * s];
            for (int j = 0; j < h * s; j++) {
                for (int i = 0; i < w * s; i++) {
                    int sx = x * s + i, sy = y * s + j;
                    if (sx < t.w() && sy < t.h()) p[j * w * s + i] = t.px()[sy * t.w() + sx];
                }
            }
            return new Scene3D.Tex(p, w * s, h * s);
        });
    }

    public static Scene3D.Tex layers(String... names) {
        return CUT.computeIfAbsent(String.join("+", names), k -> {
            Scene3D.Tex t = tex(names[0]);
            int[] p = t.px().clone();
            for (int n = 1; n < names.length; n++) {
                Scene3D.Tex o = tex(names[n]);
                for (int j = 0; j < t.h(); j++) {
                    for (int i = 0; i < t.w(); i++) {
                        int c = o.px()[j * o.h() / t.h() * o.w() + i * o.w() / t.w()];
                        if (c >>> 24 > 0) p[j * t.w() + i] = Canvas.over(p[j * t.w() + i], c, c >>> 24);
                    }
                }
            }
            return new Scene3D.Tex(p, t.w(), t.h());
        });
    }

    public static Scene3D.Tex catFace(String names) {
        return CUT.computeIfAbsent("#cat" + names, k -> {
            Scene3D.Tex t = tex(names);
            if (t == missing()) return t;
            int[] p = new int[100];
            int[][] parts = {{5, 5, 5, 4, 0, 2}, {2, 12, 1, 1, 1, 0}, {8, 12, 1, 1, 7, 0}, {2, 26, 3, 2, 2, 6}};
            for (int[] a : parts) {
                for (int y = 0; y < a[3] * 2; y++) for (int x = 0; x < a[2] * 2; x++) {
                    int c = t.px()[(a[1] + y / 2) * t.h() / 32 * t.w() + (a[0] + x / 2) * t.w() / 64];
                    if (c >>> 24 > 0) p[(a[5] + y) * 10 + a[4] + x] = c | 0xFF000000;
                }
            }
            return new Scene3D.Tex(p, 10, 10);
        });
    }

    public static Scene3D.Tex potion(int col) {
        return CUT.computeIfAbsent("#potion" + Integer.toHexString(col), k -> {
            Scene3D.Tex in = tex("item/potion_overlay"), t = tex("item/splash_potion");
            int[] p = t.px().clone();
            if (in.w() == t.w() && in.h() == t.h()) for (int i = 0; i < p.length; i++) if (p[i] >>> 24 < 128) p[i] = times(in.px()[i], col);
            return new Scene3D.Tex(p, t.w(), t.h());
        });
    }

    public static Scene3D.Tex flat(int col) {
        return CUT.computeIfAbsent("#" + Integer.toHexString(col), k -> new Scene3D.Tex(new int[]{col}, 1, 1));
    }

    static int times(int c, int tint) {
        return c & 0xFF000000 | (c >> 16 & 255) * (tint >> 16 & 255) / 255 << 16 | (c >> 8 & 255) * (tint >> 8 & 255) / 255 << 8 | (c & 255) * (tint & 255) / 255;
    }

    public static int hash(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ h >>> 13) * 1274126177;
        return (h ^ h >>> 16) & 0x7FFFFFFF;
    }

    public static Scene3D.Tex pick(int hash, String... names) {
        return tex(names[hash % names.length]);
    }

    public static List<Scene3D.Tex> series(String start, int count) {
        List<Scene3D.Tex> out = new ArrayList<>();
        for (int i = 0; i < count; i++) out.add(tex(start + i));
        return out;
    }
}
