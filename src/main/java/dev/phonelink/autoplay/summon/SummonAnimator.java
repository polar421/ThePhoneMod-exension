package dev.phonelink.autoplay.summon;

/**
 * Pure Java animation state machine and pose sampler for the physical VR phone.
 *
 * <p>States: STOWED, SUMMONING, HELD, PUTTING_AWAY. Every animation plays one timeline:
 * a summon timeline goes from the stowed pose (t=0) to the held pose (t=1); a stow timeline goes
 * from the held pose (t=0) to the stowed pose (t=1). If the opposite request arrives during an
 * animation, the same timeline plays backwards, so the pose stays continuous and the phone never
 * jumps. Duplicate requests are ignored. Sampling writes into a reused {@link SummonPose} and
 * allocates nothing.</p>
 */
public final class SummonAnimator {
    public enum State {
        STOWED,
        SUMMONING,
        HELD,
        PUTTING_AWAY
    }

    private State state = State.STOWED;
    /** Timeline progress 0..1 (0 = start of the active timeline, 1 = end of it). */
    private float t;
    /** True when the active timeline is a stow timeline. */
    private boolean timelineStow;
    private SummonStyle summonTimelineStyle = SummonStyle.CLASSIC_PULL;
    private StowStyle stowTimelineStyle = StowStyle.CLASSIC_STOW;

    public State state() {
        return state;
    }

    public float progress() {
        return t;
    }

    public boolean isAnimating() {
        return state == State.SUMMONING || state == State.PUTTING_AWAY;
    }

    public boolean isHeld() {
        return state == State.HELD;
    }

    public boolean isVisible() {
        return state != State.STOWED;
    }

    public boolean timelineIsStow() {
        return timelineStow;
    }

    /** Returns true when this request started a summon (or reversed a put-away). */
    public boolean requestSummon() {
        switch (state) {
            case STOWED -> {
                SummonStyle style = SummonConfig.summonStyle;
                summonTimelineStyle = style;
                timelineStow = false;
                if (style.instant()) {
                    state = State.HELD;
                    t = 1.0F;
                } else {
                    state = State.SUMMONING;
                    t = 0.0F;
                }
                return true;
            }
            case PUTTING_AWAY -> {
                // Play the stow timeline backwards to the held pose. No pose jump.
                state = State.SUMMONING;
                return true;
            }
            default -> {
                // Already held or already summoning: ignore duplicate requests.
                return false;
            }
        }
    }

    /** Returns true when this request started a put-away (or reversed a summon). */
    public boolean requestPutAway() {
        switch (state) {
            case HELD -> {
                StowStyle style = SummonConfig.stowStyle;
                stowTimelineStyle = style;
                timelineStow = true;
                if (style.instant()) {
                    state = State.STOWED;
                    t = 0.0F;
                    timelineStow = false;
                } else {
                    state = State.PUTTING_AWAY;
                    t = 0.0F;
                }
                return true;
            }
            case SUMMONING -> {
                // Play the summon timeline backwards to the stowed pose. No pose jump.
                state = State.PUTTING_AWAY;
                return true;
            }
            default -> {
                // Already stowed or already putting away: ignore duplicate requests.
                return false;
            }
        }
    }

    /**
     * Advances the active animation. Progress pauses when the VR session is not focused or the
     * holding controller pose is unavailable, so the phone never advances into a stale pose.
     */
    public void update(float dt, boolean focused, boolean trackingOk) {
        if (!isAnimating()) {
            return;
        }
        if (!focused || !trackingOk || !(dt > 0.0F) || !Float.isFinite(dt)) {
            return;
        }
        float duration = timelineStow
                ? effectiveStowDuration(stowTimelineStyle)
                : effectiveSummonDuration(summonTimelineStyle);
        if (duration <= 0.001F) {
            duration = 0.03F;
        }
        boolean forward = (state == State.SUMMONING && !timelineStow)
                || (state == State.PUTTING_AWAY && timelineStow);
        float step = Math.min(dt, 0.1F) / duration;
        if (forward) {
            t += step;
            if (t >= 1.0F) {
                t = 1.0F;
                finish();
            }
        } else {
            t -= step;
            if (t <= 0.0F) {
                t = 0.0F;
                finish();
            }
        }
    }

