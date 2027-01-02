package dev.phonelink.autoplay;

import dev.thephonemod.Config;

/** Raises the PhoneLink Video FPS setting limit from 30 to 120. */
public final class VideoFpsSettings {
    public static final int MAX_FPS = 120;
    private static final int[] STEPS = {10, 15, 20, 25, 30, 60, 90, 120};

    private VideoFpsSettings() {
    }

    public static void cycle() {
        int cur = Config.videoFps;
        int next = STEPS[0];
        for (int step : STEPS) {
            if (step > cur) {
                next = step;
                break;
            }
        }
        Config.videoFps = next;
        Config.save();
        DebugLog.log("EXT", "PhoneLink video FPS set to " + next);
    }

    public static int clamp(int fps) {
        return Math.max(2, Math.min(MAX_FPS, fps));
    }
}
