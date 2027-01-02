package dev.phonelink.autoplay;

import dev.thephonemod.ThePhoneMod;
import dev.phonelink.autoplay.ai.CatGridAI;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.games.CatGrid;

/** Coordinates Purrzle solving, completion tracking and Auto Redo. Runs on the client thread only. */
public final class PurrzleAutoPlay {
    public static final int ACTION_NONE = 0;
    public static final int ACTION_SOLVE = 1;
    public static final int ACTION_REDO = 2;
    private static final long SAVE_INTERVAL_MS = 1000L;

    private static CatGrid grid;
    private static CatGrid stageGrid;
    private static CatGrid completedGrid;
    private static CatGrid redoGrid;
    private static boolean attemptActive;
    private static boolean completionSeen;
    private static boolean solving;
    private static int runCount;
    private static boolean dirty;
    private static long lastSaveMs;

    private PurrzleAutoPlay() {
    }

    public static int runCount() {
        return runCount;
    }

    /** Remembers the CatGrid of the active Purrzle stage so the panel and tick handler can see it. */
    public static void noteActiveGrid(CatGrid p) {
        stageGrid = p;
    }

    public static CatGrid currentGrid() {
        return stageGrid;
    }

    public static long completionTimeMs(CatGrid p, long nowMs) {
        if (p == null) {
            return -1L;
        }
        long end = p.solved() && p.solvedAt > 0L ? p.solvedAt : nowMs;
        return Math.max(0L, end - p.startedAt);
    }

    public static void seedBest(CatGrid p, long existingMs) {
        if (p == null || existingMs <= 0L) {
            return;
        }
        int ord = p.level.ordinal();
        if (ord < 0 || ord >= AutoPlayConfig.bestMs.length) {
            return;
        }
        if (AutoPlayConfig.bestMs[ord] < 0L) {
            AutoPlayConfig.bestMs[ord] = existingMs;
            dirty = true;
        }
    }

    /** Registers a newly created puzzle. Returns true when Auto Play should solve it now. */
    public static boolean onPuzzleCreated(CatGrid p, long nowMs) {
        if (p == null) {
            return false;
        }
        if (grid != null && grid != p && attemptActive && !grid.solved()) {
            recordFailed();
        }
        grid = p;
        attemptActive = false;
        completionSeen = false;
        redoGrid = null;
        if (!AutoPlay.enabled() || p.solved()) {
            return false;
        }
        AutoPlayConfig.puzzlesStarted++;
        attemptActive = true;
        markDirty();
        DebugLog.log("EXT-AUTOPLAY", "Purrzle started level=" + p.level + " started=" + AutoPlayConfig.puzzlesStarted);
        return true;
    }

    /** Called at the start of each Purrzle draw. Returns ACTION_NONE, ACTION_SOLVE or ACTION_REDO. */
    public static int beforeDraw(CatGrid p, long nowMs) {
        if (p == null) {
            return ACTION_NONE;
        }
        if (!AutoPlay.enabled()) {
            onInactive(p, nowMs);
            return ACTION_NONE;
        }
        if (grid != p) {
            onPuzzleCreated(p, nowMs);
        }
        if (!p.solved()) {
            return attemptActive && !solving ? ACTION_SOLVE : ACTION_NONE;
        }
        if (completedGrid != p) {
            recordSolved(p, nowMs);
        }
        if (!AutoPlayConfig.autoRedo || !completionSeen || redoGrid == p) {
            return ACTION_NONE;
        }
        long solvedAt = p.solvedAt > 0L ? p.solvedAt : nowMs;
        if (nowMs - solvedAt < AutoPlayConfig.redoPauseMs) {
            return ACTION_NONE;
        }
        redoGrid = p;
        DebugLog.log("EXT-AUTOPLAY", "Purrzle auto redo requested level=" + p.level);
        return ACTION_REDO;
    }

