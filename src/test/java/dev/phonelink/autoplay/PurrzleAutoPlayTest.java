package dev.phonelink.autoplay;

import dev.phonelink.autoplay.ai.CatGridAI;
import dev.thephonemod.games.CatGrid;

import java.util.Locale;
import java.util.Random;

/** Self-contained tests for Purrzle recognition, solving, completion tracking and Auto Redo. */
public final class PurrzleAutoPlayTest {
    private static int checks;

    private PurrzleAutoPlayTest() {
    }

    public static void main(String[] args) {
        testSolveAllLevels();
        testPartialAndWrongBoard();
        testCompletionAndRedo();
        testRedoNeedsRenderedCompletion();
        testRedoPause();
        testRedoDoesNotDuplicate();
        testAutoPlayOffStopsRedo();
        testAutoPlayOffDuringAttempt();
        testDifficultySwitch();
        testLeaveAndReopen();
        testRepeatedAutoRedo();
        benchmark();
        System.out.println("ALL PURRZLE TESTS PASSED (" + checks + " checks)");
    }

    private static void testSolveAllLevels() {
        int totalPuzzles = 0;
        for (CatGrid.Level level : CatGrid.Level.values()) {
            for (int seed = 1; seed <= 15; seed++) {
                reset(true, false, 0);
                CatGrid p = new CatGrid(level, 1000L * seed + level.ordinal());
                int[] plan = CatGridAI.plan(p);
                check(plan.length == countMissing(p), "plan length matches missing cells");
                long now = System.currentTimeMillis();
                check(PurrzleAutoPlay.onPuzzleCreated(p, now), "new puzzle asks for solve");
                check(PurrzleAutoPlay.solveNow(p, now, p::place), "solveNow succeeds " + level + " seed " + seed);
                check(p.solved(), "board is solved");
                check(p.mistakes == 0, "no mistakes on " + level);
                check(PurrzleAutoPlay.beforeDraw(p, now + 10) == PurrzleAutoPlay.ACTION_NONE, "auto redo off stays on result");
                check(AutoPlayConfig.puzzlesStarted == 1, "started count");
                check(AutoPlayConfig.puzzlesSolved == 1, "solved count");
                check(AutoPlayConfig.puzzlesFailed == 0, "failed count zero");
                check(AutoPlayConfig.bestMs[level.ordinal()] >= 0L, "best recorded");
                check(PurrzleAutoPlay.runCount() == 1, "run count increments");
                totalPuzzles++;
            }
        }
        System.out.println("OK solve all levels: " + totalPuzzles + " puzzles");
    }

    private static void testPartialAndWrongBoard() {
        reset(true, false, 0);
        CatGrid p = new CatGrid(CatGrid.Level.HARD, 424242L);
        int erased = 0;
        for (int i = 0; i < p.grid.length && erased < 5; i++) {
            if (!p.given[i] && p.grid[i] >= 0) {
                p.place(i, -1);
                erased++;
            }
        }
        int wrongCell = -1;
        for (int i = 0; i < p.grid.length; i++) {
            if (!p.given[i]) {
                p.grid[i] = (p.solution[i] + 1) % p.n;
                wrongCell = i;
                break;
            }
        }
        check(!p.solved(), "prepared board is incomplete");
        long now = System.currentTimeMillis();
        PurrzleAutoPlay.onPuzzleCreated(p, now);
        check(PurrzleAutoPlay.solveNow(p, now, (c, v) -> p.place(c, v)), "solves incomplete/wrong board");
        check(p.solved(), "wrong value corrected");
        check(p.grid[wrongCell] == p.solution[wrongCell], "wrong cell equals solution");
    }

