package dev.phonelink.autoplay;

import dev.thephonemod.ThePhoneMod;
import dev.phonelink.autoplay.mixin.RelayClientAccessor;
import dev.thephonemod.proto.Proto;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Central gate for online score uploads.
 *
 * The global master switch must allow uploads before any per-game preference is considered.
 * Every check reads the live configuration immediately before the score is handed to the relay.
 * PhoneLink has no score-delete command, so uploads can only be prevented, not removed online.
 */
public final class ScorePrivacy {
    public static final String RHYTHM = "rhythm";

    private static final String ONLINE_DELETE_LIMITATION =
            "PhoneLink relay has no score-delete or account-data deletion command. "
                    + "Online records cannot be removed; local history can be cleared in LOCAL.";

    private static final Object LOCK = new Object();
    private static int blockedCount;
    private static String lastBlockedGame = "";
    private static String lastBlockedSource = "";
    private static long lastBlockedAt;
    private static long lastQueuedAt;
    private static long lastWrittenAt;
    private static int writtenCount;
    private static long lastDeletionAt;
    private static String lastDeletionSummary = "";
    private static long lastOnlineAttemptAt;
    private static String lastOnlineAttemptSummary = "";
    private static String lastDisableNote = "";
    private static long lastDisableNoteAt;

    private ScorePrivacy() {
    }

    public static boolean allowed(String game) {
        if (game == null || !ScoreGames.isKnownId(game)) {
            return false;
        }
        return AutoPlayConfig.uploadAllowed(game);
    }

    public static boolean rhythmAllowed() {
        return allowed(RHYTHM);
    }

    public static boolean globalBlocked() {
        return !AutoPlayConfig.scoreUpload;
    }

    public static boolean gamePreference(String game) {
        return ScoreGames.isKnownId(game) && AutoPlayConfig.gameUploadPreference(game);
    }

    public static String statusFor(String game) {
        if (game == null || !ScoreGames.isKnownId(game)) {
            return "UNKNOWN";
        }
        if (!AutoPlayConfig.scoreUpload) {
            return "BLOCKED (global)";
        }
        if (!AutoPlayConfig.gameUploadPreference(game)) {
            return "BLOCKED (game)";
        }
        ScoreGames.GameDef def = ScoreGames.byId(game);
        return def != null && def.onlineUploadSupported() ? "ALLOWED" : "NO UPLOAD PATH";
    }

    public static String shortStatusFor(String game) {
        String s = statusFor(game);
        return switch (s) {
            case "ALLOWED" -> "ALLOWED";
            case "NO UPLOAD PATH" -> "NO PATH";
            case "BLOCKED (global)" -> "GLOBAL";
            case "BLOCKED (game)" -> "OFF";
            default -> "?";
        };
    }

    /** Game-level gate used by the shared score submission boundary. */
    public static boolean allowGameUpload(String game, String source) {
        if (allowed(game)) {
            return true;
        }
        noteBlocked(game, source);
        return false;
    }

    /** Protocol-level gate used by the relay queue and encrypted channel. */
    public static boolean protocolAllowed(byte opcode) {
        if (opcode != Proto.C_RHYTHM_SCORE) {
            return true;
        }
        return allowGameUpload(RHYTHM, "relay protocol");
    }

    public static void noteProtocolQueued(byte opcode) {
        if (opcode != Proto.C_RHYTHM_SCORE) {
            return;
        }
        synchronized (LOCK) {
            lastQueuedAt = System.currentTimeMillis();
        }
    }

    public static void noteProtocolWritten(byte opcode) {
        if (opcode != Proto.C_RHYTHM_SCORE) {
            return;
        }
        synchronized (LOCK) {
            lastWrittenAt = System.currentTimeMillis();
            writtenCount++;
        }
    }

    public static void noteBlocked(String game, String source) {
        synchronized (LOCK) {
            blockedCount++;
            lastBlockedGame = game == null ? "?" : game;
            lastBlockedSource = source == null ? "" : source;
            lastBlockedAt = System.currentTimeMillis();
        }
    }

    public static String setGlobalUploadsAllowed(boolean allowed) {
        AutoPlayConfig.scoreUpload = allowed;
        AutoPlayConfig.save();
        long queuedAt;
        synchronized (LOCK) {
            queuedAt = lastQueuedAt;
        }
        int purged = allowed ? 0 : purgeQueuedUploads();
        long now = System.currentTimeMillis();
        String note;
        if (allowed) {
            note = "Uploads follow per-game settings. Rhythm preference is "
                    + (AutoPlayConfig.scoreUploadRhythm ? "ON" : "OFF") + ".";
        } else if (purged > 0) {
            note = "All uploads blocked. Cancelled " + purged + " queued upload(s).";
        } else if (queuedAt > 0L && now - queuedAt < 15000L) {
            note = "All uploads blocked. A recent upload may already be with the server.";
        } else {
            note = "All uploads blocked. No pending uploads.";
        }
        synchronized (LOCK) {
            lastDisableNote = note;
            lastDisableNoteAt = now;
        }
        return note;
    }

