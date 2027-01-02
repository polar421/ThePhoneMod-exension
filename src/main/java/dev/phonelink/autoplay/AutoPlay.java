package dev.phonelink.autoplay;

import dev.thephonemod.ThePhoneMod;

public final class AutoPlay {
    public static final int MIN_RHYTHM_RATE = 1;
    public static final int MAX_RHYTHM_RATE = 100;
    private static final int[] PAUSE_STEPS = {0, 250, 500, 1000, 2000};

    private AutoPlay() {
    }

    public static boolean enabled() {
        return AutoPlayConfig.enabled;
    }

    /** Scores, stats, rewards and uploads are off while Auto Play or Score Privacy is on. */
    public static boolean scoresAllowed() {
        return !AutoPlayConfig.enabled && !ScorePrivacyConfig.blockScores;
    }

    public static void toggle() {
        AutoPlayConfig.enabled = !AutoPlayConfig.enabled;
        PurrzleAutoPlay.onAutoPlayChanged(AutoPlayConfig.enabled);
        if (!AutoPlayConfig.enabled) {
            ChessAutoPlay.cancel();
        }
        AutoPlayConfig.save();
        DebugLog.log("EXT-AUTOPLAY", "Auto Play " + (AutoPlayConfig.enabled ? "ON" : "OFF"));
        if (ThePhoneMod.ui() != null) {
            ThePhoneMod.ui().toast("Autoplay " + (AutoPlayConfig.enabled ? "ON" : "OFF"));
        }
    }

    public static void toggleAutoRedo() {
        AutoPlayConfig.autoRedo = !AutoPlayConfig.autoRedo;
        AutoPlayConfig.save();
        DebugLog.log("EXT-AUTOPLAY", "Auto Redo " + (AutoPlayConfig.autoRedo ? "ON" : "OFF"));
        if (ThePhoneMod.ui() != null) {
            ThePhoneMod.ui().toast("Auto Redo " + (AutoPlayConfig.autoRedo ? "ON" : "OFF"));
        }
    }

    public static void cycleRedoPause() {
        int cur = AutoPlayConfig.redoPauseMs;
        int next = 0;
        for (int step : PAUSE_STEPS) {
            if (step > cur) {
                next = step;
                break;
            }
        }
        AutoPlayConfig.redoPauseMs = next;
        AutoPlayConfig.save();
        DebugLog.log("EXT-AUTOPLAY", "Redo pause " + pauseLabel(next));
        if (ThePhoneMod.ui() != null) {
            ThePhoneMod.ui().toast("Redo pause " + pauseLabel(next));
        }
    }

    public static int clampRhythmRate(int rate) {
        return Math.max(MIN_RHYTHM_RATE, Math.min(MAX_RHYTHM_RATE, rate));
    }

    public static void setRhythmRate(int rate) {
        int next = clampRhythmRate(rate);
        AutoPlayConfig.rhythmRate = next;
        AutoPlayConfig.save();
        DebugLog.log("EXT-AUTOPLAY", "Keybeat rate " + next + "x");
        if (ThePhoneMod.ui() != null) {
            ThePhoneMod.ui().toast("Keybeat rate " + next + "x");
        }
    }

    public static void setRhythmRate(String text) {
        if (text == null) {
            return;
        }
        String s = text.trim();
        if (s.isEmpty()) {
            return;
        }
        try {
            setRhythmRate(Integer.parseInt(s));
        } catch (NumberFormatException ignored) {
        }
    }

    private static String pauseLabel(int ms) {
        if (ms <= 0) {
            return "0ms";
        }
        if (ms % 1000 == 0) {
            return (ms / 1000) + "s";
        }
        return ms + "ms";
    }
}