    private static void testCompletionAndRedo() {
        reset(true, true, 0);
        CatGrid p = new CatGrid(CatGrid.Level.HARD, 7777L);
        long now = System.currentTimeMillis();
        check(PurrzleAutoPlay.onPuzzleCreated(p, now), "solve requested");
        check(PurrzleAutoPlay.solveNow(p, now, p::place), "solved");
        PurrzleAutoPlay.onFrameDrawn(p, now);
        check(PurrzleAutoPlay.beforeDraw(p, now + 1) == PurrzleAutoPlay.ACTION_REDO, "redo requested after completion");
        CatGrid p2 = new CatGrid(p.level, 7778L);
        check(PurrzleAutoPlay.onPuzzleCreated(p2, now + 1), "next puzzle requested");
        check(PurrzleAutoPlay.solveNow(p2, now + 1, p2::place), "next puzzle solved");
        PurrzleAutoPlay.onFrameDrawn(p2, now + 1);
        check(AutoPlayConfig.puzzlesStarted == 2, "two started");
        check(AutoPlayConfig.puzzlesSolved == 2, "two solved");
        check(AutoPlayConfig.puzzlesFailed == 0, "no failures");
        check(PurrzleAutoPlay.runCount() == 2, "two runs");
    }

    private static void testRedoNeedsRenderedCompletion() {
        reset(true, true, 0);
        CatGrid p = new CatGrid(CatGrid.Level.EASY, 1234L);
        long now = System.currentTimeMillis();
        PurrzleAutoPlay.onPuzzleCreated(p, now);
        PurrzleAutoPlay.solveNow(p, now, p::place);
        check(PurrzleAutoPlay.beforeDraw(p, now + 5) == PurrzleAutoPlay.ACTION_NONE, "wait for completion screen");
        PurrzleAutoPlay.onFrameDrawn(p, now + 5);
        check(PurrzleAutoPlay.beforeDraw(p, now + 6) == PurrzleAutoPlay.ACTION_REDO, "redo after screen drawn");
    }

    private static void testRedoPause() {
        reset(true, true, 250);
        CatGrid p = new CatGrid(CatGrid.Level.MEDIUM, 999L);
        long now = System.currentTimeMillis();
        PurrzleAutoPlay.onPuzzleCreated(p, now);
        PurrzleAutoPlay.solveNow(p, now, p::place);
        long solvedAt = p.solvedAt;
        PurrzleAutoPlay.onFrameDrawn(p, solvedAt);
        check(PurrzleAutoPlay.beforeDraw(p, solvedAt + 100) == PurrzleAutoPlay.ACTION_NONE, "pause blocks early redo");
        check(PurrzleAutoPlay.beforeDraw(p, solvedAt + 249) == PurrzleAutoPlay.ACTION_NONE, "pause blocks at 249ms");
        check(PurrzleAutoPlay.beforeDraw(p, solvedAt + 250) == PurrzleAutoPlay.ACTION_REDO, "pause allows at 250ms");
    }

    private static void testRedoDoesNotDuplicate() {
        reset(true, true, 0);
        CatGrid p = new CatGrid(CatGrid.Level.MINI, 55L);
        long now = System.currentTimeMillis();
        PurrzleAutoPlay.onPuzzleCreated(p, now);
        PurrzleAutoPlay.solveNow(p, now, p::place);
        PurrzleAutoPlay.onFrameDrawn(p, now);
        check(PurrzleAutoPlay.beforeDraw(p, now + 1) == PurrzleAutoPlay.ACTION_REDO, "first redo");
        check(PurrzleAutoPlay.beforeDraw(p, now + 2) == PurrzleAutoPlay.ACTION_NONE, "second redo suppressed");
        check(PurrzleAutoPlay.beforeDraw(p, now + 3) == PurrzleAutoPlay.ACTION_NONE, "third redo suppressed");
    }

    private static void testAutoPlayOffStopsRedo() {
        reset(true, true, 0);
        CatGrid p = new CatGrid(CatGrid.Level.HARD, 31L);
        long now = System.currentTimeMillis();
        PurrzleAutoPlay.onPuzzleCreated(p, now);
        PurrzleAutoPlay.solveNow(p, now, p::place);
        PurrzleAutoPlay.onFrameDrawn(p, now);
        AutoPlayConfig.enabled = false;
        PurrzleAutoPlay.onAutoPlayChanged(false);
        check(PurrzleAutoPlay.beforeDraw(p, now + 100) == PurrzleAutoPlay.ACTION_NONE, "off blocks redo");
        check(PurrzleAutoPlay.beforeDraw(p, now + 200) == PurrzleAutoPlay.ACTION_NONE, "off keeps blocking redo");
        check(PurrzleAutoPlay.runCount() == 0, "run count reset on off");
    }

