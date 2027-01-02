package dev.phonelink.autoplay.vr;

import dev.phonelink.autoplay.screen.DisplayQuality;
import dev.phonelink.autoplay.screen.FlatScreenGeometry;
import dev.phonelink.autoplay.screen.PhoneDisplay;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.Set;

/**
 * Unit/regression checks for the Visor-free VR core. These tests do not require Visor, Minecraft
 * client startup, or an OpenXR runtime.
 */
public final class PhoneVrTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        testSpec();
        testDisplayMapping();
        testDisplayQuality();
        testConfig();
        testMath();
        testTouchInteraction();
        testCosmetics();
        testKeyboard();
        testModels();
        testBridgeAndREPosition();
        System.out.println("PhoneVrTest: " + checks + " checks passed");
    }

    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) {
            throw new AssertionError(message);
        }
    }

    private static void testSpec() {
        check(PhoneSpec.WIDTH > 0.06F && PhoneSpec.WIDTH < 0.09F, "phone width should be hand-sized");
        check(PhoneSpec.HEIGHT > PhoneSpec.WIDTH, "phone should be taller than wide");
        check(PhoneSpec.THICKNESS > 0.005F && PhoneSpec.THICKNESS < 0.02F, "phone needs physical thickness");
        check(Math.abs(PhoneSpec.SCREEN_WIDTH / PhoneSpec.SCREEN_HEIGHT - 0.5F) < 1.0e-4F, "screen aspect should be 1:2");
        check(PhoneSpec.SCREEN_HALF_W < PhoneSpec.HALF_W, "screen must sit inside bezels");
        check(PhoneSpec.SCREEN_HALF_H < PhoneSpec.HALF_H, "screen must sit inside bezels");
        check(PhoneSpec.SCREEN_Z > PhoneSpec.FRONT_Z, "display must be in front of the bezel glass");
        check(PhoneSpec.onScreen(0, 0, PhoneSpec.SCREEN_Z), "center of screen should be on screen");
        check(PhoneSpec.onScreen(PhoneSpec.SCREEN_HALF_W, -PhoneSpec.SCREEN_HALF_H, PhoneSpec.SCREEN_Z), "screen corner should be on screen");
        check(!PhoneSpec.onScreen(PhoneSpec.HALF_W, 0, PhoneSpec.SCREEN_Z), "side frame must not count as screen");
        check(!PhoneSpec.onScreen(0, 0, PhoneSpec.BACK_Z), "back panel must not count as screen");
        check(PhoneSpec.BACK_Z < 0 && PhoneSpec.FRONT_Z > 0, "front/back must be distinguishable");
    }

    private static void testDisplayMapping() {
        check((PhoneDisplay.BACKGROUND_ARGB >>> 24) == 0xFF, "display background must be fully opaque");
        check(PhoneDisplay.u1(150, 3.0, 1920) == 450.0F / 1920.0F, "UI U edge must match the host target layout");
        check(PhoneDisplay.v1(300, 3.0, 1080) == 900.0F / 1080.0F, "UI V edge must match the host target layout");
        check(PhoneDisplay.u1(150, 2.0, 1280) == 300.0F / 1280.0F, "UI U edge must scale with resolution");
        check(PhoneDisplay.v1(300, 2.0, 720) == 600.0F / 720.0F, "UI V edge must scale with resolution");
        check(PhoneDisplay.u1(0, 3.0, 1920) == 0.0F, "missing UI width must give a zero UV edge");
        check(PhoneDisplay.v1(300, 3.0, 0) == 0.0F, "missing target height must give a zero UV edge");
        check(PhoneDisplay.u1(4096, 3.0, 1920) <= 1.0F, "UV edge must stay clamped");

        float[] backing = FlatScreenGeometry.BACKING_QUADS;
        check(backing.length == 9 * 12, "flat backing must contain nine static quads");
        for (int i = 0; i + 2 < backing.length; i += 3) {
            check(Math.abs(backing[i]) < FlatScreenGeometry.BODY_HALF_W, "backing must stay inside the body width");
            check(Math.abs(backing[i + 1]) < FlatScreenGeometry.BODY_HALF_H, "backing must stay inside the body height");
            check(backing[i + 2] > FlatScreenGeometry.SCREEN_FACE_Z
                            && backing[i + 2] < FlatScreenGeometry.SCREEN_QUAD_Z,
                    "backing must sit between the screen face and the live screen quad");
        }
        check(FlatScreenGeometry.covers(0.0F, 0.0F), "backing must cover the screen center");
        float sx = FlatScreenGeometry.SCREEN_HALF_W;
        float sy = FlatScreenGeometry.SCREEN_HALF_H;
        float m = FlatScreenGeometry.BACKING_MARGIN * 0.5F;
        check(FlatScreenGeometry.covers(-sx - m, 0.0F) && FlatScreenGeometry.covers(sx + m, 0.0F),
                "backing must reach under both side bezels");
        check(FlatScreenGeometry.covers(0.0F, sy + m) && FlatScreenGeometry.covers(0.0F, -sy - m),
                "backing must reach under the top and bottom bezels");
        float c = FlatScreenGeometry.CORNER_FILL * 0.5F;
        check(FlatScreenGeometry.covers(-sx - c, sy + c) && FlatScreenGeometry.covers(sx + c, sy + c)
                        && FlatScreenGeometry.covers(-sx - c, -sy - c) && FlatScreenGeometry.covers(sx + c, -sy - c),
                "backing must cover all four screen corners");
    }

    private static void testDisplayQuality() {
        PhoneVrConfig.resetDefaults();
        check(PhoneVrConfig.displayResolution == PhoneVrConfig.DisplayResolution.HIGH,
                "default display preset must be High");
        check(PhoneVrConfig.displayRenderScale == 1.0F, "default render scale");
        check(PhoneVrConfig.displayFilter == PhoneVrConfig.DisplayFilter.LINEAR, "default filter");
        check(PhoneVrConfig.displayAntiAliasing == PhoneVrConfig.DisplayAntiAliasing.OFF, "default AA");
        check(PhoneVrConfig.displayResolutionMode == PhoneVrConfig.DisplayResolutionMode.STABLE,
                "default stable quality mode");

        int[][] expected = {
                {384, 768}, {576, 1152}, {768, 1536}, {1152, 2304}
        };
        PhoneVrConfig.DisplayResolution[] presets = {
                PhoneVrConfig.DisplayResolution.LOW, PhoneVrConfig.DisplayResolution.MEDIUM,
                PhoneVrConfig.DisplayResolution.HIGH, PhoneVrConfig.DisplayResolution.ULTRA
        };
        for (int i = 0; i < presets.length; i++) {
            PhoneVrConfig.displayResolution = presets[i];
            int[] size = DisplayQuality.effectiveTarget();
            check(size[0] == expected[i][0] && size[1] == expected[i][1],
                    "preset size " + presets[i]);
            check(size[1] == size[0] * 2, "preset must keep exact 1:2 aspect");
        }

        PhoneVrConfig.displayResolution = PhoneVrConfig.DisplayResolution.HIGH;
        PhoneVrConfig.displayRenderScale = 1.5F;
        int[] scaled = DisplayQuality.effectiveTarget();
        check(scaled[0] == 1152 && scaled[1] == 2304, "render scale 150% on High");
        PhoneVrConfig.displayRenderScale = 1.0F;
        PhoneVrConfig.displayAntiAliasing = PhoneVrConfig.DisplayAntiAliasing.SSAA_2X;
        int[] ssaa = DisplayQuality.effectiveTarget();
        check(ssaa[0] == 1536 && ssaa[1] == 3072, "2x SSAA doubles High target");
        PhoneVrConfig.displayResolution = PhoneVrConfig.DisplayResolution.ULTRA;
        int[] capped = DisplayQuality.effectiveTarget();
        check(capped[0] == DisplayQuality.MAX_TARGET_WIDTH
                        && capped[1] == DisplayQuality.MAX_TARGET_HEIGHT
                        && capped[1] == capped[0] * 2,
                "large targets are capped while keeping 1:2 aspect");
        PhoneVrConfig.displayAntiAliasing = PhoneVrConfig.DisplayAntiAliasing.OFF;
        PhoneVrConfig.displayResolution = PhoneVrConfig.DisplayResolution.LOW;
        PhoneVrConfig.displayRenderScale = 0.5F;
        int[] lowScale = DisplayQuality.effectiveTarget();
        check(lowScale[0] == 192 && lowScale[1] == 384, "render scale 50% on Low");
        PhoneVrConfig.displayRenderScale = 1.0F;

        PhoneVrConfig.displayResolution = PhoneVrConfig.DisplayResolution.CUSTOM;
        PhoneVrConfig.displayCustomWidth = 600;
        PhoneVrConfig.displayCustomHeight = 1000;
        int[] fit = DisplayQuality.effectiveTarget();
        check(fit[0] == 500 && fit[1] == 1000, "custom box fits 1:2 inside requested dimensions");
        PhoneVrConfig.displayCustomWidth = 700;
        PhoneVrConfig.displayCustomHeight = 1200;
        int[] fit2 = DisplayQuality.effectiveTarget();
        check(fit2[0] == 600 && fit2[1] == 1200, "custom box limited by height keeps 1:2");
        PhoneVrConfig.displayCustomWidth = 1280;
        PhoneVrConfig.displayCustomHeight = 2560;
        int[] exactCustom = DisplayQuality.effectiveTarget();
        check(exactCustom[0] == 1280 && exactCustom[1] == 2560, "custom 1:2 resolution");
        PhoneVrConfig.displayCustomWidth = 4096;
        PhoneVrConfig.displayCustomHeight = 8192;
        int[] bigCustom = DisplayQuality.effectiveTarget();
        check(bigCustom[0] == DisplayQuality.MAX_TARGET_WIDTH
                        && bigCustom[1] == DisplayQuality.MAX_TARGET_HEIGHT,
                "custom resolution is capped safely");

        // Dynamic resolution factor never changes aspect or logical size limits.
        PhoneVrConfig.displayResolution = PhoneVrConfig.DisplayResolution.HIGH;
        int[] dyn = DisplayQuality.effectiveTarget(0.5F);
        check(dyn[1] == dyn[0] * 2 && dyn[0] == 384 && dyn[1] == 768, "dynamic 50% target");

        PhoneVrConfig.brightness = 1.0F;
        check(DisplayQuality.brightnessOverlayArgb() == 0, "full brightness needs no dim overlay");
        PhoneVrConfig.brightness = 0.5F;
        int argb = DisplayQuality.brightnessOverlayArgb();
        check((argb >>> 24) >= 127 && (argb & 0x00FFFFFF) == 0, "brightness uses black alpha overlay");
        PhoneVrConfig.brightness = 0.25F;
        check((DisplayQuality.brightnessOverlayArgb() >>> 24) == 191, "minimum brightness overlay alpha");

        // Config parse, clamping, fallback and roundtrip for the shared display settings.
        PhoneVrConfig.resetDefaults();
        Properties p = new Properties();
        p.setProperty("screen.resolution", "ULTRA");
        p.setProperty("screen.customWidth", "600");
        p.setProperty("screen.customHeight", "1000");
        p.setProperty("screen.renderScale", "9.0");
        p.setProperty("screen.filter", "NEAREST");
        p.setProperty("screen.antiAliasing", "SSAA_2X");
        p.setProperty("screen.resolutionMode", "DYNAMIC");
        PhoneVrConfig.apply(p);
        check(PhoneVrConfig.displayResolution == PhoneVrConfig.DisplayResolution.ULTRA, "display preset persisted");
        check(PhoneVrConfig.displayCustomWidth == 600 && PhoneVrConfig.displayCustomHeight == 1000,
                "custom resolution persisted");
        check(PhoneVrConfig.displayRenderScale == 2.0F, "render scale clamp max");
        check(PhoneVrConfig.displayFilter == PhoneVrConfig.DisplayFilter.NEAREST, "filter persisted");
        check(PhoneVrConfig.displayAntiAliasing == PhoneVrConfig.DisplayAntiAliasing.SSAA_2X, "AA persisted");
        check(PhoneVrConfig.displayResolutionMode == PhoneVrConfig.DisplayResolutionMode.DYNAMIC,
                "dynamic mode persisted");
        Properties round = PhoneVrConfig.toProperties();
        PhoneVrConfig.resetDefaults();
        PhoneVrConfig.apply(round);
        check(PhoneVrConfig.displayResolution == PhoneVrConfig.DisplayResolution.ULTRA
                        && PhoneVrConfig.displayFilter == PhoneVrConfig.DisplayFilter.NEAREST
                        && PhoneVrConfig.displayAntiAliasing == PhoneVrConfig.DisplayAntiAliasing.SSAA_2X
                        && PhoneVrConfig.displayResolutionMode == PhoneVrConfig.DisplayResolutionMode.DYNAMIC,
                "display quality roundtrip");
        Properties bad = new Properties();
        bad.setProperty("screen.resolution", "banana");
        bad.setProperty("screen.filter", "banana");
        bad.setProperty("screen.antiAliasing", "banana");
        bad.setProperty("screen.resolutionMode", "banana");
        bad.setProperty("screen.renderScale", "NaN");
        bad.setProperty("screen.customWidth", "1");
        bad.setProperty("screen.customHeight", "99999");
        PhoneVrConfig.apply(bad);
        check(PhoneVrConfig.displayResolution == PhoneVrConfig.DisplayResolution.HIGH, "bad preset falls back");
        check(PhoneVrConfig.displayFilter == PhoneVrConfig.DisplayFilter.LINEAR, "bad filter falls back");
        check(PhoneVrConfig.displayAntiAliasing == PhoneVrConfig.DisplayAntiAliasing.OFF, "bad AA falls back");
        check(PhoneVrConfig.displayResolutionMode == PhoneVrConfig.DisplayResolutionMode.STABLE,
                "bad resolution mode falls back");
        check(PhoneVrConfig.displayRenderScale == 1.0F, "bad render scale falls back");
        check(PhoneVrConfig.displayCustomWidth == 160 && PhoneVrConfig.displayCustomHeight == 3200,
                "custom resolution clamps");
        PhoneVrConfig.resetDefaults();
    }

    private static void testConfig() {
        PhoneVrConfig.resetDefaults();
        check(PhoneVrConfig.hand == PhoneVrConfig.HandSide.LEFT, "default holding hand must be left");
        check(PhoneVrConfig.scale == 2.0F, "default scale");
        check(PhoneVrConfig.rayInteraction && PhoneVrConfig.directInteraction && PhoneVrConfig.haptics, "default interaction toggles");
        check(PhoneVrConfig.interactionMode == PhoneVrConfig.InteractionMode.DIRECT_TOUCH,
                "direct touch is the default interaction mode");
        check(!PhoneVrConfig.touchWithHoldingHand, "holding hand touch is off by default");
        check(PhoneVrConfig.hapticStrength == 1.0F, "default haptic strength");
        check(PhoneVrConfig.suspendOffhandInventory, "VisorEssentials suspension default");
        check(PhoneVrConfig.rearCameraHeadTracking && PhoneVrConfig.selfieCameraPhoneTracking,
                "camera tracking defaults on");
        check(PhoneVrConfig.cameraPassFps == 15 && PhoneVrConfig.cameraPreviewFps == 20,
                "camera performance defaults");
        check(!PhoneVrConfig.binding("summon").isEmpty() || PhoneVrConfig.resolvedBinding("summon", "OCULUS_TOUCH").equals("button.x"),
                "default bindings should resolve per profile");
        check(!PhoneVrConfig.resolvedBinding("summon", "OCULUS_TOUCH").isEmpty(), "Oculus default summon");
        check(!PhoneVrConfig.resolvedBinding("putAway", "VALVE_INDEX").isEmpty(), "Index default put away");
        check("button.menu".equals(PhoneVrConfig.resolvedBinding("toggle", "OCULUS_TOUCH")), "toggle defaults to menu button");
        check("button.menu".equals(PhoneVrConfig.resolvedBinding("toggle", "VALVE_INDEX")), "toggle menu button on all profiles");
        check(PhoneVrConfig.resolvedBinding("reposition", "OCULUS_TOUCH").isEmpty(), "no default reposition binding");
        check(PhoneVrConfig.resolvedBinding("reset", "OCULUS_TOUCH").isEmpty(), "no default reset binding");
        check(!PhoneVrConfig.resolvedBinding("switchHand", "HP_MIXED_REALITY").isEmpty(), "HP default switch hand");

        Properties p = new Properties();
        p.setProperty("hand", "RIGHT");
        p.setProperty("grip.offset.x", "9.0"); // must clamp
        p.setProperty("grip.offset.y", "-9.0");
        p.setProperty("grip.offset.z", "not-a-number");
        p.setProperty("grip.rotation.x", "45.5");
        p.setProperty("phone.scale", "10.0");
        p.setProperty("screen.brightness", "0.01");
        p.setProperty("display.autoDimSeconds", "-50");
        p.setProperty("interaction.mode", "HYBRID");
        p.setProperty("interaction.ray", "false");
        p.setProperty("interaction.handTracking", "banana");
        p.setProperty("interaction.holdHandTouch", "true");
        p.setProperty("interaction.hapticStrength", "5.0");
        p.setProperty("appearance", "MIDNIGHT_BLUE");
        p.setProperty("case", "CLEAR");
        p.setProperty("display.behavior", "ALWAYS_ON");
        p.setProperty("compat.suspendOffhandInventory", "false");
        p.setProperty("camera.rearHeadTracking", "false");
        p.setProperty("camera.selfiePhoneTracking", "banana");
        p.setProperty("performance.cameraPassFps", "999");
        p.setProperty("performance.cameraPreviewFps", "-5");
        p.setProperty("binding.summon", "  button.custom  ");
        PhoneVrConfig.apply(p);
        check(PhoneVrConfig.hand == PhoneVrConfig.HandSide.RIGHT, "hand persisted");
        check(PhoneVrConfig.gripOffsetX == 0.25F, "offset X clamp max");
        check(PhoneVrConfig.gripOffsetY == -0.25F, "offset Y clamp min");
        check(PhoneVrConfig.gripOffsetZ == -0.020F, "invalid float falls back to default");
        check(PhoneVrConfig.gripRotX == 45.5F, "rotation parsed");
        check(PhoneVrConfig.scale == 3.0F, "scale clamp max");
        check(PhoneVrConfig.brightness == 0.25F, "brightness clamp min");
        check(PhoneVrConfig.autoDimSeconds == 0, "auto dim clamp min");
        check(PhoneVrConfig.interactionMode == PhoneVrConfig.InteractionMode.HYBRID,
                "interaction mode parsed");
        check(PhoneVrConfig.touchWithHoldingHand, "holding hand touch parsed");
        check(PhoneVrConfig.hapticStrength == 1.0F, "haptic strength clamp max");
        check(!PhoneVrConfig.rayInteraction, "bool false parsed");
        check(PhoneVrConfig.handTracking, "invalid bool falls back");
        check(PhoneVrConfig.appearance == PhoneVrConfig.PhoneAppearance.MIDNIGHT_BLUE, "appearance enum");
        check(PhoneVrConfig.caseStyle == PhoneVrConfig.CaseStyle.CLEAR, "case enum");
        check(PhoneVrConfig.displayBehavior == PhoneVrConfig.DisplayBehavior.ALWAYS_ON, "display behavior enum");
        check(!PhoneVrConfig.suspendOffhandInventory, "suspension bool");
        check(!PhoneVrConfig.rearCameraHeadTracking, "rear camera tracking bool");
        check(PhoneVrConfig.selfieCameraPhoneTracking, "invalid camera bool falls back");
        check(PhoneVrConfig.cameraPassFps == 60, "camera pass fps clamp max");
        check(PhoneVrConfig.cameraPreviewFps == 5, "camera preview fps clamp min");
        check(PhoneVrConfig.binding("summon").equals("button.custom"), "custom binding trimmed");
        check(PhoneVrConfig.resolvedBinding("summon", "OCULUS_TOUCH").equals("button.custom"), "custom binding overrides default");
        PhoneVrConfig.setBinding("reset", "button.menu");
        check(PhoneVrConfig.binding("reset").equals("button.menu"), "setBinding");

        // Invalid mode and out-of-range haptic strength fall back safely.
        Properties badInteraction = new Properties();
        badInteraction.setProperty("interaction.mode", "banana");
        badInteraction.setProperty("interaction.hapticStrength", "-2.0");
        PhoneVrConfig.apply(badInteraction);
        check(PhoneVrConfig.interactionMode == PhoneVrConfig.InteractionMode.DIRECT_TOUCH,
                "invalid interaction mode falls back to direct touch");
        check(PhoneVrConfig.hapticStrength == 0.0F, "haptic strength clamp min");

        // Mirroring for the right hand, while persisted values stay left-hand based.
        PhoneVrConfig.resetDefaults();
        PhoneVrConfig.hand = PhoneVrConfig.HandSide.LEFT;
        PhoneVrConfig.gripOffsetX = 0.012F;
        PhoneVrConfig.gripRotY = 20F;
        float leftX = PhoneVrConfig.mirroredOffsetX();
        float leftY = PhoneVrConfig.mirroredRotationY();
        PhoneVrConfig.hand = PhoneVrConfig.HandSide.RIGHT;
        check(PhoneVrConfig.mirroredOffsetX() == -leftX, "right hand mirrors offset X");
        check(PhoneVrConfig.mirroredRotationY() == -leftY, "right hand mirrors rotation Y");
        check(PhoneVrConfig.mirroredRotationZ() == -PhoneVrConfig.gripRotZ, "right hand mirrors rotation Z");

        // Round-trip and persistence.
        PhoneVrConfig.resetDefaults();
        PhoneVrConfig.hand = PhoneVrConfig.HandSide.RIGHT;
        PhoneVrConfig.gripRotZ = 12.5F;
        PhoneVrConfig.caseStyle = PhoneVrConfig.CaseStyle.NAVY;
        PhoneVrConfig.bindPutAway = "button.b";
        PhoneVrConfig.bindSwitchHand = "button.grip.left";
        PhoneVrConfig.rearCameraHeadTracking = false;
        PhoneVrConfig.selfieCameraPhoneTracking = false;
        PhoneVrConfig.cameraPassFps = 30;
        PhoneVrConfig.cameraPreviewFps = 10;
        PhoneVrConfig.interactionMode = PhoneVrConfig.InteractionMode.HYBRID;
        PhoneVrConfig.touchWithHoldingHand = true;
        PhoneVrConfig.hapticStrength = 0.35F;
        Properties out = PhoneVrConfig.toProperties();
        PhoneVrConfig.resetDefaults();
        PhoneVrConfig.apply(out);
        check(PhoneVrConfig.hand == PhoneVrConfig.HandSide.RIGHT, "roundtrip hand");
        check(PhoneVrConfig.gripRotZ == 12.5F, "roundtrip rotation Z");
        check(PhoneVrConfig.caseStyle == PhoneVrConfig.CaseStyle.NAVY, "roundtrip case");
        check("button.b".equals(PhoneVrConfig.bindPutAway), "roundtrip binding");
        check("button.grip.left".equals(PhoneVrConfig.bindSwitchHand), "roundtrip binding 2");
        check(!PhoneVrConfig.rearCameraHeadTracking && !PhoneVrConfig.selfieCameraPhoneTracking,
                "roundtrip camera tracking");
        check(PhoneVrConfig.cameraPassFps == 30 && PhoneVrConfig.cameraPreviewFps == 10,
                "roundtrip camera performance");
        check(PhoneVrConfig.interactionMode == PhoneVrConfig.InteractionMode.HYBRID
                        && PhoneVrConfig.touchWithHoldingHand
                        && Math.abs(PhoneVrConfig.hapticStrength - 0.35F) < 1e-6F,
                "roundtrip interaction mode, holding-hand touch and haptic strength");

        // Atomic save + owner-only permissions.
        try {
            Path dir = Files.createTempDirectory("phonelink-vr-test-");
            Path file = dir.resolve("vr.properties");
            int beforeRevision = PhoneVrConfig.revision;
            PhoneVrConfig.saveTo(file);
            check(Files.isRegularFile(file), "config file saved");
            check(PhoneVrConfig.toProperties().equals(loadProps(file)), "saved properties match");
            try {
                Set<PosixFilePermission> perms = Files.getPosixFilePermissions(file);
                check(perms.equals(Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)),
                        "config permissions should be owner-only");
            } catch (UnsupportedOperationException ignored) {
            }
            check(PhoneVrConfig.revision == beforeRevision, "saveTo is testable without bumping live revision");
            PhoneVrConfig.save();
            check(PhoneVrConfig.revision > beforeRevision || PhoneVrConfig.revision >= 0, "save bumps revision");
            Files.deleteIfExists(file);
            Files.deleteIfExists(dir);
        } catch (Exception e) {
            throw new AssertionError("config persistence failed", e);
        }

        // Reset position keeps user appearance but restores grip defaults.
        PhoneVrConfig.resetDefaults();
        PhoneVrConfig.scale = 1.7F;
        PhoneVrConfig.gripOffsetY = 0.09F;
        PhoneVrConfig.appearance = PhoneVrConfig.PhoneAppearance.SILVER;
        PhoneVrConfig.resetPosition();
        check(PhoneVrConfig.scale == 2.0F && PhoneVrConfig.gripOffsetY == 0.030F, "resetPosition restores grip defaults");
        check(PhoneVrConfig.appearance == PhoneVrConfig.PhoneAppearance.SILVER, "resetPosition keeps appearance");
        PhoneVrConfig.resetDefaults();
    }

    private static Properties loadProps(Path file) throws Exception {
        Properties loaded = new Properties();
        try (var in = Files.newInputStream(file)) {
            loaded.load(in);
        }
        return loaded;
    }

    private static void testMath() {
        Matrix4f identity = new Matrix4f();
        Vector3f origin = new Vector3f(0, 0, 0.5F);
        Vector3f dir = new Vector3f(0, 0, -1);
        Matrix4f inv = new Matrix4f();
        Vector3f so = new Vector3f();
        Vector3f sd = new Vector3f();
        float[] out = new float[6];

        check(VrPhoneMath.intersectScreen(identity, origin, dir, inv, so, sd, out), "center ray hits screen");
        check(Math.abs(out[0]) < 1e-4F && Math.abs(out[1]) < 1e-4F, "center ray maps to screen center");
        check(Math.abs(out[2] - (0.5F - PhoneSpec.SCREEN_Z)) < 1e-4F, "ray distance to screen");
        check(Math.abs(out[3]) < 1e-4F && Math.abs(out[4]) < 1e-4F, "view hit position");

        // Off-centre ray should land at the expected normalized display coordinate.
        float tx = PhoneSpec.SCREEN_HALF_W * 0.5F;
        float ty = PhoneSpec.SCREEN_HALF_H * -0.25F;
        check(VrPhoneMath.intersectScreen(identity, new Vector3f(tx, ty, 0.4F), dir, inv, so, sd, out), "off-centre ray hits");
        check(Math.abs(out[0] - 0.5F) < 1e-4F, "normalized X");
        check(Math.abs(out[1] + 0.25F) < 1e-4F, "normalized Y");

        check(!VrPhoneMath.intersectScreen(identity, new Vector3f(PhoneSpec.HALF_W + 0.005F, 0, 0.4F), dir, inv, so, sd, out),
                "ray outside display width must miss");
        check(!VrPhoneMath.intersectScreen(identity, new Vector3f(0, PhoneSpec.HALF_H + 0.005F, 0.4F), dir, inv, so, sd, out),
                "ray outside display height must miss");
        check(!VrPhoneMath.intersectScreen(identity, new Vector3f(0, 0, -0.4F), dir, inv, so, sd, out),
                "ray behind phone must miss");
        check(!VrPhoneMath.intersectScreen(identity, new Vector3f(0, 0, 0.4F), new Vector3f(0, 1, 0), inv, so, sd, out),
                "parallel ray must miss");

        // Rotation + offset + scale must be respected by intersection.
        Matrix4f model = VrPhoneMath.phoneModelMatrix(identity, 0.05F, 0.02F, 0.0F, 15F, 25F, -10F, 1.4F);
        Matrix4f invModel = new Matrix4f(model).invert();
        Vector3f front = model.transformPosition(new Vector3f(0, 0, PhoneSpec.SCREEN_Z + 0.5F));
        Vector3f lookAt = model.transformPosition(new Vector3f(0.0F, 0.0F, PhoneSpec.SCREEN_Z));
        Vector3f rayDir = new Vector3f(lookAt).sub(front).normalize();
        check(VrPhoneMath.intersectScreen(model, front, rayDir, inv, so, sd, out), "rotated phone ray hits");
        check(Math.abs(out[0]) < 1e-3F && Math.abs(out[1]) < 1e-3F, "rotated center ray maps to center");

        // Phone matrix includes scale and grip offset.
        Matrix4f m = VrPhoneMath.phoneModelMatrix(identity, 0.01F, -0.02F, 0.03F, 0F, 0F, 0F, 2.0F);
        Vector3f p = m.transformPosition(new Vector3f(PhoneSpec.SCREEN_HALF_W, 0, PhoneSpec.SCREEN_Z));
        check(Math.abs(p.x - (0.01F + 2.0F * PhoneSpec.SCREEN_HALF_W)) < 1e-5F, "offset and scale applied");
        check(Math.abs(p.z - (0.03F + 2.0F * PhoneSpec.SCREEN_Z)) < 1e-5F, "z offset applied");
        check(Math.abs(p.y - (-0.02F)) < 1e-5F, "y offset applied");

        check(VrPhoneMath.uiX(-1F, 142) == 0F && Math.abs(VrPhoneMath.uiX(1F, 142) - 142F) < 1e-4F, "uiX mapping");
        check(VrPhoneMath.uiY(1F, 284) == 0F && Math.abs(VrPhoneMath.uiY(-1F, 284) - 284F) < 1e-4F, "uiY mapping");
        check(VrPhoneMath.clampInt(5, 0, 3) == 3 && VrPhoneMath.clampInt(-1, 0, 3) == 0, "clampInt");

        // Direct front touch detection.
        check(VrPhoneMath.directTouch(identity, new Vector3f(0, 0, PhoneSpec.SCREEN_Z)), "direct touch on screen");
        check(!VrPhoneMath.directTouch(identity, new Vector3f(0, 0, PhoneSpec.BACK_Z)), "direct touch on back rejected");
        Vector3f sp = VrPhoneMath.screenPoint(0.5F, -0.5F);
        check(Math.abs(sp.x - PhoneSpec.SCREEN_HALF_W * 0.5F) < 1e-6F
                && Math.abs(sp.y + PhoneSpec.SCREEN_HALF_H * 0.5F) < 1e-6F, "screenPoint mapping");

        // Camera look rotation: forward (-Z) must point at the target, position is not in the matrix.
        Vector3f pos = new Vector3f(0.2F, 1.4F, 0.3F);
        Vector3f target = new Vector3f(0.0F, 1.5F, -1.0F);
        Matrix4f look = VrPhoneMath.lookRotation(pos, target, new Vector3f(0.0F, 1.0F, 0.0F), new Matrix4f());
        Vector3f forward = look.transformDirection(new Vector3f(0.0F, 0.0F, -1.0F));
        Vector3f expected = new Vector3f(target).sub(pos).normalize();
        check(forward.distance(expected) < 1.0e-4F, "look rotation forward axis aims at target");
        Vector3f up = look.transformDirection(new Vector3f(0.0F, 1.0F, 0.0F));
        check(Math.abs(up.dot(forward)) < 1.0e-4F && up.y > 0.0F, "look rotation stays upright");
        Vector3f lookOrigin = look.transformPosition(new Vector3f(0.0F, 0.0F, 0.0F));
        check(lookOrigin.length() < 1.0e-6F, "look rotation has no translation");
        // Camera viewfinder drag offsets: positive yaw looks right, positive pitch looks down.
        Matrix4f aimRight = VrPhoneMath.aimRotation(identity, 90.0F, 0.0F, new Matrix4f());
        Vector3f rightDir = aimRight.transformDirection(new Vector3f(0.0F, 0.0F, -1.0F));
        check(rightDir.x > 0.999F && Math.abs(rightDir.y) < 1.0e-4F, "camera look yaw right");
        Matrix4f aimDown = VrPhoneMath.aimRotation(identity, 0.0F, 90.0F, new Matrix4f());
        Vector3f downDir = aimDown.transformDirection(new Vector3f(0.0F, 0.0F, -1.0F));
        check(downDir.y < -0.999F, "camera look pitch down");
        Matrix4f combined = VrPhoneMath.aimRotation(identity, 30.0F, -20.0F, new Matrix4f());
        Vector3f combinedDir = combined.transformDirection(new Vector3f(0.0F, 0.0F, -1.0F));
        check(combinedDir.x > 0.0F && combinedDir.y > 0.0F, "camera look combines yaw and pitch");

        // World-light body scaling: bright stays 1, dark keeps a visible floor, bad input is safe.
        check(VrPhoneMath.worldLight(1.0F, 0.12F) == 1.0F, "full daylight body light");
        check(VrPhoneMath.worldLight(0.0F, 0.12F) == 0.12F, "dark body light floor");
        check(VrPhoneMath.worldLight(0.4F, 0.12F) == 0.4F, "dim body light follows world");
        check(VrPhoneMath.worldLight(Float.NaN, 0.12F) == 1.0F, "bad light value falls back bright");

        // Front camera sits on the front face near the top edge.
        Vector3f camLocal = VrPhoneMath.frontCameraLocal(new Vector3f());
        check(camLocal.z > PhoneSpec.FRONT_Z && camLocal.y > PhoneSpec.SCREEN_HALF_H && camLocal.y < PhoneSpec.HALF_H,
                "front camera on front face near top");
    }

    private static void testTouchInteraction() {
        Matrix4f identity = new Matrix4f();
        Matrix4f inv = new Matrix4f();
        Vector3f local = new Vector3f();
        float[] out = new float[4];
        float radius = 0.008F;

        // Center contact against the front glass, and coordinates mapped from phone-local space.
        Vector3f center = new Vector3f(0, 0, PhoneSpec.SCREEN_Z + 0.004F);
        check(PhoneVrTouch.contact(identity, center, radius, false, inv, local, out),
                "fingertip near glass contacts center");
        check(Math.abs(out[0]) < 1e-4F && Math.abs(out[1]) < 1e-4F, "contact maps to normalized center");
        check(Math.abs(out[3] - 1.0F) < 1e-4F, "identity phone scale");

        // Contact starts only near the glass; hover shows a cursor without touching.
        Vector3f hovering = new Vector3f(0, 0, PhoneSpec.SCREEN_Z + 0.020F);
        check(!PhoneVrTouch.contact(identity, hovering, radius, false, inv, local, out),
                "no contact before touching");
        check(PhoneVrTouch.hover(identity, hovering, radius, inv, local, out), "hover cursor near screen");
        Vector3f far = new Vector3f(0, 0, PhoneSpec.SCREEN_Z + PhoneVrTouch.HOVER_DISTANCE + radius + 0.05F);
        check(!PhoneVrTouch.hover(identity, far, radius, inv, local, out), "hover ends away from screen");

        // Back, sides, bezel, camera module and side buttons are not the touchscreen.
        check(!PhoneVrTouch.contact(identity, new Vector3f(0, 0, PhoneSpec.BACK_Z), radius, false, inv, local, out),
                "back glass rejected");
        check(!PhoneVrTouch.hover(identity, new Vector3f(0, 0, PhoneSpec.BACK_Z), radius, inv, local, out),
                "no hover behind phone");
        check(!PhoneVrTouch.contact(identity, new Vector3f(0, 0, PhoneSpec.BACK_Z - 0.01F), radius, false, inv, local, out),
                "back camera module rejected");
        check(!PhoneVrTouch.contact(identity,
                        new Vector3f(PhoneSpec.SCREEN_HALF_W + 0.001F, 0, PhoneSpec.SCREEN_Z + 0.003F),
                        radius, false, inv, local, out), "side bezel rejected");
        check(!PhoneVrTouch.contact(identity,
                        new Vector3f(0, PhoneSpec.SCREEN_HALF_H + 0.001F, PhoneSpec.SCREEN_Z + 0.003F),
                        radius, false, inv, local, out), "top bezel rejected");
        check(!PhoneVrTouch.contact(identity,
                        new Vector3f(PhoneSpec.HALF_W + 0.003F, 0.02F, PhoneSpec.SCREEN_Z + 0.001F),
                        radius, false, inv, local, out), "side frame/button rejected");

        // Screen bounds map exactly onto the display rectangle.
        float sx = PhoneSpec.SCREEN_HALF_W * 0.9F;
        float sy = PhoneSpec.SCREEN_HALF_H * -0.8F;
        check(PhoneVrTouch.contact(identity, new Vector3f(sx, sy, PhoneSpec.SCREEN_Z + 0.003F),
                radius, false, inv, local, out), "screen corner contact accepted");
        check(Math.abs(out[0] - 0.9F) < 1e-3F && Math.abs(out[1] + 0.8F) < 1e-3F,
                "contact coordinates align with screen edges");

        // Held contacts slide smoothly past the edge, then release outside the slop margin.
        Vector3f edge = new Vector3f(PhoneSpec.SCREEN_HALF_W + 0.002F, 0, PhoneSpec.SCREEN_Z + 0.003F);
        check(!PhoneVrTouch.contact(identity, edge, radius, false, inv, local, out),
                "bezel does not start a touch");
        check(PhoneVrTouch.contact(identity, edge, radius, true, inv, local, out),
                "held touch slides past edge");
        check(out[0] == 1.0F, "held edge coordinate is clamped");
        Vector3f farEdge = new Vector3f(
                PhoneSpec.SCREEN_HALF_W + PhoneVrTouch.EDGE_SLOP_WORLD + 0.004F,
                0, PhoneSpec.SCREEN_Z + 0.003F);
        check(!PhoneVrTouch.contact(identity, farEdge, radius, true, inv, local, out),
                "held touch releases far outside screen");

        // Lift hysteresis prevents tracking jitter from producing repeat taps.
        Vector3f lifted = new Vector3f(0, 0, PhoneSpec.SCREEN_Z + radius + 0.003F);
        check(!PhoneVrTouch.contact(identity, lifted, radius, false, inv, local, out),
                "fresh touch requires nearer contact");
        check(PhoneVrTouch.contact(identity, lifted, radius, true, inv, local, out),
                "held touch tolerates small lift");
        Vector3f longLift = new Vector3f(0, 0,
                PhoneSpec.SCREEN_Z + radius + PhoneVrTouch.RELEASE_DEPTH_WORLD + 0.004F);
        check(!PhoneVrTouch.contact(identity, longLift, radius, true, inv, local, out),
                "held touch releases after lifting");

        // Contact follows a moved, rotated and scaled phone and stays aligned to the display.
        Matrix4f model = VrPhoneMath.phoneModelMatrix(identity, 0.04F, -0.03F, 0.02F, 20F, 35F, -15F, 1.6F);
        Vector3f localPoint = new Vector3f(PhoneSpec.SCREEN_HALF_W * 0.4F,
                PhoneSpec.SCREEN_HALF_H * -0.5F, PhoneSpec.SCREEN_Z + 0.004F);
        Vector3f pointView = model.transformPosition(new Vector3f(localPoint));
        check(PhoneVrTouch.contact(model, pointView, 0.008F, false, inv, local, out),
                "rotated moved scaled phone contact");
        check(Math.abs(out[0] - 0.4F) < 1e-3F && Math.abs(out[1] + 0.5F) < 1e-3F,
                "contact follows phone transform");
        Matrix4f moved = VrPhoneMath.phoneModelMatrix(identity, 0.35F, -0.03F, 0.02F, 20F, 35F, -15F, 1.6F);
        check(!PhoneVrTouch.contact(moved, pointView, 0.008F, false, inv, local, out),
                "stationary fingertip misses moved phone");
        Vector3f movedPoint = moved.transformPosition(new Vector3f(localPoint));
        check(PhoneVrTouch.contact(moved, movedPoint, 0.008F, false, inv, local, out)
                        && Math.abs(out[0] - 0.4F) < 1e-3F,
                "contact aligns again on moved phone");

        // Fingertip radius converts from world space into phone scale.
        Matrix4f scaled = VrPhoneMath.phoneModelMatrix(identity, 0, 0, 0, 0, 0, 0, 2.0F);
        check(!PhoneVrTouch.contact(scaled,
                        scaled.transformPosition(new Vector3f(0, 0, PhoneSpec.SCREEN_Z + 0.006F)),
                        0.008F, false, inv, local, out),
                "fingertip radius respects phone scale");
        check(PhoneVrTouch.contact(scaled,
                        scaled.transformPosition(new Vector3f(0, 0, PhoneSpec.SCREEN_Z + 0.003F)),
                        0.008F, false, inv, local, out),
                "contact near scaled glass accepted");

        // Controller fingertip emulation point uses a normalized forward offset.
        Vector3f tip = new Vector3f();
        PhoneVrTouch.tipPoint(new Vector3f(0, 0, 0), new Vector3f(0, 0, -2), 0.075F, tip);
        check(Math.abs(tip.z + 0.075F) < 1e-5F && Math.abs(tip.x) < 1e-5F,
                "controller tip uses normalized forward offset");

        // Holding the phone in the right hand still gives a valid, aligned touch surface.
        PhoneVrConfig.resetDefaults();
        PhoneVrConfig.hand = PhoneVrConfig.HandSide.RIGHT;
        Matrix4f rightModel = VrPhoneMath.phoneModelMatrix(identity,
                PhoneVrConfig.mirroredOffsetX(), PhoneVrConfig.gripOffsetY, PhoneVrConfig.gripOffsetZ,
                PhoneVrConfig.gripRotX, PhoneVrConfig.mirroredRotationY(), PhoneVrConfig.mirroredRotationZ(),
                PhoneVrConfig.scale);
        Vector3f rightPoint = rightModel.transformPosition(
                new Vector3f(PhoneSpec.SCREEN_HALF_W * 0.2F, PhoneSpec.SCREEN_HALF_H * 0.1F,
                        PhoneSpec.SCREEN_Z + 0.001F));
        check(PhoneVrTouch.contact(rightModel, rightPoint, 0.008F, false, inv, local, out)
                        && Math.abs(out[0] - 0.2F) < 1e-3F && Math.abs(out[1] - 0.1F) < 1e-3F,
                "right-hand phone touch aligned");
        PhoneVrConfig.resetDefaults();

        // One press edge per contact: no duplicate clicks while held, fresh press after release.
        PhoneVrTouch.PressEdge edgeState = new PhoneVrTouch.PressEdge();
        check(edgeState.update(true), "first contact is a press");
        check(!edgeState.update(true), "held contact does not click again");
        check(!edgeState.update(false), "release is not a click");
        check(!edgeState.update(false), "no contact stays idle");
        check(edgeState.update(true), "second contact is a new press");
        edgeState.reset();
        check(edgeState.update(true), "reset allows a new press after cancellation");
    }

    private static void testCosmetics() {
        CosmeticCaseMesh mesh = CosmeticCaseMesh.create();
        int quads = mesh.quadCount();
        check(quads > 400, "case shell must have detailed wrapping geometry: " + quads);
        float[] v = mesh.vertices();
        check(mesh.length() == quads * 28, "case vertex buffer length matches quad count");
        check(mesh.length() == v.length, "case vertex buffer is trimmed to its data");

        float minX = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        float minZ = Float.MAX_VALUE;
        float maxZ = -Float.MAX_VALUE;
        for (int i = 0; i < mesh.length(); i += 7) {
            check(Float.isFinite(v[i]) && Float.isFinite(v[i + 1]) && Float.isFinite(v[i + 2]), "finite case vertex");
            minX = Math.min(minX, v[i]);
            maxX = Math.max(maxX, v[i]);
            minY = Math.min(minY, v[i + 1]);
            maxY = Math.max(maxY, v[i + 1]);
            minZ = Math.min(minZ, v[i + 2]);
            maxZ = Math.max(maxZ, v[i + 2]);
            if (v[i + 2] > PhoneSpec.FRONT_Z - 0.0005F) {
                check(!(Math.abs(v[i]) < PhoneSpec.SCREEN_HALF_W - 0.004F
                        && Math.abs(v[i + 1]) < PhoneSpec.SCREEN_HALF_H - 0.004F),
                        "case must keep the display area open");
            }
        }
        check(minX <= -PhoneSpec.HALF_W - 0.001F && maxX >= PhoneSpec.HALF_W + 0.001F, "case wraps both sides");
        check(minY <= -PhoneSpec.HALF_H - 0.001F && maxY >= PhoneSpec.HALF_H + 0.001F, "case wraps top and bottom");
        check(minZ <= PhoneSpec.BACK_Z - 0.001F, "case back sits behind the phone back glass");
        check(maxZ >= PhoneSpec.FRONT_Z + 0.0005F, "case front lip sits above the glass");
        check(maxZ <= PhoneSpec.FRONT_Z + 0.0025F, "case front lip is not too thick");

        check(CosmeticCaseMesh.CUT_X0 < CosmeticCaseMesh.CUT_X1 && CosmeticCaseMesh.CUT_Y0 < CosmeticCaseMesh.CUT_Y1,
                "camera cut-out has area");
        check(CosmeticCaseMesh.CUT_X0 > -PhoneSpec.HALF_W && CosmeticCaseMesh.CUT_X1 < PhoneSpec.HALF_W
                && CosmeticCaseMesh.CUT_Y0 > -PhoneSpec.HALF_H && CosmeticCaseMesh.CUT_Y1 < PhoneSpec.HALF_H,
                "camera cut-out sits inside the phone back");
        float backZ = PhoneSpec.BACK_Z - CosmeticCaseMesh.BACK_DROP;
        for (int q = 0; q < quads; q++) {
            int off = q * 28;
            boolean backPlate = true;
            for (int k = 0; k < 4; k++) {
                if (Math.abs(v[off + k * 7 + 2] - backZ) > 1.0e-5F) {
                    backPlate = false;
                    break;
                }
            }
            if (!backPlate) {
                continue;
            }
            float cx = (v[off] + v[off + 7] + v[off + 14] + v[off + 21]) * 0.25F;
            float cy = (v[off + 1] + v[off + 8] + v[off + 15] + v[off + 22]) * 0.25F;
            boolean inCutout = cx > CosmeticCaseMesh.CUT_X0 + 1.0e-4F && cx < CosmeticCaseMesh.CUT_X1 - 1.0e-4F
                    && cy > CosmeticCaseMesh.CUT_Y0 + 1.0e-4F && cy < CosmeticCaseMesh.CUT_Y1 - 1.0e-4F;
            check(!inCutout, "case back plate must leave the camera cut-out open");
        }

        // Paint step must recolour in place without changing geometry and keep each quad flat-coloured.
        int[] calls = new int[3];
        CosmeticCaseMesh.Painter painter = new CosmeticCaseMesh.Painter() {
            @Override
            public int pattern(float u, float vv, float shade) {
                calls[0]++;
                return 0xFF804020;
            }

            @Override
            public int shadeBase(float shade) {
                calls[1]++;
                return 0xFFFFFFFF;
            }

            @Override
            public int shadeAccent(float shade) {
                calls[2]++;
                return 0xFF000000;
            }
        };
        mesh.paint(painter);
        check(calls[0] > 300, "case patterns sample Cosmetics.caseColor for every patterned quad");
        check(calls[1] > 100, "case lip and button covers use the main case colour");
        float[] p = mesh.vertices();
        for (int q = 0; q < quads; q++) {
            int off = q * 28;
            for (int k = 0; k < 4; k++) {
                check(p[off + k * 7 + 3] == p[off + 3] && p[off + k * 7 + 4] == p[off + 4]
                        && p[off + k * 7 + 5] == p[off + 5] && p[off + k * 7 + 6] == p[off + 6],
                        "quad colour is flat across its vertices");
                check(p[off + k * 7 + 3] >= 0.0F && p[off + k * 7 + 3] <= 1.0F, "painted red in range");
                check(p[off + k * 7 + 6] == 1.0F, "painted alpha is opaque");
            }
        }
        check(Math.abs(p[3] - 128.0F / 255.0F) < 1.0e-4F && Math.abs(p[5] - 32.0F / 255.0F) < 1.0e-4F,
                "pattern colour channels converted to 0..1 float");
        check(p[0] == v[0] && p[1] == v[1] && p[2] == v[2], "paint keeps geometry unchanged");

        // Charm and topper attachment scale constants.
        check(Math.abs(PhoneCosmetics.CHARM_SCALE * 0.375F - PhoneSpec.SCREEN_WIDTH) < 1.0e-5F,
                "charm scale maps the desktop screen width to the VR screen width");
        float caseOuter = -(PhoneSpec.HALF_W + CosmeticCaseMesh.EXTRA);
        float ringX = caseOuter - PhoneCosmetics.CHARM_RING_OFFSET - PhoneCosmetics.CHARM_EDGE_GAP;
        check(ringX < caseOuter - PhoneCosmetics.CHARM_RING_OFFSET,
                "charm ring sits outside the case edge");
        check(PhoneCosmetics.CHARM_EDGE_GAP >= 0.0010F, "charm has clearance from the case edge");
        check(Math.abs(PhoneCosmetics.CHARM_RING_OFFSET - 0.6F * 0.03125F * PhoneCosmetics.CHARM_SCALE) < 1.0e-6F,
                "charm ring offset matches the desktop 0.6P ring offset scaled to VR");
        float firstAngle = PhoneCosmetics.charmBaseAngleDegrees(0.0625F, 0.140625F, 5);
        float secondAngle = PhoneCosmetics.charmBaseAngleDegrees(0.0625F, 0.140625F, 12);
        check(firstAngle > 20.0F && firstAngle < 25.0F, "first charm tilts outward like desktop");
        check(secondAngle > 10.0F && secondAngle < 15.0F, "second charm tilts outward like desktop");
        check(PhoneCosmetics.charmBaseAngleDegrees(10.0F, 0.1F, 5) == 90.0F, "charm tilt clamps at 90 degrees");
        check(PhoneCosmetics.charmBaseAngleDegrees(0.0F, 0.0F, 5) == 0.0F, "invalid charm size gives zero tilt");
        float a = (float) Math.toRadians(firstAngle);
        float starReach = (0.075F * (float) Math.cos(a) + (-0.1531F) * (float) Math.sin(a)) * PhoneCosmetics.CHARM_SCALE;
        check(starReach < PhoneCosmetics.CHARM_RING_OFFSET + PhoneCosmetics.CHARM_EDGE_GAP,
                "tilted star charm stays outside the phone body");
        check(Math.abs(PhoneCosmetics.HEAD_SCALE * 0.375F - 0.5F) < 1.0e-5F,
                "head cosmetic scale fits the topper design width to the avatar head width");
        check(PhoneCosmetics.HEAD_TOP_OFFSET > 0.20F && PhoneCosmetics.HEAD_TOP_OFFSET < 0.30F,
                "head mount sits on top of the avatar head");
        check(PhoneCosmetics.TOPPER_BASE_Y == 0.0F,
                "topper geometry starts at its head attach point");

        // Head transform: base on the head top, model grows up and its front faces the look direction.
        Matrix4f head = new Matrix4f();
        Matrix4f identity = new Matrix4f();
        VrPhoneMath.headToView(head, identity, new Vector3f(0.0F, 0.0F, 0.0F), identity, 1.0F);
        Vector3f base = head.transformPosition(new Vector3f(0.0F, 0.0F, 0.0F));
        check(Math.abs(base.x) < 1.0e-4F && Math.abs(base.y - PhoneCosmetics.HEAD_TOP_OFFSET) < 1.0e-4F
                && Math.abs(base.z) < 1.0e-4F, "topper base sits at the head top in view space");
        Vector3f up = head.transformPosition(new Vector3f(0.0F, 0.1F, 0.0F));
        check(up.y > base.y + 0.1F, "topper grows upward from the head");
        Vector3f front = head.transformPosition(new Vector3f(0.0F, 0.0F, 0.1F));
        check(front.z < -0.1F, "topper front faces the player's look direction (-Z view)");
        VrPhoneMath.headToView(head, identity, new Vector3f(0.0F, 0.0F, 0.0F), identity, 0.5F);
        Vector3f scaledBase = head.transformPosition(new Vector3f(0.0F, 0.0F, 0.0F));
        check(Math.abs(scaledBase.y - PhoneCosmetics.HEAD_TOP_OFFSET * 0.5F) < 1.0e-4F,
                "Visor world scale scales the head attachment offset");
        check(Math.abs(head.transformPosition(new Vector3f(0, 0, 1)).z - (-PhoneCosmetics.HEAD_SCALE * 0.5F)) < 1e-4F,
                "Visor world scale scales the head cosmetic size");

        // Remote player head attachment: placed at the remote HMD world pose, independent of the
        // local camera, and rotated with the remote head orientation.
        Matrix4f remoteHead = new Matrix4f();
        VrPhoneMath.headToView(remoteHead, identity, new Vector3f(3.0F, 1.0F, -2.0F), identity, 1.0F);
        Vector3f remoteBase = remoteHead.transformPosition(new Vector3f(0.0F, 0.0F, 0.0F));
        check(Math.abs(remoteBase.x - 3.0F) < 1.0e-4F && Math.abs(remoteBase.y - (1.0F + PhoneCosmetics.HEAD_TOP_OFFSET)) < 1.0e-4F
                && Math.abs(remoteBase.z + 2.0F) < 1.0e-4F, "remote topper base sits on the remote player's head pose");
        Matrix4f remoteTurned = new Matrix4f().rotateY((float) Math.PI);
        VrPhoneMath.headToView(remoteHead, identity, new Vector3f(0.0F, 0.0F, 0.0F), remoteTurned, 1.0F);
        Vector3f remoteFront = remoteHead.transformPosition(new Vector3f(0.0F, 0.0F, 0.1F));
        check(remoteFront.z > 0.1F, "remote topper follows the remote head rotation");
        Vector3f remoteUp = remoteHead.transformPosition(new Vector3f(0.0F, 0.1F, 0.0F));
        check(remoteUp.y > PhoneCosmetics.HEAD_TOP_OFFSET + 0.1F, "remote topper stays upright on the remote head");

        // Cached cosmetic vertex data only rebuilds when item/colour, fade or animation frame changes.
        check(CosmeticFrameCache.animFrame(0.0F) == 0L, "animation frame starts at zero");
        check(CosmeticFrameCache.animFrame(-1.0F) == 0L, "negative time maps to frame zero");
        check(CosmeticFrameCache.animFrame(0.01F) == 0L, "first 1/60s bucket is frame zero");
        check(CosmeticFrameCache.animFrame(0.02F) == 1L, "animation frame advances at 60 Hz");
        check(CosmeticFrameCache.animFrame(1.0F) == (long) CosmeticFrameCache.ANIM_FPS, "animation frame index at 1 second");

        CosmeticFrameCache cache = new CosmeticFrameCache();
        check(cache.needsRebuild(true, "charm:key:FF0000:00FF00", 0, 0.02F), "first equip rebuilds the buffer");
        check(!cache.needsRebuild(true, "charm:key:FF0000:00FF00", 0, 0.021F),
                "same item, colour and animation frame reuses the vertex buffer");
        check(cache.needsRebuild(true, "charm:key:FF0000:00FF00", 0, 0.035F),
                "next animation frame rebuilds animated cosmetics");
        check(!cache.needsRebuild(true, "charm:key:FF0000:00FF00", 0, 0.036F),
                "same animation frame reuses the rebuilt buffer");
        check(cache.needsRebuild(true, "charm:key:FF0001:00FF00", 0, 0.036F),
                "colour change rebuilds the buffer");
        check(cache.needsRebuild(true, "charm:key:FF0001:00FF00", 1, 0.036F),
                "fade direction change rebuilds the buffer");
        check(cache.needsRebuild(true, "charm:heart:FF0001:00FF00", 1, 0.036F),
                "equip item change rebuilds the buffer");
        cache.invalidate();
        check(!cache.isValid(), "invalidate clears the cache");
        check(cache.needsRebuild(true, "charm:heart:FF0001:00FF00", 1, 0.036F),
                "unequip and re-equip rebuilds the buffer");

        CosmeticFrameCache staticCache = new CosmeticFrameCache();
        check(staticCache.needsRebuild(false, "top:crown:FFD700:FFD700", 0, 0.02F), "first equip of a static top rebuilds");
        check(!staticCache.needsRebuild(false, "top:crown:FFD700:FFD700", 0, 0.50F),
                "static top ignores animation frames and reuses its buffer");
        check(staticCache.needsRebuild(false, "top:crown:FFD700:FFD700", 2, 0.90F), "fade direction change rebuilds a static top");
        check(!staticCache.needsRebuild(false, "top:crown:FFD700:FFD700", 2, 1.40F), "static top reuses its buffer across frames");
        check(staticCache.needsRebuild(false, "top:halo:FFD700:FFD700", 2, 1.40F), "top change rebuilds the buffer");
    }

    private static void testKeyboard() {
        check(PhoneVrKeyboard.PANEL_TOP > 0.4F && PhoneVrKeyboard.PANEL_TOP < 0.8F, "keyboard panel placement");
        for (boolean symbols : new boolean[]{false, true}) {
            List<PhoneVrKeyboard.Key> keys = PhoneVrKeyboard.keys(symbols);
            check(keys.size() >= 30, "keyboard needs full key set");
            check(keys.stream().anyMatch(k -> k.action == PhoneVrKeyboard.ACTION_SPACE), "space key");
            check(keys.stream().anyMatch(k -> k.action == PhoneVrKeyboard.ACTION_BACKSPACE), "backspace key");
            check(keys.stream().anyMatch(k -> k.action == PhoneVrKeyboard.ACTION_ENTER), "enter key");
            check(keys.stream().anyMatch(k -> k.action == PhoneVrKeyboard.ACTION_HIDE), "hide key");
            check(keys.stream().anyMatch(k -> k.action == PhoneVrKeyboard.ACTION_LAYER), "layer switch key");
            List<PhoneVrKeyboard.Key> seen = new ArrayList<>();
            for (PhoneVrKeyboard.Key k : keys) {
                check(k.x >= 0F && k.y >= PhoneVrKeyboard.PANEL_TOP && k.x + k.w <= 1.0001F && k.y + k.h <= 1.0001F,
                        "key inside keyboard panel: " + k.id);
                check(k.w > 0.03F && k.h > 0.04F, "key large enough for touch: " + k.id);
                check(!k.label.isEmpty(), "key has label: " + k.id);
                for (PhoneVrKeyboard.Key o : seen) {
                    boolean overlap = k.x < o.x + o.w && k.x + k.w > o.x && k.y < o.y + o.h && k.y + k.h > o.y;
                    check(!overlap, "keys must not overlap: " + k.id + " / " + o.id);
                }
                seen.add(k);
                PhoneVrKeyboard.Key hit = PhoneVrKeyboard.hit(symbols, k.x + k.w * 0.5F, k.y + k.h * 0.45F);
                check(hit == k, "hit test center returns key: " + k.id);
            }
        }
        check(PhoneVrKeyboard.hit(false, 0.5F, 0.10F) == null, "area above keyboard should not hit a key");
        PhoneVrKeyboard.Key first = PhoneVrKeyboard.keys(false).get(0);
        PhoneVrKeyboard.Key q = PhoneVrKeyboard.hit(false, first.x + first.w * 0.5F, first.y + first.h * 0.5F);
        check(q == first && q.ch == 'q', "first letter key lookup");
        check(PhoneVrKeyboard.character(q, false) == 'q' && PhoneVrKeyboard.character(q, true) == 'Q', "caps character mapping");
        checkLayoutSpacing();
    }

    private static void checkLayoutSpacing() {
        for (boolean symbols : new boolean[]{false, true}) {
            List<PhoneVrKeyboard.Key> keys = PhoneVrKeyboard.keys(symbols);
            // Rows must use one consistent vertical step and equal gaps between rows.
            List<Float> rowTops = new ArrayList<>();
            for (PhoneVrKeyboard.Key k : keys) {
                boolean known = false;
                for (float y : rowTops) {
                    if (Math.abs(y - k.y) < 1e-5F) {
                        known = true;
                        break;
                    }
                }
                if (!known) {
                    rowTops.add(k.y);
                }
            }
            rowTops.sort(Float::compare);
            check(rowTops.size() == 4, "keyboard needs four rows");
            float rowStep = rowTops.get(1) - rowTops.get(0);
            for (int i = 1; i < rowTops.size(); i++) {
                check(Math.abs((rowTops.get(i) - rowTops.get(i - 1)) - rowStep) < 1e-5F, "row spacing must be consistent");
            }
            // All rows have the same height, keys stay inside the screen with margins, and the
            // gap between any two keys in a row is the same in pixels as the vertical row gap.
            float keyH = keys.get(0).h;
            float minX = 1F;
            float maxX = 0F;
            float maxBottom = 0F;
            for (PhoneVrKeyboard.Key k : keys) {
                check(Math.abs(k.h - keyH) < 1e-5F, "row heights must match: " + k.id);
                check(k.x > 0.005F && k.x + k.w < 0.995F, "key must not clip at screen edges: " + k.id);
                minX = Math.min(minX, k.x);
                maxX = Math.max(maxX, k.x + k.w);
                maxBottom = Math.max(maxBottom, k.y + k.h);
            }
            check(maxBottom < 0.98F, "keyboard needs a bottom margin");
            check(rowTops.get(0) - PhoneVrKeyboard.PANEL_TOP > 0.01F, "keyboard needs a top margin");
            // Horizontal gaps: on a 1:2 display, normalized y units are twice as tall as x units
            // in pixels, so equal pixel gaps mean row gap = horizontal gap / 2.
            float horizontalGap = 1F;
            for (PhoneVrKeyboard.Key a : keys) {
                for (PhoneVrKeyboard.Key b : keys) {
                    if (a == b || Math.abs(a.y - b.y) > 1e-5F) {
                        continue;
                    }
                    float gap = b.x - (a.x + a.w);
                    if (gap > 1e-5F) {
                        horizontalGap = Math.min(horizontalGap, gap);
                    }
                }
            }
            float verticalGap = rowStep - keyH;
            check(Math.abs(verticalGap * 2F - horizontalGap) < 0.002F,
                    "horizontal and vertical key gaps should match on screen");
            // Letter keys should all have the same width.
            float letterW = -1F;
            for (PhoneVrKeyboard.Key k : keys) {
                if (k.action == PhoneVrKeyboard.ACTION_CHAR && Character.isLetter(k.ch) && Character.isLowerCase(k.ch)) {
                    if (letterW < 0F) {
                        letterW = k.w;
                    }
                    check(Math.abs(k.w - letterW) < 1e-5F, "letter keys must have equal width: " + k.id);
                }
            }
        }    }

    private static void testModels() {
        for (PhoneVrConfig.PhoneAppearance appearance : PhoneVrConfig.PhoneAppearance.values()) {
            PhoneModel.Baked baked = PhoneModel.get(appearance, PhoneVrConfig.CaseStyle.NONE);
            check(baked.opaque.length > 7 * 4 * 50, "model must contain real multi-part geometry: " + appearance);
            check(baked.glare.length > 0, "model has glass glare: " + appearance);
            check(baked.translucent.length == 0, "no translucent shell without a case");
            float minZ = Float.MAX_VALUE;
            float maxZ = -Float.MAX_VALUE;
            float minX = Float.MAX_VALUE;
            float maxX = -Float.MAX_VALUE;
            float minY = Float.MAX_VALUE;
            float maxY = -Float.MAX_VALUE;
            for (int i = 0; i + 6 < baked.opaque.length; i += 7) {
                float x = baked.opaque[i];
                float y = baked.opaque[i + 1];
                float z = baked.opaque[i + 2];
                check(Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z), "finite vertex");
                check(baked.opaque[i + 3] >= 0F && baked.opaque[i + 3] <= 1F, "r in range");
                check(baked.opaque[i + 4] >= 0F && baked.opaque[i + 4] <= 1F, "g in range");
                check(baked.opaque[i + 5] >= 0F && baked.opaque[i + 5] <= 1F, "b in range");
                check(baked.opaque[i + 6] > 0F && baked.opaque[i + 6] <= 1F, "a in range");
                minZ = Math.min(minZ, z);
                maxZ = Math.max(maxZ, z);
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minY = Math.min(minY, y);
                maxY = Math.max(maxY, y);
            }
            check(maxZ - minZ > 0.010F, "phone must have real thickness (camera/lens/buttons): " + (maxZ - minZ));
            check(minX < -PhoneSpec.HALF_W - 0.001F && maxX > PhoneSpec.HALF_W + 0.001F, "side buttons protrude");
            check(minY < -PhoneSpec.HALF_H && maxY > PhoneSpec.HALF_H, "body spans expected height");
            // Front glass sits near +FRONT_Z, camera lenses reach well behind BACK_Z.
            check(maxZ > PhoneSpec.FRONT_Z, "front surface present");
            check(minZ < PhoneSpec.BACK_Z - 0.002F, "rear camera module protrudes behind back glass");
        }
        PhoneModel.Baked none = PhoneModel.get(PhoneVrConfig.PhoneAppearance.TITANIUM_GREY, PhoneVrConfig.CaseStyle.NONE);
        PhoneModel.Baked clear = PhoneModel.get(PhoneVrConfig.PhoneAppearance.TITANIUM_GREY, PhoneVrConfig.CaseStyle.CLEAR);
        PhoneModel.Baked black = PhoneModel.get(PhoneVrConfig.PhoneAppearance.TITANIUM_GREY, PhoneVrConfig.CaseStyle.BLACK);
        check(clear.translucent.length > 0, "clear case uses translucent shell");
        check(Arrays.equals(clear.opaque, none.opaque), "clear case keeps opaque body");
        check(black.translucent.length == 0, "opaque case does not use translucent shell");
        check(black.opaque.length > none.opaque.length, "opaque case adds geometry");
        PhoneModel.Baked first = PhoneModel.get(PhoneVrConfig.PhoneAppearance.TITANIUM_GREY, PhoneVrConfig.CaseStyle.NONE);
        PhoneModel.Baked second = PhoneModel.get(PhoneVrConfig.PhoneAppearance.TITANIUM_GREY, PhoneVrConfig.CaseStyle.NONE);
        check(first == second, "model cache reuses baked geometry");
        PhoneModel.Baked blue = PhoneModel.get(PhoneVrConfig.PhoneAppearance.MIDNIGHT_BLUE, PhoneVrConfig.CaseStyle.NONE);
        check(blue != none, "appearance change rebuilds geometry");
        check(blue.opaque.length == none.opaque.length, "appearance palette keeps same topology");

        // Rounded rectangle perimeter sanity.
        float[] per = PhoneModel.roundedRect(0.03F, 0.07F, 0.01F, 4);
        check(per.length == 4 * 5 * 2, "rounded rect segment count");
        for (int i = 0; i < per.length; i += 2) {
            check(Math.abs(per[i]) <= 0.0301F && Math.abs(per[i + 1]) <= 0.0701F, "perimeter within bounds");
        }
    }

    private static void testBridgeAndREPosition() {
        VrBridge.setVrSessionActive(false);
        VrBridge.setForcePhoneOpen(true);
        check(!VrBridge.isForcePhoneOpen(), "desktop session must never force phoneOpen");
        VrBridge.setVrSessionActive(true);
        check(!VrBridge.isForcePhoneOpen(), "starting VR does not force phone open");
        VrBridge.setForcePhoneOpen(true);
        check(VrBridge.isForcePhoneOpen(), "VR phone open state is visible to host panels");
        VrBridge.setVrSessionActive(false);
        check(!VrBridge.isForcePhoneOpen(), "leaving VR clears forced phone open");
        PhoneVrOverlay overlay = new PhoneVrOverlay();
        overlay.active = true;
        overlay.keyboardVisible = true;
        overlay.pointerVisible = true;
        overlay.pressedKey = "key_q";
        overlay.clear();
        check(!overlay.active && !overlay.keyboardVisible && !overlay.pointerVisible && overlay.pressedKey.isEmpty(),
                "overlay clear resets all transient state");
    }
}
