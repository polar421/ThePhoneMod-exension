package dev.phonelink.autoplay.ai;

import dev.thephonemod.games.StackerGame;

/**
 * Stacker autoplay. Places one piece per call from the visible board, using an
 * El-Tetris style board evaluation, and pre-aligns the next piece so gravity
 * between frames cannot move it out of its planned column.
 */
public final class StackerAI {
    private static final int W = StackerGame.W;
    // Solo play tops out once a piece locks completely above the visible 20 rows.
    private static final int H = StackerGame.VISIBLE;

    private static StackerGame lastGame;

    private StackerAI() {
    }

    public static void reset() {
        lastGame = null;
    }

    public static void step(StackerGame g) {
        if (g == null || g.over()) {
            reset();
            return;
        }
        if (g != lastGame) {
            lastGame = g;
        }
        int[] plan = plan(g);
        apply(g, plan[0], plan[1], true);
        if (!g.over()) {
            int[] next = plan(g);
            apply(g, next[0], next[1], false);
        }
    }

    /** Rotates and moves the piece to the planned spot, then optionally hard drops it. */
    private static void apply(StackerGame g, int rot, int tx, boolean drop) {
        int guard = 0;
        while (g.rot() != rot && guard++ < 8) {
            int diff = (rot - g.rot()) & 3;
            if (diff == 2) {
                if (!g.rotate(2)) {
                    break;
                }
            } else if (!g.rotate(1)) {
                break;
            }
        }
        guard = 0;
        while (g.px() != tx && guard++ < 12) {
            if (!g.move(Integer.compare(tx, g.px()))) {
                break;
            }
        }
        if (drop) {
            g.hardDrop();
        }
    }

    /** Returns {rotation, targetPx} for the current piece. */
    private static int[] plan(StackerGame g) {
        int[][] board = new int[H][W];
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                board[y][x] = g.cell(x, y) != 0 ? 1 : 0;
            }
        }
        int kind = g.kind();
        double bestScore = -Double.MAX_VALUE;
        int bestRot = g.rot();
        int bestX = g.px();
        for (int rot = 0; rot < 4; rot++) {
            int[][] cs = StackerGame.cells(kind, rot);
            int minX = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE;
            int maxY = Integer.MIN_VALUE;
            for (int[] c : cs) {
                minX = Math.min(minX, c[0]);
                maxX = Math.max(maxX, c[0]);
                maxY = Math.max(maxY, c[1]);
            }
            for (int px = -minX; px <= W - 1 - maxX; px++) {
                int topY = H - 1 - maxY;
                if (topY < 0 || !fits(board, cs, px, topY)) {
                    continue;
                }
                int py = topY;
                while (fits(board, cs, px, py - 1)) {
                    py--;
                }
                int[][] nb = copy(board);
                for (int[] c : cs) {
                    nb[py + c[1]][px + c[0]] = 1;
                }
                int lines = clearLines(nb);
                double score = evaluate(nb, py, lines);
                if (score > bestScore) {
                    bestScore = score;
                    bestRot = rot;
                    bestX = px;
                }
            }
        }
        return new int[]{bestRot, bestX};
    }

    private static boolean fits(int[][] board, int[][] cs, int px, int py) {
        for (int[] c : cs) {
            int x = px + c[0];
            int y = py + c[1];
            if (x < 0 || x >= W || y < 0 || y >= H || board[y][x] != 0) {
                return false;
            }
        }
        return true;
    }

    private static int[][] copy(int[][] b) {
        int[][] n = new int[H][];
        for (int y = 0; y < H; y++) {
            n[y] = b[y].clone();
        }
        return n;
    }

    private static int clearLines(int[][] b) {
        int cleared = 0;
        for (int y = 0; y < H; y++) {
            boolean full = true;
            for (int x = 0; x < W; x++) {
                if (b[y][x] == 0) {
                    full = false;
                    break;
                }
            }
            if (full) {
                cleared++;
                for (int yy = y; yy < H - 1; yy++) {
                    b[yy] = b[yy + 1].clone();
                }
                b[H - 1] = new int[W];
                y--;
            }
        }
        return cleared;
    }

    private static double evaluate(int[][] b, int landingY, int lines) {
        int rowTrans = 0;
        for (int y = 0; y < H; y++) {
            int prev = 1;
            for (int x = 0; x < W; x++) {
                int cur = b[y][x] != 0 ? 1 : 0;
                if (cur != prev) {
                    rowTrans++;
                }
                prev = cur;
            }
            if (prev != 1) {
                rowTrans++;
            }
        }
        int colTrans = 0;
        int holes = 0;
        int wells = 0;
        for (int x = 0; x < W; x++) {
            int prev = 0;
            boolean seenBlock = false;
            for (int y = H - 1; y >= 0; y--) {
                int cur = b[y][x] != 0 ? 1 : 0;
                if (cur != prev) {
                    colTrans++;
                }
                prev = cur;
                if (cur == 1) {
                    seenBlock = true;
                } else if (seenBlock) {
                    holes++;
                }
            }
            if (prev != 0) {
                colTrans++;
            }
            for (int y = 0; y < H; y++) {
                if (b[y][x] == 0) {
                    boolean l = x == 0 || b[y][x - 1] != 0;
                    boolean r = x == W - 1 || b[y][x + 1] != 0;
                    if (l && r) {
                        wells++;
                    }
                }
            }
        }
        return -4.500158825082766 * (landingY + 1.0)
                + 3.4181268101392694 * lines
                - 3.2178882868487753 * rowTrans
                - 9.348695305445199 * colTrans
                - 7.899265427351652 * holes
                - 3.3855972247263626 * wells;
    }
}
