package dev.phonelink.autoplay.summon;

/**
 * One sampled animation pose, relative to the normal holding pose. All fields are offsets from
 * the held grip transform, so the real phone model, case, charm and display all move together
 * when the same pose is applied to the phone matrix. Reused per frame to avoid allocations.
 */
public final class SummonPose {
    /** Position offset in meters, in hand-local space (+X right, +Y up, +Z toward the player). */
    public float dx;
    public float dy;
    public float dz;
    /** Rotation offsets in degrees. */
    public float rotX;
    public float rotY;
    public float rotZ;
    /** Uniform scale multiplier (1 = normal phone size). */
    public float scaleMul = 1.0F;
    /** Visual opacity 0..1. */
    public float alpha = 1.0F;
    /** Display power 0..1 from the wake / shutdown timing. */
    public float screen = 1.0F;
    /** Decorative effect amount 0..1 (0 = off). */
    public float effect;

    public void reset() {
        dx = 0.0F;
        dy = 0.0F;
        dz = 0.0F;
        rotX = 0.0F;
        rotY = 0.0F;
        rotZ = 0.0F;
        scaleMul = 1.0F;
        alpha = 1.0F;
        screen = 1.0F;
        effect = 0.0F;
    }

    public void set(SummonPose other) {
        dx = other.dx;
        dy = other.dy;
        dz = other.dz;
        rotX = other.rotX;
        rotY = other.rotY;
        rotZ = other.rotZ;
        scaleMul = other.scaleMul;
        alpha = other.alpha;
        screen = other.screen;
        effect = other.effect;
    }
}
