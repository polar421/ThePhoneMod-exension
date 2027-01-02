package dev.phonelink.autoplay.vr;

import org.joml.Matrix4fc;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** Pure math for the handheld phone: rigid transform composition, ray tests and gesture hit tests. */
public final class VrPhoneMath {
    private VrPhoneMath() {
    }

    /**
     * Builds a phone-to-view matrix from the grip hand matrix (view space) and grip adjustments.
     * Rotation is applied in phone-local YXZ order; scale scales uniformly around the phone center.
     */
    public static Matrix4f phoneModelMatrix(Matrix4f gripToView,
                                            float offsetX, float offsetY, float offsetZ,
                                            float rotDegX, float rotDegY, float rotDegZ,
                                            float scale) {
        return phoneModelMatrix(new Matrix4f(), gripToView, offsetX, offsetY, offsetZ,
                rotDegX, rotDegY, rotDegZ, scale);
    }

    /** Allocation-free variant that writes into {@code dest}. */
    public static Matrix4f phoneModelMatrix(Matrix4f dest, Matrix4f gripToView,
                                            float offsetX, float offsetY, float offsetZ,
                                            float rotDegX, float rotDegY, float rotDegZ,
                                            float scale) {
        dest.set(gripToView);
        dest.translate(offsetX, offsetY, offsetZ);
        dest.rotateY((float) Math.toRadians(rotDegY));
        dest.rotateX((float) Math.toRadians(rotDegX));
        dest.rotateZ((float) Math.toRadians(rotDegZ));
        dest.scale(scale);
        return dest;
    }

    /**
     * Allocation-free screen intersection. Writes nx, ny, distance and view-space world hit
     * coordinates into {@code out[0..5]}; returns false if the ray misses the display.
     */
    public static boolean intersectScreen(Matrix4f phoneToView, Vector3f origin, Vector3f direction,
                                          Matrix4f scratchInverse, Vector3f scratchOrigin, Vector3f scratchDir,
                                          float[] out) {
        scratchInverse.set(phoneToView).invert();
        scratchOrigin.set(origin);
        scratchInverse.transformPosition(scratchOrigin);
        scratchDir.set(direction);
        scratchInverse.transformDirection(scratchDir);
        float len = scratchDir.length();
        if (len < 1.0e-7F) {
            return false;
        }
        scratchDir.div(len);
        if (Math.abs(scratchDir.z) < 1.0e-5F) {
            return false;
        }
        float t = (PhoneSpec.SCREEN_Z - scratchOrigin.z) / scratchDir.z;
        if (t < 0.0F) {
            return false;
        }
        float x = scratchOrigin.x + scratchDir.x * t;
        float y = scratchOrigin.y + scratchDir.y * t;
        if (Math.abs(x) > PhoneSpec.UI_HALF_W || Math.abs(y) > PhoneSpec.UI_HALF_H) {
            return false;
        }
        out[0] = x / PhoneSpec.UI_HALF_W;
        out[1] = y / PhoneSpec.UI_HALF_H;
        out[2] = t * len;
        scratchOrigin.set(x, y, PhoneSpec.SCREEN_Z);
        phoneToView.transformPosition(scratchOrigin);
        out[3] = scratchOrigin.x;
        out[4] = scratchOrigin.y;
        out[5] = scratchOrigin.z;
        return true;
    }

    /** Intersects a view-space ray with the phone's front display surface. */
    public static ScreenHit intersectScreen(Matrix4f phoneToView, Vector3f origin, Vector3f direction) {
        Matrix4f inverse = new Matrix4f(phoneToView).invert();
        Vector3f localOrigin = inverse.transformPosition(new Vector3f(origin));
        Vector3f localDir = inverse.transformDirection(new Vector3f(direction));
        float len = localDir.length();
        if (len < 1.0e-7F) {
            return null;
        }
        localDir.div(len);
        float planeZ = PhoneSpec.SCREEN_Z;
        if (Math.abs(localDir.z) < 1.0e-5F) {
            return null;
        }
        float t = (planeZ - localOrigin.z) / localDir.z;
        if (t < 0.0F) {
            return null;
        }
        float x = localOrigin.x + localDir.x * t;
        float y = localOrigin.y + localDir.y * t;
        if (Math.abs(x) > PhoneSpec.UI_HALF_W || Math.abs(y) > PhoneSpec.UI_HALF_H) {
            return null;
        }
        float nx = x / PhoneSpec.UI_HALF_W;
        float ny = y / PhoneSpec.UI_HALF_H;
        // View-space point on the screen, for distance comparisons between pointer sources.
        Vector3f worldHit = phoneToView.transformPosition(new Vector3f(x, y, planeZ));
        return new ScreenHit(nx, ny, worldHit, t * len);
    }

    /** True if a point touches the front screen in phone-local coordinates. */
    public static boolean directTouch(Matrix4f phoneToView, Vector3f worldPoint) {
        Vector3f local = new Matrix4f(phoneToView).invert().transformPosition(new Vector3f(worldPoint));
        return Math.abs(local.x) <= PhoneSpec.UI_HALF_W
                && Math.abs(local.y) <= PhoneSpec.UI_HALF_H
                && Math.abs(local.z - PhoneSpec.SCREEN_Z) <= 0.006F;
    }

