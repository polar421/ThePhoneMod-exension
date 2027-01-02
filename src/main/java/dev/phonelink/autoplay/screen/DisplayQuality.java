package dev.phonelink.autoplay.screen;

import dev.phonelink.autoplay.vr.PhoneVrConfig;

/**
 * Shared resolution and display-quality math for the physical phone screen in flat and VR mode.
 *
 * <p>Every preset keeps the phone's real 1:2 aspect ratio. The suggested 3:5 table dimensions are
 * adjusted by keeping the requested width and setting height = 2 * width. The phone UI is still
 * laid out and touched in its original logical coordinates; only the render-target pixel size
 * changes.</p>
 */
public final class DisplayQuality {
    public static final int MAX_TARGET_WIDTH = 1600;
    public static final int MAX_TARGET_HEIGHT = 3200;
    public static final int MIN_TARGET_WIDTH = 160;
    public static final float MIN_RENDER_SCALE = 0.5F;
    public static final float MAX_RENDER_SCALE = 2.0F;
    public static final float MIN_BRIGHTNESS = 0.25F;
    public static final float MAX_BRIGHTNESS = 1.0F;
    public static final int CUSTOM_WIDTH_MIN = 256;
    public static final int CUSTOM_WIDTH_MAX = 1280;
    public static final int CUSTOM_HEIGHT_MIN = 512;
    public static final int CUSTOM_HEIGHT_MAX = 2560;
    public static final float ASPECT = 0.5F;

    private DisplayQuality() {
    }

    /** Base target width before render scale, anti-aliasing and dynamic resolution. Always 1:2. */
    public static int baseTargetWidth() {
        PhoneVrConfig.DisplayResolution preset = PhoneVrConfig.displayResolution;
        if (preset == null) {
            preset = PhoneVrConfig.DisplayResolution.HIGH;
        }
        if (preset == PhoneVrConfig.DisplayResolution.CUSTOM) {
            int cw = clamp(PhoneVrConfig.displayCustomWidth, CUSTOM_WIDTH_MIN, MAX_TARGET_WIDTH);
            int ch = clamp(PhoneVrConfig.displayCustomHeight, CUSTOM_HEIGHT_MIN, MAX_TARGET_HEIGHT);
            // Largest 1:2 rectangle inside the requested custom box.
            return clamp(Math.min(cw, ch / 2), MIN_TARGET_WIDTH, MAX_TARGET_WIDTH);
        }
        return clamp(preset.width, MIN_TARGET_WIDTH, MAX_TARGET_WIDTH);
    }

    /** Base target before render scale, anti-aliasing and dynamic resolution. Always 1:2. */
    public static int[] baseTarget() {
        int w = baseTargetWidth();
        return new int[]{w, w * 2};
    }

    /** Final target width for a dynamic-resolution factor; height is always 2 * width. */
    public static int effectiveTargetWidth(float dynamicScale) {
        float renderScale = clamp(PhoneVrConfig.displayRenderScale, MIN_RENDER_SCALE, MAX_RENDER_SCALE);
        int aa = PhoneVrConfig.displayAntiAliasing == null
                ? 1 : PhoneVrConfig.displayAntiAliasing.factor;
        float dyn = Float.isFinite(dynamicScale) ? clamp(dynamicScale, 0.5F, 1.0F) : 1.0F;
        double factor = renderScale * aa * dyn;
        int w = (int) Math.round(baseTargetWidth() * factor);
        return clamp(w, MIN_TARGET_WIDTH, MAX_TARGET_WIDTH);
    }

    /** Final target size for a dynamic-resolution factor (1.0 = selected quality). Always 1:2. */
    public static int[] effectiveTarget(float dynamicScale) {
        int w = effectiveTargetWidth(dynamicScale);
        return new int[]{w, w * 2};
    }

    /** Target size with dynamic resolution at its full selected quality (factor 1.0). */
    public static int[] effectiveTarget() {
        return effectiveTarget(1.0F);
    }

    /** Alpha of the black overlay that applies the shared display brightness. */
    public static int brightnessOverlayAlpha() {
        float b = clamp(PhoneVrConfig.brightness, MIN_BRIGHTNESS, MAX_BRIGHTNESS);
        int alpha = Math.round(255.0F * (1.0F - b));
        return clamp(alpha, 0, 255);
    }

    /** ARGB black with the brightness alpha, or 0 when no overlay is needed. */
    public static int brightnessOverlayArgb() {
        int alpha = brightnessOverlayAlpha();
        return alpha == 0 ? 0 : (alpha << 24);
    }

    public static String sizeText(int[] size) {
        if (size == null || size.length < 2) {
            return "0 x 0";
        }
        return size[0] + " x " + size[1];
    }

    public static String presetValueLabel(PhoneVrConfig.DisplayResolution preset) {
        if (preset == null || preset == PhoneVrConfig.DisplayResolution.CUSTOM) {
            int[] custom = baseTarget();
            return "Custom " + custom[0] + "x" + custom[1];
        }
        return preset.label + " " + preset.width + "x" + preset.height;
    }

    public static int filterModeOrdinal() {
        PhoneVrConfig.DisplayFilter f = PhoneVrConfig.displayFilter;
        return f == null ? PhoneVrConfig.DisplayFilter.LINEAR.ordinal() : f.ordinal();
    }

    public static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
