package dev.phonelink.autoplay;

/** Frame-rate pacer for high PhoneLink video FPS settings. */
public final class VideoCapturePacer {
    private static long lastGrantAt;
    private static boolean pending;

    private VideoCapturePacer() {
    }

    public static boolean grant(long intervalMs) {
        long now = System.currentTimeMillis();
        if (now - lastGrantAt >= intervalMs) {
            lastGrantAt = now;
            pending = true;
            return true;
        }
        pending = false;
        return false;
    }

    public static boolean consume() {
        boolean value = pending;
        pending = false;
        return value;
    }
}
