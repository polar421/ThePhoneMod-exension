package dev.phonelink.autoplay.vr;

/**
 * Physical dimensions of the handheld phone model in meters.
 * Phone local space: +X = right edge (when looking at the screen), +Y = top edge, +Z = screen.
 */
public final class PhoneSpec {
    public static final float WIDTH = 0.0724F;
    public static final float HEIGHT = 0.1488F;
    public static final float THICKNESS = 0.0084F;
    public static final float HALF_W = WIDTH * 0.5F;
    public static final float HALF_H = HEIGHT * 0.5F;
    public static final float HALF_T = THICKNESS * 0.5F;
    public static final float FRONT_Z = HALF_T;
    public static final float BACK_Z = -HALF_T;
    public static final float CORNER_RADIUS = 0.0108F;
    public static final float FRAME_INSET_W = 0.0011F;
    public static final float FRAME_INSET_H = 0.0011F;

    // Exact 1:2 aspect matches PhoneUi.phoneSize(), so the desktop UI is not stretched.
    public static final float SCREEN_WIDTH = 0.0672F;
    public static final float SCREEN_HEIGHT = 0.1344F;
    public static final float SCREEN_HALF_W = SCREEN_WIDTH * 0.5F;
    public static final float SCREEN_HALF_H = SCREEN_HEIGHT * 0.5F;
    public static final float UI_HALF_W = SCREEN_HALF_W;
    public static final float UI_HALF_H = SCREEN_HALF_H;
    /** Just above the front glass so the display never z-fights with the bezel. */
    public static final float SCREEN_Z = FRONT_Z + 0.00045F;
    public static final float BACK_GLASS_Z = BACK_Z - 0.0003F;
    /** Display content aspect is ~1:2 like PhoneLink's own phone layout. */
    public static final int UI_ASPECT_W = 1;
    public static final int UI_ASPECT_H = 2;

    public static final float SIDE_POWER_X = HALF_W;
    public static final float SIDE_VOLUME_X = -HALF_W;

    private PhoneSpec() {
    }

    /** Returns true if the point lies on the front display surface. */
    public static boolean onScreen(float localX, float localY, float localZ) {
        return localZ > FRONT_Z - 0.0025F
                && Math.abs(localX) <= SCREEN_HALF_W
                && Math.abs(localY) <= SCREEN_HALF_H;
    }
}
