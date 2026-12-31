package dev.thephonemod.media;

import dev.thephonemod.Config;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.web.WebPage;
import java.io.IOException;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;

public final class WebCamera {
    private static final int WIDTH = 720;
    private static final int HEIGHT = 1280;
    private static final AtomicInteger flying = new AtomicInteger();
    private static volatile WebPage to;
    private static volatile long sentAt;
    private static boolean failed;

    private WebCamera() {
    }

    public static boolean on() {
        return to != null;
    }

    public static void start(WebPage page, boolean back) {
        to = page;
        flying.set(0);
        Capture.setSelfie(!back);
    }

    public static void stop(WebPage page) {
        if (to == page) {
            to = null;
        }
    }

    static boolean due() {
        long since = System.currentTimeMillis() - sentAt;
        return to != null && since >= 1000 / Math.max(10, Math.min(30, Config.videoFps)) - 4 && (flying.get() < 2 || since > 1500L);
    }

    static void requested() {
        if (flying.get() >= 2) {
            flying.set(0);
        }

        flying.incrementAndGet();
        sentAt = System.currentTimeMillis();
    }

    static void picture(CameraFeed.Shot s) throws IOException {
        WebPage page = to;
        if (page == null) {
            return;
        }

        try {
            byte[] jpeg = Images.jpeg(Images.fromArgb(s.argb(WIDTH, HEIGHT), WIDTH, HEIGHT), 0.75F);
            page.film(Base64.getEncoder().encodeToString(jpeg), () -> flying.updateAndGet(n -> Math.max(0, n - 1)));
        } catch (IOException e) {
            if (!failed) {
                ThePhoneMod.LOG.warn("The Phone Mod: a camera picture for Discord failed", e);
            }

            failed = true;
        }
    }
}