    /** Solves the puzzle in one main-thread pass. Returns true when it is solved. */
    public static boolean solveNow(CatGrid p, long nowMs, CatGridAI.Sink sink) {
        if (p == null || sink == null || !AutoPlay.enabled() || solving) {
            return false;
        }
        solving = true;
        try {
            boolean ok;
            try {
                ok = CatGridAI.solve(p, sink);
            } catch (Throwable t) {
                ok = false;
            }
            if (ok && p.solved()) {
                completionSeen = false;
                recordSolved(p, nowMs);
                attemptActive = false;
                DebugLog.log("EXT-AUTOPLAY", "Purrzle solved level=" + p.level);
                return true;
            }
            if (attemptActive && grid == p && !p.solved()) {
                recordFailed();
                attemptActive = false;
            }
            DebugLog.log("EXT-AUTOPLAY", "Purrzle solve failed level=" + p.level);
            return false;
        } finally {
            solving = false;
        }
    }

    /** Called after the Purrzle screen finished drawing, so completion UI was really shown. */
    public static void onFrameDrawn(CatGrid p, long nowMs) {
        if (p == null) {
            return;
        }
        if (AutoPlay.enabled() && p == grid && p.solved()) {
            completionSeen = true;
        } else if (p == grid && !p.solved()) {
            completionSeen = false;
        }
    }

    /** Called when the player leaves Purrzle, closes the phone or turns Auto Play off. */
    public static void onInactive(CatGrid p, long nowMs) {
        if (p != null && p.solved() && completedGrid != p) {
            completedGrid = p;
        }
        endSession(nowMs);
    }

    public static void onAutoPlayChanged(boolean nowEnabled) {
        endSession(System.currentTimeMillis());
    }

    public static void onClientTick() {
        long now = System.currentTimeMillis();
        try {
            Object ui = ThePhoneMod.ui();
            boolean open = Compat.phoneOpen();
            String app = ui == null ? "" : MixinReflect.enumName(ui, "app");
            CatGrid p = stageGrid;
            boolean active = AutoPlay.enabled() && open && "PURRZLE".equals(app) && p != null;
            if (!active) {
                onInactive(p, now);
            } else if (grid != null && grid != p) {
                onPuzzleCreated(p, now);
            }
            flushIfDue(now);
        } catch (Throwable t) {
            resetState();
        }
    }

    private static void endSession(long nowMs) {
        if (attemptActive && grid != null && !grid.solved()) {
            recordFailed();
        }
        boolean had = grid != null || attemptActive || runCount != 0 || dirty;
        grid = null;
        attemptActive = false;
        completionSeen = false;
        redoGrid = null;
        runCount = 0;
        if (had && dirty) {
            AutoPlayConfig.save();
            dirty = false;
            lastSaveMs = nowMs;
        }
    }

    private static void resetState() {
        grid = null;
        stageGrid = null;
        attemptActive = false;
        completionSeen = false;
        redoGrid = null;
        runCount = 0;
        solving = false;
    }

    private static void recordSolved(CatGrid p, long nowMs) {
        if (p == null || completedGrid == p) {
            return;
        }
        completedGrid = p;
        if (grid == p) {
            attemptActive = false;
        }
        long solvedAt = p.solvedAt > 0L ? p.solvedAt : nowMs;
        long ms = Math.max(0L, solvedAt - p.startedAt);
        AutoPlayConfig.puzzlesSolved++;
        AutoPlayConfig.totalSolveMs += ms;
        int ord = p.level.ordinal();
        if (ord >= 0 && ord < AutoPlayConfig.bestMs.length) {
            long best = AutoPlayConfig.bestMs[ord];
            if (best < 0L || ms < best) {
                AutoPlayConfig.bestMs[ord] = ms;
            }
        }
        if (AutoPlay.enabled()) {
            runCount++;
        }
        markDirty();
    }

    private static void recordFailed() {
        AutoPlayConfig.puzzlesFailed++;
        markDirty();
        DebugLog.log("EXT-AUTOPLAY", "Purrzle attempt failed; total failed=" + AutoPlayConfig.puzzlesFailed);
    }

    private static void markDirty() {
        dirty = true;
    }

    private static void flushIfDue(long nowMs) {
        if (dirty && nowMs - lastSaveMs >= SAVE_INTERVAL_MS) {
            AutoPlayConfig.save();
            dirty = false;
            lastSaveMs = nowMs;
        }
    }
}