    private void finish() {
        if (state == State.SUMMONING) {
            state = State.HELD;
            t = 1.0F;
        } else if (state == State.PUTTING_AWAY) {
            state = State.STOWED;
            t = 0.0F;
        }
        timelineStow = false;
    }

    /** Snaps to the stowed state (session shutdown, disconnect, interrupt recovery). */
    public void forceStowed() {
        state = State.STOWED;
        t = 0.0F;
        timelineStow = false;
    }

    /** Snaps to the held state (synchronise with an already summoned phone). */
    public void forceHeld() {
        state = State.HELD;
        t = 1.0F;
        timelineStow = false;
    }

    /** Samples the current pose into {@code out}. */
    public void sample(SummonPose out) {
        switch (state) {
            case STOWED -> {
                out.reset();
                out.alpha = 0.0F;
                out.screen = 0.0F;
            }
            case HELD -> out.reset();
            case SUMMONING, PUTTING_AWAY -> {
                if (timelineStow) {
                    sampleStow(stowTimelineStyle, t, out);
                } else {
                    sampleSummon(summonTimelineStyle, t, out);
                }
            }
        }
    }

    /** Render visibility from a sampled pose: 0 when fully stowed or fully faded out. */
    public static float visibility(State state, SummonPose pose) {
        if (state == State.STOWED) {
            return 0.0F;
        }
        if (state == State.HELD) {
            return 1.0F;
        }
        return clamp01(pose.alpha);
    }

    // ------------------------------------------------------------------ timing

    public static float effectiveSummonDuration(SummonStyle style) {
        if (style == null) {
            return 0.0F;
        }
        float speed = Math.max(SummonConfig.MIN_SPEED, SummonConfig.summonSpeed);
        return style.baseDuration * SummonConfig.summonDuration / speed;
    }

    public static float effectiveStowDuration(StowStyle style) {
        if (style == null) {
            return 0.0F;
        }
        float speed = Math.max(SummonConfig.MIN_SPEED, SummonConfig.stowSpeed);
        return style.baseDuration * SummonConfig.stowDuration / speed;
    }

    // ------------------------------------------------------------------ sampling

    /** Samples a summon timeline pose (p: 0 = stowed, 1 = held). */
    public static void sampleSummon(SummonStyle style, float p, SummonPose out) {
        out.reset();
        float pp = clamp01(p);
        boolean reduced = SummonConfig.reducedMotion;
        float dist = SummonConfig.summonDistance * (reduced ? 0.35F : 1.0F);
        float rot = SummonConfig.summonRotation * (reduced ? 0.25F : 1.0F);
        float effect = effects(reduced);
        float e = eased(pp, SummonConfig.smoothing);
        float s = 1.0F - e;
        float arc = (float) Math.sin(Math.PI * e);
        float wake = Math.max(0.0F, Math.min(0.95F, SummonConfig.wakeTiming));
        out.screen = wakeCurve(pp, wake);
        switch (style) {
            case CLASSIC_PULL -> {
                out.dx = 0.030F * dist * arc;
                out.dy = -0.075F * dist * s + 0.022F * dist * arc;
                out.dz = 0.020F * dist * s;
                out.rotX = -40.0F * rot * s;
                out.rotZ = 12.0F * rot * s;
                out.scaleMul = 1.0F - 0.45F * s;
            }
            case QUICK_PULL -> {
                out.dy = -0.030F * dist * s;
                out.dz = 0.008F * dist * s;
                out.rotX = -12.0F * rot * s;
                out.rotZ = 4.0F * rot * s;
                out.scaleMul = 1.0F - 0.18F * s;
            }
            case FLIP_REVEAL -> {
                float r = Math.min(rot, 1.0F);
                out.dx = 0.012F * dist * arc;
                out.dy = -0.045F * dist * s;
                out.dz = 0.012F * dist * s;
                out.rotX = -20.0F * rot * s;
                out.rotY = -180.0F * r * s;
                out.rotZ = 6.0F * rot * s;
                out.scaleMul = 1.0F - 0.30F * s;
            }
            case SLIDE_IN -> {
                out.dy = -0.075F * dist * s;
                out.dz = 0.020F * dist * s;
            }
            case MATERIALIZE -> {
                out.alpha = smooth01(pp);
                out.effect = effect * (float) Math.sin(Math.PI * pp);
            }
            case INSTANT -> {
                // Identity pose: already held with the screen on.
                out.screen = 1.0F;
            }
        }
    }