    /** Converts normalized screen coordinates (x right, y up, -1..1) to PhoneUi pixel coordinates. */
    public static float uiX(float nx, int width) {
        return (nx + 1.0F) * 0.5F * width;
    }

    public static float uiY(float ny, int height) {
        return (1.0F - ny) * 0.5F * height;
    }

    public static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    /**
     * Maps a normalized point on the phone display to the physical front-glass point in phone-local
     * space. Used to place the touch dot and to verify coordinate conventions in tests.
     */
    public static Vector3f screenPoint(float nx, float ny) {
        return new Vector3f(nx * PhoneSpec.UI_HALF_W, ny * PhoneSpec.UI_HALF_H, PhoneSpec.SCREEN_Z);
    }

    /**
     * Builds a camera-to-world rotation matrix for a camera at {@code position} that looks at
     * {@code target}. Camera local axes: +X right, +Y up, -Z forward. The position is not part of
     * the returned matrix.
     */
    public static Matrix4f lookRotation(Vector3f position, Vector3f target, Vector3f upHint, Matrix4f dest) {
        Vector3f forward = new Vector3f(target).sub(position);
        if (forward.lengthSquared() < 1.0e-10F) {
            forward.set(0.0F, 0.0F, -1.0F);
        }
        forward.normalize();
        Vector3f right = new Vector3f(forward).cross(upHint);
        if (right.lengthSquared() < 1.0e-6F) {
            right.set(0.0F, 0.0F, 1.0F).cross(forward);
            if (right.lengthSquared() < 1.0e-6F) {
                right.set(1.0F, 0.0F, 0.0F);
            }
        }
        right.normalize();
        Vector3f up = new Vector3f(right).cross(forward).normalize();
        Vector3f back = new Vector3f(forward).negate();
        // JOML's 16-argument set() takes columns in order: column 0 = right, 1 = up, 2 = back.
        dest.set(
                right.x, right.y, right.z, 0.0F,
                up.x, up.y, up.z, 0.0F,
                back.x, back.y, back.z, 0.0F,
                0.0F, 0.0F, 0.0F, 1.0F);
        return dest;
    }

    /**
     * Builds the view-space transform for head cosmetics (Tops) attached to the tracked VR head.
     *
     * @param dest               output view-space matrix
     * @param camToView          camera-to-view rotation (cameraPose.getRotation().transpose())
     * @param hmdMinusCam        HMD world position minus the render camera world position
     * @param hmdWorldRotation   HMD-local to world rotation (hmd.getRotation())
     * @param worldScale         Visor world scale (values <= 0 fall back to 1)
     * @return {@code dest}
     */
    public static Matrix4f headToView(Matrix4f dest, Matrix4fc camToView, Vector3fc hmdMinusCam,
                                      Matrix4fc hmdWorldRotation, float worldScale) {
        float ws = worldScale > 0.0F ? worldScale : 1.0F;
        dest.set(camToView);
        dest.translate(hmdMinusCam.x(), hmdMinusCam.y(), hmdMinusCam.z());
        dest.mul(hmdWorldRotation);
        // Local +Z (topper front) faces the look direction (-Z in camera space).
        dest.rotateY((float) Math.PI);
        // Base sits on the top of the avatar head, slightly sunk to avoid floating/clipping.
        dest.translate(0.0F, PhoneCosmetics.HEAD_TOP_OFFSET * ws, 0.0F);
        dest.scale(ws * PhoneCosmetics.HEAD_SCALE);
        return dest;
    }

    /**
     * Adds a camera look offset in camera-local axes. Positive yaw looks right and positive
     * pitch looks down, matching PhoneLink's Player.turn() drag direction.
     */
    public static Matrix4f aimRotation(Matrix4fc baseRotation, float yawDeg, float pitchDeg,
                                       Matrix4f dest) {
        dest.set(baseRotation);
        dest.rotateY((float) Math.toRadians(-yawDeg));
        dest.rotateX((float) Math.toRadians(-pitchDeg));
        return dest;
    }

    /** Maps Minecraft's light-level brightness to a safe body-light factor with a dark floor. */
    public static float worldLight(float magicValue, float floor) {
        if (!Float.isFinite(magicValue)) {
            return 1.0F;
        }
        float clamped = Math.max(0.0F, Math.min(1.0F, magicValue));
        return Math.max(floor, clamped);
    }

    /** Local position of the phone's front-facing (selfie) camera in phone model space. */
    public static Vector3f frontCameraLocal(Vector3f dest) {
        return dest.set(0.0F, PhoneSpec.HALF_H - 0.0065F, PhoneSpec.SCREEN_Z + 0.0035F);
    }

    public static final class ScreenHit {
        public final float nx;
        public final float ny;
        public final Vector3f world;
        public final float distance;

        ScreenHit(float nx, float ny, Vector3f world, float distance) {
            this.nx = nx;
            this.ny = ny;
            this.world = world;
            this.distance = distance;
        }
    }
}
