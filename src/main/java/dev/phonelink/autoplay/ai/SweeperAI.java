package dev.phonelink.autoplay.ai;

import dev.thephonemod.games.Sweeper;

import java.util.ArrayList;
import java.util.List;

public final class SweeperAI {
    private SweeperAI() {
    }

    /** Returns {0=dig/1=flag, index}, or null when the game is over. */
    public static int[] nextMove(Sweeper s) {
        if (s.over()) {
            return null;
        }
        int cols = s.cols;
        int rows = s.rows;
        int n = cols * rows;
        if (s.state == Sweeper.State.READY) {
            return new int[]{0, (rows / 2) * cols + cols / 2};
        }
        boolean[] safe = new boolean[n];
        boolean[] mine = new boolean[n];
        boolean any = false;
        int unknownTotal = 0;
        int flaggedTotal = 0;
        for (int i = 0; i < n; i++) {
            if (!s.open(i)) {
                if (s.flagged(i)) {
                    flaggedTotal++;
                } else {
                    unknownTotal++;
                }
            }
        }
        int creepersLeft = s.level.creepers - flaggedTotal;
        if (creepersLeft <= 0 && unknownTotal > 0) {
            for (int i = 0; i < n; i++) {
                if (!s.open(i) && !s.flagged(i)) {
                    return new int[]{0, i};
                }
            }
        }
        if (creepersLeft >= unknownTotal && unknownTotal > 0) {
            for (int i = 0; i < n; i++) {
                if (!s.open(i) && !s.flagged(i)) {
                    return new int[]{1, i};
                }
            }
        }
        // Constraints from open cells.
        List<int[]> constraints = new ArrayList<>(); // [remainingMines, unknownCount]
        List<int[]> constraintIdx = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (!s.open(i)) {
                continue;
            }
            int near = s.near(i);
            if (near == 0) {
                continue;
            }
            int[] ns = neighbors(i, cols, rows);
            int flagged = 0;
            List<Integer> unknown = new ArrayList<>();
            for (int j : ns) {
                if (s.flagged(j)) {
                    flagged++;
                } else if (!s.open(j)) {
                    unknown.add(j);
                }
            }
            if (unknown.isEmpty()) {
                continue;
            }
            int rem = near - flagged;
            if (rem <= 0) {
                for (int j : unknown) {
                    safe[j] = true;
                    any = true;
                }
            } else if (rem >= unknown.size()) {
                for (int j : unknown) {
                    mine[j] = true;
                    any = true;
                }
            } else {
                constraints.add(new int[]{rem, unknown.size()});
                constraintIdx.add(unknown.stream().mapToInt(Integer::intValue).toArray());
            }
        }
        if (any) {
            for (int i = 0; i < n; i++) {
                if (safe[i] && !s.open(i) && !s.flagged(i) && !mine[i]) {
                    return new int[]{0, i};
                }
            }
            for (int i = 0; i < n; i++) {
                if (mine[i] && !s.open(i) && !s.flagged(i) && !safe[i]) {
                    return new int[]{1, i};
                }
            }
        }
        // Simple subset inference.
        for (int a = 0; a < constraints.size(); a++) {
            int[] ca = constraints.get(a);
            int[] ia = constraintIdx.get(a);
            for (int b = 0; b < constraints.size(); b++) {
                if (a == b) {
                    continue;
                }
                int[] cb = constraints.get(b);
                int[] ib = constraintIdx.get(b);
                if (ca[1] >= cb[1]) {
                    continue;
                }
                if (!subset(ia, ib)) {
                    continue;
                }
                int diffRem = cb[0] - ca[0];
                int diffCount = cb[1] - ca[1];
                if (diffRem == 0) {
                    for (int j : ib) {
                        if (!contains(ia, j) && !s.open(j) && !s.flagged(j)) {
                            return new int[]{0, j};
                        }
                    }
                } else if (diffRem == diffCount) {
                    for (int j : ib) {
                        if (!contains(ia, j) && !s.open(j) && !s.flagged(j)) {
                            return new int[]{1, j};
                        }
                    }
                }
            }
        }
        // Guess: lowest risk.
        int best = -1;
        double bestRisk = Double.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            if (s.open(i) || s.flagged(i) || mine[i]) {
                continue;
            }
            if (safe[i]) {
                return new int[]{0, i};
            }
            int[] ns = neighbors(i, cols, rows);
            double risk = 0.0;
            for (int j : ns) {
                if (!s.open(j)) {
                    continue;
                }
                int near = s.near(j);
                if (near == 0) {
                    continue;
                }
                int flagged = 0;
                int unknown = 0;
                for (int k : neighbors(j, cols, rows)) {
                    if (s.flagged(k)) {
                        flagged++;
                    } else if (!s.open(k)) {
                        unknown++;
                    }
                }
                if (unknown > 0) {
                    risk += (double) (near - flagged) / unknown;
                }
            }
            // Slight preference to corners/edges when guessing.
            int x = i % cols;
            int y = i / cols;
            if (x == 0 || y == 0 || x == cols - 1 || y == rows - 1) {
                risk -= 0.02;
            }
            if (risk < bestRisk) {
                bestRisk = risk;
                best = i;
            }
        }
        if (best >= 0) {
            return new int[]{0, best};
        }
        return null;
    }

    private static boolean subset(int[] a, int[] b) {
        for (int v : a) {
            if (!contains(b, v)) {
                return false;
            }
        }
        return true;
    }

    private static boolean contains(int[] arr, int v) {
        for (int x : arr) {
            if (x == v) {
                return true;
            }
        }
        return false;
    }

    private static int[] neighbors(int i, int cols, int rows) {
        int x = i % cols;
        int y = i / cols;
        int[] out = new int[(y > 0 && y < rows - 1 ? 3 : 1) * (x > 0 && x < cols - 1 ? 3 : 1) + (y > 0 && y < rows - 1 ? 0 : (x > 0 && x < cols - 1 ? 2 : 0))];
        int k = 0;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dy == 0) {
                    continue;
                }
                int nx = x + dx;
                int ny = y + dy;
                if (nx >= 0 && ny >= 0 && nx < cols && ny < rows) {
                    if (k == out.length) {
                        int[] bigger = java.util.Arrays.copyOf(out, k + 1);
                        out = bigger;
                    }
                    out[k++] = ny * cols + nx;
                }
            }
        }
        return java.util.Arrays.copyOf(out, k);
    }
}