    private static void testAutoPlayOffDuringAttempt() {
        reset(true, true, 0);
        CatGrid p = new CatGrid(CatGrid.Level.HARD, 3131L);
        long now = System.currentTimeMillis();
        check(PurrzleAutoPlay.onPuzzleCreated(p, now), "attempt started");
        AutoPlayConfig.enabled = false;
        PurrzleAutoPlay.onAutoPlayChanged(false);
        check(!p.solved(), "off stops solve");
        check(AutoPlayConfig.puzzlesFailed == 1, "off during attempt counts failure");
        check(PurrzleAutoPlay.beforeDraw(p, now + 10) == PurrzleAutoPlay.ACTION_NONE, "no solve while off");
        AutoPlayConfig.enabled = true;
        PurrzleAutoPlay.onAutoPlayChanged(true);
        PurrzleAutoPlay.onPuzzleCreated(p, now + 20);
        check(PurrzleAutoPlay.solveNow(p, now + 20, p::place), "solves after re-enable");
        check(p.solved(), "board solved after re-enable");
    }

    private static void testDifficultySwitch() {
        reset(true, true, 0);
        CatGrid a = new CatGrid(CatGrid.Level.MINI, 808L);
        CatGrid b = new CatGrid(CatGrid.Level.HARD, 809L);
        long now = System.currentTimeMillis();
        PurrzleAutoPlay.onPuzzleCreated(a, now);
        PurrzleAutoPlay.onPuzzleCreated(b, now + 1);
        check(AutoPlayConfig.puzzlesStarted == 2, "both puzzles started");
        check(AutoPlayConfig.puzzlesFailed == 1, "switching while unsolved counts interrupted");
        check(PurrzleAutoPlay.solveNow(b, now + 1, b::place), "hard puzzle solves after switch");
        check(b.solved(), "hard puzzle solved");
        check(AutoPlayConfig.puzzlesSolved == 1, "one solved");
        check(AutoPlayConfig.bestMs[CatGrid.Level.HARD.ordinal()] >= 0L, "hard best recorded");
        check(AutoPlayConfig.bestMs[CatGrid.Level.MINI.ordinal()] < 0L, "mini best untouched");
    }

    private static void testLeaveAndReopen() {
        reset(true, true, 0);
        CatGrid p = new CatGrid(CatGrid.Level.EASY, 606L);
        long now = System.currentTimeMillis();
        PurrzleAutoPlay.onPuzzleCreated(p, now);
        PurrzleAutoPlay.solveNow(p, now, p::place);
        PurrzleAutoPlay.onFrameDrawn(p, now);
        check(AutoPlayConfig.puzzlesSolved == 1, "solved before leave");
        PurrzleAutoPlay.onInactive(p, now + 5);
        check(PurrzleAutoPlay.runCount() == 0, "leave resets run count");
        check(PurrzleAutoPlay.beforeDraw(p, now + 10) == PurrzleAutoPlay.ACTION_NONE, "reopened solved puzzle waits");
        PurrzleAutoPlay.onFrameDrawn(p, now + 10);
        check(AutoPlayConfig.puzzlesSolved == 1, "same solved puzzle not counted twice");
        check(PurrzleAutoPlay.beforeDraw(p, now + 11) == PurrzleAutoPlay.ACTION_REDO, "reopened solved puzzle can redo");

        reset(true, true, 0);
        CatGrid q = new CatGrid(CatGrid.Level.MEDIUM, 607L);
        PurrzleAutoPlay.onPuzzleCreated(q, now);
        PurrzleAutoPlay.onInactive(q, now + 1);
        check(AutoPlayConfig.puzzlesFailed == 1, "leave during attempt counts interrupted");
        check(PurrzleAutoPlay.runCount() == 0, "leave resets run");
    }

