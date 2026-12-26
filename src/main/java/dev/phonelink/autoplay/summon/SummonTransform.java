package dev.phonelink.autoplay.summon;

import org.joml.Matrix4f;

/**
 * Applies a {@link SummonPose} to the actual physical phone transform. One matrix carries the
 * phone body, the display, the Style case shell and the charms, so they always stay aligned and
 * keep their physical size (scale 1 = real phone dimensions).
 */
public final class SummonTransform {
    private SummonTransform() {
    }

    /**
     * Post-multiplies the grip transform onto {@code dest} (which already holds the hand-to-view
     * transform, or the world hand matrix).
     */
    public static void apply(Matrix4f dest, SummonPose pose,
                             float gripOffsetX, float gripOffsetY, float gripOffsetZ,
                             float gripRotX, float gripRotY, float gripRotZ,
                             float phoneScale, boolean leftHand) {
        float mirror = leftHand ? 1.0F : -1.0F;
        float ox = (leftHand ? gripOffsetX : -gripOffsetX) + pose.dx * mirror;
        float oy = gripOffsetY + pose.dy;
        float oz = gripOffsetZ + pose.dz;
        float rx = gripRotX + pose.rotX;
        float ry = (leftHand ? gripRotY : -gripRotY) + pose.rotY * mirror;
        float rz = (leftHand ? gripRotZ : -gripRotZ) + pose.rotZ * mirror;
        float sc = phoneScale * pose.scaleMul;
        dest.translate(ox, oy, oz);
        dest.rotateY((float) Math.toRadians(ry));
        dest.rotateX((float) Math.toRadians(rx));
        dest.rotateZ((float) Math.toRadians(rz));
        dest.scale(sc);
    }
}
