package dev.thephonemod.media;

import dev.thephonemod.Config;
import dev.thephonemod.video.SoundPlayer;
import dev.thephonemod.web.Safari;

public final class MediaVolume {
    private static float sent = -1.0F;

    private MediaVolume() {
    }

    public static float curve() {
        return Config.mediaVolume * Config.mediaVolume;
    }

    public static float level() {
        return curve() * SoundPlayer.masterVolume();
    }

    public static float set(float v) {
        Config.mediaVolume = Math.max(0.0F, Math.min(1.0F, Math.round(v * 20.0F) / 20.0F));
        tick();
        return Config.mediaVolume;
    }

    public static void tick() {
        float now = level();
        if (now != sent) {
            sent = now;
            WebView.applyVolume();
            Safari.volume();
        }
    }
}
