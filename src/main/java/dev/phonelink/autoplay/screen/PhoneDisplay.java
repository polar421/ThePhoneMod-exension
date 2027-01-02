package dev.phonelink.autoplay.screen;

/**
 * Shared display settings for the physical phone in flat (desktop) and VR mode.
 * The phone UI texture always has a 1:2 aspect and is composited over an opaque dark background.
 */
public final class PhoneDisplay {
    /** Opaque dark background used behind every phone UI frame (ARGB 0xFF0B0B0F). */
    public static final int BACKGROUND_ARGB = 0xFF0B0B0F;
    public static final float BACKGROUND_R = 11.0F / 255.0F;
    public static final float BACKGROUND_G = 11.0F / 255.0F;
    public static final float BACKGROUND_B = 15.0F / 255.0F;

    /** Logical phone layout aspect: width / height. Matches PhoneUi.phoneSize(). */
    public static final float UI_ASPECT = 0.5F;
    /** Dark rounded frame PhoneLink leaves around each UI page inside the texture. */
    public static final int UI_FRAME_PADDING = 5;

    private PhoneDisplay() {
    }

    /**
     * Horizontal UV edge of the rendered UI region in PhoneScreenTexture's full-window target.
     * Matches PhoneLink's own PhoneScreenTexture formula, including integer pixel truncation.
     */
    public static float u1(int uiW, double guiScale, int targetWidth) {
        if (uiW <= 0 || targetWidth <= 0 || !(guiScale > 0.0)) {
            return 0.0F;
        }
        double pixels = (int) (uiW * guiScale);
        return clamp01((float) (pixels / targetWidth));
    }

    /**
     * Vertical UV edge of the rendered UI region in PhoneScreenTexture's full-window target.
     */
    public static float v1(int uiH, double guiScale, int targetHeight) {
        if (uiH <= 0 || targetHeight <= 0 || !(guiScale > 0.0)) {
            return 0.0F;
        }
        double pixels = (int) (uiH * guiScale);
        return clamp01((float) (pixels / targetHeight));
    }

    private static float clamp01(float value) {
        if (!Float.isFinite(value)) {
            return 0.0F;
        }
        return Math.max(0.0F, Math.min(1.0F, value));
    }
}
