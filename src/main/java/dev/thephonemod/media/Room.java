package dev.thephonemod.media;

import com.sun.management.OperatingSystemMXBean;
import dev.thephonemod.Config;
import dev.thephonemod.ThePhoneMod;
import java.lang.management.ManagementFactory;
import java.util.Locale;

// Windows ends the whole game when the computer runs out of memory, so the camera gives some back before that
public final class Room {
    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    private static final long LOW = 1_800L << 20;
    private static final long NONE = 700L << 20;
    private static long lookedAt;
    private static volatile int left = 2;
    private static long pauseUntil;
    private static int failed;
    private static boolean told;

    private Room() {
    }

    // 2 is plenty, 1 is little, 0 is almost nothing
    public static int left() {
        long now = System.currentTimeMillis();
        if (WINDOWS && now - lookedAt > 1000L) {
            lookedAt = now;
            long free = free();
            int was = left;
            left = free < NONE ? 0 : free < LOW ? 1 : free > LOW * 5 / 4 ? 2 : Math.max(1, was);
            if (left < was) {
                ThePhoneMod.LOG.warn("The Phone Mod: the computer only has {} MB of memory left, the camera uses a smaller picture", free >> 20);
                if (!told) {
                    told = true;
                    ThePhoneMod.ui().toast("Your computer is low on memory, the camera picture is smaller now");
                }
            }
        }

        return left;
    }

    private static long free() {
        try {
            return ((OperatingSystemMXBean)ManagementFactory.getOperatingSystemMXBean()).getFreeSwapSpaceSize();
        } catch (LinkageError | ClassCastException e) {
            return Long.MAX_VALUE;
        }
    }

    public static Config.VideoQuality fit(Config.VideoQuality q) {
        int most = switch (left()) {
            case 0 -> 0;
            case 1 -> Config.VideoQuality.HIGH.ordinal();
            default -> Config.VideoQuality.UHD.ordinal();
        };
        return q.ordinal() > most ? Config.VideoQuality.values()[most] : q;
    }

    static boolean waiting() {
        return System.currentTimeMillis() < pauseUntil;
    }

    public static void failed(Throwable why) {
        failed++;
        pauseUntil = System.currentTimeMillis() + Math.min(60_000L, 1000L << Math.min(failed, 6));
        if (failed == 1) {
            ThePhoneMod.LOG.warn("The Phone Mod: a camera picture failed", why);
        } else if (failed == 4) {
            ThePhoneMod.ui().toast("The camera can't keep going right now, it will try again");
        }
    }

    static void worked() {
        failed = 0;
    }
}
