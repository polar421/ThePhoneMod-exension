package dev.phonelink.autoplay.vr;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Direct physical touch model for the 3D phone display.
 * Pure math (no Visor types): allocation-free per-frame contact tests and a press-edge tracker.
 */
public final class PhoneVrTouch {
    /** Default fingertip radius when raw hand data gives no radius. */
    public static final float DEFAULT_FINGER_RADIUS = 0.0085F;
    /** Forward distance from the controller aim pose to the emulated fingertip. */
    public static final float CONTROLLER_TIP_OFFSET = 0.075F;
    /** Simulated fingertip radius for controller touch. */
    public static final float CONTROLLER_TIP_RADIUS = 0.007F;
    /** How close (world metres) a tip may be in front of the glass and still show a cursor. */
    public static final float HOVER_DISTANCE = 0.06F;
    /** Extra edge margin while a contact is held, so sliding off the edge drags smoothly. */
    public static final float EDGE_SLOP_WORLD = 0.006F;
    /** Extra lift needed to release a held contact (stops jitter double taps). */
    public static final float RELEASE_DEPTH_WORLD = 0.006F;
    /** Maximum press-through depth in phone-local space; keeps contact on the front, never back. */
    public static final float MAX_PENETRATION = 0.0075F;

    private PhoneVrTouch() {
    }

    /** Simulated controller fingertip point: origin plus offset along the forward axis. */
    public static void tipPoint(Vector3fc origin, Vector3fc direction, float offset, Vector3f out) {
        float len = direction.length();
        if (len < 1.0e-6F) {
            out.set(origin);
            return;
        }
        out.set(direction).mul(offset / len).add(origin);
    }

    /** Uniform scale of the phone transform (includes world scale and phone scale). */
    public static float matrixScale(Matrix4f phoneToView) {
        float s = (float) Math.sqrt(phoneToView.m00() * phoneToView.m00()
                + phoneToView.m01() * phoneToView.m01()
                + phoneToView.m02() * phoneToView.m02());
        return s > 1.0e-6F ? s : 1.0F;
    }

    /**
     * Contact test against the front display rectangle. Rejects the back, sides, bezel, camera
     * module and anything not close to the glass. {@code radiusWorld} is the fingertip radius in
     * view-space metres; {@code held} continues an existing contact with edge/lift hysteresis.
     * Writes out[0]=nx, out[1]=ny, out[2]=localZ, out[3]=matrix scale.
     */
    public static boolean contact(Matrix4f phoneToView, Vector3fc pointView, float radiusWorld,
                                  boolean held, Matrix4f scratchInverse, Vector3f scratchLocal,
                                  float[] out) {
        float scale = matrixScale(phoneToView);
        scratchInverse.set(phoneToView).invert();
        scratchLocal.set(pointView);
        scratchInverse.transformPosition(scratchLocal);
        float edge = held ? EDGE_SLOP_WORLD / scale : 0.0F;
        if (Math.abs(scratchLocal.x) > PhoneSpec.UI_HALF_W + edge
                || Math.abs(scratchLocal.y) > PhoneSpec.UI_HALF_H + edge) {
            return false;
        }
        if (scratchLocal.z < PhoneSpec.SCREEN_Z - MAX_PENETRATION) {
            return false;
        }
        float maxZ = PhoneSpec.SCREEN_Z
                + (radiusWorld + (held ? RELEASE_DEPTH_WORLD : 0.0F)) / scale;
        if (scratchLocal.z > maxZ) {
            return false;
        }
        out[0] = clamp(scratchLocal.x / PhoneSpec.UI_HALF_W, -1.0F, 1.0F);
        out[1] = clamp(scratchLocal.y / PhoneSpec.UI_HALF_H, -1.0F, 1.0F);
        out[2] = scratchLocal.z;
        out[3] = scale;
        return true;
    }

    /**
     * Near-screen test for the visual cursor. Only in front of the display and within
     * {@link #HOVER_DISTANCE} of the glass; the cursor never triggers a click.
     * Writes out[0]=nx, out[1]=ny, out[2]=localZ, out[3]=matrix scale.
     */
    public static boolean hover(Matrix4f phoneToView, Vector3fc pointView, float radiusWorld,
                                Matrix4f scratchInverse, Vector3f scratchLocal, float[] out) {
        float scale = matrixScale(phoneToView);
        scratchInverse.set(phoneToView).invert();
        scratchLocal.set(pointView);
        scratchInverse.transformPosition(scratchLocal);
        if (Math.abs(scratchLocal.x) > PhoneSpec.UI_HALF_W
                || Math.abs(scratchLocal.y) > PhoneSpec.UI_HALF_H) {
            return false;
        }
        if (scratchLocal.z < PhoneSpec.SCREEN_Z - MAX_PENETRATION) {
            return false;
        }
        if (scratchLocal.z > PhoneSpec.SCREEN_Z + (radiusWorld + HOVER_DISTANCE) / scale) {
            return false;
        }
        out[0] = clamp(scratchLocal.x / PhoneSpec.UI_HALF_W, -1.0F, 1.0F);
        out[1] = clamp(scratchLocal.y / PhoneSpec.UI_HALF_H, -1.0F, 1.0F);
        out[2] = scratchLocal.z;
        out[3] = scale;
        return true;
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    /** Converts a raw contact flag stream into press-edge events: one press per contact. */
    public static final class PressEdge {
        private boolean down;

        public boolean update(boolean contact) {
            boolean edge = contact && !down;
            down = contact;
            return edge;
        }

        public boolean isDown() {
            return down;
        }

        public void reset() {
            down = false;
        }
    }
}