    public static String setGameUpload(String game, boolean enabled) {
        if (!ScoreGames.isKnownId(game)) {
            return "Unknown game.";
        }
        AutoPlayConfig.setGameUpload(game, enabled);
        String title = ScoreGames.byId(game).title();
        int purged = enabled ? 0 : (RHYTHM.equals(game) ? purgeQueuedUploads() : 0);
        String note;
        if (enabled) {
            note = AutoPlayConfig.scoreUpload
                    ? title + " uploads enabled."
                    : title + " preference saved; global block still overrides it.";
        } else if (purged > 0) {
            note = title + " uploads blocked. Cancelled " + purged + " queued upload(s).";
        } else {
            note = AutoPlayConfig.scoreUpload
                    ? title + " uploads blocked."
                    : title + " preference saved; global block still overrides it.";
        }
        synchronized (LOCK) {
            lastDisableNote = note;
            lastDisableNoteAt = System.currentTimeMillis();
        }
        return note;
    }

    /** Removes queued score frames from PhoneLink's relay queue. */
    public static int purgeQueuedUploads() {
        try {
            Object relay = ThePhoneMod.relay;
            if (relay instanceof RelayClientAccessor accessor) {
                Object lock = accessor.phonelinkAutoplay$writeLock();
                if (lock == null) {
                    return 0;
                }
                synchronized (lock) {
                    return purgeFrames(accessor.phonelinkAutoplay$mainQueue(), Proto.C_RHYTHM_SCORE)
                            + purgeFrames(accessor.phonelinkAutoplay$held(), Proto.C_RHYTHM_SCORE);
                }
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    /** Counts queued score frames waiting in PhoneLink's relay queue. */
    public static int pendingUploadCount() {
        try {
            Object relay = ThePhoneMod.relay;
            if (relay instanceof RelayClientAccessor accessor) {
                Object lock = accessor.phonelinkAutoplay$writeLock();
                if (lock == null) {
                    return 0;
                }
                synchronized (lock) {
                    return countFrames(accessor.phonelinkAutoplay$mainQueue(), Proto.C_RHYTHM_SCORE)
                            + countFrames(accessor.phonelinkAutoplay$held(), Proto.C_RHYTHM_SCORE);
                }
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    /** Pure helpers used by queue cleanup and tests. */
    public static int countFrames(Deque<byte[]> queue, byte opcode) {
        if (queue == null) {
            return 0;
        }
        int n = 0;
        for (byte[] frame : queue) {
            if (frame != null && frame.length > 0 && frame[0] == opcode) {
                n++;
            }
        }
        return n;
    }

    public static int purgeFrames(Deque<byte[]> queue, byte opcode) {
        if (queue == null) {
            return 0;
        }
        int before = queue.size();
        queue.removeIf(frame -> frame != null && frame.length > 0 && frame[0] == opcode);
        return before - queue.size();
    }

    public static void noteLocalDeletion(LocalScoreManager.DeleteResult result) {
        if (result == null || !result.deletedAny()) {
            return;
        }
        synchronized (LOCK) {
            lastDeletionAt = result.at();
            lastDeletionSummary = result.message();
        }
    }

    public static void noteOnlineAttempt(LocalScoreManager.DeleteResult result) {
        if (result == null) {
            return;
        }
        synchronized (LOCK) {
            lastOnlineAttemptAt = result.at();
            lastOnlineAttemptSummary = result.message();
        }
    }

    public static boolean serverDeleteSupported() {
        return false;
    }

    public static boolean accountDataDeleteSupported() {
        return false;
    }

    public static String onlineDeleteLimitation() {
        return ONLINE_DELETE_LIMITATION;
    }

    public static int blockedCount() {
        synchronized (LOCK) {
            return blockedCount;
        }
    }

    public static String lastBlockedSummary() {
        synchronized (LOCK) {
            if (blockedCount == 0) {
                return "None";
            }
            return blockedCount + " (" + lastBlockedSource + " · "
                    + LocalScoreManager.formatTime(lastBlockedAt) + ")";
        }
    }

    public static String lastUploadSummary() {
        synchronized (LOCK) {
            if (lastWrittenAt == 0L) {
                return "None";
            }
            return writtenCount + " sent " + LocalScoreManager.formatTime(lastWrittenAt)
                    + " (may have reached server)";
        }
    }

    public static String lastSuccessfulDeletionSummary() {
        synchronized (LOCK) {
            if (lastDeletionAt == 0L) {
                return "None";
            }
            return LocalScoreManager.formatTime(lastDeletionAt) + " · " + lastDeletionSummary;
        }
    }

    public static String lastOnlineAttemptSummary() {
        synchronized (LOCK) {
            if (lastOnlineAttemptAt == 0L) {
                return "None";
            }
            return LocalScoreManager.formatTime(lastOnlineAttemptAt) + " · " + lastOnlineAttemptSummary;
        }
    }

    public static String lastDisableNote() {
        synchronized (LOCK) {
            return lastDisableNote;
        }
    }

    public static void resetTrackingForTests() {
        synchronized (LOCK) {
            blockedCount = 0;
            lastBlockedGame = "";
            lastBlockedSource = "";
            lastBlockedAt = 0L;
            lastQueuedAt = 0L;
            lastWrittenAt = 0L;
            writtenCount = 0;
            lastDeletionAt = 0L;
            lastDeletionSummary = "";
            lastOnlineAttemptAt = 0L;
            lastOnlineAttemptSummary = "";
            lastDisableNote = "";
            lastDisableNoteAt = 0L;
        }
    }

    /** Test helper for an empty relay queue. */
    public static Deque<byte[]> newQueueForTests() {
        return new ArrayDeque<>();
    }
}