    /** Samples a put-away timeline pose (p: 0 = held, 1 = stowed). */
    public static void sampleStow(StowStyle style, float p, SummonPose out) {
        out.reset();
        float pp = clamp01(p);
        boolean reduced = SummonConfig.reducedMotion;
        float dist = SummonConfig.stowDistance * (reduced ? 0.35F : 1.0F);
        float rot = SummonConfig.stowRotation * (reduced ? 0.25F : 1.0F);
        float effect = effects(reduced);
        float e = eased(pp, SummonConfig.smoothing);
        float s = e;
        float arc = (float) Math.sin(Math.PI * e);
        float shut = Math.max(0.05F, Math.min(1.0F, SummonConfig.shutdownTiming));
        float screenCurve = 1.0F - smooth01(Math.min(1.0F, pp / shut));
        out.screen = screenCurve;
        switch (style) {
            case CLASSIC_STOW -> {
                out.dx = 0.030F * dist * arc;
                out.dy = -0.075F * dist * s + 0.022F * dist * arc;
                out.dz = 0.020F * dist * s;
                out.rotX = -40.0F * rot * s;
                out.rotZ = 12.0F * rot * s;
                out.scaleMul = 1.0F - 0.45F * s;
            }
            case QUICK_STOW -> {
                out.dy = -0.030F * dist * s;
                out.dz = 0.008F * dist * s;
                out.rotX = -12.0F * rot * s;
                out.rotZ = 4.0F * rot * s;
                out.scaleMul = 1.0F - 0.18F * s;
            }
            case FLIP_AWAY -> {
                float r = Math.min(rot, 1.0F);
                out.dx = 0.012F * dist * arc;
                out.dy = -0.040F * dist * s;
                out.dz = 0.010F * dist * s;
                out.rotX = -18.0F * rot * s;
                out.rotY = 180.0F * r * s;
                out.rotZ = 6.0F * rot * s;
                out.scaleMul = 1.0F - 0.28F * s;
            }
            case SLIDE_AWAY -> {
                out.dy = -0.075F * dist * s;
                out.dz = 0.020F * dist * s;
            }
            case POWER_DOWN -> {
                float offFrac = Math.max(0.25F, Math.min(0.90F, shut));
                out.screen = 1.0F - smooth01(Math.min(1.0F, pp / offFrac));
                float fade = clamp01((pp - offFrac) / (1.0F - offFrac));
                out.alpha = 1.0F - smooth01(fade);
                out.effect = effect * (float) Math.sin(Math.PI * fade);
            }
            case INSTANT_PUT_AWAY -> {
                // Identity pose, hidden: used by the preview only.
                out.alpha = 0.0F;
                out.screen = 0.0F;
            }
        }
    }

    private static float effects(boolean reduced) {
        if (reduced || !SummonConfig.effectsEnabled) {
            return 0.0F;
        }
        return SummonConfig.effectIntensity;
    }

    /** Blends linear motion with smoothstep by the movement smoothing setting (0..1). */
    public static float eased(float p, float smoothing) {
        float pp = clamp01(p);
        float linear = pp;
        float smooth = pp * pp * (3.0F - 2.0F * pp);
        float k = clamp01(smoothing);
        return linear + (smooth - linear) * k;
    }

    /** Display wake curve: dark until the wake timing, then turns on smoothly. */
    public static float wakeCurve(float p, float wakeTiming) {
        float pp = clamp01(p);
        if (pp <= wakeTiming) {
            return 0.0F;
        }
        return smooth01((pp - wakeTiming) / Math.max(0.0001F, 1.0F - wakeTiming));
    }

    public static float smooth01(float x) {
        float v = clamp01(x);
        return v * v * (3.0F - 2.0F * v);
    }

    public static float clamp01(float v) {
        return Math.max(0.0F, Math.min(1.0F, v));
    }
}
