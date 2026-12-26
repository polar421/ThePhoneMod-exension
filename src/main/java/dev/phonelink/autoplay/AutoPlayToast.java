package dev.phonelink.autoplay;

import dev.thephonemod.ThePhoneMod;

/** Short phone toasts for Auto Play gate events. Rate limited so they do not spam. */
public final class AutoPlayToast {
    private static final long COOLDOWN_MS = 4000L;
    private static long lastScoreAt;
    private static long lastSkipAt;

    private AutoPlayToast() {
    }

    public static void scoreBlocked() {
        long now = System.currentTimeMillis();
        if (now - lastScoreAt < COOLDOWN_MS) {
            return;
        }
        lastScoreAt = now;
        boolean privacy = !AutoPlayConfig.enabled && ScorePrivacyConfig.blockScores;
        show(privacy ? "Score Privacy ON: score not saved" : "Auto Play ON: score not saved");
    }

    public static void skippedAgainstPlayer() {
        long now = System.currentTimeMillis();
        if (now - lastSkipAt < COOLDOWN_MS) {
            return;
        }
        lastSkipAt = now;
        show("Auto Play skipped: playing another player");
    }

    /** Clears the rate limits. Used by tests. */
    static void reset() {
        lastScoreAt = 0L;
        lastSkipAt = 0L;
    }

    private static void show(String text) {
        try {
            if (ThePhoneMod.ui() != null) {
                ThePhoneMod.ui().toast(text);
            }
        } catch (Throwable ignored) {
        }
    }
}
