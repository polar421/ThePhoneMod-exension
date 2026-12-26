package dev.phonelink.autoplay.ai;

import dev.thephonemod.games.BlockGame;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class BlockAI {
    private static final int N = BlockGame.SIZE;
    private static final int BEAM = 24;

    private BlockAI() {
    }

    /** Returns {trayIndex, x, y} for the best placement, or null. */
    public static int[] choose(BlockGame g) {
        if (g.over()) {
            return null;
        }
        int[][] board = new int[N][N];
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                board[y][x] = g.cell(x, y) != 0 ? 1 : 0;
            }
        }
        BlockGame.Piece[] tray = {g.tray(0), g.tray(1), g.tray(2)};
        List<Node> beam = new ArrayList<>();
        Node root = new Node(board, 0, 0, null, 0.0);
        beam.add(root);
        int placedMax = 0;
        for (int depth = 0; depth < 3; depth++) {
            List<Node> next = new ArrayList<>();
            for (Node n : beam) {
                for (int i = 0; i < 3; i++) {
                    if ((n.used & (1 << i)) != 0 || tray[i] == null) {
                        continue;
                    }
                    BlockGame.Piece p = tray[i];
                    for (int y = 0; y < N; y++) {
                        for (int x = 0; x < N; x++) {
                            if (!fits(n.board, p, x, y)) {
                                continue;
                            }
                            int[][] nb = copy(n.board);
                            for (int[] c : p.cells()) {
                                nb[y + c[1]][x + c[0]] = 1;
                            }
                            int lines = clearLines(nb);
                            double val = evaluate(nb) + lines * 1200.0;
                            Node nn = new Node(nb, n.used | (1 << i), n.lines + lines, n.first == null ? new int[]{i, x, y} : n.first, val);
                            next.add(nn);
                        }
                    }
                }
            }
            if (next.isEmpty()) {
                break;
            }
            next.sort(Comparator.comparingDouble((Node a) -> -a.val));
            beam = new ArrayList<>(next.subList(0, Math.min(BEAM, next.size())));
            placedMax = depth + 1;
            // Keep checking for dead states: eliminate states where no remaining tray piece fits.
            List<Node> alive = new ArrayList<>();
            for (Node n : beam) {
                boolean any = false;
                for (int i = 0; i < 3; i++) {
                    if ((n.used & (1 << i)) == 0 && tray[i] != null && fitsAnywhere(n.board, tray[i])) {
                        any = true;
                        break;
                    }
                }
                if (any || allUsed(n.used, tray)) {
                    n.val += 200.0 * n.lines; // reward cleaner clears slightly on top
                    alive.add(n);
                }
            }
            if (!alive.isEmpty()) {
                beam = alive;
            }
        }
        Node best = null;
        for (Node n : beam) {
            double v = n.val;
            if (allUsed(n.used, tray)) {
                // Refilled tray; reward keeping the board open.
                v += evaluate(n.board) * 0.5;
            }
            if (best == null || v > best.val) {
                best = n;
                best.val = v;
            }
        }
        return best == null ? null : best.first;
    }

    private static boolean allUsed(int used, BlockGame.Piece[] tray) {
        for (int i = 0; i < 3; i++) {
            if ((used & (1 << i)) == 0 && tray[i] != null) {
                return false;
            }
        }
        return true;
    }

    private static boolean fits(int[][] b, BlockGame.Piece p, int x, int y) {
        for (int[] c : p.cells()) {
            int cx = x + c[0];
            int cy = y + c[1];
            if (cx < 0 || cy < 0 || cx >= N || cy >= N || b[cy][cx] != 0) {
                return false;
            }
        }
        return true;
    }

    private static boolean fitsAnywhere(int[][] b, BlockGame.Piece p) {
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                if (fits(b, p, x, y)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int[][] copy(int[][] b) {
        int[][] n = new int[N][];
        for (int y = 0; y < N; y++) {
            n[y] = b[y].clone();
        }
        return n;
    }

    private static int clearLines(int[][] b) {
        int lines = 0;
        boolean[] rowFull = new boolean[N];
        boolean[] colFull = new boolean[N];
        for (int r = 0; r < N; r++) {
            boolean full = true;
            for (int c = 0; c < N && full; c++) {
                full = b[r][c] != 0;
            }
            rowFull[r] = full;
            if (full) {
                lines++;
            }
        }
        for (int c = 0; c < N; c++) {
            boolean full = true;
            for (int r = 0; r < N && full; r++) {
                full = b[r][c] != 0;
            }
            colFull[c] = full;
            if (full) {
                lines++;
            }
        }
        for (int r = 0; r < N; r++) {
            if (rowFull[r]) {
                for (int c = 0; c < N; c++) {
                    b[r][c] = 0;
                }
            }
        }
        for (int c = 0; c < N; c++) {
            if (colFull[c]) {
                for (int r = 0; r < N; r++) {
                    b[r][c] = 0;
                }
            }
        }
        return lines;
    }

    private static double evaluate(int[][] b) {
        int filled = 0;
        int[] rowCount = new int[N];
        int[] colCount = new int[N];
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                if (b[y][x] != 0) {
                    filled++;
                    rowCount[y]++;
                    colCount[x]++;
                }
            }
        }
        // Potential: reward rows/columns that are nearly full, strongly at 7.
        double score = 0.0;
        for (int i = 0; i < N; i++) {
            score += nearRow(rowCount[i]) + nearRow(colCount[i]);
        }
        score -= filled * 1.8;
        // Penalise gaps that are surrounded in a line.
        int gaps = 0;
        for (int y = 0; y < N; y++) {
            boolean left = false;
            for (int x = 0; x < N; x++) {
                if (b[y][x] != 0) {
                    left = true;
                } else if (left) {
                    boolean right = false;
                    for (int k = x + 1; k < N; k++) {
                        if (b[y][k] != 0) {
                            right = true;
                            break;
                        }
                    }
                    if (right) {
                        gaps++;
                    }
                }
            }
        }
        for (int x = 0; x < N; x++) {
            boolean up = false;
            for (int y = 0; y < N; y++) {
                if (b[y][x] != 0) {
                    up = true;
                } else if (up) {
                    boolean down = false;
                    for (int k = y + 1; k < N; k++) {
                        if (b[k][x] != 0) {
                            down = true;
                            break;
                        }
                    }
                    if (down) {
                        gaps++;
                    }
                }
            }
        }
        score -= gaps * 8.0;
        // Penalty for isolated single cells.
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                if (b[y][x] != 0) {
                    int nb = 0;
                    if (x > 0 && b[y][x - 1] != 0) nb++;
                    if (x < N - 1 && b[y][x + 1] != 0) nb++;
                    if (y > 0 && b[y - 1][x] != 0) nb++;
                    if (y < N - 1 && b[y + 1][x] != 0) nb++;
                    if (nb == 0) {
                        score -= 10.0;
                    }
                }
            }
        }
        return score;
    }

    private static double nearRow(int count) {
        return switch (count) {
            case 7 -> 90.0;
            case 6 -> 22.0;
            case 5 -> 6.0;
            case 4 -> 1.5;
            default -> 0.0;
        };
    }

    private static final class Node {
        final int[][] board;
        final int used;
        final int lines;
        final int[] first;
        double val;

        Node(int[][] board, int used, int lines, int[] first, double val) {
            this.board = board;
            this.used = used;
            this.lines = lines;
            this.first = first;
            this.val = val;
        }
    }
}
