package dev.thephonemod.call;

import dev.thephonemod.Config;
import dev.thephonemod.ThePhoneMod;

public final class VideoPace {
    private static final double[] MOST = {220_000, 400_000, 700_000, 1_250_000, 1_250_000};
    private static final double[] MOST_HD = {180_000, 320_000, 800_000, 1_800_000, 4_200_000};
    private static final double[] LEAST_HD = {0, 90_000, 200_000, 480_000, 1_250_000};
    private static final double LEAST = 30_000;
    private static final int SMOOTH_FPS = 20;
    private static final int LATE_MS = 220;

    private static boolean hd;
    private static int hdLevel;
    private static double budget;
    private static double saved;
    private static long savedAt;
    private static long lastCut;
    private static long lastRise;
    private static float sharp = 0.6F;
    private static int level = 3;
    private static int tooBig;
    private static int small;
    private static int cuts;
    private static double ceiling;
    private static long ceilingAt;
    private static long lastTrouble;
    private static int lateBefore;
    private static long holdUntil;
    private static long settledAt;

    private VideoPace() {
    }

    private static double most() {
        int q = ThePhoneMod.calls.effectiveQuality().ordinal();
        return hd ? Math.min(MOST_HD[q], ThePhoneMod.relay.mediaBytes * 0.77) : MOST[q];
    }

    static synchronized void begin() {
        hd = false;
        long now = System.currentTimeMillis();
        hdLevel = Config.VideoQuality.values().length - 1;
        budget = Math.min(most(), 520_000);
        saved = 0.0;
        savedAt = now;
        lastCut = now;
        lastRise = now;
        sharp = 0.6F;
        level = Config.videoQuality.ordinal();
        tooBig = 0;
        small = 0;
        cuts = 0;
        ceiling = Double.MAX_VALUE;
        lateBefore = 0;
        holdUntil = 0L;
        settledAt = 0L;
    }

    public static synchronized boolean room() {
        long now = System.currentTimeMillis();
        if (budget <= 0.0) {
            begin();
        }

        if (now - lastRise >= 1000L) {
            lastRise = now;
            if (now - lastCut > 3500L && budget < most()) {
                boolean near = budget > ceiling * 0.8;
                budget = Math.min(most(), near ? budget * 1.02 + 500 : budget * 1.12 + 8_000);
                if (near && now - lastCut > 20000L && now - ceilingAt > 10000L) {
                    ceiling *= 1.5;
                    ceilingAt = now;
                }
            }
        }

        budget = Math.min(budget, most());
        saved = Math.min(budget * 0.25, saved + budget * Math.min(1000L, now - savedAt) / 1000.0);
        savedAt = now;
        return saved >= 0.0 && now >= holdUntil;
    }

    public static synchronized boolean open() {
        hd = true;
        room();
        return System.currentTimeMillis() >= holdUntil;
    }

    public static synchronized long hdBits() {
        return (long)(Math.min(budget, most()) * 8 * 0.9);
    }

    public static synchronized int hdFps() {
        return switch (Config.num("call.slow", 0)) {
            case 1 -> budget < 150_000 ? 20 : budget < 400_000 ? 30 : 60;
            case 2 -> budget < 60_000 ? 30 : 60;
            default -> budget < 60_000 ? 20 : budget < 130_000 ? 30 : 60;
        };
    }

    public static synchronized Config.VideoQuality hdSize(Config.VideoQuality chosen) {
        double have = budget <= 0.0 ? 420_000 : budget;
        int slow = Config.num("call.slow", 0);
        have *= slow == 1 ? 2.0 : slow == 2 ? 0.6 : 1.0;
        while (hdLevel > 0 && have < LEAST_HD[hdLevel]) {
            hdLevel--;
        }

        while (hdLevel < LEAST_HD.length - 1 && have > LEAST_HD[hdLevel + 1] * 1.25) {
            hdLevel++;
        }

        return Config.VideoQuality.values()[Math.min(hdLevel, chosen.ordinal())];
    }

    static synchronized void sentHd(int raw) {
        saved = Math.max(-budget, saved - raw);
    }

    public static synchronized Config.VideoQuality size(Config.VideoQuality chosen) {
        hd = false;
        level = Math.max(0, Math.min(level, chosen.ordinal()));
        return Config.VideoQuality.values()[level];
    }

    public static synchronized float sharpness(float most) {
        return Math.min(sharp, most);
    }

    public static synchronized void sent(int raw, float most, Config.VideoQuality chosen) {
        saved -= raw;
        double want = budget / Math.max(5, Math.min(SMOOTH_FPS, Config.videoFps));
        if (raw > want * 1.1) {
            small = 0;
            if (sharp > 0.42F) {
                sharp = Math.max(0.42F, sharp - (raw > want * 1.6 ? 0.05F : 0.02F));
            } else if (raw > want * 1.35 && ++tooBig >= 8 && level > 0) {
                level--;
                tooBig = 0;
                sharp = 0.55F;
            }
        } else if (raw < want * 0.85) {
            tooBig = 0;
            if (sharp < most) {
                sharp = Math.min(most, sharp + 0.01F);
            } else if (level < chosen.ordinal() && raw < want * 0.5 && ++small >= 40) {
                level++;
                small = 0;
                sharp = 0.55F;
            }
        }
    }

    public static void slow() {
        cut(0.7, false);
    }

    static void reaching(float part) {
        if (part < 0.9F) {
            cut(Math.max(0.5, part), true);
        }
    }

    public static synchronized void late(int ms) {
        long now = System.currentTimeMillis();
        boolean twice = lateBefore > LATE_MS / 2;
        lateBefore = ms;
        if ((ms > LATE_MS || ms > LATE_MS / 2 && twice) && now >= settledAt) {
            lastCut = Math.min(lastCut, now - 800L);
            cut(ms > 900 ? 0.55 : ms > 450 ? 0.7 : 0.82, ms < 4000);
            holdUntil = now + Math.min(1500L, ms - 80L);
            settledAt = now + Math.min(3000L, ms) + 700L;
        }
    }

    private static synchronized void cut(double to, boolean measured) {
        long now = System.currentTimeMillis();
        if (now - lastCut >= 800L) {
            lastCut = now;
            if (measured || now - lastTrouble > 3000L) {
                ceiling = Math.min(ceiling, budget);
                ceilingAt = now;
            }

            lastTrouble = now;
            budget = Math.max(LEAST, budget * to);
            saved = Math.min(saved, 0.0);
            if (++cuts == 1 && ThePhoneMod.calls.state() == CallManager.State.ACTIVE) {
                ThePhoneMod.LOG.info("The Phone Mod: the connection can't keep up with the video, making it smaller");
            }
        }
    }
}
