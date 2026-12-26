package dev.phonelink.autoplay.ai;

import dev.thephonemod.games.CatGrid;

public final class CatGridAI {
    public interface Sink {
        boolean place(int cell, int value);
    }

    private CatGridAI() {
    }

    /** Returns the cells that do not yet hold their solution value. */
    public static int[] plan(CatGrid p) {
        if (p == null || p.solution == null || p.grid == null || p.given == null || p.n <= 0) {
            return new int[0];
        }
        int total = p.n * p.n;
        if (p.solution.length < total || p.grid.length < total || p.given.length < total) {
            return new int[0];
        }
        int count = 0;
        for (int i = 0; i < total; i++) {
            if (!p.given[i] && p.grid[i] != p.solution[i]) {
                count++;
            }
        }
        int[] out = new int[count];
        int k = 0;
        for (int i = 0; i < total; i++) {
            if (!p.given[i] && p.grid[i] != p.solution[i]) {
                out[k++] = i;
            }
        }
        return out;
    }

    /** Places every missing or wrong cell in one pass. Returns true when the board is solved. */
    public static boolean solve(CatGrid p, Sink sink) {
        if (p == null || sink == null || p.solution == null || p.grid == null || p.given == null || p.n <= 0) {
            return false;
        }
        int total = p.n * p.n;
        if (p.solution.length < total || p.grid.length < total || p.given.length < total) {
            return false;
        }
        if (p.solved()) {
            return true;
        }
        for (int i = 0; i < total; i++) {
            if (p.given[i]) {
                continue;
            }
            int value = p.solution[i];
            if (value < 0 || value >= p.n) {
                return false;
            }
            if (p.grid[i] == value) {
                continue;
            }
            if (!sink.place(i, value)) {
                return false;
            }
            if (p.grid[i] != value) {
                return false;
            }
        }
        return p.solved();
    }
}
