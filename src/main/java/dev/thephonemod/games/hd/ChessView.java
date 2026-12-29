package dev.thephonemod.games.hd;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ChessView {
    private static final String[][] SHAPES = {null, {
        "................", "................", "................", "......####......", ".....#oooo#.....", ".....#oooo#.....", ".....#oooo#.....", "......#oo#......",
        ".....######.....", "......#oo#......", "......#oo#......", ".....#oooo#.....", "....#oooooo#....", "...##########...", "...#bbbbbbbb#...", "...##########..."}, {
        "................", "......##.##.....", ".....#oo#oo#....", "....#ooooooo#...", "...#oo#oooooo#..", "..#oooooooooo#..", ".#ooooooooooo#..", ".#o#ooo##oooo#..",
        ".#ooo##.#oooo#..", "..###..#ooooo#..", "......#oooooo#..", ".....#ooooooo#..", "....#oooooooo#..", "..############..", "..#bbbbbbbbbb#..", "..############.."}, {
        ".......##.......", "......#oo#......", ".......##.......", "......#oo#......", ".....#oo#o#.....", "....#oo#ooo#....", "....#o#oooo#....", "....#oooooo#....",
        ".....#oooo#.....", "....########....", "......#oo#......", "......#oo#......", ".....#oooo#.....", "...##########...", "...#bbbbbbbb#...", "...##########..."}, {
        "................", "..###..##..###..", "..#o#.#oo#.#o#..", "..#o###oo###o#..", "..#oooooooooo#..", "..#oooooooooo#..", "...##########...", "....#oooooo#....",
        "....#oooooo#....", "....#oooooo#....", "....#oooooo#....", "...#oooooooo#...", "..#oooooooooo#..", "..############..", "..#bbbbbbbbbb#..", "..############.."}, {
        ".......##.......", ".##...#oo#...##.", "#oo#...##...#oo#", ".##.#.#oo#.#.##.", "..#.###oo###.#..", "..###o#oo#o###..", "..#oooooooooo#..", "..#oooooooooo#..",
        "...#oooooooo#...", "...#oooooooo#...", "....########....", "....#oooooo#....", "...#oooooooo#...", "..############..", "..#bbbbbbbbbb#..", "..############.."}, {
        "......####......", "......#oo#......", "....###oo###....", "....#oooooo#....", "....###oo###....", "......#oo#......", "..#####oo#####..", ".#oooo#oo#oooo#.",
        ".#ooooo##ooooo#.", ".#oooooooooooo#.", "..#oooooooooo#..", "...#oooooooo#...", "..#oooooooooo#..", "..############..", "..#bbbbbbbbbb#..", "..############.."}
    };
    private static final String[] BAND = {null, null, "emerald_block", "amethyst_block", "lapis_block", "redstone_block", "gold_block"};
    private static final Map<Integer, Scene3D.Tex> CACHE = new HashMap<>();
    private static Scene3D.Tex madeFrom;
    public static boolean bands = true;
    private int[] before = new int[64];
    private int seenFrom = -1, seenTo = -1, seenCount = -1;
    private float slide = 1;
    private int taken;
    private float time;
    private final Bits bits = new Bits();

    public static void piece(Canvas c, int p, float x, float y, float size) {
        if (p != 0) c.pic(sprite(p), x, y, size, size);
    }

    private static Scene3D.Tex sprite(int p) {
        Scene3D.Tex quartz = Mc.block("quartz_block_side");
        if (quartz != madeFrom) {
            madeFrom = quartz;
            CACHE.clear();
        }
        return CACHE.computeIfAbsent(p * 2 + (bands ? 1 : 0), k -> {
            int kind = Math.abs(p);
            boolean white = p > 0;
            Scene3D.Tex body = white ? quartz : Mc.block("polished_blackstone"), band = bands && BAND[kind] != null ? Mc.block(BAND[kind]) : body;
            String[] rows = SHAPES[kind];
            int[] px = new int[256];
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    char ch = rows[y].charAt(x);
                    if (ch == '.') continue;
                    if (ch == '#') {
                        px[y * 16 + x] = white ? 0xFF4A3B32 : 0xFF0A0A0F;
                        continue;
                    }
                    Scene3D.Tex t = ch == 'b' ? band : body;
                    int col = t.px()[y * t.h() / 16 * t.w() + x * t.w() / 16] | 0xFF000000;
                    boolean lit = rows[y].charAt(x - 1) == '#' || rows[y - 1].charAt(x) == '#', dim = rows[y].charAt(x + 1) == '#';
                    if (ch == 'o') col = lit ? Canvas.light(col, white ? 0.5F : 0.42F) : dim ? Canvas.dark(col, white ? 0.2F : 0.3F) : white ? col : Canvas.light(col, 0.14F);
                    px[y * 16 + x] = col;
                }
            }
            return new Scene3D.Tex(px, 16, 16);
        });
    }

    public static final float EDGE = 6;

    public void draw(Canvas c, float x, float y, float cell, int[] board, boolean flip, int pick, List<Integer> targets, int from, int to, int moves, int check, float dt) {
        this.time += dt;
        if (moves != this.seenCount || from != this.seenFrom || to != this.seenTo) {
            boolean one = this.seenCount >= 0 && moves == this.seenCount + 1 && from >= 0;
            this.slide = one ? 0 : 1;
            this.taken = one ? this.before[to] : 0;
            if (this.taken != 0) {
                float cx = x + (col(to, flip) + 0.5F) * cell, cy = y + (row(to, flip) + 0.5F) * cell;
                this.bits.crumbs(Mc.block(this.taken > 0 ? "quartz_block_side" : "polished_blackstone"), cx, cy, 16, cell * 0.3F, 40);
            }
            this.seenCount = moves;
            this.seenFrom = from;
            this.seenTo = to;
        }
        this.before = board.clone();
        this.slide = Math.min(1, this.slide + dt * 5);
        float size = cell * 8;
        c.tile(Mc.block("dark_oak_planks"), x - EDGE, y - EDGE, size + EDGE * 2, size + EDGE * 2, 16, x, y);
        c.rect(x - EDGE, y - EDGE, size + EDGE * 2, 1, 0x40FFFFFF);
        c.rect(x - EDGE, y + size + EDGE - 1, size + EDGE * 2, 1, 0x80000000);
        c.rect(x - 1, y - 1, size + 2, size + 2, 0xFF1E1208);
        Scene3D.Tex pale = Mc.block("birch_planks"), deep = Mc.block("jungle_planks");
        for (int i = 0; i < 64; i++) {
            float sx = x + col(i, flip) * cell, sy = y + row(i, flip) * cell;
            boolean light = (i % 8 + i / 8) % 2 == 1;
            c.pic(light ? pale : deep, sx, sy, cell, cell);
            if (i == from || i == to) c.rect(sx, sy, cell, cell, 0x70FFFF55);
            if (i == pick) c.rect(sx, sy, cell, cell, 0x80FFFFFF);
            if (i == check) c.rect(sx, sy, cell, cell, (int)(this.time * 3) % 2 == 0 ? 0xC0FF3030 : 0x80FF3030);
        }
        for (int i = 0; i < 8; i++) {
            c.text(String.valueOf(flip ? i + 1 : 8 - i), x - 4.6F, y + i * cell + cell / 2 - 1.6F, 2.34F, 0xFFFFFFFF, false);
            c.text(String.valueOf((char)('a' + (flip ? 7 - i : i))), x + i * cell + cell / 2 - 1, y + size + 1.7F, 2.34F, 0xFFFFFFFF, false);
        }
        for (int i = 0; i < 64; i++) {
            if (board[i] == 0 || i == to && this.slide < 1 || i == pick) continue;
            piece(c, board[i], x + col(i, flip) * cell, y + row(i, flip) * cell, cell);
        }
        for (int t : targets) {
            float sx = x + col(t, flip) * cell, sy = y + row(t, flip) * cell;
            if (board[t] != 0) {
                for (int k = 0; k < 4; k++) {
                    float cx = k % 2 == 0 ? sx : sx + cell - 4, cy = k < 2 ? sy : sy + cell - 4;
                    c.rect(cx, k < 2 ? cy : cy + 3, 4, 1, Ui.RED);
                    c.rect(k % 2 == 0 ? cx : cx + 3, cy, 1, 4, Ui.RED);
                }
            } else {
                c.rect(sx + cell / 2 - 2, sy + cell / 2 - 2, 4, 4, 0xFF1D5A1D);
                c.rect(sx + cell / 2 - 2, sy + cell / 2 - 2, 3, 3, 0xFF55FF55);
            }
        }
        if (this.slide < 1 && to >= 0) {
            float e = this.slide * this.slide * (3 - 2 * this.slide);
            float fx = x + col(from, flip) * cell, fy = y + row(from, flip) * cell, tx = x + col(to, flip) * cell, ty = y + row(to, flip) * cell;
            piece(c, board[to], fx + (tx - fx) * e, fy + (ty - fy) * e - Math.round(Math.sin(Math.PI * e) * 3), cell);
        }
        if (pick >= 0 && board[pick] != 0) piece(c, board[pick], x + col(pick, flip) * cell, y + row(pick, flip) * cell - 2, cell);
        this.bits.draw(c, dt);
    }

    public static void lost(Canvas c, int[] board, boolean whiteOnes, float x, float y, float size) {
        int[] full = {0, 8, 2, 2, 2, 1, 1};
        for (int p : board) if (p != 0 && p > 0 == whiteOnes) full[Math.abs(p)]--;
        for (int k = 1; k <= 5; k++) {
            for (int i = 0; i < full[k]; i++) {
                piece(c, whiteOnes ? k : -k, x, y, size);
                x += size * 0.5F;
            }
            if (full[k] > 0) x += size * 0.2F;
        }
    }

    private static int col(int i, boolean flip) {
        return flip ? 7 - i % 8 : i % 8;
    }

    private static int row(int i, boolean flip) {
        return flip ? i / 8 : 7 - i / 8;
    }
}