    private static void testRepeatedAutoRedo() {
        reset(true, true, 0);
        CatGrid.Level[] levels = CatGrid.Level.values();
        Random random = new Random(99L);
        CatGrid.Level level = levels[3];
        CatGrid p = new CatGrid(level, 20001L);
        long now = System.currentTimeMillis();
        PurrzleAutoPlay.onPuzzleCreated(p, now);
        check(PurrzleAutoPlay.solveNow(p, now, p::place), "first repeated solve");
        PurrzleAutoPlay.onFrameDrawn(p, now);
        int runs = 1;
        for (int i = 0; i < 199; i++) {
            check(PurrzleAutoPlay.beforeDraw(p, now + i + 1) == PurrzleAutoPlay.ACTION_REDO, "redo frame " + i);
            level = levels[random.nextInt(levels.length)];
            CatGrid next = new CatGrid(level, 30000L + i);
            now = System.currentTimeMillis();
            check(PurrzleAutoPlay.onPuzzleCreated(next, now), "start next " + i);
            check(PurrzleAutoPlay.solveNow(next, now, next::place), "solve next " + i);
            check(next.solved() && next.mistakes == 0, "accurate next " + i);
            PurrzleAutoPlay.onFrameDrawn(next, now);
            p = next;
            runs++;
        }
        check(AutoPlayConfig.puzzlesStarted == runs, "all repeated started");
        check(AutoPlayConfig.puzzlesSolved == runs, "all repeated solved");
        check(AutoPlayConfig.puzzlesFailed == 0, "no repeated failures");
        check(PurrzleAutoPlay.runCount() == runs, "run count repeated");
        long avg = AutoPlayConfig.totalSolveMs / AutoPlayConfig.puzzlesSolved;
        check(avg >= 0L, "average computed");
        System.out.println("OK repeated auto redo: " + runs + " puzzles, avg " + avg + " ms");
    }

    private static void benchmark() {
        int count = 24;
        CatGrid[] puzzles = new CatGrid[count];
        for (int i = 0; i < count; i++) {
            puzzles[i] = new CatGrid(CatGrid.Level.HARD, 900000L + i);
        }
        long start = System.nanoTime();
        for (CatGrid p : puzzles) {
            boolean ok = CatGridAI.solve(p, p::place);
            check(ok && p.solved(), "benchmark solve");
        }
        long elapsed = System.nanoTime() - start;
        double micros = elapsed / 1000.0 / count;
        System.out.println(String.format(Locale.ROOT,
                "BENCHMARK: Hard solve average %.1f us over %d puzzles (no per-frame delay)", micros, count));
        checks++;
    }

    private static int countMissing(CatGrid p) {
        int n = 0;
        for (int i = 0; i < p.n * p.n; i++) {
            if (!p.given[i] && p.grid[i] != p.solution[i]) {
                n++;
            }
        }
        return n;
    }

    private static void reset(boolean enabled, boolean autoRedo, int pauseMs) {
        AutoPlayConfig.enabled = enabled;
        AutoPlayConfig.autoRedo = autoRedo;
        AutoPlayConfig.redoPauseMs = pauseMs;
        AutoPlayConfig.puzzlesStarted = 0L;
        AutoPlayConfig.puzzlesSolved = 0L;
        AutoPlayConfig.puzzlesFailed = 0L;
        AutoPlayConfig.totalSolveMs = 0L;
        for (int i = 0; i < AutoPlayConfig.bestMs.length; i++) {
            AutoPlayConfig.bestMs[i] = -1L;
        }
        PurrzleAutoPlay.onAutoPlayChanged(enabled);
        AutoPlayConfig.puzzlesFailed = 0L;
        AutoPlayConfig.puzzlesStarted = 0L;
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("FAILED: " + message);
        }
    }
}
