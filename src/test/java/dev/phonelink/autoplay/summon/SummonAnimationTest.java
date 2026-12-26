package dev.phonelink.autoplay.summon;

import dev.phonelink.autoplay.vr.PhoneSpec;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;

/**
 * Checks for the Summon Animations core: styles, settings, state machine, pose sampling,
 * interruption handling, continuity and the physical phone transform. These tests need no Visor,
 * OpenXR or Minecraft client startup.
 */
public final class SummonAnimationTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        testStyles();
        testConfig();
        testStateMachine();
        testInterruptions();
        testPauseAndRecovery();
        testSummonSamples();
        testStowSamples();
        testStyleSpecifics();
        testTuning();
        testReducedMotionAndEffects();
        testContinuity();
        testTransform();
        System.out.println("ALL SUMMON ANIMATION TESTS PASSED (" + checks + " checks)");
    }

    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) {
            throw new AssertionError("FAILED: " + message);
        }
    }

    private static void near(float actual, float expected, float eps, String message) {
        check(Math.abs(actual - expected) <= eps, message + " (expected " + expected + ", got " + actual + ")");
    }

    private static void resetDefaults() {
        SummonConfig.resetDefaults();
    }

    private static void testStyles() {
        check(SummonStyle.values().length == 6, "six summon styles");
        check(StowStyle.values().length == 6, "six put-away styles");
        Set<String> summonNames = new HashSet<>();
        for (SummonStyle s : SummonStyle.values()) {
            check(summonNames.add(s.label), "unique summon label " + s.label);
            check(s.description != null && s.description.length() > 8, "summon description " + s);
            check(s.baseDuration >= 0.0F, "summon duration non-negative " + s);
            check(s.instant() == (s == SummonStyle.INSTANT), "instant flag " + s);
            if (s.instant()) {
                check(s.baseDuration == 0.0F, "instant summon has zero duration");
            }
            check(SummonStyle.fromId(s.name()) == s, "summon fromId roundtrip " + s);
        }
        Set<String> stowNames = new HashSet<>();
        for (StowStyle s : StowStyle.values()) {
            check(stowNames.add(s.label), "unique stow label " + s.label);
            check(s.description != null && s.description.length() > 8, "stow description " + s);
            check(s.baseDuration >= 0.0F, "stow duration non-negative " + s);
            check(s.instant() == (s == StowStyle.INSTANT_PUT_AWAY), "instant flag " + s);
            if (s.instant()) {
                check(s.baseDuration == 0.0F, "instant stow has zero duration");
            }
            check(StowStyle.fromId(s.name()) == s, "stow fromId roundtrip " + s);
        }
        check(SummonStyle.fromId("bogus") == SummonStyle.CLASSIC_PULL, "bad summon id falls back");
        check(SummonStyle.fromId(null) == SummonStyle.CLASSIC_PULL, "null summon id falls back");
        check(StowStyle.fromId("bogus") == StowStyle.CLASSIC_STOW, "bad stow id falls back");
        check(StowStyle.fromId(null) == StowStyle.CLASSIC_STOW, "null stow id falls back");
    }

    private static void testConfig() throws Exception {
        resetDefaults();
        check(SummonConfig.summonStyle == SummonStyle.CLASSIC_PULL, "default summon style");
        check(SummonConfig.stowStyle == StowStyle.CLASSIC_STOW, "default stow style");
        check(SummonConfig.summonDistance == 1.0F && SummonConfig.stowDistance == 1.0F, "default distance");
        check(SummonConfig.summonRotation == 1.0F && SummonConfig.stowRotation == 1.0F, "default rotation");
        check(SummonConfig.summonSpeed == 1.0F && SummonConfig.stowSpeed == 1.0F, "default speed");
        check(SummonConfig.summonDuration == 1.0F && SummonConfig.stowDuration == 1.0F, "default duration");
        check(SummonConfig.effectsEnabled && !SummonConfig.reducedMotion, "default effects and motion");
        check(SummonConfig.effectIntensity == 0.5F, "default effect intensity");
        check(SummonConfig.wakeTiming > 0.0F && SummonConfig.wakeTiming < 1.0F, "default wake timing");
        check(SummonConfig.shutdownTiming > 0.0F && SummonConfig.shutdownTiming <= 1.0F, "default shutdown timing");

        Properties p = new Properties();
        p.setProperty("summon.style", "FLIP_REVEAL");
        p.setProperty("stow.style", "POWER_DOWN");
        p.setProperty("summon.speed", "9");
        p.setProperty("summon.duration", "0.01");
        p.setProperty("summon.distance", "-4");
        p.setProperty("summon.rotation", "99");
        p.setProperty("stow.speed", "not-a-number");
        p.setProperty("stow.distance", "2.0");
        p.setProperty("smoothing", "2");
        p.setProperty("wake.timing", "-1");
        p.setProperty("shutdown.timing", "0");
        p.setProperty("effect.intensity", "5");
        p.setProperty("effects.enabled", "false");
        p.setProperty("reduced.motion", "true");
        SummonConfig.apply(p);
        check(SummonConfig.summonStyle == SummonStyle.FLIP_REVEAL, "summon style parsed");
        check(SummonConfig.stowStyle == StowStyle.POWER_DOWN, "stow style parsed");
        near(SummonConfig.summonSpeed, SummonConfig.MAX_SPEED, 1e-6F, "summon speed clamps high");
        near(SummonConfig.summonDuration, SummonConfig.MIN_DURATION, 1e-6F, "summon duration clamps low");
        near(SummonConfig.summonDistance, SummonConfig.MIN_DISTANCE, 1e-6F, "summon distance clamps low");
        near(SummonConfig.summonRotation, SummonConfig.MAX_ROTATION, 1e-6F, "summon rotation clamps high");
        near(SummonConfig.stowSpeed, 1.0F, 1e-6F, "bad float falls back");
        near(SummonConfig.stowDistance, 2.0F, 1e-6F, "stow distance parsed");
        near(SummonConfig.smoothing, 1.0F, 1e-6F, "smoothing clamps high");
        near(SummonConfig.wakeTiming, 0.0F, 1e-6F, "wake timing clamps low");
        near(SummonConfig.shutdownTiming, 0.05F, 1e-6F, "shutdown timing clamps low");
        near(SummonConfig.effectIntensity, 1.0F, 1e-6F, "effect intensity clamps high");
        check(!SummonConfig.effectsEnabled, "effects bool parsed");
        check(SummonConfig.reducedMotion, "reduced motion parsed");

        // Roundtrip through a saved file.
        Path dir = Files.createTempDirectory("summon-test-");
        try {
            Path file = dir.resolve("summon.properties");
            resetDefaults();
            SummonConfig.summonStyle = SummonStyle.MATERIALIZE;
            SummonConfig.stowStyle = StowStyle.FLIP_AWAY;
            SummonConfig.summonSpeed = 1.5F;
            SummonConfig.stowRotation = 0.75F;
            SummonConfig.saveTo(file);
            check(Files.isRegularFile(file), "config file saved");
            String text = Files.readString(file);
            check(text.contains("MATERIALIZE") && text.contains("FLIP_AWAY"), "saved file has selected styles");
            resetDefaults();
            SummonConfig.loadFrom(file);
            check(SummonConfig.summonStyle == SummonStyle.MATERIALIZE, "summon style loaded");
            check(SummonConfig.stowStyle == StowStyle.FLIP_AWAY, "stow style loaded");
            near(SummonConfig.summonSpeed, 1.5F, 1e-6F, "summon speed loaded");
            near(SummonConfig.stowRotation, 0.75F, 1e-6F, "stow rotation loaded");

            // A missing file falls back to defaults without throwing.
            resetDefaults();
            SummonConfig.loadFrom(dir.resolve("missing.properties"));
            check(SummonConfig.summonStyle == SummonStyle.CLASSIC_PULL, "missing file keeps defaults");
            // A corrupt file falls back to defaults.
            Path bad = dir.resolve("bad.properties");
            Files.writeString(bad, "summon.style=FLIP_REVEAL\nsummon.distance=@@@\n");
            SummonConfig.loadFrom(bad);
            check(SummonConfig.summonStyle == SummonStyle.FLIP_REVEAL, "partial file still applies valid keys");
            near(SummonConfig.summonDistance, 1.0F, 1e-6F, "bad value in file falls back");
            // null path is safe.
            SummonConfig.loadFrom(null);
            check(SummonConfig.summonStyle == SummonStyle.CLASSIC_PULL, "null path keeps defaults");
            // Saving to null is safe.
            SummonConfig.saveTo(null);
        } finally {
            try (var stream = Files.walk(dir)) {
                stream.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (Exception ignored) {
                    }
                });
            }
        }
    }

    private static void testStateMachine() {
        resetDefaults();
        SummonAnimator a = new SummonAnimator();
        SummonPose pose = new SummonPose();
        check(a.state() == SummonAnimator.State.STOWED, "starts stowed");
        check(!a.isVisible() && !a.isHeld() && !a.isAnimating(), "stowed flags");
        check(!a.requestPutAway(), "put away ignored while stowed");
        check(a.requestSummon(), "summon starts from stowed");
        check(a.state() == SummonAnimator.State.SUMMONING, "state summoning");
        check(a.isVisible() && a.isAnimating() && !a.isHeld(), "summoning flags");
        // Duplicate summon does not restart the animation.
        for (int i = 0; i < 10; i++) {
            a.update(0.02F, true, true);
        }
        float mid = a.progress();
        check(mid > 0.0F && mid < 1.0F, "progress mid summon");
        for (int i = 0; i < 5; i++) {
            check(!a.requestSummon(), "duplicate summon ignored");
        }
        near(a.progress(), mid, 1e-6F, "duplicate summon keeps progress");
        // Finish summon.
        for (int i = 0; i < 200 && a.isAnimating(); i++) {
            a.update(0.02F, true, true);
        }
        check(a.state() == SummonAnimator.State.HELD, "summon finishes held");
        check(!a.requestSummon(), "summon ignored while held");
        a.sample(pose);
        near(pose.dx, 0.0F, 1e-6F, "held pose x");
        near(pose.dy, 0.0F, 1e-6F, "held pose y");
        near(pose.scaleMul, 1.0F, 1e-6F, "held pose scale");
        near(pose.screen, 1.0F, 1e-6F, "held pose screen");
        near(SummonAnimator.visibility(a.state(), pose), 1.0F, 1e-6F, "held visibility");

        check(a.requestPutAway(), "put away starts from held");
        check(a.state() == SummonAnimator.State.PUTTING_AWAY, "state putting away");
        check(!a.requestPutAway(), "duplicate put away ignored");
        for (int i = 0; i < 200 && a.isAnimating(); i++) {
            a.update(0.02F, true, true);
        }
        check(a.state() == SummonAnimator.State.STOWED, "put away finishes stowed");
        a.sample(pose);
        near(pose.alpha, 0.0F, 1e-6F, "stowed alpha");
        near(pose.screen, 0.0F, 1e-6F, "stowed screen");
        near(SummonAnimator.visibility(a.state(), pose), 0.0F, 1e-6F, "stowed visibility");
        // Extra updates after arrival are harmless.
        a.update(0.05F, true, true);
        check(a.state() == SummonAnimator.State.STOWED, "stays stowed");

        // Instant styles skip the transition.
        SummonConfig.summonStyle = SummonStyle.INSTANT;
        SummonConfig.stowStyle = StowStyle.INSTANT_PUT_AWAY;
        SummonAnimator fast = new SummonAnimator();
        check(fast.requestSummon(), "instant summon starts");
        check(fast.state() == SummonAnimator.State.HELD, "instant summon goes straight to held");
        fast.sample(pose);
        near(pose.alpha, 1.0F, 1e-6F, "instant summon visible");
        near(pose.screen, 1.0F, 1e-6F, "instant summon screen on");
        check(fast.requestPutAway(), "instant put away starts");
        check(fast.state() == SummonAnimator.State.STOWED, "instant put away goes straight to stowed");
        check(!fast.requestPutAway(), "instant put away not repeated");
        // Independent style selection: a stow style different from the summon style is used.
        resetDefaults();
        SummonConfig.summonStyle = SummonStyle.QUICK_PULL;
        SummonConfig.stowStyle = StowStyle.FLIP_AWAY;
        SummonAnimator mixed = new SummonAnimator();
        mixed.requestSummon();
        check(!mixed.timelineIsStow(), "summon uses the summon timeline");
        for (int i = 0; i < 200 && mixed.isAnimating(); i++) {
            mixed.update(0.02F, true, true);
        }
        mixed.requestPutAway();
        check(mixed.timelineIsStow(), "put away uses the stow timeline");
    }

    private static void testInterruptions() {
        resetDefaults();
        SummonConfig.summonStyle = SummonStyle.CLASSIC_PULL;
        SummonConfig.stowStyle = StowStyle.CLASSIC_STOW;
        SummonAnimator a = new SummonAnimator();
        SummonPose before = new SummonPose();
        SummonPose after = new SummonPose();

        // Put-away request during summoning reverses from the current pose.
        a.requestSummon();
        for (int i = 0; i < 8; i++) {
            a.update(0.02F, true, true);
        }
        float t = a.progress();
        a.sample(before);
        check(a.requestPutAway(), "put away during summon accepted");
        check(a.state() == SummonAnimator.State.PUTTING_AWAY, "reversed to putting away");
        near(a.progress(), t, 1e-6F, "progress unchanged on reversal");
        a.sample(after);
        assertSamePose(before, after, "no jump when put away starts during summoning");
        // It returns to stowed, not held.
        for (int i = 0; i < 200 && a.isAnimating(); i++) {
            a.update(0.02F, true, true);
        }
        check(a.state() == SummonAnimator.State.STOWED, "reversed put away ends stowed");

        // Summon request during put-away reverses back to held.
        a.requestSummon();
        for (int i = 0; i < 200 && a.isAnimating(); i++) {
            a.update(0.02F, true, true);
        }
        a.requestPutAway();
        for (int i = 0; i < 8; i++) {
            a.update(0.02F, true, true);
        }
        t = a.progress();
        a.sample(before);
        check(a.requestSummon(), "summon during put away accepted");
        check(a.state() == SummonAnimator.State.SUMMONING, "reversed to summoning");
        near(a.progress(), t, 1e-6F, "progress unchanged on summon reversal");
        a.sample(after);
        assertSamePose(before, after, "no jump when summon starts during put away");
        for (int i = 0; i < 200 && a.isAnimating(); i++) {
            a.update(0.02F, true, true);
        }
        check(a.state() == SummonAnimator.State.HELD, "reversed summon ends held");

        // Repeated toggling never gets stuck and always ends in a valid state.
        for (int cycle = 0; cycle < 60; cycle++) {
            if (a.isHeld()) {
                a.requestPutAway();
            } else {
                a.requestSummon();
            }
            for (int i = 0; i < (cycle % 5); i++) {
                a.update(0.03F, true, true);
            }
        }
        for (int i = 0; i < 1000 && a.isAnimating(); i++) {
            a.update(0.02F, true, true);
        }
        check(!a.isAnimating(), "repeated toggling leaves no stuck animation");
        check(a.state() == SummonAnimator.State.HELD || a.state() == SummonAnimator.State.STOWED,
                "repeated toggling ends in a stable state");
        // Rapid repeated presses in either state stay valid.
        for (int i = 0; i < 50; i++) {
            a.requestSummon();
            a.requestPutAway();
            a.requestSummon();
        }
        check(a.isHeld() || a.isAnimating(), "spam presses keep the phone in a valid state");
    }

    private static void assertSamePose(SummonPose a, SummonPose b, String message) {
        near(a.dx, b.dx, 1e-5F, message + " dx");
        near(a.dy, b.dy, 1e-5F, message + " dy");
        near(a.dz, b.dz, 1e-5F, message + " dz");
        near(a.rotX, b.rotX, 1e-4F, message + " rotX");
        near(a.rotY, b.rotY, 1e-4F, message + " rotY");
        near(a.rotZ, b.rotZ, 1e-4F, message + " rotZ");
        near(a.scaleMul, b.scaleMul, 1e-5F, message + " scale");
        near(a.alpha, b.alpha, 1e-5F, message + " alpha");
        near(a.screen, b.screen, 1e-5F, message + " screen");
        near(a.effect, b.effect, 1e-5F, message + " effect");
    }

    private static void testPauseAndRecovery() {
        resetDefaults();
        SummonAnimator a = new SummonAnimator();
        a.requestSummon();
        a.update(0.05F, true, true);
        float p = a.progress();
        // Focus lost pauses progress (no stuck state, resumes cleanly).
        for (int i = 0; i < 10; i++) {
            a.update(0.05F, false, true);
        }
        near(a.progress(), p, 1e-6F, "focus loss pauses animation");
        // Controller tracking unavailable pauses progress.
        for (int i = 0; i < 10; i++) {
            a.update(0.05F, true, false);
        }
        near(a.progress(), p, 1e-6F, "tracking loss pauses animation");
        // Bad dt values are ignored.
        a.update(Float.NaN, true, true);
        a.update(-1.0F, true, true);
        near(a.progress(), p, 1e-6F, "bad dt ignored");
        // Focus returns: animation finishes.
        for (int i = 0; i < 200 && a.isAnimating(); i++) {
            a.update(0.02F, true, true);
        }
        check(a.state() == SummonAnimator.State.HELD, "animation finishes after focus returns");
        // Session shutdown / interrupt recovery.
        a.forceStowed();
        check(a.state() == SummonAnimator.State.STOWED, "forceStowed recovers to stowed");
        check(!a.isVisible() && !a.isAnimating(), "forceStowed clears flags");
        a.forceHeld();
        check(a.state() == SummonAnimator.State.HELD, "forceHeld synchronises to held");
        SummonPose pose = new SummonPose();
        a.sample(pose);
        near(pose.dx, 0.0F, 1e-6F, "forceHeld pose is the normal grip pose");
    }

    private static void testSummonSamples() {
        resetDefaults();
        SummonPose pose = new SummonPose();
        for (SummonStyle style : SummonStyle.values()) {
            for (int i = 0; i <= 20; i++) {
                float p = i / 20.0F;
                SummonAnimator.sampleSummon(style, p, pose);
                checkFinite(pose, style + " summon sample finite at " + p);
                check(pose.alpha >= 0.0F && pose.alpha <= 1.0F, "alpha in range " + style);
                check(pose.screen >= 0.0F && pose.screen <= 1.0F, "screen in range " + style);
                check(pose.effect >= 0.0F && pose.effect <= 1.0F, "effect in range " + style);
                check(pose.scaleMul > 0.3F && pose.scaleMul <= 1.0001F, "scale sane " + style);
            }
            SummonAnimator.sampleSummon(style, 0.0F, pose);
            if (style != SummonStyle.MATERIALIZE) {
                near(pose.alpha, 1.0F, 1e-6F, "summon starts visible " + style);
            }
            SummonAnimator.sampleSummon(style, 1.0F, pose);
            near(pose.dx, 0.0F, 1e-4F, "summon ends at held x " + style);
            near(pose.dy, 0.0F, 1e-4F, "summon ends at held y " + style);
            near(pose.dz, 0.0F, 1e-4F, "summon ends at held z " + style);
            near(pose.rotX, 0.0F, 1e-3F, "summon ends rotation X " + style);
            near(pose.rotY, 0.0F, 1e-2F, "summon ends rotation Y " + style);
            near(pose.rotZ, 0.0F, 1e-3F, "summon ends rotation Z " + style);
            near(pose.scaleMul, 1.0F, 1e-4F, "summon ends full scale " + style);
            near(pose.alpha, 1.0F, 1e-4F, "summon ends opaque " + style);
            near(pose.screen, 1.0F, 1e-4F, "summon ends with screen on " + style);
            near(pose.effect, 0.0F, 1e-4F, "summon ends with no effect " + style);
        }
        // Materialize never moves the model off its aligned held position.
        for (int i = 0; i <= 20; i++) {
            SummonAnimator.sampleSummon(SummonStyle.MATERIALIZE, i / 20.0F, pose);
            near(pose.dx, 0.0F, 1e-6F, "materialize stays aligned x");
            near(pose.dy, 0.0F, 1e-6F, "materialize stays aligned y");
            near(pose.dz, 0.0F, 1e-6F, "materialize stays aligned z");
            near(pose.rotX, 0.0F, 1e-6F, "materialize no rotation");
            near(pose.rotY, 0.0F, 1e-6F, "materialize no yaw");
            near(pose.scaleMul, 1.0F, 1e-6F, "materialize keeps real size");
        }
        SummonAnimator.sampleSummon(SummonStyle.MATERIALIZE, 0.0F, pose);
        near(pose.alpha, 0.0F, 1e-6F, "materialize starts invisible");
        near(pose.effect, 0.0F, 1e-5F, "materialize effect starts at zero");
        SummonAnimator.sampleSummon(SummonStyle.MATERIALIZE, 0.5F, pose);
        check(pose.alpha > 0.45F && pose.alpha < 0.55F, "materialize fades midway");
        check(pose.effect > 0.1F, "materialize has a subtle glow midway");
        // Instant summon is the held pose at any progress.
        SummonAnimator.sampleSummon(SummonStyle.INSTANT, 0.3F, pose);
        near(pose.dx, 0.0F, 1e-6F, "instant no x offset");
        near(pose.dy, 0.0F, 1e-6F, "instant no y offset");
        near(pose.alpha, 1.0F, 1e-6F, "instant visible");
        near(pose.screen, 1.0F, 1e-6F, "instant screen on");
    }

    private static void testStowSamples() {
        resetDefaults();
        SummonPose pose = new SummonPose();
        for (StowStyle style : StowStyle.values()) {
            if (style == StowStyle.INSTANT_PUT_AWAY) {
                continue;
            }
            for (int i = 0; i <= 20; i++) {
                float p = i / 20.0F;
                SummonAnimator.sampleStow(style, p, pose);
                checkFinite(pose, style + " stow sample finite at " + p);
                check(pose.alpha >= 0.0F && pose.alpha <= 1.0F, "alpha in range " + style);
                check(pose.screen >= 0.0F && pose.screen <= 1.0F, "screen in range " + style);
                check(pose.effect >= 0.0F && pose.effect <= 1.0F, "effect in range " + style);
                check(pose.scaleMul > 0.3F && pose.scaleMul <= 1.0001F, "scale sane " + style);
            }
            SummonAnimator.sampleStow(style, 0.0F, pose);
            near(pose.dx, 0.0F, 1e-5F, "stow starts held x " + style);
            near(pose.dy, 0.0F, 1e-5F, "stow starts held y " + style);
            near(pose.dz, 0.0F, 1e-5F, "stow starts held z " + style);
            near(pose.rotX, 0.0F, 1e-4F, "stow starts rotation X " + style);
            near(pose.rotY, 0.0F, 1e-4F, "stow starts rotation Y " + style);
            near(pose.rotZ, 0.0F, 1e-4F, "stow starts rotation Z " + style);
            near(pose.scaleMul, 1.0F, 1e-5F, "stow starts full scale " + style);
            near(pose.alpha, 1.0F, 1e-5F, "stow starts opaque " + style);
            near(pose.screen, 1.0F, 1e-5F, "stow starts with screen on " + style);
            SummonAnimator.sampleStow(style, 1.0F, pose);
            near(pose.screen, 0.0F, 1e-4F, "stow ends with screen off " + style);
        }
        // Instant put-away is hidden immediately.
        SummonAnimator.sampleStow(StowStyle.INSTANT_PUT_AWAY, 0.0F, pose);
        near(pose.alpha, 0.0F, 1e-6F, "instant put-away hidden");
        near(pose.screen, 0.0F, 1e-6F, "instant put-away screen off");
    }

    private static void testStyleSpecifics() {
        resetDefaults();
        SummonPose pose = new SummonPose();
        // Flip Reveal does exactly one half turn, never more.
        float prev = -180.0F;
        for (int i = 0; i <= 100; i++) {
            SummonAnimator.sampleSummon(SummonStyle.FLIP_REVEAL, i / 100.0F, pose);
            check(pose.rotY >= prev - 1e-3F, "flip reveal monotonic yaw");
            check(pose.rotY >= -180.01F && pose.rotY <= 0.01F, "flip reveal yaw within one half turn");
            prev = pose.rotY;
        }
        SummonAnimator.sampleSummon(SummonStyle.FLIP_REVEAL, 0.5F, pose);
        check(pose.rotY < -30.0F && pose.rotY > -150.0F, "flip reveal midway faces sideways");
        // Even with max rotation intensity the flip stays one controlled half turn.
        SummonConfig.summonRotation = SummonConfig.MAX_ROTATION;
        SummonAnimator.sampleSummon(SummonStyle.FLIP_REVEAL, 0.999F, pose);
        check(pose.rotY >= -180.01F, "flip reveal capped at one turn");
        resetDefaults();
        // Flip Away does exactly one half turn the other way.
        prev = 0.0F;
        for (int i = 0; i <= 100; i++) {
            SummonAnimator.sampleStow(StowStyle.FLIP_AWAY, i / 100.0F, pose);
            check(pose.rotY >= prev - 1e-3F, "flip away monotonic yaw");
            check(pose.rotY >= -0.01F && pose.rotY <= 180.01F, "flip away yaw within one half turn");
            prev = pose.rotY;
        }
        SummonConfig.stowRotation = SummonConfig.MAX_ROTATION;
        SummonAnimator.sampleStow(StowStyle.FLIP_AWAY, 0.999F, pose);
        check(pose.rotY <= 180.01F, "flip away capped at one turn");
        resetDefaults();

        // Slide In / Slide Away keep the natural holding orientation (no extra rotation).
        for (int i = 0; i <= 20; i++) {
            SummonAnimator.sampleSummon(SummonStyle.SLIDE_IN, i / 20.0F, pose);
            near(pose.rotX, 0.0F, 1e-6F, "slide in no pitch");
            near(pose.rotY, 0.0F, 1e-6F, "slide in no yaw");
            near(pose.rotZ, 0.0F, 1e-6F, "slide in no roll");
            near(pose.scaleMul, 1.0F, 1e-6F, "slide in keeps real size");
            SummonAnimator.sampleStow(StowStyle.SLIDE_AWAY, i / 20.0F, pose);
            near(pose.rotX, 0.0F, 1e-6F, "slide away no pitch");
            near(pose.rotY, 0.0F, 1e-6F, "slide away no yaw");
            near(pose.rotZ, 0.0F, 1e-6F, "slide away no roll");
        }
        // Classic Pull has a natural arc: sideways displacement peaks mid-move, zero at the ends.
        SummonAnimator.sampleSummon(SummonStyle.CLASSIC_PULL, 0.0F, pose);
        near(pose.dx, 0.0F, 1e-6F, "classic pull arc starts at zero");
        SummonAnimator.sampleSummon(SummonStyle.CLASSIC_PULL, 1.0F, pose);
        near(pose.dx, 0.0F, 1e-6F, "classic pull arc ends at zero");
        SummonAnimator.sampleSummon(SummonStyle.CLASSIC_PULL, 0.5F, pose);
        check(pose.dx > 0.01F, "classic pull has a sideways arc midway");
        check(pose.dy < -0.01F, "classic pull starts below the held position midway");
        // Classic Pull starts from the stowed pose (offset and rotation).
        SummonAnimator.sampleSummon(SummonStyle.CLASSIC_PULL, 0.0F, pose);
        near(pose.dy, -0.075F, 1e-4F, "classic pull starts below");
        near(pose.dz, 0.020F, 1e-4F, "classic pull starts forward");
        near(pose.rotX, -40.0F, 1e-3F, "classic pull starts tilted");
        near(pose.scaleMul, 0.55F, 1e-3F, "classic pull starts smaller");
        // Quick Pull uses much less movement and rotation than Classic Pull.
        SummonAnimator.sampleSummon(SummonStyle.QUICK_PULL, 0.0F, pose);
        float quickDy = Math.abs(pose.dy);
        float quickRot = Math.abs(pose.rotX);
        SummonAnimator.sampleSummon(SummonStyle.CLASSIC_PULL, 0.0F, pose);
        check(quickDy < Math.abs(pose.dy) * 0.6F, "quick pull moves less");
        check(quickRot < Math.abs(pose.rotX) * 0.5F, "quick pull rotates less");
        // Classic Stow turns the display off gradually and ends stowed.
        SummonAnimator.sampleStow(StowStyle.CLASSIC_STOW, 0.0F, pose);
        float startScreen = pose.screen;
        SummonAnimator.sampleStow(StowStyle.CLASSIC_STOW, 0.3F, pose);
        check(pose.screen < startScreen && pose.screen > 0.0F, "classic stow dims screen gradually");
        SummonAnimator.sampleStow(StowStyle.CLASSIC_STOW, 0.7F, pose);
        near(pose.screen, 0.0F, 1e-4F, "classic stow screen off before the end");
        // Power Down turns the screen off before the fade starts and never translates.
        SummonConfig.shutdownTiming = 0.6F;
        SummonAnimator.sampleStow(StowStyle.POWER_DOWN, 0.55F, pose);
        near(pose.alpha, 1.0F, 1e-4F, "power down still opaque before screen is off");
        SummonAnimator.sampleStow(StowStyle.POWER_DOWN, 0.6F, pose);
        near(pose.screen, 0.0F, 1e-3F, "power down screen off at shutdown timing");
        near(pose.alpha, 1.0F, 1e-4F, "power down starts fading after screen off");
        SummonAnimator.sampleStow(StowStyle.POWER_DOWN, 0.8F, pose);
        check(pose.alpha < 0.8F && pose.alpha > 0.0F, "power down fading");
        SummonAnimator.sampleStow(StowStyle.POWER_DOWN, 1.0F, pose);
        near(pose.alpha, 0.0F, 1e-4F, "power down ends invisible");
        check(pose.dx == 0.0F && pose.dy == 0.0F && pose.dz == 0.0F, "power down never teleports");
        check(pose.rotX == 0.0F && pose.rotY == 0.0F && pose.rotZ == 0.0F, "power down never rotates");
        // Power Down fade is monotonic.
        float lastAlpha = 2.0F;
        for (int i = 0; i <= 50; i++) {
            SummonAnimator.sampleStow(StowStyle.POWER_DOWN, i / 50.0F, pose);
            check(pose.alpha <= lastAlpha + 1e-4F, "power down fade monotonic");
            lastAlpha = pose.alpha;
        }
    }

    private static void testTuning() {
        resetDefaults();
        SummonPose a = new SummonPose();
        SummonPose b = new SummonPose();

        // Distance setting scales the movement distance.
        SummonConfig.summonDistance = 1.0F;
        SummonAnimator.sampleSummon(SummonStyle.CLASSIC_PULL, 0.0F, a);
        SummonConfig.summonDistance = 2.0F;
        SummonAnimator.sampleSummon(SummonStyle.CLASSIC_PULL, 0.0F, b);
        near(b.dy, a.dy * 2.0F, 1e-4F, "summon distance doubles travel");
        near(a.rotX, b.rotX, 1e-4F, "distance does not change rotation");
        SummonConfig.summonDistance = 1.0F;
        SummonConfig.stowDistance = 1.0F;
        SummonAnimator.sampleStow(StowStyle.SLIDE_AWAY, 1.0F, a);
        SummonConfig.stowDistance = 2.0F;
        SummonAnimator.sampleStow(StowStyle.SLIDE_AWAY, 1.0F, b);
        near(b.dy, a.dy * 2.0F, 1e-4F, "stow distance doubles travel");

        // Rotation intensity scales rotation only.
        resetDefaults();
        SummonConfig.summonRotation = 1.0F;
        SummonAnimator.sampleSummon(SummonStyle.CLASSIC_PULL, 0.0F, a);
        SummonConfig.summonRotation = 0.5F;
        SummonAnimator.sampleSummon(SummonStyle.CLASSIC_PULL, 0.0F, b);
        near(b.rotX, a.rotX * 0.5F, 1e-4F, "summon rotation scales");
        near(a.dy, b.dy, 1e-5F, "rotation does not change travel");
        resetDefaults();
        SummonConfig.stowRotation = 1.0F;
        SummonAnimator.sampleStow(StowStyle.CLASSIC_STOW, 0.0F, a);
        SummonConfig.stowRotation = 0.5F;
        SummonAnimator.sampleStow(StowStyle.CLASSIC_STOW, 0.0F, b);
        near(b.rotX, a.rotX * 0.5F, 1e-4F, "stow rotation scales");
        resetDefaults();

        // Speed and duration change the effective animation time independently per side.
        SummonStyle summon = SummonStyle.CLASSIC_PULL;
        StowStyle stow = StowStyle.CLASSIC_STOW;
        float baseSummon = SummonAnimator.effectiveSummonDuration(summon);
        float baseStow = SummonAnimator.effectiveStowDuration(stow);
        check(baseSummon > 0.1F && baseStow > 0.1F, "base durations sensible");
        SummonConfig.summonSpeed = 2.0F;
        near(SummonAnimator.effectiveSummonDuration(summon), baseSummon * 0.5F, 1e-5F, "summon speed halves time");
        near(SummonAnimator.effectiveStowDuration(stow), baseStow, 1e-5F, "summon speed leaves stow time");
        resetDefaults();
        SummonConfig.stowDuration = 2.0F;
        near(SummonAnimator.effectiveStowDuration(stow), baseStow * 2.0F, 1e-5F, "stow duration doubles time");
        near(SummonAnimator.effectiveSummonDuration(summon), baseSummon, 1e-5F, "stow duration leaves summon time");
        resetDefaults();
        // State machine uses the tuned duration: a 2x speed animation finishes roughly twice as fast.
        SummonConfig.summonSpeed = 2.0F;
        SummonAnimator fast = new SummonAnimator();
        SummonAnimator slow = new SummonAnimator();
        SummonConfig.summonSpeed = 1.0F;
        slow.requestSummon();
        SummonConfig.summonSpeed = 2.0F;
        fast.requestSummon();
        int stepsFast = 0;
        int stepsSlow = 0;
        for (int i = 0; i < 1000 && fast.isAnimating(); i++) {
            fast.update(0.01F, true, true);
            stepsFast++;
        }
        SummonConfig.summonSpeed = 1.0F;
        for (int i = 0; i < 1000 && slow.isAnimating(); i++) {
            slow.update(0.01F, true, true);
            stepsSlow++;
        }
        check(stepsFast > 0 && stepsSlow > stepsFast * 1.5, "speed tuning changes real duration");
        resetDefaults();

        // Smoothing blends linear and eased motion.
        SummonConfig.smoothing = 0.0F;
        SummonAnimator.sampleSummon(SummonStyle.CLASSIC_PULL, 0.25F, a);
        float linearDy = a.dy;
        SummonConfig.smoothing = 1.0F;
        SummonAnimator.sampleSummon(SummonStyle.CLASSIC_PULL, 0.25F, b);
        check(Math.abs(b.dy - linearDy) > 1e-3F, "smoothing changes the progress curve");
        resetDefaults();
        near(SummonAnimator.eased(0.0F, 1.0F), 0.0F, 1e-6F, "ease at start");
        near(SummonAnimator.eased(1.0F, 1.0F), 1.0F, 1e-6F, "ease at end");
        near(SummonAnimator.eased(0.5F, 1.0F), 0.5F, 1e-6F, "ease midpoint");
        near(SummonAnimator.eased(0.3F, 0.0F), 0.3F, 1e-6F, "linear at smoothing zero");

        // Wake timing: dark until the wake point, on at the end.
        SummonConfig.wakeTiming = 0.7F;
        SummonAnimator.sampleSummon(SummonStyle.CLASSIC_PULL, 0.5F, a);
        near(a.screen, 0.0F, 1e-6F, "screen stays dark before wake timing");
        SummonAnimator.sampleSummon(SummonStyle.CLASSIC_PULL, 0.7F, a);
        near(a.screen, 0.0F, 1e-6F, "screen dark at wake timing");
        SummonAnimator.sampleSummon(SummonStyle.CLASSIC_PULL, 0.85F, a);
        check(a.screen > 0.0F && a.screen < 1.0F, "screen wakes gradually after timing");
        SummonAnimator.sampleSummon(SummonStyle.CLASSIC_PULL, 1.0F, a);
        near(a.screen, 1.0F, 1e-4F, "screen fully on at the hand");
        SummonConfig.wakeTiming = 0.0F;
        SummonAnimator.sampleSummon(SummonStyle.CLASSIC_PULL, 0.5F, a);
        check(a.screen > 0.0F, "earlier wake timing wakes earlier");
        resetDefaults();

        // Shutdown timing: screen reaches zero by the shutdown fraction.
        SummonConfig.shutdownTiming = 0.3F;
        SummonAnimator.sampleStow(StowStyle.CLASSIC_STOW, 0.3F, a);
        near(a.screen, 0.0F, 1e-4F, "shutdown timing turns screen off early");
        SummonConfig.shutdownTiming = 1.0F;
        SummonAnimator.sampleStow(StowStyle.CLASSIC_STOW, 0.3F, b);
        check(b.screen > 0.0F, "later shutdown timing keeps screen on longer");
        resetDefaults();
    }

    private static void testReducedMotionAndEffects() {
        resetDefaults();
        SummonPose normal = new SummonPose();
        SummonPose reduced = new SummonPose();
        SummonConfig.effectsEnabled = true;
        SummonConfig.effectIntensity = 0.8F;
        SummonAnimator.sampleSummon(SummonStyle.MATERIALIZE, 0.5F, normal);
        check(normal.effect > 0.5F, "effects on by default setting");
        SummonConfig.effectsEnabled = false;
        SummonAnimator.sampleSummon(SummonStyle.MATERIALIZE, 0.5F, reduced);
        near(reduced.effect, 0.0F, 1e-6F, "decorative effects can be disabled");
        near(reduced.alpha, normal.alpha, 1e-6F, "fade still works without effects");
        SummonAnimator.sampleStow(StowStyle.POWER_DOWN, 0.8F, reduced);
        near(reduced.effect, 0.0F, 1e-6F, "power down effect disabled");
        check(reduced.alpha < 0.8F, "power down fade still works without effects");
        // Disabling effects keeps the physical movement.
        SummonAnimator.sampleSummon(SummonStyle.CLASSIC_PULL, 0.0F, reduced);
        check(reduced.dy < -0.01F, "movement kept when effects are off");

        resetDefaults();
        SummonConfig.effectsEnabled = true;
        SummonConfig.effectIntensity = 0.8F;
        SummonAnimator.sampleSummon(SummonStyle.CLASSIC_PULL, 0.0F, normal);
        SummonConfig.reducedMotion = true;
        SummonAnimator.sampleSummon(SummonStyle.CLASSIC_PULL, 0.0F, reduced);
        check(Math.abs(reduced.dy) < Math.abs(normal.dy), "reduced motion cuts movement");
        check(Math.abs(reduced.rotX) < Math.abs(normal.rotX), "reduced motion cuts rotation");
        SummonAnimator.sampleSummon(SummonStyle.MATERIALIZE, 0.5F, reduced);
        near(reduced.effect, 0.0F, 1e-6F, "reduced motion turns effects off");
        SummonAnimator.sampleStow(StowStyle.FLIP_AWAY, 0.5F, reduced);
        check(Math.abs(reduced.rotY) < 90.0F, "reduced motion cuts flip rotation");
        SummonConfig.reducedMotion = false;
        SummonConfig.effectIntensity = 0.0F;
        SummonAnimator.sampleSummon(SummonStyle.MATERIALIZE, 0.5F, reduced);
        near(reduced.effect, 0.0F, 1e-6F, "zero effect intensity disables the glow");
        resetDefaults();
    }

    private static void testContinuity() {
        resetDefaults();
        // Test at the largest distance and rotation settings to catch any discontinuity.
        SummonConfig.summonDistance = SummonConfig.MAX_DISTANCE;
        SummonConfig.stowDistance = SummonConfig.MAX_DISTANCE;
        SummonConfig.summonRotation = SummonConfig.MAX_ROTATION;
        SummonConfig.stowRotation = SummonConfig.MAX_ROTATION;
        SummonPose prev = new SummonPose();
        SummonPose cur = new SummonPose();
        int steps = 600;
        for (SummonStyle style : SummonStyle.values()) {
            if (style == SummonStyle.INSTANT) {
                continue;
            }
            SummonAnimator.sampleSummon(style, 0.0F, prev);
            for (int i = 1; i <= steps; i++) {
                SummonAnimator.sampleSummon(style, i / (float) steps, cur);
                checkStep(prev, cur, style + " summon step " + i);
                prev.set(cur);
            }
        }
        for (StowStyle style : StowStyle.values()) {
            if (style == StowStyle.INSTANT_PUT_AWAY) {
                continue;
            }
            SummonAnimator.sampleStow(style, 0.0F, prev);
            for (int i = 1; i <= steps; i++) {
                SummonAnimator.sampleStow(style, i / (float) steps, cur);
                checkStep(prev, cur, style + " stow step " + i);
                prev.set(cur);
            }
        }
        resetDefaults();
    }

    private static void checkStep(SummonPose a, SummonPose b, String label) {
        float dx = b.dx - a.dx;
        float dy = b.dy - a.dy;
        float dz = b.dz - a.dz;
        float move = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        check(move < 0.0025F, label + " position jump " + move);
        check(Math.abs(b.rotX - a.rotX) < 4.0F, label + " pitch jump");
        check(Math.abs(b.rotY - a.rotY) < 4.0F, label + " yaw jump");
        check(Math.abs(b.rotZ - a.rotZ) < 4.0F, label + " roll jump");
        check(Math.abs(b.scaleMul - a.scaleMul) < 0.02F, label + " scale jump");
        check(Math.abs(b.alpha - a.alpha) < 0.05F, label + " alpha jump");
    }

    private static void checkFinite(SummonPose pose, String label) {
        check(Float.isFinite(pose.dx) && Float.isFinite(pose.dy) && Float.isFinite(pose.dz), label + " position");
        check(Float.isFinite(pose.rotX) && Float.isFinite(pose.rotY) && Float.isFinite(pose.rotZ), label + " rotation");
        check(Float.isFinite(pose.scaleMul) && Float.isFinite(pose.alpha), label + " scale/alpha");
        check(Float.isFinite(pose.screen) && Float.isFinite(pose.effect), label + " screen/effect");
    }

    private static void testTransform() {
        SummonPose pose = new SummonPose();
        float gx = 0.006F;
        float gy = 0.030F;
        float gz = -0.020F;
        float rx = -22.0F;
        float ry = 14.0F;
        float rz = 0.0F;
        float scale = 2.0F;

        // Held pose, left hand: the matrix must match the original grip transform exactly.
        Matrix4f actual = new Matrix4f();
        SummonTransform.apply(actual, pose, gx, gy, gz, rx, ry, rz, scale, true);
        Matrix4f expected = new Matrix4f()
                .translate(gx, gy, gz)
                .rotateY((float) Math.toRadians(ry))
                .rotateX((float) Math.toRadians(rx))
                .rotateZ((float) Math.toRadians(rz))
                .scale(scale);
        checkMatrices(actual, expected, "left hand held pose matches the original grip transform");

        // Right hand mirrors the X offset, grip X, yaw and roll, and keeps pitch and Y/Z offsets.
        pose.dx = 0.02F;
        pose.dy = -0.03F;
        pose.dz = 0.01F;
        pose.rotX = -10.0F;
        pose.rotY = 25.0F;
        pose.rotZ = 8.0F;
        pose.scaleMul = 0.8F;
        Matrix4f left = new Matrix4f();
        Matrix4f right = new Matrix4f();
        SummonTransform.apply(left, pose, gx, gy, gz, rx, ry, rz, scale, true);
        SummonTransform.apply(right, pose, gx, gy, gz, rx, ry, rz, scale, false);
        Matrix4f leftExpected = new Matrix4f()
                .translate(gx + pose.dx, gy + pose.dy, gz + pose.dz)
                .rotateY((float) Math.toRadians(ry + pose.rotY))
                .rotateX((float) Math.toRadians(rx + pose.rotX))
                .rotateZ((float) Math.toRadians(rz + pose.rotZ))
                .scale(scale * pose.scaleMul);
        Matrix4f rightExpected = new Matrix4f()
                .translate(-gx - pose.dx, gy + pose.dy, gz + pose.dz)
                .rotateY((float) Math.toRadians(-ry - pose.rotY))
                .rotateX((float) Math.toRadians(rx + pose.rotX))
                .rotateZ((float) Math.toRadians(-rz - pose.rotZ))
                .scale(scale * pose.scaleMul);
        checkMatrices(left, leftExpected, "left hand pose offsets applied in order");
        checkMatrices(right, rightExpected, "right hand mirrors X offset, yaw and roll");
        // With no pose, switching hands keeps the original grip mirror behaviour.
        SummonPose zero = new SummonPose();
        Matrix4f leftZero = new Matrix4f();
        Matrix4f rightZero = new Matrix4f();
        SummonTransform.apply(leftZero, zero, gx, gy, gz, rx, ry, rz, scale, true);
        SummonTransform.apply(rightZero, zero, gx, gy, gz, rx, ry, rz, scale, false);
        checkMatrices(rightZero, new Matrix4f()
                .translate(-gx, gy, gz)
                .rotateY((float) Math.toRadians(-ry))
                .rotateX((float) Math.toRadians(rx))
                .rotateZ((float) Math.toRadians(-rz))
                .scale(scale), "right hand held pose matches the original mirrored grip");
        // Hand switch mid-pose does not flip the phone upside down (pitch is not mirrored).
        Vector3f leftUp = left.transformPosition(new Vector3f(0.0F, 0.1F, 0.0F));
        Vector3f leftCentre = left.transformPosition(new Vector3f(0.0F, 0.0F, 0.0F));
        Vector3f rightUp = right.transformPosition(new Vector3f(0.0F, 0.1F, 0.0F));
        Vector3f rightCentre = right.transformPosition(new Vector3f(0.0F, 0.0F, 0.0F));
        check(leftUp.y - leftCentre.y > 0.0F, "left hand phone points up");
        check(rightUp.y - rightCentre.y > 0.0F, "right hand phone points up");
        pose.reset();

        // Physical dimensions are preserved: the phone stays rigid and keeps its real size.
        float zAxis = -2.0F;
        float yAxis = -1.5F;
        for (SummonStyle style : SummonStyle.values()) {
            for (int i = 0; i <= 10; i++) {
                SummonAnimator.sampleSummon(style, i / 10.0F, pose);
                Matrix4f m = new Matrix4f();
                SummonTransform.apply(m, pose, gx, gy, gz, rx, ry, rz, 1.0F, true);
                Vector3f a = m.transformPosition(new Vector3f(-PhoneSpec.HALF_W, yAxis, zAxis));
                Vector3f b = m.transformPosition(new Vector3f(PhoneSpec.HALF_W, yAxis, zAxis));
                float width = a.distance(b);
                float expectedWidth = PhoneSpec.WIDTH * pose.scaleMul;
                check(Math.abs(width - expectedWidth) < 2e-4F, "phone width preserved " + style + " p=" + i);
                Vector3f top = m.transformPosition(new Vector3f(0.0F, PhoneSpec.HALF_H, PhoneSpec.BACK_Z));
                Vector3f bottom = m.transformPosition(new Vector3f(0.0F, -PhoneSpec.HALF_H, PhoneSpec.FRONT_Z));
                float height = top.distance(bottom);
                float expectedHeight = (float) Math.sqrt(PhoneSpec.HEIGHT * PhoneSpec.HEIGHT
                        + PhoneSpec.THICKNESS * PhoneSpec.THICKNESS) * pose.scaleMul;
                check(Math.abs(height - expectedHeight) < 2e-4F, "phone height preserved " + style + " p=" + i);
                // Display corner and case corner keep their offset from the body (aligned and moving together).
                Vector3f screenCorner = m.transformPosition(new Vector3f(PhoneSpec.SCREEN_HALF_W, -PhoneSpec.SCREEN_HALF_H, PhoneSpec.SCREEN_Z));
                Vector3f bodyCorner = m.transformPosition(new Vector3f(PhoneSpec.HALF_W, -PhoneSpec.HALF_H, PhoneSpec.FRONT_Z));
                float localDistance = (float) Math.sqrt(
                        (PhoneSpec.HALF_W - PhoneSpec.SCREEN_HALF_W) * (PhoneSpec.HALF_W - PhoneSpec.SCREEN_HALF_W)
                                + (PhoneSpec.HALF_H - PhoneSpec.SCREEN_HALF_H) * (PhoneSpec.HALF_H - PhoneSpec.SCREEN_HALF_H)
                                + (PhoneSpec.FRONT_Z - PhoneSpec.SCREEN_Z) * (PhoneSpec.FRONT_Z - PhoneSpec.SCREEN_Z));
                float moved = screenCorner.distance(bodyCorner);
                check(Math.abs(moved - localDistance * pose.scaleMul) < 2e-4F, "display stays aligned " + style + " p=" + i);
            }
        }

        // No sudden jump between adjacent poses after transform (start and end of an interruption).
        resetDefaults();
        SummonAnimator anim = new SummonAnimator();
        anim.requestSummon();
        Matrix4f before = new Matrix4f();
        Matrix4f after = new Matrix4f();
        for (int i = 0; i < 6; i++) {
            anim.update(0.02F, true, true);
        }
        anim.sample(pose);
        SummonTransform.apply(before, pose, gx, gy, gz, rx, ry, rz, scale, true);
        anim.requestPutAway();
        anim.sample(pose);
        SummonTransform.apply(after, pose, gx, gy, gz, rx, ry, rz, scale, true);
        checkMatrices(before, after, "transform unchanged when the animation is interrupted");

        // The phone display and charms are both children of the same matrix, so a scale change keeps them together.
        SummonConfig.summonStyle = SummonStyle.CLASSIC_PULL;
        SummonAnimator.sampleSummon(SummonStyle.CLASSIC_PULL, 0.0F, pose);
        Matrix4f stowed = new Matrix4f();
        SummonTransform.apply(stowed, pose, gx, gy, gz, rx, ry, rz, scale, true);
        Vector3f centre = stowed.transformPosition(new Vector3f(0.0F, 0.0F, 0.0F));
        Vector3f screen = stowed.transformPosition(new Vector3f(0.0F, 0.0F, PhoneSpec.SCREEN_Z));
        near(centre.distance(screen), PhoneSpec.SCREEN_Z * scale * pose.scaleMul, 2e-4F, "display tracks the scaled phone");
        resetDefaults();
    }

    private static void checkMatrices(Matrix4f actual, Matrix4f expected, String message) {
        float[] a = actual.get(new float[16]);
        float[] e = expected.get(new float[16]);
        for (int i = 0; i < 16; i++) {
            check(Math.abs(a[i] - e[i]) < 1e-4F, message + " element " + i);
        }
    }
}
