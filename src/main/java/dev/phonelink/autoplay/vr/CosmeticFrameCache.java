package dev.phonelink.autoplay.vr;

import java.util.Objects;

/**
 * Rebuild gate for cached cosmetic vertex data. A rebuild happens only when the equipped item
 * key (which includes item id, shape and custom colours), the fade direction, or (for animated
 * cosmetics) the quantized animation frame changes. Static cosmetics ignore animation frames.
 */
public final class CosmeticFrameCache {
    /** Animation rebuild rate for cached cosmetic meshes (slower than the VR eye frame rate). */
    public static final float ANIM_FPS = 60.0F;

    private boolean valid;
    private Object itemKey;
    private int fadeDirection;
    private long animFrame;

    /** Quantized animation frame index for a time in seconds. */
    public static long animFrame(float timeSeconds) {
        if (!(timeSeconds > 0.0F) || Float.isInfinite(timeSeconds)) {
            return 0L;
        }
        return (long) Math.floor((double) timeSeconds * ANIM_FPS);
    }

    /**
     * Returns true when cached vertex data must be rebuilt and records the new cache state.
     * Returns false to reuse the existing vertex buffer unchanged.
     */
    public boolean needsRebuild(boolean animated, Object key, int fade, float timeSeconds) {
        long frame = animated ? animFrame(timeSeconds) : 0L;
        if (valid && Objects.equals(itemKey, key) && fadeDirection == fade && animFrame == frame) {
            return false;
        }
        valid = true;
        itemKey = key;
        fadeDirection = fade;
        animFrame = frame;
        return true;
    }

    /** Forces the next needsRebuild() call to rebuild (for example after unequipping). */
    public void invalidate() {
        valid = false;
        itemKey = null;
    }

    public boolean isValid() {
        return valid;
    }

    public long cachedAnimFrame() {
        return animFrame;
    }
}
